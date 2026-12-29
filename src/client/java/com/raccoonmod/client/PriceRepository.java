package com.raccoonmod.client;

import com.raccoonmod.items.SkyblockItemIndex;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.prices.PriceBook;
import com.raccoonmod.prices.SkyblockPricesCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;

/**
 * Owns the SkyBlock market price snapshot used to value drops and filter cheap ones out.
 *
 * <p>Resolution order at startup: local cache from a previous online refresh, bundled snapshot
 * shipped in the jar, then nothing. When the snapshot is older than
 * {@link #REFRESH_INTERVAL_MILLIS} it is refreshed in the background from the public Hypixel API:
 * the Bazaar endpoint ({@code /bz sell offer} = cheapest {@code sell_summary} price) and every page
 * of the Auction House endpoint (lowest Buy-It-Now per item name = {@code /ah lowest bin}).</p>
 */
public final class PriceRepository {
	public static final URI BAZAAR_URI = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
	public static final String AUCTIONS_PAGE_URI = "https://api.hypixel.net/v2/skyblock/auctions?page=";
	public static final String CACHE_FILE_NAME = "raccoonmod_prices.tsv.gz";
	/** Refresh market prices once a day. */
	public static final long REFRESH_INTERVAL_MILLIS = 24L * 60L * 60L * 1000L;
	/** Wait this long before retrying after a failed download. */
	public static final long RETRY_DELAY_MILLIS = 15L * 60L * 1000L;
	private static final int AUCTION_THREADS = 6;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(40);

	private static final Logger LOGGER = LoggerFactory.getLogger("raccoonmod");

	public enum Source {
		BUNDLED("bundled snapshot"),
		CACHE("local cache"),
		ONLINE("Hypixel API"),
		EMPTY("unavailable");

		private final String label;

		Source(String label) {
			this.label = label;
		}

		public String label() {
			return this.label;
		}
	}

	private final Path cachePath;
	private final AtomicReference<PriceBook> book = new AtomicReference<>(PriceBook.EMPTY);
	private final AtomicReference<Source> source = new AtomicReference<>(Source.EMPTY);
	private final AtomicBoolean refreshing = new AtomicBoolean(false);
	private volatile String lastError;
	private volatile long nextRefreshAttemptMillis;

	public PriceRepository(Path cachePath) {
		this.cachePath = cachePath;
	}

	/** Loads the freshest prices available offline: the disk cache if usable, else the bundled snapshot. */
	public void loadInitial() {
		PriceBook cached = this.tryLoadCache();
		if (cached != null && !cached.isEmpty()) {
			this.book.set(cached);
			this.source.set(Source.CACHE);
			return;
		}
		PriceBook bundled = tryLoadBundled();
		if (bundled != null && !bundled.isEmpty()) {
			this.book.set(bundled);
			this.source.set(Source.BUNDLED);
		} else {
			this.book.set(PriceBook.EMPTY);
			this.source.set(Source.EMPTY);
		}
	}

	/** Starts a background refresh when the prices are missing or older than a day. */
	public void refreshIfStaleAsync() {
		long now = System.currentTimeMillis();
		PriceBook current = this.book.get();
		long fetchedAt = current.fetchedAt();
		boolean fresh = !current.isEmpty() && fetchedAt > 0L && now - fetchedAt < REFRESH_INTERVAL_MILLIS;
		if (fresh || now < this.nextRefreshAttemptMillis) {
			return;
		}
		this.refreshAsync();
	}

	/**
	 * Starts an asynchronous download of the Bazaar and Auction House prices and swaps them in on
	 * success. The previous snapshot stays in use until the new one is complete.
	 *
	 * @return false when a refresh is already running
	 */
	public boolean refreshAsync() {
		if (!this.refreshing.compareAndSet(false, true)) {
			return false;
		}
		Thread thread = new Thread(this::downloadAndSwap, "raccoonmod-prices");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	private void downloadAndSwap() {
		try {
			PriceBook downloaded = download();
			if (downloaded.isEmpty()) {
				throw new IOException("empty response");
			}
			this.book.set(downloaded);
			this.source.set(Source.ONLINE);
			this.lastError = null;
			this.nextRefreshAttemptMillis = 0L;
			try {
				SkyblockPricesCodec.writeGzip(downloaded, this.cachePath);
			} catch (IOException e) {
				LOGGER.warn("[raccoonmod] Could not write the SkyBlock price cache {}: {}", this.cachePath, e.getMessage());
			}
			LOGGER.info("[raccoonmod] SkyBlock prices refreshed: {} Bazaar offers, {} Auction House lowest BIN prices.",
					downloaded.bazaarSize(), downloaded.auctionSize());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			this.lastError = "interrupted";
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
		} catch (Exception e) {
			this.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
			LOGGER.warn("[raccoonmod] Could not refresh SkyBlock prices ({}), will retry later.", this.lastError);
		} finally {
			this.refreshing.set(false);
		}
	}

	private static PriceBook download() throws IOException, InterruptedException {
		HttpClient client = HttpClient.newBuilder()
				.connectTimeout(CONNECT_TIMEOUT)
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();

		// 1) Bazaar: cheapest sell offer of every product.
		Map<String, Long> bazaar;
		try (Reader reader = openJson(client, BAZAAR_URI)) {
			bazaar = SkyblockPricesCodec.parseBazaar(reader);
		}

		// 2) Auction House: lowest Buy-It-Now of every item, across all pages.
		SkyblockPricesCodec.AuctionPage first;
		try (Reader reader = openJson(client, URI.create(AUCTIONS_PAGE_URI + 0))) {
			first = SkyblockPricesCodec.parseAuctionPage(reader);
		}
		int totalPages = first.totalPages();
		Map<String, Long> lowestBin = new HashMap<>(first.lowestBin());
		if (totalPages > 1) {
			ExecutorService pool = Executors.newFixedThreadPool(Math.min(AUCTION_THREADS, totalPages - 1), runnable -> {
				Thread thread = new Thread(runnable, "raccoonmod-prices-page");
				thread.setDaemon(true);
				return thread;
			});
			try {
				List<Future<SkyblockPricesCodec.AuctionPage>> futures = new ArrayList<>(totalPages - 1);
				for (int page = 1; page < totalPages; page++) {
					int pageNumber = page;
					futures.add(pool.submit(() -> fetchAuctionPage(client, pageNumber)));
				}
				for (Future<SkyblockPricesCodec.AuctionPage> future : futures) {
					SkyblockPricesCodec.AuctionPage auctionPage;
					try {
						auctionPage = future.get();
					} catch (ExecutionException e) {
						Throwable cause = e.getCause();
						if (cause instanceof IOException io) {
							throw io;
						}
						if (cause instanceof InterruptedException interrupted) {
							throw interrupted;
						}
						throw new IOException("unreadable Auction House page: " + cause, cause);
					}
					auctionPage.lowestBin().forEach((name, price) -> lowestBin.merge(name, price, Math::min));
				}
			} finally {
				pool.shutdownNow();
			}
		}
		if (bazaar.isEmpty() && lowestBin.isEmpty()) {
			throw new IOException("no prices fetched");
		}
		return PriceBook.of(bazaar, lowestBin, System.currentTimeMillis());
	}

	private static SkyblockPricesCodec.AuctionPage fetchAuctionPage(HttpClient client, int page)
			throws IOException, InterruptedException {
		try (Reader reader = openJson(client, URI.create(AUCTIONS_PAGE_URI + page))) {
			return SkyblockPricesCodec.parseAuctionPage(reader);
		}
	}

	/** Opens a JSON response as a UTF-8 reader, transparently decompressing gzip bodies. */
	private static Reader openJson(HttpClient client, URI uri) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(uri)
				.timeout(REQUEST_TIMEOUT)
				.header("User-Agent", "raccoonmod/1.0")
				.header("Accept", "application/json")
				.header("Accept-Encoding", "gzip")
				.GET()
				.build();
		HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() != 200) {
			try (InputStream ignored = response.body()) {
				// drain/close
			}
			throw new IOException("HTTP " + response.statusCode() + " (" + uri.getPath() + ")");
		}
		InputStream body = response.body();
		String encoding = response.headers().firstValue("Content-Encoding").orElse("").toLowerCase(Locale.ROOT);
		if (encoding.contains("gzip")) {
			body = new GZIPInputStream(body, 1 << 16);
		}
		return new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
	}

	private PriceBook tryLoadCache() {
		try {
			if (!Files.isRegularFile(this.cachePath)) {
				return null;
			}
			try (InputStream in = Files.newInputStream(this.cachePath)) {
				return SkyblockPricesCodec.readGzip(in);
			}
		} catch (Exception e) {
			LOGGER.warn("[raccoonmod] Unreadable SkyBlock price cache ({}), using the bundled snapshot.", e.getMessage());
			return null;
		}
	}

	private static PriceBook tryLoadBundled() {
		try (InputStream in = PriceRepository.class.getResourceAsStream(SkyblockPricesCodec.BUNDLED_RESOURCE)) {
			if (in == null) {
				LOGGER.warn("[raccoonmod] Bundled price snapshot not found ({})", SkyblockPricesCodec.BUNDLED_RESOURCE);
				return null;
			}
			return SkyblockPricesCodec.readGzip(in);
		} catch (Exception e) {
			LOGGER.warn("[raccoonmod] Unreadable bundled price snapshot: {}", e.getMessage());
			return null;
		}
	}

	/** The prices currently in use. */
	public PriceBook book() {
		return this.book.get();
	}

	/**
	 * Resolves the coin value of a dropped item: Bazaar sell offer when the item is on the Bazaar,
	 * otherwise Auction House lowest bin, otherwise NPC sell price, otherwise empty.
	 */
	public Optional<ItemPrice> find(SkyblockItemIndex items, String rawName) {
		return this.book.get().find(items, rawName);
	}

	public Source source() {
		return this.source.get();
	}

	public boolean isRefreshing() {
		return this.refreshing.get();
	}

	/** Last refresh error message, or {@code null} when the last attempt succeeded. */
	public String lastError() {
		return this.lastError;
	}

	public Path cachePath() {
		return this.cachePath;
	}
}

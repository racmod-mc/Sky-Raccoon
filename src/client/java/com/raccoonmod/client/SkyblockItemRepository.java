package com.raccoonmod.client;

import com.raccoonmod.items.SkyblockItem;
import com.raccoonmod.items.SkyblockItemIndex;
import com.raccoonmod.items.SkyblockItemsCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns the Hypixel SkyBlock item list used to pick drop icons.
 *
 * <p>Resolution order: local cache from a previous online refresh, bundled snapshot shipped in the
 * jar, then nothing. When the list is older than {@link #REFRESH_INTERVAL_MILLIS} (or missing) it is
 * refreshed in the background from the public Hypixel API and cached under the config directory, so
 * new SkyBlock items get their real icon without shipping a mod update.</p>
 */
public final class SkyblockItemRepository {
	public static final URI API_URI = URI.create("https://api.hypixel.net/v2/resources/skyblock/items");
	public static final String CACHE_FILE_NAME = "raccoonmod_skyblock_items.tsv.gz";
	/** Refresh the list once a day. */
	public static final long REFRESH_INTERVAL_MILLIS = 24L * 60L * 60L * 1000L;
	/** Wait this long before retrying after a failed download. */
	public static final long RETRY_DELAY_MILLIS = 15L * 60L * 1000L;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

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
	private final AtomicReference<SkyblockItemIndex> index = new AtomicReference<>(SkyblockItemIndex.EMPTY);
	private final AtomicReference<SkyblockItemIndex> dropCatalog = new AtomicReference<>(SkyblockItemIndex.EMPTY);
	private final AtomicReference<Source> source = new AtomicReference<>(Source.EMPTY);
	private final AtomicBoolean refreshing = new AtomicBoolean(false);
	private volatile String lastError;
	private volatile long nextRefreshAttemptMillis;

	public SkyblockItemRepository(Path cachePath) {
		this.cachePath = cachePath;
	}

	/** Loads the freshest list available offline: the disk cache if usable, else the bundled snapshot. */
	public void loadInitial() {
		SkyblockItemIndex drops = this.tryLoadBundledDrops();
		this.dropCatalog.set(drops != null ? drops : SkyblockItemIndex.EMPTY);
		SkyblockItemIndex cached = this.tryLoadCache();
		if (cached != null && !cached.isEmpty()) {
			this.index.set(cached);
			this.source.set(Source.CACHE);
			return;
		}
		SkyblockItemIndex bundled = this.tryLoadBundled();
		if (bundled != null && !bundled.isEmpty()) {
			this.index.set(bundled);
			this.source.set(Source.BUNDLED);
		} else {
			this.index.set(SkyblockItemIndex.EMPTY);
			this.source.set(Source.EMPTY);
		}
	}

	/** Starts a background refresh when the current list is missing or was fetched more than a day ago. */
	public void refreshIfStaleAsync() {
		long now = System.currentTimeMillis();
		SkyblockItemIndex current = this.index.get();
		// Use our own fetch timestamp: the API's lastUpdated can already be days old when we download it.
		long fetchedAt = current.fetchedAt() > 0L ? current.fetchedAt() : current.updatedAt();
		boolean fresh = !current.isEmpty() && fetchedAt > 0L && now - fetchedAt < REFRESH_INTERVAL_MILLIS;
		if (fresh || now < this.nextRefreshAttemptMillis) {
			return;
		}
		this.refreshAsync();
	}

	/**
	 * Starts an asynchronous download of the public Hypixel item list and swaps it in on success.
	 *
	 * @return false when a refresh is already running
	 */
	public boolean refreshAsync() {
		if (!this.refreshing.compareAndSet(false, true)) {
			return false;
		}
		Thread thread = new Thread(this::downloadAndSwap, "raccoonmod-skyblock-items");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	private void downloadAndSwap() {
		try {
			SkyblockItemIndex downloaded = download();
			if (downloaded.isEmpty()) {
				throw new IOException("empty list");
			}
			long fetchedAt = System.currentTimeMillis();
			long updatedAt = downloaded.updatedAt() > 0L ? downloaded.updatedAt() : fetchedAt;
			SkyblockItemIndex fresh = SkyblockItemIndex.of(downloaded.items(), updatedAt, fetchedAt);
			this.index.set(fresh);
			this.source.set(Source.ONLINE);
			this.lastError = null;
			this.nextRefreshAttemptMillis = 0L;
			try {
				SkyblockItemsCodec.writeGzip(fresh, this.cachePath);
			} catch (IOException e) {
				LOGGER.warn("[raccoonmod] Could not write the SkyBlock item list cache {}: {}", this.cachePath, e.getMessage());
			}
			LOGGER.info("[raccoonmod] SkyBlock item list refreshed: {} items.", fresh.size());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			this.lastError = "interrupted";
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
		} catch (Exception e) {
			this.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
			LOGGER.warn("[raccoonmod] Could not refresh the SkyBlock item list ({}), will retry later.", this.lastError);
		} finally {
			this.refreshing.set(false);
		}
	}

	private static SkyblockItemIndex download() throws IOException, InterruptedException {
		HttpClient client = HttpClient.newBuilder()
				.connectTimeout(CONNECT_TIMEOUT)
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
		HttpRequest request = HttpRequest.newBuilder(API_URI)
				.timeout(REQUEST_TIMEOUT)
				.header("User-Agent", "raccoonmod/1.0")
				.header("Accept", "application/json")
				.GET()
				.build();
		HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		if (response.statusCode() != 200) {
			try (InputStream ignored = response.body()) {
				// drain/close
			}
			throw new IOException("HTTP " + response.statusCode());
		}
		try (InputStream body = response.body();
			 Reader reader = new InputStreamReader(body, StandardCharsets.UTF_8)) {
			return SkyblockItemsCodec.parseHypixelApi(reader);
		}
	}

	private SkyblockItemIndex tryLoadCache() {
		try {
			if (!Files.isRegularFile(this.cachePath)) {
				return null;
			}
			try (InputStream in = Files.newInputStream(this.cachePath)) {
				return SkyblockItemsCodec.readGzip(in);
			}
		} catch (Exception e) {
			LOGGER.warn("[raccoonmod] Unreadable SkyBlock item list cache ({}), using the bundled snapshot.", e.getMessage());
			return null;
		}
	}

	private static SkyblockItemIndex tryLoadBundled() {
		try (InputStream in = SkyblockItemRepository.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_RESOURCE)) {
			if (in == null) {
				LOGGER.warn("[raccoonmod] Bundled SkyBlock item snapshot not found ({})", SkyblockItemsCodec.BUNDLED_RESOURCE);
				return null;
			}
			return SkyblockItemsCodec.readGzip(in);
		} catch (Exception e) {
			LOGGER.warn("[raccoonmod] Unreadable bundled SkyBlock item snapshot: {}", e.getMessage());
			return null;
		}
	}

	private static SkyblockItemIndex tryLoadBundledDrops() {
		try (InputStream in = SkyblockItemRepository.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_DROPS_RESOURCE)) {
			if (in == null) {
				LOGGER.warn("[raccoonmod] Bundled NEU drop table not found ({})", SkyblockItemsCodec.BUNDLED_DROPS_RESOURCE);
				return null;
			}
			return SkyblockItemsCodec.readGzip(in);
		} catch (Exception e) {
			LOGGER.warn("[raccoonmod] Unreadable bundled NEU drop table: {}", e.getMessage());
			return null;
		}
	}

	public SkyblockItemIndex index() {
		return this.index.get();
	}

	/** Bundled NEU drop item table, used as fallback for names missing from the official item list. */
	public SkyblockItemIndex dropCatalog() {
		return this.dropCatalog.get();
	}

	public Optional<SkyblockItem> resolve(String rawName) {
		SkyblockItemIndex official = this.index.get();
		Optional<SkyblockItem> exact = official.findExact(rawName);
		if (exact.isPresent()) {
			return exact;
		}
		SkyblockItemIndex drops = this.dropCatalog.get();
		Optional<SkyblockItem> drop = drops.findExact(rawName);
		if (drop.isPresent()) {
			return drop;
		}
		Optional<SkyblockItem> loose = official.find(rawName);
		if (loose.isPresent()) {
			return loose;
		}
		return drops.find(rawName);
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

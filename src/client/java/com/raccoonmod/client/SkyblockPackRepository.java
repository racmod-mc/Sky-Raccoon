package com.raccoonmod.client;

import com.raccoonmod.pack.SkyblockPack;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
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
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Keeps the official Hypixel SkyBlock item models available even when the player does not load the
 * forced server resource pack (no texture pack, or a mod skipping server packs).
 *
 * <p>On startup (and once a week), the official pack is downloaded from the public Hypixel API,
 * trimmed to its item definitions/models/textures and written to a local resource pack folder in
 * the game's {@code resourcepacks/} directory. That pack is then added to the selected packs just
 * above the vanilla/base packs and below the player's own packs, so real packs still take priority
 * when present. The pack assets are never shipped in the mod jar.</p>
 */
public final class SkyblockPackRepository {
	/** Minecraft 26.3 client resource pack format (pack_version.resource_major). */
	public static final int PACK_FORMAT = 97;
	private static final String PACK_FOLDER_NAME = "raccoonmod_skyblock";
	/** FolderRepositorySource prefixes folder packs with "file/". */
	public static final String PACK_ID = "file/" + PACK_FOLDER_NAME;
	public static final URI PACKS_URI = URI.create("https://api.hypixel.net/v2/resources/packs");
	public static final long REFRESH_INTERVAL_MILLIS = 7L * 24L * 60L * 60L * 1000L;
	public static final long RETRY_DELAY_MILLIS = 15L * 60L * 1000L;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);

	private static final Logger LOGGER = LoggerFactory.getLogger("raccoonmod");

	private final Path packDirectory;
	private final Path stateFile;
	private final Path tempZip;
	private final AtomicBoolean refreshing = new AtomicBoolean(false);
	private volatile boolean registrationPending;
	private volatile long nextRefreshAttemptMillis;
	private volatile String lastError;

	public SkyblockPackRepository(Path configDirectory, Path resourcePackDirectory) {
		this.packDirectory = resourcePackDirectory.resolve(PACK_FOLDER_NAME);
		this.stateFile = configDirectory.resolve("raccoonmod_skyblock_pack.txt");
		this.tempZip = configDirectory.resolve("raccoonmod_skyblock_pack.zip.tmp");
	}

	/** Uses an already extracted local pack right away, without waiting for the network. */
	public void loadInitial() {
		if (hasUsablePack()) {
			this.registrationPending = true;
		}
	}

	/** Downloads the official pack when missing or older than a week (runs in the background). */
	public void refreshIfStaleAsync() {
		long now = System.currentTimeMillis();
		if (hasUsablePack() && now - markerFetchedAt() < REFRESH_INTERVAL_MILLIS) {
			return;
		}
		if (now < this.nextRefreshAttemptMillis) {
			return;
		}
		refreshAsync();
	}

	public boolean refreshAsync() {
		if (!this.refreshing.compareAndSet(false, true)) {
			return false;
		}
		Thread thread = new Thread(this::downloadAndExtract, "raccoonmod-skyblock-pack");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	private void downloadAndExtract() {
		try {
			SkyblockPack.PackFile version;
			HttpClient client = HttpClient.newBuilder()
					.connectTimeout(CONNECT_TIMEOUT)
					.followRedirects(HttpClient.Redirect.NORMAL)
					.build();
			try (Reader reader = openReader(client, PACKS_URI)) {
				version = SkyblockPack.selectVersion(reader, PACK_FORMAT);
			}
			long now = System.currentTimeMillis();
			if (hasUsablePack() && !version.hash().isEmpty() && version.hash().equals(markerHash())) {
				writeMarker(version.hash(), version.deployId(), now);
				return;
			}
			LOGGER.info("[raccoonmod] Downloading the official SkyBlock resource pack ({} pack format)...", PACK_FORMAT);
			Files.createDirectories(this.tempZip.getParent());
			HttpRequest request = HttpRequest.newBuilder(URI.create(version.url()))
					.timeout(Duration.ofSeconds(180))
					.header("User-Agent", "raccoonmod/1.0")
					.GET()
					.build();
			HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFile(this.tempZip));
			if (response.statusCode() != 200) {
				throw new IOException("HTTP " + response.statusCode());
			}
			int files = SkyblockPack.extract(this.tempZip, this.packDirectory, PACK_FORMAT);
			writeMarker(version.hash(), version.deployId(), System.currentTimeMillis());
			this.lastError = null;
			this.nextRefreshAttemptMillis = 0L;
			this.registrationPending = true;
			LOGGER.info("[raccoonmod] SkyBlock item models ready ({} files extracted from the official pack).", files);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			this.lastError = "interrupted";
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
		} catch (Exception e) {
			this.lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			this.nextRefreshAttemptMillis = System.currentTimeMillis() + RETRY_DELAY_MILLIS;
			LOGGER.warn("[raccoonmod] Could not prepare the SkyBlock item models ({}), will retry later.", this.lastError);
		} finally {
			this.refreshing.set(false);
			deleteQuietly(this.tempZip);
		}
	}

	/**
	 * Adds the local pack to the selected packs once at startup and reloads resources when needed.
	 * Call once per client tick on the render thread.
	 */
	public void tick(Minecraft minecraft) {
		if (!this.registrationPending || minecraft == null || minecraft.gui == null) {
			return;
		}
		// Reloading resources while the loading overlay is up would be ignored by the client.
		if (minecraft.gui.overlay() != null) {
			return;
		}
		if (!hasUsablePack()) {
			this.registrationPending = false;
			return;
		}
		PackRepository repository = minecraft.getResourcePackRepository();
		repository.reload();
		if (!repository.isAvailable(PACK_ID)) {
			this.registrationPending = false;
			LOGGER.warn("[raccoonmod] Local SkyBlock pack folder was not found in the resource pack list.");
			return;
		}
		this.registrationPending = false;
		if (!repository.getSelectedIds().contains(PACK_ID)) {
			List<String> ids = new ArrayList<>();
			int insertAt = 0;
			for (Pack pack : repository.getSelectedPacks()) {
				ids.add(pack.getId());
				if (pack.isFixedPosition() || pack.isRequired()) {
					insertAt++;
				}
			}
			ids.add(Math.min(insertAt, ids.size()), PACK_ID);
			repository.setSelected(ids);
		}
		// Also runs when the pack was already selected: a refreshed download needs a reload too.
		minecraft.reloadResourcePacks();
	}

	private boolean hasUsablePack() {
		return Files.isRegularFile(this.packDirectory.resolve("pack.mcmeta"))
				&& Files.isDirectory(this.packDirectory.resolve("assets/hypixel_skyblock"));
	}

	private long markerFetchedAt() {
		String value = markerValue("fetchedAt=");
		if (value == null) {
			return 0L;
		}
		try {
			return Long.parseLong(value);
		} catch (NumberFormatException e) {
			return 0L;
		}
	}

	private String markerHash() {
		return markerValue("hash=");
	}

	private String markerValue(String prefix) {
		if (!Files.isRegularFile(this.stateFile)) {
			return null;
		}
		try {
			for (String line : Files.readAllLines(this.stateFile, StandardCharsets.UTF_8)) {
				if (line.startsWith(prefix)) {
					return line.substring(prefix.length()).trim();
				}
			}
		} catch (IOException ignored) {
			// Unreadable marker: behave like a missing pack marker.
		}
		return null;
	}

	private void writeMarker(String hash, String deployId, long fetchedAt) throws IOException {
		Path parent = this.stateFile.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		String content = "hash=" + (hash == null ? "" : hash) + "\ndeployId=" + (deployId == null ? "" : deployId)
				+ "\nfetchedAt=" + fetchedAt + "\n";
		Path temp = this.stateFile.resolveSibling(this.stateFile.getFileName() + ".tmp");
		Files.writeString(temp, content, StandardCharsets.UTF_8);
		try {
			Files.move(temp, this.stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Files.move(temp, this.stateFile, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static Reader openReader(HttpClient client, URI uri) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(uri)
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
			throw new IOException("HTTP " + response.statusCode() + " (" + uri.getPath() + ")");
		}
		InputStream body = response.body();
		String encoding = response.headers().firstValue("Content-Encoding").orElse("").toLowerCase(Locale.ROOT);
		if (encoding.contains("gzip")) {
			body = new GZIPInputStream(body);
		}
		return new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
	}

	private static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException ignored) {
			// Temp file: nothing else to do.
		}
	}
}

package com.raccoonmod.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure helpers around the official Hypixel SkyBlock resource pack, used to keep the real item
 * models available on the client even when the forced server pack is not loaded.
 *
 * <p>The mod never redistributes the pack assets in its jar: the client downloads the official
 * pack from the public Hypixel API ({@code /v2/resources/packs}) and extracts only the item
 * definitions, item models and item textures into a local resource pack, which is then enabled
 * below the player's own packs. No Minecraft classes are used here so the logic is unit tested.</p>
 */
public final class SkyblockPack {
	/** Assets kept in the local pack; sounds, fonts and GUI overrides are left out. */
	private static final String[] WANTED_PREFIXES = {
			"assets/hypixel_skyblock/items/",
			"assets/hypixel_skyblock/models/",
			"assets/hypixel_skyblock/textures/item/"
	};

	private SkyblockPack() {
	}

	/** Selected SkyBlock pack version from the Hypixel packs API. */
	public record PackFile(String url, String hash, String deployId) {
	}

	/**
	 * Picks the SkyBlock pack version matching the client's resource pack format.
	 *
	 * @param reader     JSON returned by {@code https://api.hypixel.net/v2/resources/packs}
	 * @param packFormat resource pack format of the running client (97 for Minecraft 26.3)
	 * @throws IOException when the response is malformed or has no usable SkyBlock pack
	 */
	public static PackFile selectVersion(Reader reader, int packFormat) throws IOException {
		JsonElement rootElement;
		try {
			rootElement = JsonParser.parseReader(reader);
		} catch (RuntimeException e) {
			throw new IOException("Invalid packs JSON: " + e.getMessage(), e);
		}
		if (rootElement == null || !rootElement.isJsonObject()) {
			throw new IOException("Packs JSON root is not an object");
		}
		JsonObject root = rootElement.getAsJsonObject();
		JsonElement success = root.get("success");
		if (success != null && success.isJsonPrimitive() && !success.getAsBoolean()) {
			throw new IOException("Hypixel API answered success=false");
		}
		JsonElement packsElement = root.get("packs");
		if (packsElement == null || !packsElement.isJsonArray()) {
			throw new IOException("Packs JSON has no packs array");
		}
		for (JsonElement packElement : packsElement.getAsJsonArray()) {
			if (!packElement.isJsonObject()) {
				continue;
			}
			JsonObject pack = packElement.getAsJsonObject();
			String id = stringField(pack, "id");
			if (id == null || !id.equalsIgnoreCase("SkyBlock")) {
				continue;
			}
			String deployId = stringField(pack, "deployId");
			JsonElement versionsElement = pack.get("versions");
			if (versionsElement == null || !versionsElement.isJsonArray()) {
				continue;
			}
			JsonArray versions = versionsElement.getAsJsonArray();
			JsonObject best = null;
			int bestFormat = -1;
			JsonObject fallback = null;
			int fallbackFormat = Integer.MAX_VALUE;
			for (JsonElement versionElement : versions) {
				if (!versionElement.isJsonObject()) {
					continue;
				}
				JsonObject version = versionElement.getAsJsonObject();
				String url = stringField(version, "url");
				JsonElement formatElement = version.get("packFormat");
				if (url == null || url.isBlank() || formatElement == null
						|| !formatElement.isJsonPrimitive() || !formatElement.getAsJsonPrimitive().isNumber()) {
					continue;
				}
				int format = formatElement.getAsInt();
				if (format == packFormat) {
					best = version;
					bestFormat = format;
					break;
				}
				if (format < packFormat && format > bestFormat) {
					best = version;
					bestFormat = format;
				}
				if (format < fallbackFormat) {
					fallback = version;
					fallbackFormat = format;
				}
			}
			JsonObject chosen = best != null ? best : fallback;
			if (chosen == null) {
				throw new IOException("No usable SkyBlock pack version was found");
			}
			return new PackFile(stringField(chosen, "url"),
					chosen.has("hash") && chosen.get("hash").isJsonPrimitive() ? chosen.get("hash").getAsString() : "",
					deployId == null ? "" : deployId);
		}
		throw new IOException("No SkyBlock pack in the Hypixel packs response");
	}

	/**
	 * Extracts the item definitions, models and item textures of {@code zipFile} into a ready to
	 * use resource pack folder ({@code pack.mcmeta} included with {@code packFormat}). The folder
	 * is replaced atomically as far as the file system allows.
	 *
	 * @return number of files extracted
	 */
	public static int extract(Path zipFile, Path targetDirectory, int packFormat) throws IOException {
		Path absolute = targetDirectory.toAbsolutePath();
		Path parent = absolute.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Path temp = absolute.resolveSibling(absolute.getFileName() + ".tmp");
		deleteRecursively(temp);
		Files.createDirectories(temp);
		int extracted = 0;
		try {
			try (ZipFile zip = new ZipFile(zipFile.toFile(), StandardCharsets.UTF_8)) {
				Enumeration<? extends ZipEntry> entries = zip.entries();
				while (entries.hasMoreElements()) {
					ZipEntry entry = entries.nextElement();
					if (entry.isDirectory()) {
						continue;
					}
					String name = entry.getName();
					if (!isWanted(name) || name.startsWith("/") || name.contains("..") || name.indexOf('\\') >= 0) {
						continue;
					}
					Path destination = temp.resolve(name).normalize();
					if (!destination.startsWith(temp)) {
						continue;
					}
					Path destParent = destination.getParent();
					if (destParent != null) {
						Files.createDirectories(destParent);
					}
					try (InputStream in = zip.getInputStream(entry)) {
						Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
					}
					extracted++;
				}
			}
			if (extracted == 0) {
				throw new IOException("The SkyBlock pack archive contains no item assets");
			}
			String meta = "{\"pack\":{\"pack_format\":" + packFormat
					+ ",\"min_format\":" + packFormat + ",\"max_format\":" + packFormat
					+ ",\"description\":\"RaccoonMod SkyBlock item models\"}}";
			Files.writeString(temp.resolve("pack.mcmeta"), meta, StandardCharsets.UTF_8);
			deleteRecursively(absolute);
			try {
				Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			deleteRecursively(temp);
		}
		return extracted;
	}

	private static boolean isWanted(String name) {
		if ("LICENSE".equals(name)) {
			return true;
		}
		for (String prefix : WANTED_PREFIXES) {
			if (name.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	private static void deleteRecursively(Path directory) throws IOException {
		if (!Files.exists(directory)) {
			return;
		}
		List<Path> paths = new ArrayList<>();
		try (var stream = Files.walk(directory)) {
			stream.forEach(paths::add);
		}
		paths.sort(Comparator.reverseOrder());
		for (Path path : paths) {
			Files.deleteIfExists(path);
		}
	}

	private static String stringField(JsonObject object, String key) {
		JsonElement element = object.get(key);
		if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
			return null;
		}
		return element.getAsString();
	}
}

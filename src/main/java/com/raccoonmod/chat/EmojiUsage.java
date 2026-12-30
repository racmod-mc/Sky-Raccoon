package com.raccoonmod.chat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts how often each chat emoji is used, for the "Frequently Used" tab of the emoji picker.
 * Every known {@code :name:} token of a chat message sent by the player (picked from the picker or
 * typed) increments the count of that emoji. The counts are stored in a small JSON file in the
 * config folder ({@code config/raccoonmod_emoji_usage.json}).
 *
 * <p>Pure logic, no Minecraft classes.</p>
 */
public final class EmojiUsage {
	/** File name of the emoji usage counts, inside the config folder. */
	public static final String FILE_NAME = "raccoonmod_emoji_usage.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type COUNTS_TYPE = new TypeToken<LinkedHashMap<String, Integer>>() {
	}.getType();

	/** Emoji name -> number of times it was sent in chat. */
	private final Map<String, Integer> counts = new LinkedHashMap<>();

	/**
	 * Counts every known emoji of a sent chat message. Unknown names stay plain text and are
	 * ignored. Returns true when at least one emoji was counted.
	 */
	public boolean recordMessage(String text) {
		boolean counted = false;
		for (Emojis.Segment segment : Emojis.tokenize(text)) {
			if (segment.isEmoji()) {
				this.counts.merge(segment.emoji().name(), 1, Integer::sum);
				counted = true;
			}
		}
		return counted;
	}

	/** Number of times an emoji was sent in chat; 0 when unknown or never used. */
	public int count(String name) {
		Emojis.Emoji emoji = Emojis.find(name);
		return emoji == null ? 0 : this.counts.getOrDefault(emoji.name(), 0);
	}

	/**
	 * Emojis that were used at least once, most used first. Emojis with the same count keep the
	 * catalog order. Names that are not in the catalog or have a non-positive count are ignored.
	 */
	public List<Emojis.Emoji> frequentlyUsed() {
		List<Emojis.Emoji> used = new ArrayList<>();
		for (Map.Entry<String, Integer> entry : this.counts.entrySet()) {
			Integer count = entry.getValue();
			if (count == null || count <= 0) {
				continue;
			}
			Emojis.Emoji emoji = Emojis.find(entry.getKey());
			if (emoji != null) {
				used.add(emoji);
			}
		}
		used.sort(Comparator.comparingInt((Emojis.Emoji emoji) -> this.counts.getOrDefault(emoji.name(), 0))
				.reversed()
				.thenComparingInt(Emojis.Emoji::index));
		return List.copyOf(used);
	}

	/**
	 * Loads the usage counts from {@code file}. A missing or unreadable file gives empty counts;
	 * unknown emoji names and non-positive counts in the file are ignored.
	 */
	public static EmojiUsage load(Path file) {
		EmojiUsage usage = new EmojiUsage();
		if (file != null && Files.isRegularFile(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				Map<String, Integer> loaded = GSON.fromJson(reader, COUNTS_TYPE);
				if (loaded != null) {
					for (Map.Entry<String, Integer> entry : loaded.entrySet()) {
						Emojis.Emoji emoji = Emojis.find(entry.getKey());
						Integer count = entry.getValue();
						if (emoji != null && count != null && count > 0) {
							usage.counts.merge(emoji.name(), count, Integer::sum);
						}
					}
				}
			} catch (IOException | JsonParseException e) {
				System.err.println("[raccoonmod] Could not read " + file + " (" + e.getMessage() + "), starting with empty emoji usage.");
			}
		}
		return usage;
	}

	/** Writes the usage counts as pretty-printed JSON, creating parent directories when needed. */
	public void save(Path file) throws IOException {
		Path parent = file.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (Writer writer = Files.newBufferedWriter(file)) {
			GSON.toJson(this.counts, COUNTS_TYPE, writer);
			writer.write(System.lineSeparator());
		}
	}
}

package com.raccoonmod.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmojiUsageTest {
	@Test
	void recordsEmojisSentInMessages() {
		EmojiUsage usage = new EmojiUsage();
		assertTrue(usage.frequentlyUsed().isEmpty());
		assertFalse(usage.recordMessage("hello there"));
		assertFalse(usage.recordMessage(":unknown:"));
		assertFalse(usage.recordMessage(""));
		assertFalse(usage.recordMessage(null));
		assertTrue(usage.recordMessage("hi :smile: :heart: and :smile: again"));
		assertEquals(2, usage.count("smile"));
		assertEquals(1, usage.count("heart"));
		assertEquals(0, usage.count("raccoon"));
		assertEquals(0, usage.count("no_such_emoji"));
		assertEquals(0, usage.count(null));
		assertTrue(usage.recordMessage(":SMILE:"));
		assertEquals(3, usage.count("smile"));
	}

	@Test
	void frequentlyUsedSortsByCountThenCatalogOrder() {
		EmojiUsage usage = new EmojiUsage();
		usage.recordMessage(":heart: :raccoon: :heart: :smile:");
		usage.recordMessage(":raccoon:");
		List<Emojis.Emoji> used = usage.frequentlyUsed();
		List<String> names = used.stream().map(Emojis.Emoji::name).toList();
		assertEquals(List.of("heart", "raccoon", "smile"), names);
	}

	@Test
	void savesAndLoadsCounts(@TempDir Path dir) throws IOException {
		Path file = dir.resolve(EmojiUsage.FILE_NAME);
		EmojiUsage usage = new EmojiUsage();
		usage.recordMessage(":smile: :smile: :heart:");
		usage.save(file);

		EmojiUsage loaded = EmojiUsage.load(file);
		assertEquals(2, loaded.count("smile"));
		assertEquals(1, loaded.count("heart"));
		assertEquals(0, loaded.count("raccoon"));
		assertEquals(List.of("smile", "heart"), loaded.frequentlyUsed().stream().map(Emojis.Emoji::name).toList());

		EmojiUsage missing = EmojiUsage.load(dir.resolve("missing.json"));
		assertTrue(missing.frequentlyUsed().isEmpty());
		assertTrue(EmojiUsage.load(null).frequentlyUsed().isEmpty());
	}

	@Test
	void ignoresUnknownAndBrokenEntries(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("usage.json");
		Files.writeString(file, "{\"smile\": 3, \"unknown\": 5, \"heart\": -2, \"raccoon\": 0}");
		EmojiUsage usage = EmojiUsage.load(file);
		assertEquals(3, usage.count("smile"));
		assertEquals(0, usage.count("heart"));
		assertEquals(0, usage.count("raccoon"));
		assertEquals(List.of("smile"), usage.frequentlyUsed().stream().map(Emojis.Emoji::name).toList());

		Files.writeString(file, "{not json");
		assertTrue(EmojiUsage.load(file).frequentlyUsed().isEmpty());
	}
}

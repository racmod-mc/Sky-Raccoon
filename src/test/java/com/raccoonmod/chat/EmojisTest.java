package com.raccoonmod.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmojisTest {
	@Test
	void catalogNamesAreLowerCaseAndUnique() {
		List<String> names = new ArrayList<>();
		for (Emojis.Emoji emoji : Emojis.all()) {
			assertTrue(emoji.name().matches("[a-z0-9][a-z0-9_]*"), emoji.name());
			assertTrue(names.add(emoji.name()), "duplicate name " + emoji.name());
			assertEquals(Emojis.BASE_CODEPOINT + emoji.index(), emoji.codepoint());
			assertEquals(":" + emoji.name() + ":", emoji.token());
		}
		assertEquals(1595, Emojis.count());
		assertNotNull(Emojis.find("wilted_rose"));
		assertNotNull(Emojis.find("raccoon"));
		assertNotNull(Emojis.find("angry"));
		assertNotNull(Emojis.find("apple"));
		assertNotNull(Emojis.find("zany_face"));
		assertNotNull(Emojis.find("1st_place_medal"));
		assertNotNull(Emojis.find("a_button_blood_type"));
		assertNull(Emojis.find("thumbs_up")); // same image as the historical "thumbsup" alias
		assertEquals(Emojis.find("smile"), Emojis.find("SMILE"));
		assertNull(Emojis.find("unknown"));
		assertNull(Emojis.find(""));
		assertEquals(Emojis.find("smile"), Emojis.byCodepoint(Emojis.BASE_CODEPOINT));
		assertNull(Emojis.byCodepoint('A'));
	}

	@Test
	void tokenizeSplitsTextAndEmojis() {
		List<Emojis.Segment> segments = Emojis.tokenize("hi :smile:!");
		assertEquals(3, segments.size());
		assertEquals("hi ", segments.get(0).text());
		assertNull(segments.get(0).emoji());
		assertEquals("smile", segments.get(1).emoji().name());
		assertNull(segments.get(1).text());
		assertEquals("!", segments.get(2).text());

		List<Emojis.Segment> multi = Emojis.tokenize(":fire::heart:");
		assertEquals(2, multi.size());
		assertEquals("fire", multi.get(0).emoji().name());
		assertEquals("heart", multi.get(1).emoji().name());

		List<Emojis.Segment> caseInsensitive = Emojis.tokenize(":SMILE:");
		assertEquals(1, caseInsensitive.size());
		assertTrue(caseInsensitive.get(0).isEmoji());

		List<Emojis.Segment> glued = Emojis.tokenize(":heart::broken_heart:");
		assertEquals(2, glued.size());
		assertEquals("heart", glued.get(0).emoji().name());
		assertEquals("broken_heart", glued.get(1).emoji().name());

		List<Emojis.Segment> trailing = Emojis.tokenize(":smile:smile:");
		assertEquals(2, trailing.size());
		assertEquals("smile", trailing.get(0).emoji().name());
		assertEquals("smile:", trailing.get(1).text());

		List<Emojis.Segment> longName = Emojis.tokenize("so sad :wilted_rose:");
		assertEquals(2, longName.size());
		assertEquals("so sad ", longName.get(0).text());
		assertEquals("wilted_rose", longName.get(1).emoji().name());
	}

	@Test
	void unknownOrIncompleteTokensStayPlainText() {
		for (String plain : new String[]{":nope:", ":smile", "smile:", "12:30:45", "a : b", "::", ""}) {
			assertFalse(Emojis.containsEmoji(plain), plain);
			for (Emojis.Segment segment : Emojis.tokenize(plain)) {
				assertFalse(segment.isEmoji(), plain);
			}
		}
		assertTrue(Emojis.containsEmoji("time 12:30:45 :smile:"));
		List<Emojis.Segment> doubled = Emojis.tokenize("::smile:");
		assertEquals(2, doubled.size());
		assertEquals(":", doubled.get(0).text());
		assertEquals("smile", doubled.get(1).emoji().name());
	}

	@Test
	void emojiQueryFindsTheWordBeingTyped() {
		assertEquals(":sm", Emojis.emojiQuery("hi :sm", 6));
		assertEquals(":", Emojis.emojiQuery(":", 1));
		assertEquals(":sm", Emojis.emojiQuery(":sm there", 3));
		assertEquals(":br", Emojis.emojiQuery("hi :br", 6));
		assertNull(Emojis.emojiQuery("hi :smile:", 10));
		assertNull(Emojis.emojiQuery("hi :sm ", 7));
		assertNull(Emojis.emojiQuery("hello", 5));
		assertNull(Emojis.emojiQuery(":sm", 0));
		assertNull(Emojis.emojiQuery("", 0));
		assertNull(Emojis.emojiQuery(null, 0));
	}

	@Test
	void searchFindsEmojisByName() {
		assertEquals(Emojis.count(), Emojis.search("").size());
		assertEquals(Emojis.count(), Emojis.search(null).size());
		assertEquals(Emojis.count(), Emojis.search(" : ").size());
		assertTrue(Emojis.search("raccoon").stream().anyMatch(e -> e.name().equals("raccoon")));
		assertTrue(Emojis.search("ROCKET").stream().anyMatch(e -> e.name().equals("rocket")));
		assertTrue(Emojis.search(":rocket:").stream().anyMatch(e -> e.name().equals("rocket")));
		assertTrue(Emojis.search("green apple").stream().anyMatch(e -> e.name().equals("green_apple")));
		assertTrue(Emojis.search("  green   apple ").stream().anyMatch(e -> e.name().equals("green_apple")));
		assertTrue(Emojis.search("zzz").stream().anyMatch(e -> e.name().equals("zzz")));
		assertTrue(Emojis.search("no_such_emoji_xyz").isEmpty());
		for (Emojis.Emoji emoji : Emojis.search("heart")) {
			assertTrue(emoji.name().contains("heart"), emoji.name());
		}
	}

	@Test
	void everyEmojiBelongsToOneCategory() {
		assertTrue(Emojis.byCategory(Emojis.Category.FREQUENTLY_USED).isEmpty());
		assertNotNull(Emojis.Category.FREQUENTLY_USED.icon());
		int total = 0;
		for (Emojis.Category category : Emojis.Category.values()) {
			if (category == Emojis.Category.FREQUENTLY_USED) {
				continue;
			}
			List<Emojis.Emoji> emojis = Emojis.byCategory(category);
			assertFalse(emojis.isEmpty(), category.name());
			for (Emojis.Emoji emoji : emojis) {
				assertEquals(category, emoji.category(), emoji.name());
			}
			assertNotNull(category.icon(), "tab icon of " + category.name());
			total += emojis.size();
		}
		assertEquals(Emojis.count(), total);
		assertEquals(Emojis.Category.SMILEYS, Emojis.find("smile").category());
		assertEquals(Emojis.Category.PEOPLE, Emojis.find("wave").category());
		assertEquals(Emojis.Category.ANIMALS, Emojis.find("raccoon").category());
		assertEquals(Emojis.Category.FOOD, Emojis.find("hamburger").category());
		assertEquals(Emojis.Category.TRAVEL, Emojis.find("rocket").category());
		assertEquals(Emojis.Category.ACTIVITIES, Emojis.find("trophy").category());
		assertEquals(Emojis.Category.OBJECTS, Emojis.find("package").category());
		assertEquals(Emojis.Category.SYMBOLS, Emojis.find("check").category());
		assertEquals(Emojis.Category.FLAGS, Emojis.find("chequered_flag").category());
	}

	@Test
	void suggestionTokensMatchTheCatalog() {
		List<String> tokens = Emojis.suggestionTokens();
		assertEquals(Emojis.count(), tokens.size());
		for (int i = 0; i < tokens.size(); i++) {
			assertEquals(Emojis.all().get(i).token(), tokens.get(i));
		}
	}

	@Test
	void bundledFontAndTextureMatchTheCatalog() throws IOException {
		String json;
		try (InputStream in = Emojis.class.getResourceAsStream("/assets/raccoonmod/font/emoji.json")) {
			assertNotNull(in, "emoji.json must be bundled");
			json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		JsonObject provider = root.getAsJsonArray("providers").get(0).getAsJsonObject();
		assertEquals("bitmap", provider.get("type").getAsString());
		assertEquals("raccoonmod:font/emoji.png", provider.get("file").getAsString());
		assertEquals(9, provider.get("height").getAsInt());
		assertEquals(8, provider.get("ascent").getAsInt());
		JsonArray charRows = provider.getAsJsonArray("chars");
		assertTrue(charRows.size() > 0, "at least one glyph row");
		int glyphsPerRow = charRows.get(0).getAsString().length();
		assertTrue(glyphsPerRow > 0, "at least one glyph per row");
		int glyphCount = 0;
		int paddingCells = 0;
		for (int rowIndex = 0; rowIndex < charRows.size(); rowIndex++) {
			String row = charRows.get(rowIndex).getAsString();
			assertEquals(glyphsPerRow, row.length(), "every glyph row has the same length");
			for (int col = 0; col < row.length(); col++) {
				char glyph = row.charAt(col);
				if (glyph == '\0') {
					paddingCells++;
					continue;
				}
				assertEquals(Emojis.BASE_CODEPOINT + glyphCount, glyph);
				assertNotNull(Emojis.byCodepoint(glyph));
				glyphCount++;
			}
		}
		assertEquals(Emojis.count(), glyphCount, "one glyph per emoji");
		assertEquals(charRows.size() * glyphsPerRow, glyphCount + paddingCells, "only NUL padding cells after the last emoji");
		assertTrue(paddingCells < glyphsPerRow, "at most one padded row");

		byte[] png;
		try (InputStream in = Emojis.class.getResourceAsStream("/assets/raccoonmod/textures/font/emoji.png")) {
			assertNotNull(in, "emoji.png must be bundled");
			png = in.readAllBytes();
		}
		int width = ((png[16] & 0xFF) << 24) | ((png[17] & 0xFF) << 16) | ((png[18] & 0xFF) << 8) | (png[19] & 0xFF);
		int height = ((png[20] & 0xFF) << 24) | ((png[21] & 0xFF) << 16) | ((png[22] & 0xFF) << 8) | (png[23] & 0xFF);
		int gridRows = charRows.size();
		assertEquals(0, width % glyphsPerRow, "texture width must be a whole number of cells");
		assertEquals(0, height % gridRows, "texture height must be a whole number of cells");
		int cellWidth = width / glyphsPerRow;
		int cellHeight = height / gridRows;
		assertTrue(cellWidth > 0 && cellHeight > 0);
		assertEquals(cellWidth, cellHeight, "emoji cells must be square");
		assertEquals(32, cellWidth, "emoji cells are 32x32 pixels");
	}
}

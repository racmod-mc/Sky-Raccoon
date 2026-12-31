package com.raccoonmod.levelup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class LevelUpParserTest {
	@Test
	void standardLevelUpLineUsesNewLevelInBrackets() {
		LevelUpEvent event = LevelUpParser.parse("  SKYBLOCK LEVEL UP Level 239 ➡ [240]");
		assertNotNull(event);
		assertEquals(240, event.level());
	}

	@Test
	void formattingCodesAndSpacesAreTolerated() {
		LevelUpEvent event = LevelUpParser.parse("  §r§3§lSKYBLOCK LEVEL UP §bLevel 477 ➡ §8[§6480§8]");
		assertNotNull(event);
		assertEquals(480, event.level());
	}

	@Test
	void extraSuffixAfterBracketIsIgnored() {
		LevelUpEvent event = LevelUpParser.parse("SKYBLOCK LEVEL UP Level 99 ➡ [100] (2)");
		assertNotNull(event);
		assertEquals(100, event.level());
	}

	@Test
	void lineWithoutBracketFallsBackToFirstNumber() {
		LevelUpEvent event = LevelUpParser.parse("SKYBLOCK LEVEL UP Level 42");
		assertNotNull(event);
		assertEquals(42, event.level());
	}

	@Test
	void asciiArrowIsAccepted() {
		LevelUpEvent event = LevelUpParser.parse("SKYBLOCK LEVEL UP Level 239 -> [240]");
		assertNotNull(event);
		assertEquals(240, event.level());
	}

	@Test
	void multiLineMessageWithRewardsUsesNewLevel() {
		LevelUpEvent event = LevelUpParser.parse(
				"SKYBLOCK LEVEL UP\nLevel 36 ➡ [37]\nREWARDS\n+5❤ Health");
		assertNotNull(event);
		assertEquals(37, event.level());
	}

	@Test
	void multiLineMessageWithPaddedUnicodeSpacesIsParsed() {
		LevelUpEvent event = LevelUpParser.parse(
				"  §3§lSKYBLOCK LEVEL UP\n  \u00a0§bLevel 36 §8➡ §8[§637§8]\n  §6§lREWARDS\n  §c+5❤ Health");
		assertNotNull(event);
		assertEquals(37, event.level());
	}

	@Test
	void splitHeaderAndLevelLinesAreCombined() {
		LevelUpChatDetector detector = new LevelUpChatDetector();
		assertNull(detector.onMessage("  SKYBLOCK LEVEL UP"));
		LevelUpEvent event = detector.onMessage("  Level 36 ➡ [37]");
		assertNotNull(event);
		assertEquals(37, event.level());
		assertNull(detector.onMessage("  REWARDS"));
		assertNull(detector.onMessage("  +5❤ Health"));
	}

	@Test
	void detectorHandlesSingleMultiLineMessage() {
		LevelUpChatDetector detector = new LevelUpChatDetector();
		LevelUpEvent event = detector.onMessage("SKYBLOCK LEVEL UP\nLevel 36 ➡ [37]\nREWARDS\n+5❤ Health");
		assertNotNull(event);
		assertEquals(37, event.level());
		assertNull(detector.onMessage("Level 36 ➡ [37]"), "no pending header after a full message");
	}

	@Test
	void headerFollowedByAnotherMessageDoesNotTrigger() {
		LevelUpChatDetector detector = new LevelUpChatDetector();
		assertNull(detector.onMessage("SKYBLOCK LEVEL UP"));
		assertNull(detector.onMessage("Guild > Steve: hello"));
		assertNull(detector.onMessage("Level 36 ➡ [37]"));
	}

	@Test
	void levelLineAloneDoesNotTrigger() {
		LevelUpChatDetector detector = new LevelUpChatDetector();
		assertNull(detector.onMessage("Level 36 ➡ [37]"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"SKYBLOCK LEVEL UP Level",
			"SKYBLOCK LEVEL UP Level 239 ➡ []",
			"[MVP+] Steve: SKYBLOCK LEVEL UP Level 239 ➡ [240]",
			"SKILL LEVEL UP Farming 23 ➡ 24",
			"SKYBLOCK LEVEL UP",
			"SKYBLOCK LEVEL UP Level abc"
	})
	void otherLinesAreIgnored(String line) {
		assertNull(LevelUpParser.parse(line));
	}

	@ParameterizedTest
	@NullAndEmptySource
	void nullAndEmptyAreIgnored(String line) {
		assertNull(LevelUpParser.parse(line));
	}

	@Test
	void colorsFollowTheSkyBlockBrackets() {
		assertEquals(0xAAAAAA, LevelUpColors.primaryColor(0));
		assertEquals(0xAAAAAA, LevelUpColors.primaryColor(39));
		assertEquals(0xFFFFFF, LevelUpColors.primaryColor(40));
		assertEquals(0xFFFF55, LevelUpColors.primaryColor(80));
		assertEquals(0x55FF55, LevelUpColors.primaryColor(120));
		assertEquals(0x00AA00, LevelUpColors.primaryColor(160));
		assertEquals(0x55FFFF, LevelUpColors.primaryColor(200));
		assertEquals(0x00AAAA, LevelUpColors.primaryColor(240));
		assertEquals(0x5555FF, LevelUpColors.primaryColor(280));
		assertEquals(0xFF55FF, LevelUpColors.primaryColor(320));
		assertEquals(0xAA00AA, LevelUpColors.primaryColor(360));
		assertEquals(0xFFAA00, LevelUpColors.primaryColor(400));
		assertEquals(0xFF5555, LevelUpColors.primaryColor(440));
		assertEquals(0xAA0000, LevelUpColors.primaryColor(480));
		assertEquals(0xAA0000, LevelUpColors.primaryColor(999));
	}
}

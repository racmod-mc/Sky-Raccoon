package com.raccoonmod.gemstone;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GemstoneTest {
	@Test
	void parsesAreaFromTabListText() {
		String tab = "\u00A76\u00A7lSKYBLOCK\n\u00A7fProfile: Apple\n\u00A7fArea: \u00A7bCrystal Hollows\n\u00A7fCoins: 12";
		assertEquals("Crystal Hollows", GemstoneAreas.parseArea(tab));
		assertEquals("Dwarven Mines", GemstoneAreas.parseArea("Area: \u2B26 Dwarven Mines"));
		assertEquals("Glacite Mineshafts", GemstoneAreas.parseArea("line\nArea: Glacite Mineshafts"));
		assertEquals("", GemstoneAreas.parseArea("no area here"));
		assertEquals("", GemstoneAreas.parseArea(null));
	}

	@Test
	void acceptsOnlyMiningAreas() {
		assertTrue(GemstoneAreas.isMiningArea("Dwarven Mines"));
		assertTrue(GemstoneAreas.isMiningArea("Crystal Hollows"));
		assertTrue(GemstoneAreas.isMiningArea("Glacite Mineshafts"));
		assertTrue(GemstoneAreas.isMiningArea("Mineshaft"));
		assertFalse(GemstoneAreas.isMiningArea("Hub"));
		assertFalse(GemstoneAreas.isMiningArea(""));
		assertFalse(GemstoneAreas.isMiningArea(null));
	}

	@Test
	void mithrilSplashIsLimitedToTheDwarvenMines() {
		assertTrue(GemstoneAreas.isDwarvenMines("Dwarven Mines"));
		assertTrue(GemstoneAreas.isDwarvenMines("dwarven mines"));
		assertFalse(GemstoneAreas.isDwarvenMines("Crystal Hollows"));
		assertFalse(GemstoneAreas.isDwarvenMines("Glacite Mineshafts"));
		assertFalse(GemstoneAreas.isDwarvenMines("Hub"));
		assertFalse(GemstoneAreas.isDwarvenMines(""));
		assertFalse(GemstoneAreas.isDwarvenMines(null));
	}

	@Test
	void parsesPristineMessages() {
		assertEquals(OptionalInt.of(15), PristineParser.parse("PRISTINE! You got x15 Flawed Ruby Gemstone."));
		assertEquals(OptionalInt.of(7), PristineParser.parse("PRISTINE! You found Flawed Ruby Gemstone x7!"));
		assertEquals(OptionalInt.of(3), PristineParser.parse("\u00A7dPRISTINE! \u00A7fYou got x3 Flawed Amethyst Gemstone."));
		assertEquals(OptionalInt.empty(), PristineParser.parse("You got x15 Flawed Ruby Gemstone."));
		assertEquals(OptionalInt.empty(), PristineParser.parse("PRISTINE! You found something."));
		assertEquals(OptionalInt.empty(), PristineParser.parse(null));
	}

	@Test
	void splashTiersFollowTheFlawedGemstoneCount() {
		assertEquals(GemstoneSplash.GOOD, GemstoneSplash.forCount(1));
		assertEquals(GemstoneSplash.GOOD, GemstoneSplash.forCount(7));
		assertEquals(GemstoneSplash.GREAT, GemstoneSplash.forCount(8));
		assertEquals(GemstoneSplash.WOW, GemstoneSplash.forCount(16));
		assertEquals(GemstoneSplash.AWESOME, GemstoneSplash.forCount(32));
		assertEquals(GemstoneSplash.AMAZING, GemstoneSplash.forCount(64));
		assertEquals(GemstoneSplash.PERFECT, GemstoneSplash.forCount(128));
		assertEquals(GemstoneSplash.PERFECT, GemstoneSplash.forCount(5000));
	}

	@Test
	void comboResetsAfterFiveSeconds() {
		GemstoneComboState state = new GemstoneComboState();
		assertEquals(0, state.combo());
		assertFalse(state.isActive(0L));

		long t = 1_000_000_000L;
		assertEquals(1, state.registerBreak(t));
		assertEquals(1.0F, state.progress(t), 1.0E-3F);
		assertTrue(state.isActive(t + 4_000_000_000L));
		assertEquals(0.2F, state.progress(t + 4_000_000_000L), 1.0E-3F);

		t += 3_000_000_000L;
		assertEquals(2, state.registerBreak(t), "a break inside the window adds to the combo");
		assertEquals(2.0F, state.remainingSeconds(t + 3_000_000_000L), 1.0E-3F);

		assertFalse(state.isActive(t + 5_000_000_000L));
		assertEquals(0.0F, state.progress(t + 5_000_000_000L), 1.0E-3F);
		assertEquals(1, state.registerBreak(t + 6_000_000_000L), "a break after the window starts a new combo");
		state.reset();
		assertEquals(0, state.combo());
	}

	@Test
	void colorPickerConversionsRoundTrip() {
		assertEquals(0xFF0000, HsvColor.toRgb(0.0F, 1.0F, 1.0F));
		assertEquals(0x00FF00, HsvColor.toRgb(1.0F / 3.0F, 1.0F, 1.0F));
		assertEquals(0xFFFFFF, HsvColor.toRgb(0.42F, 0.0F, 1.0F));
		assertEquals(0x000000, HsvColor.toRgb(0.42F, 1.0F, 0.0F));
		float[] hsv = HsvColor.fromRgb(0x55FFFF);
		assertEquals(0.5F, hsv[0], 1.0E-3F);
		assertEquals(2.0F / 3.0F, hsv[1], 1.0E-3F);
		assertEquals(1.0F, hsv[2], 1.0E-3F);
		assertEquals(0x55FFFF, HsvColor.toRgb(hsv[0], hsv[1], hsv[2]));
		float[] orange = HsvColor.fromRgb(0xFF9800);
		assertEquals(0xFF9800, HsvColor.toRgb(orange[0], orange[1], orange[2]));
		assertEquals("55FFFF", HsvColor.toHex(0x55FFFF));
	}
}

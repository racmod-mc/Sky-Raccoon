package com.raccoonmod.drop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DropParserTest {
	private static final String STEVE = "Steve";

	// ---------------------------------------------------------------- drop lines

	@Test
	void slayerVeryRareWithNestedParenthesesAndPercentStat() {
		DropEvent event = DropParser.parse("VERY RARE DROP! (Revenant Catalyst) (+236% ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Revenant Catalyst", event.itemName());
		assertEquals(DropTier.VERY_RARE, event.tier());
		assertEquals(1, event.count());
		assertEquals(DropEvent.Source.DROP, event.source());
	}

	@Test
	void slayerInsane() {
		DropEvent event = DropParser.parse("INSANE DROP! (Warden Heart) (+145% ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Warden Heart", event.itemName());
		assertEquals(DropTier.INSANE, event.tier());
	}

	@Test
	void slayerWithLeadingStackCount() {
		DropEvent event = DropParser.parse("RARE DROP! (61x Twilight Arrow Poison) (+140% ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Twilight Arrow Poison", event.itemName());
		assertEquals(61, event.count());
		assertEquals("61x Twilight Arrow Poison", event.displayName());
		assertEquals(DropTier.RARE, event.tier());
	}

	@Test
	void slayerNestedParentheses() {
		DropEvent event = DropParser.parse("CRAZY RARE DROP! (Enchanted Book (Duplex I)) (+120% ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Enchanted Book (Duplex I)", event.itemName());
		assertEquals(DropTier.CRAZY_RARE, event.tier());
	}

	@Test
	void standardLineWithoutOuterParentheses() {
		DropEvent event = DropParser.parse("RARE DROP! Foul Flesh (+157 ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Foul Flesh", event.itemName());
		assertEquals(DropTier.RARE, event.tier());
		assertEquals(DropEvent.Source.DROP, event.source());
	}

	@Test
	void standardLineWithPercentStat() {
		DropEvent event = DropParser.parse("CRAZY RARE DROP! Overflux Capacitor (+353% ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Overflux Capacitor", event.itemName());
		assertEquals(DropTier.CRAZY_RARE, event.tier());
	}

	@Test
	void petAndRngesus() {
		DropEvent pet = DropParser.parse("PET DROP! Golden Dragon Pet (+150 ✯ Magic Find)", STEVE);
		assertNotNull(pet);
		assertEquals(DropTier.PET, pet.tier());
		assertEquals("Golden Dragon Pet", pet.itemName());

		DropEvent rngesus = DropParser.parse("PRAY TO RNGESUS DROP! You dropped 12x Enchanted Hay Bale!", STEVE);
		assertNotNull(rngesus);
		assertEquals(DropTier.RNGESUS, rngesus.tier());
		assertEquals("Enchanted Hay Bale", rngesus.itemName());
		assertEquals(12, rngesus.count());
		assertEquals(DropEvent.Source.CROP_FEVER, rngesus.source());
	}

	@Test
	void percentSignIsOptional() {
		DropEvent event = DropParser.parse("INSANE DROP! (Warden Heart) (+145 ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Warden Heart", event.itemName());
		assertEquals(DropTier.INSANE, event.tier());
	}

	@Test
	void formattingCodesAreStripped() {
		DropEvent event = DropParser.parse("§6§lRARE DROP! §r§bFoul Flesh §6(+157 ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Foul Flesh", event.itemName());
		assertEquals(DropTier.RARE, event.tier());
	}

	@Test
	void compactChatRepeatCountersAreIgnored() {
		DropEvent numeric = DropParser.parse("RARE DROP! Foul Flesh (+157 ✯ Magic Find) (2)", STEVE);
		assertNotNull(numeric);
		assertEquals("Foul Flesh", numeric.itemName());

		DropEvent withX = DropParser.parse("RARE DROP! Foul Flesh (+157 ✯ Magic Find) (x2)", STEVE);
		assertNotNull(withX);
		assertEquals("Foul Flesh", withX.itemName());

		DropEvent slayerRepeat = DropParser.parse("CRAZY RARE DROP! (Overflux Capacitor) (+353% ✯ Magic Find) (3)", STEVE);
		assertNotNull(slayerRepeat);
		assertEquals("Overflux Capacitor", slayerRepeat.itemName());
		assertEquals(DropTier.CRAZY_RARE, slayerRepeat.tier());
	}

	@Test
	void severalStatSuffixesAreStripped() {
		DropEvent event = DropParser.parse("INSANE DROP! Warden Heart (+200 ✯ Magic Find) (+15 ✯ Pet Luck)", STEVE);
		assertNotNull(event);
		assertEquals("Warden Heart", event.itemName());
		assertEquals(DropTier.INSANE, event.tier());
	}

	@Test
	void leadingDecorationOnItemIsRemoved() {
		DropEvent event = DropParser.parse("RARE DROP! ✯ Foul Flesh (+157 ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Foul Flesh", event.itemName());
	}

	@Test
	void nonBreakingSpacesAreNormalised() {
		DropEvent event = DropParser.parse("RARE DROP!\u00a0Foul Flesh\u00a0(+157 ✯ Magic Find)", STEVE);
		assertNotNull(event);
		assertEquals("Foul Flesh", event.itemName());
	}

	// ---------------------------------------------------------------- Crop Fever

	@Test
	void cropFeverDrop() {
		DropEvent event = DropParser.parse("CRAZY RARE DROP! You dropped 12x Enchanted Pumpkin!", STEVE);
		assertNotNull(event);
		assertEquals("Enchanted Pumpkin", event.itemName());
		assertEquals(12, event.count());
		assertEquals("12x Enchanted Pumpkin", event.displayName());
		assertEquals(DropTier.CRAZY_RARE, event.tier());
		assertEquals(DropEvent.Source.CROP_FEVER, event.source());
	}

	@ParameterizedTest
	@CsvSource({
			"RARE DROP! You dropped 3x Enchanted Wheat!, RARE, 3, Enchanted Wheat",
			"PRAY TO RNGESUS DROP! You dropped 12x Enchanted Melon!, RNGESUS, 12, Enchanted Melon",
			"RARE DROP! You dropped 1x Enchanted Carrot, RARE, 1, Enchanted Carrot"
	})
	void cropFeverTiers(String line, DropTier tier, int count, String item) {
		DropEvent event = DropParser.parse(line, STEVE);
		assertNotNull(event);
		assertEquals(tier, event.tier());
		assertEquals(count, event.count());
		assertEquals(item, event.itemName());
		assertEquals(DropEvent.Source.CROP_FEVER, event.source());
	}

	@Test
	void uncommonCropFeverDropIsIgnored() {
		assertNull(DropParser.parse("UNCOMMON DROP! You dropped 4x Enchanted Wheat!", STEVE));
	}

	// ---------------------------------------------------------------- Overbloom

	@Test
	void rareCropOverbloom() {
		DropEvent event = DropParser.parse("RARE CROP! Wheat (+123.5 ☯ Overbloom)", STEVE);
		assertNotNull(event);
		assertEquals("Wheat", event.itemName());
		assertEquals(DropTier.RARE, event.tier());
		assertEquals(DropEvent.Source.DROP, event.source());
	}

	@Test
	void rareCropWithoutStat() {
		DropEvent event = DropParser.parse("RARE CROP! Enchanted Moonflower", STEVE);
		assertNotNull(event);
		assertEquals("Enchanted Moonflower", event.itemName());
		assertEquals(DropTier.RARE, event.tier());
	}

	// ---------------------------------------------------------------- Dyes

	@Test
	void dyeBroadcastForLocalPlayer() {
		DropEvent event = DropParser.parse("WOW! [MVP+] Steve found a Carmine Dye!", STEVE);
		assertNotNull(event);
		assertEquals("Carmine Dye", event.itemName());
		assertEquals(DropTier.DYE, event.tier());
		assertEquals(DropEvent.Source.DYE, event.source());
	}

	@Test
	void dyeBroadcastIsCaseInsensitiveOnPlayerName() {
		DropEvent event = DropParser.parse("WOW! [MVP+] Steve found a Carmine Dye!", "steve");
		assertNotNull(event);
		assertEquals("Carmine Dye", event.itemName());
	}

	@Test
	void dyeBroadcastWithLocationSuffix() {
		DropEvent event = DropParser.parse("WOW! [MVP++] Steve found a Mythological Dye in their Bedrock Chest!", STEVE);
		assertNotNull(event);
		assertEquals("Mythological Dye", event.itemName());

		DropEvent noExclamation = DropParser.parse("WOW! Steve has found a Jade Dye in their Bedrock Chest", STEVE);
		assertNotNull(noExclamation);
		assertEquals("Jade Dye", noExclamation.itemName());
	}

	@Test
	void dyeBroadcastOfAnotherPlayerIsIgnored() {
		assertNull(DropParser.parse("WOW! [MVP+] Alex found a Carmine Dye!", STEVE));
	}

	@Test
	void dyeBroadcastWithoutKnownLocalPlayerIsIgnored() {
		assertNull(DropParser.parse("WOW! [MVP+] Steve found a Carmine Dye!", null));
		assertNull(DropParser.parse("WOW! [MVP+] Steve found a Carmine Dye!", "  "));
	}

	@Test
	void dyeSelfFormWorksEvenWithoutLocalPlayer() {
		DropEvent event = DropParser.parse("WOW! You found a Carmine Dye!", null);
		assertNotNull(event);
		assertEquals("Carmine Dye", event.itemName());
		assertEquals(DropTier.DYE, event.tier());
		assertEquals(DropEvent.Source.DYE, event.source());
	}

	@Test
	void wowMessageThatIsNotADyeIsIgnored() {
		assertNull(DropParser.parse("WOW! [MVP+] Steve found a Legendary Pet!", STEVE));
	}

	// ---------------------------------------------------------------- rejections

	@ParameterizedTest
	@ValueSource(strings = {
			"RARE DROP! You dug out a Griffin Feather!",
			"RARE DROP! You found a secret!",
			"[MVP+] Steve: RARE DROP! Overflux Capacitor (+174 ✯ Magic Find)",
			"Party > [MVP+] Steve: CRAZY RARE DROP! (Overflux Capacitor) (+353% ✯ Magic Find)",
			"Guild > Steve [MVP+]: WOW! [MVP+] Steve found a Carmine Dye!",
			"UNCOMMON DROP! You dropped 4x Enchanted Wheat!",
			"UNCOMMON DROP! Something",
			"RARE DROP!",
			"RARE DROP! (+157 ✯ Magic Find)",
			"RARE DROP! (   ) (+157 ✯ Magic Find)",
			"RARE DROP! (Unclosed (+157 ✯ Magic Find)",
			"RARE DROP! (0x Something) (+157 ✯ Magic Find)",
			"GOLD DROP! Something (+157 ✯ Magic Find)",
			"LEGENDARY DROP! Warden Heart (+200 ✯ Magic Find)",
			"rare drop! Foul Flesh (+157 ✯ Magic Find)",
			"You dropped 12x Enchanted Pumpkin!",
			"WOW! That was close!",
			"This is a normal chat message",
			"",
			"   "
	})
	void nonDropLinesAreIgnored(String line) {
		assertNull(DropParser.parse(line, STEVE));
	}

	@ParameterizedTest
	@NullAndEmptySource
	void nullAndEmptyAreIgnored(String line) {
		assertNull(DropParser.parse(line, STEVE));
	}

	@Test
	void tooLongItemNameIsRejected() {
		String longName = "X".repeat(81);
		assertNull(DropParser.parse("RARE DROP! " + longName + " (+10 ✯ Magic Find)", STEVE));
	}
}

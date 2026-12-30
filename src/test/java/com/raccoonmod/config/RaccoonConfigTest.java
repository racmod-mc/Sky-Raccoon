package com.raccoonmod.config;

import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.prices.PriceSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RaccoonConfigTest {
	private static DropEvent drop(DropTier tier) {
		return new DropEvent("Test Item", tier);
	}

	@Test
	void defaultsAreSensible() {
		RaccoonConfig config = new RaccoonConfig();
		assertTrue(config.enabled);
		assertEquals(DropTier.RARE, config.minimumRarity);
		assertTrue(config.includePets);
		assertTrue(config.includeDyes);
		assertTrue(config.includeCrops);
		assertTrue(config.volume > 0.0F && config.volume <= 1.0F);
		assertTrue(config.filterByValue);
		assertEquals(5_000_000L, config.minimumValue);
		assertTrue(config.chatEmojis);
	}

	@Test
	void missingFileFallsBackToDefaultsAndIsWritten(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("sub").resolve("raccoonmod.json");
		RaccoonConfig config = RaccoonConfig.load(file);
		assertTrue(config.enabled);
		assertEquals(DropTier.RARE, config.minimumRarity);
		assertTrue(Files.isRegularFile(file), "load() should create the template file");

		String json = readString(file);
		assertTrue(json.contains("\"enabled\": true"));
		assertTrue(json.contains("\"minimumRarity\": \"RARE\""));
		assertTrue(json.contains("\"volume\": 0.8"));
		assertTrue(json.contains("includeDyes"));
	}

	@Test
	void saveAndLoadRoundTrip(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		RaccoonConfig config = new RaccoonConfig();
		config.enabled = false;
		config.minimumRarity = DropTier.CRAZY_RARE;
		config.includePets = false;
		config.includeDyes = false;
		config.includeCrops = false;
		config.volume = 0.35F;
		config.chatEmojis = false;
		config.save(file);

		RaccoonConfig loaded = RaccoonConfig.load(file);
		assertFalse(loaded.enabled);
		assertEquals(DropTier.CRAZY_RARE, loaded.minimumRarity);
		assertFalse(loaded.includePets);
		assertFalse(loaded.includeDyes);
		assertFalse(loaded.includeCrops);
		assertFalse(loaded.chatEmojis);
		assertEquals(0.35F, loaded.volume, 1.0E-4F);
	}

	@Test
	void partialJsonKeepsDefaultsForMissingFields(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		Files.writeString(file, "{\"minimumRarity\": \"INSANE\", \"volume\": 0.5}", StandardCharsets.UTF_8);

		RaccoonConfig config = RaccoonConfig.load(file);
		assertEquals(DropTier.INSANE, config.minimumRarity);
		assertEquals(0.5F, config.volume, 1.0E-4F);
		assertTrue(config.enabled);
		assertTrue(config.includePets);
		assertTrue(config.filterByValue, "older config files without the value filter keep the 5M default");
		assertEquals(5_000_000L, config.minimumValue);
		assertTrue(config.chatEmojis, "older config files without the emoji toggle keep emojis enabled");
	}

	@Test
	void valueFilterRoundTripsAndClampsNegativeThresholds(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		RaccoonConfig config = new RaccoonConfig();
		config.filterByValue = false;
		config.minimumValue = 12_500_000L;
		config.save(file);

		RaccoonConfig loaded = RaccoonConfig.load(file);
		assertFalse(loaded.filterByValue);
		assertEquals(12_500_000L, loaded.minimumValue);

		Files.writeString(file, "{\"minimumValue\": -50}", StandardCharsets.UTF_8);
		RaccoonConfig clamped = RaccoonConfig.load(file);
		assertEquals(0L, clamped.minimumValue);
		assertTrue(clamped.filterByValue);
	}

	@Test
	void levelUpDefaultsAndSoundNormalisation(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		RaccoonConfig config = RaccoonConfig.load(file);
		assertTrue(config.levelUpAnimation);
		assertEquals(RaccoonConfig.DEFAULT_LEVEL_UP_SOUND, config.levelUpSound);

		config.levelUpAnimation = false;
		config.levelUpSound = "  Minecraft:UI.Toast.Challenge_Complete ";
		config.save(file);
		RaccoonConfig loaded = RaccoonConfig.load(file);
		assertFalse(loaded.levelUpAnimation);
		assertEquals("minecraft:ui.toast.challenge_complete", loaded.levelUpSound);

		Files.writeString(file, "{\"levelUpSound\": \"not a sound\"}", StandardCharsets.UTF_8);
		RaccoonConfig invalid = RaccoonConfig.load(file);
		assertEquals(RaccoonConfig.DEFAULT_LEVEL_UP_SOUND, invalid.levelUpSound);
		assertTrue(invalid.levelUpAnimation, "older config files without the level up toggle keep it enabled");
	}

	@Test
	void acceptsValueIsStrictAndRejectsUnknownPricesWhenEnabled() {
		RaccoonConfig config = new RaccoonConfig();
		ItemPrice atThreshold = new ItemPrice(5_000_000L, PriceSource.AUCTION_LOWEST_BIN);
		ItemPrice justAbove = new ItemPrice(5_000_001L, PriceSource.AUCTION_LOWEST_BIN);
		ItemPrice farAbove = new ItemPrice(88_000_000L, PriceSource.BAZAAR_SELL_OFFER);

		assertFalse(config.acceptsValue(atThreshold), "5 000 000 is not strictly above the 5M threshold");
		assertTrue(config.acceptsValue(justAbove));
		assertTrue(config.acceptsValue(farAbove));
		assertFalse(config.acceptsValue(null), "an item with no known price cannot pass the value filter");

		config.minimumValue = 100_000_000L;
		assertFalse(config.acceptsValue(farAbove));
		assertTrue(config.acceptsValue(new ItemPrice(100_000_001L, PriceSource.NPC_SELL)));

		config.filterByValue = false;
		assertTrue(config.acceptsValue(atThreshold));
		assertTrue(config.acceptsValue(null), "disabled value filter accepts drops with an unknown price");
	}

	@Test
	void brokenJsonFallsBackToDefaults(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);

		RaccoonConfig config = RaccoonConfig.load(file);
		assertTrue(config.enabled);
		assertEquals(DropTier.RARE, config.minimumRarity);
		assertTrue(readString(file).startsWith("{"), "the broken file is replaced by a valid template");
	}

	@Test
	void outOfRangeValuesAreClamped(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		Files.writeString(file, "{\"volume\": 7.5, \"minimumRarity\": null, \"enabled\": true}", StandardCharsets.UTF_8);
		RaccoonConfig high = RaccoonConfig.load(file);
		assertEquals(1.0F, high.volume, 0.0F);
		assertEquals(DropTier.RARE, high.minimumRarity);

		Files.writeString(file, "{\"volume\": -3}", StandardCharsets.UTF_8);
		RaccoonConfig low = RaccoonConfig.load(file);
		assertEquals(0.0F, low.volume, 0.0F);
	}

	@Test
	void acceptsAppliesMasterSwitchAndRarityFilter() {
		RaccoonConfig config = new RaccoonConfig();
		assertTrue(config.accepts(drop(DropTier.RARE)));
		assertTrue(config.accepts(drop(DropTier.VERY_RARE)));

		config.enabled = false;
		assertFalse(config.accepts(drop(DropTier.RNGESUS)));
		assertFalse(config.accepts(null));

		config.enabled = true;
		config.minimumRarity = DropTier.CRAZY_RARE;
		config.itemRarities = null; // legacy threshold re-derives the selection until it is set
		assertFalse(config.accepts(drop(DropTier.RARE)));
		assertFalse(config.accepts(drop(DropTier.VERY_RARE)));
		assertTrue(config.accepts(drop(DropTier.CRAZY_RARE)));
		assertTrue(config.accepts(drop(DropTier.INSANE)));
		assertTrue(config.accepts(drop(DropTier.RNGESUS)));
		// Pets and dyes are not part of the item rarity filter, their own toggles decide.
		assertTrue(config.accepts(drop(DropTier.PET)));
		assertTrue(config.accepts(drop(DropTier.DYE)));
		config.includePets = false;
		assertFalse(config.accepts(drop(DropTier.PET)));
	}

	@Test
	void itemRaritiesCanBeCheckedIndividually() {
		RaccoonConfig config = new RaccoonConfig();
		assertEquals(DropTier.itemTiers().size(), config.itemRarities().size());
		assertFalse(config.itemRarities().contains(DropTier.PET));
		assertFalse(config.itemRarities().contains(DropTier.DYE));

		config.itemRarities().remove(DropTier.RARE);
		config.itemRarities().remove(DropTier.VERY_RARE);
		assertFalse(config.accepts(drop(DropTier.RARE)));
		assertFalse(config.accepts(drop(DropTier.VERY_RARE)));
		assertTrue(config.accepts(drop(DropTier.CRAZY_RARE)));
		// Pets and dyes still play when their own toggle is on.
		assertTrue(config.accepts(drop(DropTier.PET)));
		assertTrue(config.accepts(drop(DropTier.DYE)));
		// Unchecking everything silences item drops only.
		config.itemRarities().clear();
		assertFalse(config.accepts(drop(DropTier.RNGESUS)));
		assertTrue(config.accepts(drop(DropTier.PET)));
		assertTrue(config.accepts(drop(DropTier.DYE)));
	}

	@Test
	void oldLegendaryTierIsDroppedOnLoad(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		Files.writeString(file, "{\"minimumRarity\": \"LEGENDARY\", \"itemRarities\": [\"RARE\", \"VERY_RARE\", \"LEGENDARY\", \"CRAZY_RARE\"]}",
				StandardCharsets.UTF_8);
		RaccoonConfig config = RaccoonConfig.load(file);
		assertFalse(config.itemRarities().contains(null), "unknown old tier must be removed");
		assertEquals(3, config.itemRarities().size());
		assertTrue(config.itemRarities().contains(DropTier.RARE));
		assertTrue(config.itemRarities().contains(DropTier.VERY_RARE));
		assertTrue(config.itemRarities().contains(DropTier.CRAZY_RARE));
		assertFalse(config.itemRarities().contains(DropTier.INSANE));
	}

	@Test
	void legacyMinimumRarityBecomesSelectedItemRarities(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		Files.writeString(file, "{\"minimumRarity\": \"CRAZY_RARE\"}", StandardCharsets.UTF_8);
		RaccoonConfig config = RaccoonConfig.load(file);
		assertFalse(config.itemRarities().contains(DropTier.RARE));
		assertTrue(config.itemRarities().contains(DropTier.CRAZY_RARE));
		assertTrue(config.itemRarities().contains(DropTier.RNGESUS));
		assertFalse(config.itemRarities().contains(DropTier.PET));
		assertFalse(config.itemRarities().contains(DropTier.DYE));
	}

	@Test
	void acceptsRespectsCategoryToggles() {
		RaccoonConfig config = new RaccoonConfig();
		DropEvent pet = new DropEvent("Golden Dragon Pet", DropTier.PET);
		DropEvent dye = new DropEvent("Carmine Dye", DropTier.DYE, 1, DropEvent.Source.DYE, "WOW!");
		DropEvent crop = new DropEvent("Enchanted Pumpkin", DropTier.CRAZY_RARE, 12, DropEvent.Source.CROP_FEVER, "CRAZY RARE DROP! You dropped 12x Enchanted Pumpkin!");

		assertTrue(config.accepts(pet));
		assertTrue(config.accepts(dye));
		assertTrue(config.accepts(crop));

		config.includePets = false;
		assertFalse(config.accepts(pet));
		assertTrue(config.accepts(dye));

		config.includeDyes = false;
		assertFalse(config.accepts(dye));
		assertTrue(config.accepts(crop));

		config.includeCrops = false;
		assertFalse(config.accepts(crop));
		assertTrue(config.accepts(drop(DropTier.CRAZY_RARE)));
	}

	private static String readString(Path file) throws IOException {
		return Files.readString(file, StandardCharsets.UTF_8);
	}
}

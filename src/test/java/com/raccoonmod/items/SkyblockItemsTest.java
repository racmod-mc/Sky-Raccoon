package com.raccoonmod.items;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkyblockItemsTest {
	private static final String JUDGEMENT_CORE_SKIN = "95f3726f6bfbc81f07025f1d6cbec7f8f7fa7abdf3a0a86b8197e092214860ba";

	private static SkyblockItemIndex bundled() throws IOException {
		try (InputStream in = SkyblockItemsTest.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_RESOURCE)) {
			assertNotNull(in, "bundled SkyBlock snapshot is missing from resources");
			return SkyblockItemsCodec.readGzip(in);
		}
	}

	@Test
	void bundledSnapshotContainsRealSkyblockItems() throws IOException {
		SkyblockItemIndex index = bundled();
		assertTrue(index.size() > 5000, "expected the full Hypixel item list, got " + index.size());
		assertTrue(index.updatedAt() > 0L);
		assertTrue(index.fetchedAt() > 0L, "bundled snapshot must record when it was generated");

		SkyblockItem judgementCore = index.find("Judgement Core").orElseThrow();
		assertEquals("JUDGEMENT_CORE", judgementCore.id());
		assertEquals("SKULL_ITEM", judgementCore.material());
		assertEquals(3, judgementCore.data());
		assertEquals(JUDGEMENT_CORE_SKIN, judgementCore.skinHash());
		assertTrue(judgementCore.hasSkin());
		assertNull(judgementCore.itemModel());

		SkyblockItem overflux = index.find("overflux capacitor").orElseThrow();
		assertEquals("QUARTZ", overflux.material());
		assertEquals(SkyblockItem.NO_DATA, overflux.data());

		SkyblockItem summoningEye = index.find("Summoning Eye").orElseThrow();
		assertEquals("PAPER", summoningEye.material());
		assertEquals("hypixel_skyblock:item/uncategorized/summoning_eye", summoningEye.itemModel());
		assertFalse(summoningEye.hasSkin());
	}

	@Test
	void lookupIgnoresCaseFormattingAndParentheticals() {
		SkyblockItem judgementCore = new SkyblockItem("Judgement Core", "JUDGEMENT_CORE", "SKULL_ITEM", 3, JUDGEMENT_CORE_SKIN, null);
		SkyblockItem book = new SkyblockItem("Enchanted Book", "ENCHANTED_BOOK", "BOOK", -1, null, null);
		SkyblockItemIndex index = SkyblockItemIndex.of(List.of(judgementCore, book), 42L);

		assertEquals(judgementCore, index.find("  judgement   core ").orElseThrow());
		assertEquals(judgementCore, index.find("\u00a7cJudgement Core").orElseThrow());
		assertEquals(judgementCore, index.find("%%red%%Judgement Core").orElseThrow());
		assertEquals(book, index.find("Enchanted Book (Sharpness VI)").orElseThrow());
		assertTrue(index.find("Carmine Dye").isEmpty());
		assertTrue(index.find("").isEmpty());
		assertTrue(index.find(null).isEmpty());
		assertEquals(42L, index.updatedAt());
		assertEquals(2, index.size());
	}

	@Test
	void tsvRoundTripKeepsEveryField() throws IOException {
		SkyblockItemIndex original = SkyblockItemIndex.of(List.of(
				new SkyblockItem("Judgement Core", "JUDGEMENT_CORE", "SKULL_ITEM", 3, JUDGEMENT_CORE_SKIN, null),
				new SkyblockItem("Summoning Eye", "SUMMONING_EYE", "PAPER", SkyblockItem.NO_DATA, null, "hypixel_skyblock:item/uncategorized/summoning_eye"),
				new SkyblockItem("Red Wool", "RED_WOOL", "WOOL", 14, null, null)
		), 1797634028559L, 1797634999999L);
		Path file = Files.createTempFile("raccoonmod-items", ".tsv.gz");
		try {
			SkyblockItemsCodec.writeGzip(original, file);
			SkyblockItemIndex read;
			try (InputStream in = Files.newInputStream(file)) {
				read = SkyblockItemsCodec.readGzip(in);
			}
			assertEquals(original.updatedAt(), read.updatedAt());
			assertEquals(original.fetchedAt(), read.fetchedAt());
			assertEquals(original.size(), read.size());
			for (SkyblockItem expected : original.items()) {
				assertEquals(expected, read.find(expected.name()).orElseThrow());
			}
		} finally {
			Files.deleteIfExists(file);
		}
	}

	@Test
	void parsesRawHypixelApiResponse() throws IOException {
		String skinJson = "{\"timestamp\":1,\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + JUDGEMENT_CORE_SKIN + "\"}}}";
		String encodedSkin = Base64.getEncoder().encodeToString(skinJson.getBytes(StandardCharsets.UTF_8));
		String api = """
				{
				  "success": true,
				  "lastUpdated": 1797634028559,
				  "items": [
				    {"id": "JUDGEMENT_CORE", "name": "Judgement Core", "material": "SKULL_ITEM", "durability": 3,
				     "skin": {"value": "%s", "signature": "ignored"}},
				    {"id": "SUMMONING_EYE", "name": "Summoning Eye", "material": "PAPER",
				     "item_model": "hypixel_skyblock:item/uncategorized/summoning_eye"},
				    {"id": "RUBY", "name": "\\u00a7cRuby", "material": "INK_SACK", "durability": 1, "skin": {"value": "not-base64!"}},
				    {"id": "BROKEN_NO_MATERIAL", "name": "Broken"}
				  ]
				}
				""".formatted(encodedSkin);

		SkyblockItemIndex index = SkyblockItemsCodec.parseHypixelApi(new StringReader(api));
		assertEquals(1797634028559L, index.updatedAt());
		assertEquals(0L, index.fetchedAt(), "codec parsing is pure; the repository stamps the fetch time");
		assertEquals(3, index.size());

		SkyblockItem core = index.find("Judgement Core").orElseThrow();
		assertEquals(JUDGEMENT_CORE_SKIN, core.skinHash());
		assertEquals(3, core.data());

		SkyblockItem eye = index.find("summoning eye").orElseThrow();
		assertEquals("hypixel_skyblock:item/uncategorized/summoning_eye", eye.itemModel());
		assertEquals(SkyblockItem.NO_DATA, eye.data());

		SkyblockItem ruby = index.find("ruby").orElseThrow();
		assertEquals("INK_SACK", ruby.material());
		assertEquals(1, ruby.data());
		assertNull(ruby.skinHash(), "invalid skin payloads must be ignored, not fail the whole list");
	}

	@Test
	void rejectsUnusableApiPayloads() {
		assertThrows(IOException.class, () -> SkyblockItemsCodec.parseHypixelApi(new StringReader("{\"success\":false}")));
		assertThrows(IOException.class, () -> SkyblockItemsCodec.parseHypixelApi(new StringReader("{\"success\":true}")));
		assertThrows(IOException.class, () -> SkyblockItemsCodec.parseHypixelApi(new StringReader("not json")));
	}

	@Test
	void legacyMaterialIdsAreTranslated() {
		assertEquals("player_head", LegacyItemIds.resolve("SKULL_ITEM", 3));
		assertEquals("dragon_head", LegacyItemIds.resolve("SKULL_ITEM", 5));
		assertEquals("wither_skeleton_skull", LegacyItemIds.resolve("SKULL_ITEM", 1));
		assertEquals("quartz", LegacyItemIds.resolve("QUARTZ", SkyblockItem.NO_DATA));
		assertEquals("red_wool", LegacyItemIds.resolve("WOOL", 14));
		assertEquals("light_gray_carpet", LegacyItemIds.resolve("CARPET", 8));
		assertEquals("light_blue_stained_glass", LegacyItemIds.resolve("STAINED_GLASS", 3));
		assertEquals("black_terracotta", LegacyItemIds.resolve("STAINED_CLAY", 15));
		assertEquals("light_gray_dye", LegacyItemIds.resolve("INK_SACK", 7));
		assertEquals("gray_dye", LegacyItemIds.resolve("INK_SACK", 8));
		assertEquals("cocoa_beans", LegacyItemIds.resolve("INK_SACK", 3));
		assertEquals("lapis_lazuli", LegacyItemIds.resolve("INK_SACK", 4));
		assertEquals("charcoal", LegacyItemIds.resolve("COAL", 1));
		assertEquals("coal", LegacyItemIds.resolve("COAL", SkyblockItem.NO_DATA));
		assertEquals("enchanted_golden_apple", LegacyItemIds.resolve("GOLDEN_APPLE", 1));
		assertEquals("cooked_salmon", LegacyItemIds.resolve("COOKED_FISH", 1));
		assertEquals("tropical_fish", LegacyItemIds.resolve("RAW_FISH", 2));
		assertEquals("acacia_door", LegacyItemIds.resolve("ACACIA_DOOR_ITEM", SkyblockItem.NO_DATA));
		assertEquals("birch_stairs", LegacyItemIds.resolve("BIRCH_WOOD_STAIRS", SkyblockItem.NO_DATA));
		assertEquals("golden_shovel", LegacyItemIds.resolve("GOLD_SPADE", SkyblockItem.NO_DATA));
		assertEquals("copper_shovel", LegacyItemIds.resolve("COPPER_SPADE", SkyblockItem.NO_DATA));
		assertEquals("wooden_axe", LegacyItemIds.resolve("WOOD_AXE", SkyblockItem.NO_DATA));
		assertEquals("music_disc_13", LegacyItemIds.resolve("GOLD_RECORD", SkyblockItem.NO_DATA));
		assertEquals("tnt_minecart", LegacyItemIds.resolve("EXPLOSIVE_MINECART", SkyblockItem.NO_DATA));
		assertEquals("comparator", LegacyItemIds.resolve("REDSTONE_COMPARATOR", SkyblockItem.NO_DATA));
		assertEquals("nether_brick", LegacyItemIds.resolve("NETHER_BRICK_ITEM", SkyblockItem.NO_DATA));
		assertEquals("grass_block", LegacyItemIds.resolve("GRASS", SkyblockItem.NO_DATA));
		assertEquals("smooth_stone_slab", LegacyItemIds.resolve("STEP", SkyblockItem.NO_DATA));
		assertEquals("quartz_slab", LegacyItemIds.resolve("STEP", 7));
		assertEquals("tall_grass", LegacyItemIds.resolve("LONG_GRASS", 1));
		assertEquals("brown_mushroom_block", LegacyItemIds.resolve("HUGE_MUSHROOM_1", SkyblockItem.NO_DATA));
		assertEquals("terracotta", LegacyItemIds.resolve("HARD_CLAY", SkyblockItem.NO_DATA));
		assertEquals("splash_potion", LegacyItemIds.resolve("POTION", 16453));
		assertEquals("diamond_shovel", LegacyItemIds.resolve("DIAMOND_SPADE", SkyblockItem.NO_DATA));
		assertEquals("end_stone", LegacyItemIds.resolve("ENDER_STONE", SkyblockItem.NO_DATA));
		assertEquals("nether_quartz_ore", LegacyItemIds.resolve("QUARTZ_ORE", SkyblockItem.NO_DATA));
		assertNull(LegacyItemIds.resolve(null, 0));
		assertNull(LegacyItemIds.resolve("  ", 0));
	}

	@Test
	void packModelIdUsesTheSkyblockNamespaceAndTheLowerCaseItemId() throws IOException {
		// Convention of modern SkyBlock packs (FurfSky Reborn): assets/skyblock/items/<id>.json.
		assertEquals("skyblock:judgement_core",
				new SkyblockItem("Judgement Core", "JUDGEMENT_CORE", "SKULL_ITEM", 3, JUDGEMENT_CORE_SKIN, null).packModelId());
		assertEquals("skyblock:bat_wand",
				new SkyblockItem("Spirit Sceptre", " bat_wand ", "PAPER", SkyblockItem.NO_DATA, null, null).packModelId());
		assertEquals("skyblock:perfect_chestplate_11",
				new SkyblockItem("Perfect Chestplate - Tier XI", "PERFECT_CHESTPLATE_11", "DIAMOND_CHESTPLATE",
						SkyblockItem.NO_DATA, null, null).packModelId());
		assertNull(new SkyblockItem("Broken", "", "PAPER", SkyblockItem.NO_DATA, null, null).packModelId());
		assertNull(new SkyblockItem("Broken", "BAD ID!", "PAPER", SkyblockItem.NO_DATA, null, null).packModelId());

		SkyblockItem judgementCore = bundled().find("Judgement Core").orElseThrow();
		assertEquals("skyblock:judgement_core", judgementCore.packModelId());
		SkyblockItem spiritSceptre = bundled().find("Spirit Sceptre").orElseThrow();
		assertEquals("skyblock:bat_wand", spiritSceptre.packModelId());
	}
}

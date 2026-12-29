package com.raccoonmod.drop;

import com.raccoonmod.items.SkyblockItem;
import com.raccoonmod.items.SkyblockItemIndex;
import com.raccoonmod.items.SkyblockItemsCodec;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestDropsTest {
	@Test
	void rngesusNeverShowsACrazyRareItem() {
		Random random = new Random(1234L);
		for (int i = 0; i < 200; i++) {
			String item = TestDrops.pick(DropTier.RNGESUS, List.of(), random);
			assertFalse(item.equals("Overflux Capacitor"), "RNGesus test must not show Overflux Capacitor");
			assertFalse(TestDrops.itemPool(DropTier.CRAZY_RARE).contains(item), "RNGesus test must not show " + item);
		}
	}

	@Test
	void eachTierPicksAmongSeveralItemsOfItsOwnPool() {
		Random random = new Random(42L);
		for (DropTier tier : List.of(DropTier.RARE, DropTier.VERY_RARE,
				DropTier.CRAZY_RARE, DropTier.INSANE, DropTier.RNGESUS, DropTier.DYE)) {
			Set<String> seen = new HashSet<>();
			for (int i = 0; i < 200; i++) {
				String item = TestDrops.pick(tier, List.of(), random);
				assertNotNull(item);
				assertFalse(item.isBlank());
				seen.add(item);
				if (tier == DropTier.DYE) {
					assertTrue(item.endsWith(" Dye"), item);
				}
			}
			assertTrue(seen.size() > 1, "tier " + tier + " should vary its item");
		}
	}

	@Test
	void everyItemPoolEntryExistsInTheBundledItemDataAndHasOneTier() throws Exception {
		Set<String> known = new HashSet<>();
		known.addAll(tsvNames("/assets/raccoonmod/skyblock_items.tsv.gz"));
		Set<String> drops = tsvNames(SkyblockItemsCodec.BUNDLED_DROPS_RESOURCE);
		assertTrue(known.size() > 5000, "official item snapshot should be loaded");
		assertTrue(drops.size() > 5000, "NEU drop table should be loaded");
		known.addAll(drops);

		Set<String> seen = new HashSet<>();
		for (DropTier tier : DropTier.itemTiers()) {
			List<String> pool = TestDrops.itemPool(tier);
			assertFalse(pool.isEmpty(), "empty pool for " + tier);
			for (String item : pool) {
				String key = item.toLowerCase(Locale.ROOT);
				assertTrue(known.contains(key), tier + " pool item missing from official snapshot and NEU drop table: " + item);
				assertTrue(seen.add(key), "item appears in two pools: " + item);
			}
		}
	}

	@Test
	void neuDropTableResolvesChatOnlyDropNames() throws Exception {
		SkyblockItemIndex catalog;
		try (InputStream in = TestDropsTest.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_DROPS_RESOURCE)) {
			assertNotNull(in, "missing bundled NEU drop table");
			catalog = SkyblockItemsCodec.readGzip(in);
		}
		SkyblockItem wisp = catalog.findExact("Wisp's Ice-Flavored Water I Splash Potion").orElseThrow();
		assertEquals("POTION_WISP_ICE;1", wisp.id());
		assertEquals("POTION", wisp.material());
		assertEquals(16384, wisp.data());

		SkyblockItem duplex = catalog.findExact("Enchanted Book (Duplex I)").orElseThrow();
		assertEquals("ULTIMATE_REITERATE;1", duplex.id());
		SkyblockItem chimera = catalog.findExact("Enchanted Book (Chimera I)").orElseThrow();
		assertEquals("ULTIMATE_CHIMERA;1", chimera.id());

		SkyblockItem pestilence = catalog.findExact("Pestilence Rune I").orElseThrow();
		assertEquals("ZOMBIE_SLAYER_RUNE;1", pestilence.id());
		assertTrue(pestilence.hasSkin(), "runes should keep their NEU player-head skin");

		SkyblockItem helios = catalog.findExact("Ray of Helios").orElseThrow();
		assertEquals("RAY_OF_HELIOS", helios.id());
	}

	private static Set<String> tsvNames(String resource) throws Exception {
		Set<String> names = new HashSet<>();
		try (InputStream raw = TestDropsTest.class.getResourceAsStream(resource)) {
			assertNotNull(raw, "missing bundled resource " + resource);
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(
					new GZIPInputStream(raw), StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (!line.isBlank() && line.charAt(0) != '#') {
						names.add(line.split("\t")[0].trim().toLowerCase(Locale.ROOT));
					}
				}
			}
		}
		return names;
	}

	@Test
	void petsUseTheGivenPetNames() {
		List<String> pets = List.of("Golden Dragon", "Baby Yeti");
		Random random = new Random(7L);
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 50; i++) {
			String item = TestDrops.pick(DropTier.PET, pets, random);
			assertTrue(item.equals("Golden Dragon Pet") || item.equals("Baby Yeti Pet"), item);
			seen.add(item);
		}
		assertEquals(2, seen.size());
	}

	@Test
	void petsFallBackWhenNoPetTableIsAvailable() {
		String item = TestDrops.pick(DropTier.PET, null, new Random(1L));
		assertTrue(item.endsWith(" Pet"), item);
	}

	@Test
	void dyesUseTheGivenDyeNames() {
		List<String> dyes = List.of("Carmine Dye", "Brass Dye");
		Random random = new Random(9L);
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 50; i++) {
			String item = TestDrops.pick(DropTier.DYE, List.of(), dyes, random);
			assertTrue(item.equals("Carmine Dye") || item.equals("Brass Dye"), item);
			seen.add(item);
		}
		assertEquals(2, seen.size());
	}

	@Test
	void bundledHeadTablesContainThePetsAndDyesUsedByTests() throws Exception {
		List<String> pets = bundledNames("/assets/raccoonmod/skyblock_pets.tsv");
		List<String> dyes = bundledNames("/assets/raccoonmod/skyblock_dyes.tsv");
		assertTrue(pets.contains("Ender Dragon"), "pet table should contain Ender Dragon");
		assertTrue(pets.contains("Golden Dragon"), "pet table should contain Golden Dragon");
		assertTrue(pets.contains("Baby Yeti"), "pet table should contain Baby Yeti");
		assertTrue(dyes.contains("Carmine Dye"), "dye table should contain Carmine Dye");
		assertTrue(dyes.contains("Brass Dye"), "dye table should contain Brass Dye");
		assertTrue(dyes.size() >= 60, "dye table should bundle the SkyBlock dyes");
		for (String dye : TestDrops.itemPool(DropTier.DYE)) {
			assertTrue(dyes.contains(dye), "dye pool item missing from bundled dye table: " + dye);
		}
	}

	private static List<String> bundledNames(String resource) throws Exception {
		List<String> names = new ArrayList<>();
		try (InputStream in = TestDropsTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, "missing bundled resource " + resource);
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (!line.isBlank() && line.charAt(0) != '#') {
						names.add(line.split("\t")[0].trim());
					}
				}
			}
		}
		return names;
	}
}

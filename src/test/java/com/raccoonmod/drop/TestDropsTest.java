package com.raccoonmod.drop;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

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
		}
	}

	@Test
	void eachTierPicksAmongSeveralItemsOfItsOwnPool() {
		Random random = new Random(42L);
		for (DropTier tier : List.of(DropTier.RARE, DropTier.VERY_RARE, DropTier.LEGENDARY,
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
		assertTrue(dyes.contains("Carmine Dye"), "dye table should contain Carmine Dye");
		assertTrue(dyes.contains("Brass Dye"), "dye table should contain Brass Dye");
		assertTrue(dyes.size() >= 60, "dye table should bundle the SkyBlock dyes");
	}

	private static List<String> bundledNames(String resource) throws Exception {
		List<String> names = new java.util.ArrayList<>();
		try (java.io.InputStream in = TestDropsTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, "missing bundled resource " + resource);
			try (java.io.BufferedReader reader = new java.io.BufferedReader(
					new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))) {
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

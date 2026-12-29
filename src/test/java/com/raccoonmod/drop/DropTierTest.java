package com.raccoonmod.drop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DropTierTest {
	@Test
	void tiersAreOrderedByRarity() {
		DropTier[] tiers = DropTier.values();
		for (int i = 1; i < tiers.length; i++) {
			assertTrue(tiers[i].order() > tiers[i - 1].order(), tiers[i] + " should be rarer than " + tiers[i - 1]);
		}
	}

	@Test
	void atLeastComparesRanks() {
		assertTrue(DropTier.VERY_RARE.atLeast(DropTier.RARE));
		assertTrue(DropTier.RARE.atLeast(DropTier.RARE));
		assertFalse(DropTier.RARE.atLeast(DropTier.VERY_RARE));
		assertTrue(DropTier.DYE.atLeast(DropTier.RNGESUS));
		assertTrue(DropTier.RARE.atLeast(null));
	}

	@Test
	void everyTierHasSensibleLookAndFeel() {
		for (DropTier tier : DropTier.values()) {
			assertFalse(tier.label().isBlank(), tier.name());
			assertFalse(tier.displayName().isBlank(), tier.name());
			assertTrue(tier.durationSeconds() > 3.0F, tier.name());
			assertTrue(tier.intensity() >= 1.0F, tier.name());
			assertTrue((tier.primaryColor() & 0xFF000000) == 0, "colors are plain RGB");
			assertTrue((tier.accentColor() & 0xFF000000) == 0, "colors are plain RGB");
		}
	}

	@Test
	void durationsIncreaseWithRarity() {
		DropTier[] tiers = DropTier.values();
		for (int i = 1; i < tiers.length; i++) {
			assertTrue(tiers[i].durationSeconds() >= tiers[i - 1].durationSeconds());
		}
	}

	@Test
	void fromPrefix() {
		assertEquals(DropTier.RARE, DropTier.fromPrefix("RARE"));
		assertEquals(DropTier.RARE, DropTier.fromPrefix("rare"));
		assertEquals(DropTier.RARE, DropTier.fromPrefix("RARE CROP"));
		assertEquals(DropTier.PET, DropTier.fromPrefix("PET"));
		assertEquals(DropTier.VERY_RARE, DropTier.fromPrefix("VERY RARE"));
		assertNull(DropTier.fromPrefix("LEGENDARY"), "Hypixel has no LEGENDARY DROP! message");
		assertEquals(DropTier.CRAZY_RARE, DropTier.fromPrefix("CRAZY RARE"));
		assertEquals(DropTier.INSANE, DropTier.fromPrefix("INSANE"));
		assertEquals(DropTier.RNGESUS, DropTier.fromPrefix("PRAY TO RNGESUS"));
		assertEquals(DropTier.RNGESUS, DropTier.fromPrefix("  pray to rngesus "));
		assertNull(DropTier.fromPrefix("UNCOMMON"));
		assertNull(DropTier.fromPrefix("DYE"));
		assertNull(DropTier.fromPrefix(""));
		assertNull(DropTier.fromPrefix(null));
	}

	@Test
	void byIdAcceptsFlexibleSpellings() {
		for (DropTier tier : DropTier.values()) {
			assertEquals(tier, DropTier.byId(tier.name()));
			assertEquals(tier, DropTier.byId(tier.name().toLowerCase()));
		}
		assertEquals(DropTier.VERY_RARE, DropTier.byId("very rare"));
		assertEquals(DropTier.VERY_RARE, DropTier.byId("very-rare"));
		assertEquals(DropTier.VERY_RARE, DropTier.byId("veryrare"));
		assertEquals(DropTier.CRAZY_RARE, DropTier.byId("CrazyRare"));
		assertNull(DropTier.byId("mythic"));
		assertNull(DropTier.byId("legendary"));
		assertNull(DropTier.byId(null));
	}
}

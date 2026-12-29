package com.raccoonmod.drop;

import java.util.List;
import java.util.Random;

/**
 * Curated real SkyBlock drops used by the Test Animation picker: each rarity draws a random item
 * from its own pool so a test never shows an off-tier item (for example Overflux Capacitor, a
 * Crazy Rare drop, under the RNGesus banner).
 *
 * <p>Pure data (no Minecraft imports) so it can be unit tested.</p>
 */
public final class TestDrops {
	private static final List<String> RARE = List.of(
			"Goblin Egg",
			"Beheaded Horror",
			"Undead Catalyst",
			"Revenant Catalyst",
			"Hunk of Ice",
			"Foul Flesh",
			"Chyme",
			"Enchanted Book (Flash I)");

	private static final List<String> VERY_RARE = List.of(
			"Scorched Power Crystal",
			"Scythe Blade",
			"Fly Swatter",
			"Digested Mosquito",
			"Red Claw Egg",
			"Tarantula Talisman",
			"Summoning Eye",
			"Wisp's Ice-Flavored Water I Splash Potion");

	private static final List<String> LEGENDARY = List.of(
			"Warden Heart",
			"Infernal Kuudra Core",
			"Giant's Sword",
			"Shadow Fury");

	private static final List<String> CRAZY_RARE = List.of(
			"Overflux Capacitor",
			"Enchanted Book (Duplex I)",
			"Enderman Cortex Rewriter");

	private static final List<String> INSANE = List.of(
			"Judgement Core",
			"Exceedingly Rare Ender Artifact Upgrade");

	private static final List<String> RNGESUS = List.of(
			"Necron's Handle",
			"Divan's Alloy");

	private static final List<String> DYES = List.of(
			"Carmine Dye",
			"Celeste Dye",
			"Byzantium Dye",
			"Matcha Dye",
			"Necron Dye",
			"Flame Dye",
			"Pearlescent Dye",
			"Jade Dye",
			"Chocolate Dye",
			"Midnight Dye",
			"Periwinkle Dye",
			"Mythological Dye",
			"Sangria Dye",
			"Wild Strawberry Dye",
			"Emerald Dye",
			"Brass Dye");

	/** Used when the bundled pet table has no names. */
	private static final List<String> FALLBACK_PETS = List.of(
			"Golden Dragon Pet",
			"Ender Dragon Pet",
			"Baby Yeti Pet");

	private TestDrops() {
	}

	/**
	 * Picks a random item name for the given rarity.
	 *
	 * @param tier     rarity to test
	 * @param petNames pet base names (without the " Pet" suffix) available on the client, may be null
	 * @param random   random source, may be null
	 * @return a real drop name shown in the test animation banner
	 */
	public static String pick(DropTier tier, List<String> petNames, Random random) {
		return pick(tier, petNames, null, random);
	}

	/**
	 * Picks a random item name for the given rarity.
	 *
	 * @param tier     rarity to test
	 * @param petNames pet base names (without the " Pet" suffix) available on the client, may be null
	 * @param dyeNames dye names available on the client, may be null
	 * @param random   random source, may be null
	 * @return a real drop name shown in the test animation banner
	 */
	public static String pick(DropTier tier, List<String> petNames, List<String> dyeNames, Random random) {
		Random rng = random == null ? new Random() : random;
		if (tier == null) {
			return RNGESUS.get(0);
		}
		if (tier == DropTier.PET) {
			List<String> pets = petNames == null || petNames.isEmpty() ? FALLBACK_PETS : petNames;
			String base = pets.get(rng.nextInt(pets.size()));
			return base.endsWith(" Pet") ? base : base + " Pet";
		}
		if (tier == DropTier.DYE && dyeNames != null && !dyeNames.isEmpty()) {
			String dye = dyeNames.get(rng.nextInt(dyeNames.size()));
			return dye.endsWith(" Dye") ? dye : dye + " Dye";
		}
		List<String> pool = switch (tier) {
			case RARE -> RARE;
			case VERY_RARE -> VERY_RARE;
			case LEGENDARY -> LEGENDARY;
			case CRAZY_RARE -> CRAZY_RARE;
			case INSANE -> INSANE;
			case RNGESUS -> RNGESUS;
			case DYE -> DYES;
			default -> RARE;
		};
		return pool.get(rng.nextInt(pool.size()));
	}
}

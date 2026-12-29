package com.raccoonmod.drop;

import java.util.List;
import java.util.Random;

/**
 * Curated real SkyBlock drops used by the Test Animation picker: each rarity draws a random item
 * from its own pool so a test never shows an off-tier item (for example Overflux Capacitor, a
 * Crazy Rare drop, under the RNGesus banner).
 *
 * <p>Every item name must exist in the bundled official SkyBlock item snapshot
 * ({@code skyblock_items.tsv.gz}) or in the bundled NEU drop item table
 * ({@code skyblock_drops.tsv.gz}, used for books, runes and renamed drops), and its real drop
 * message must match the pool tier.</p>
 *
 * <p>Pure data (no Minecraft imports) so it can be unit tested.</p>
 */
public final class TestDrops {
	/** "RARE DROP!" (Occasional slayer drops and bestiary mob drops, including Summoning Eye). */
	private static final List<String> RARE = List.of(
			"Foul Flesh",
			"Toxic Arrow Poison",
			"Revenant Viscera",
			"Tarantula Silk",
			"Hamster Wheel",
			"Enchanted Blaze Powder",
			"Bundle of Magma Arrows",
			"Golden Powder",
			"Summoning Eye",
			"Bubba Blister",
			"Twilight Arrow Poison",
			"Soultwist Rune I",
			"Fateful Stinger",
			"Manti-core",
			"Minos Relic",
			"Shimmering Wool",
			"Enchanted Book (Chimera I)",
			"Prince's Crown Jewel",
			"Pocket-sized Igloo",
			"Radioactive Vial",
			"Tiki Mask",
			"Titanoboa Shed");

	/** "VERY RARE DROP!" (Rare and Extraordinary slayer drops, including books and runes). */
	private static final List<String> VERY_RARE = List.of(
			"Undead Catalyst",
			"Revenant Catalyst",
			"Null Atom",
			"Hazmat Enderman",
			"Sinful Dice",
			"Transmission Tuner",
			"Pestilence Rune I",
			"Bite Rune I",
			"Spirit Rune I",
			"Endersnake Rune I",
			"Lavatears Rune I",
			"Enchanted Book (Smite VI)",
			"Enchanted Book (Critical VI)",
			"Enchanted Book (Mana Steal I)",
			"Enchanted Book (Smarty Pants I)",
			"Enchanted Book (Duplex I)",
			"Wisp's Ice-Flavored Water I Splash Potion",
			"Mana Disintegrator",
			"Scorched Books",
			"Kelvin Inverter",
			"Gabagool Distillate",
			"Scorched Power Crystal",
			"Archfiend Dice",
			"Furball",
			"Spider Catalyst",
			"Guardian Lucky Block",
			"Unfanged Vampire Part");

	/** "CRAZY RARE DROP!" (Pray RNGesus slayer, fishing and farming drops). */
	private static final List<String> CRAZY_RARE = List.of(
			"Overflux Capacitor",
			"Judgement Core",
			"Scythe Blade",
			"Beheaded Horror",
			"Tarantula Talisman",
			"High Class Archfiend Dice",
			"Pocket Espresso Machine",
			"Digested Mosquito",
			"Fly Swatter",
			"Red Claw Egg",
			"Shredded Sinew",
			"Severed Hand",
			"Snake Rune I",
			"Festering Maggot",
			"Darkness Within Rune I",
			"Enchanted Book (Bane of Arthropods VI)",
			"Tarantula Catalyst",
			"Vial of Venom",
			"Shriveled Wasp",
			"Ensnared Snail",
			"Couture Rune I",
			"Grizzly Salmon",
			"Handy Blood Chalice",
			"Etherwarp Merger",
			"Enchant Rune I",
			"Fiery Burst Rune I",
			"Subzero Inverter",
			"Wilson's Engineering Plans",
			"Ray of Helios");

	/** "INSANE DROP!" (RNGesus Incarnate slayer drops). */
	private static final List<String> INSANE = List.of(
			"Warden Heart",
			"Primordial Eye",
			"End Stone Idol",
			"Exceedingly Rare Ender Artifact Upgrade");

	/** "PRAY TO RNGESUS DROP!" (Crop Fever Pray to RNGesus drops, the only real users of this prefix). */
	private static final List<String> RNGESUS = List.of(
			"Enchanted Hay Bale",
			"Enchanted Golden Carrot",
			"Enchanted Baked Potato",
			"Polished Pumpkin",
			"Enchanted Sugar Cane",
			"Enchanted Melon",
			"Enchanted Cactus",
			"Enchanted Cookie",
			"Enchanted Brown Mushroom Block",
			"Enchanted Red Mushroom Block",
			"Mutant Nether Wart",
			"Compacted Sunflower",
			"Compacted Moonflower",
			"Compacted Wild Rose");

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
		List<String> pool = itemPool(tier);
		if (pool.isEmpty()) {
			pool = RARE;
		}
		return pool.get(rng.nextInt(pool.size()));
	}

	/** The bundled item pool of a tier, empty for Pet and unknown tiers. Used by tests. */
	static List<String> itemPool(DropTier tier) {
		if (tier == null) {
			return List.of();
		}
		return switch (tier) {
			case RARE -> RARE;
			case VERY_RARE -> VERY_RARE;
			case CRAZY_RARE -> CRAZY_RARE;
			case INSANE -> INSANE;
			case RNGESUS -> RNGESUS;
			case DYE -> DYES;
			default -> List.of();
		};
	}
}

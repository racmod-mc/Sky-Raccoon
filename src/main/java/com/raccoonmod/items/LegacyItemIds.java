package com.raccoonmod.items;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Translates the legacy Bukkit material + data pair used by the Hypixel SkyBlock item API into a
 * modern vanilla item id ({@code minecraft:<id>}).
 *
 * <p>Returns plain item paths such as {@code diamond_sword} or {@code red_wool}; the caller checks the
 * item registry and may fall back when an id does not exist. Unknown materials are returned as their
 * lower-cased name so new vanilla materials usually still resolve.</p>
 */
public final class LegacyItemIds {
	/** Legacy data values 0..15 in wool/carpet/glass/terracotta/banner order. */
	private static final String[] WOOL_COLORS = {
			"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
	};

	/** Legacy {@code INK_SACK} data values (different order than wool: 7 is light gray, 8 is gray). */
	private static final String[] DYE_ITEMS = {
			"ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye", "cyan_dye",
			"light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye",
			"magenta_dye", "orange_dye", "bone_meal"
	};

	private static final Set<String> GOLDEN_TOOLS_AND_ARMOR = Set.of(
			"GOLD_AXE", "GOLD_HOE", "GOLD_PICKAXE", "GOLD_SHOVEL", "GOLD_SWORD",
			"GOLD_BOOTS", "GOLD_CHESTPLATE", "GOLD_HELMET", "GOLD_LEGGINGS"
	);

	private static final Set<String> WOODEN_TOOLS = Set.of(
			"WOOD_AXE", "WOOD_HOE", "WOOD_PICKAXE", "WOOD_SHOVEL", "WOOD_SWORD"
	);

	private static final Map<String, String> ALIASES = Map.ofEntries(
			// --- renamed blocks / items
			Map.entry("BED", "red_bed"),
			Map.entry("BOAT", "oak_boat"),
			Map.entry("BOOK_AND_QUILL", "writable_book"),
			Map.entry("BREWING_STAND_ITEM", "brewing_stand"),
			Map.entry("CARROT_ITEM", "carrot"),
			Map.entry("CAULDRON_ITEM", "cauldron"),
			Map.entry("CLAY_BRICK", "brick"),
			Map.entry("COBBLE_WALL", "cobblestone_wall"),
			Map.entry("COMMAND", "command_block"),
			Map.entry("DIODE", "repeater"),
			Map.entry("EMPTY_MAP", "map"),
			Map.entry("ENCHANTMENT_TABLE", "enchanting_table"),
			Map.entry("ENDER_PORTAL_FRAME", "end_portal_frame"),
			Map.entry("ENDER_STONE", "end_stone"),
			Map.entry("EXPLOSIVE_MINECART", "tnt_minecart"),
			Map.entry("EXP_BOTTLE", "experience_bottle"),
			Map.entry("EYE_OF_ENDER", "ender_eye"),
			Map.entry("FENCE", "oak_fence"),
			Map.entry("FENCE_GATE", "oak_fence_gate"),
			Map.entry("FIREWORK", "firework_rocket"),
			Map.entry("FIREWORK_CHARGE", "firework_star"),
			Map.entry("FLOWER_POT_ITEM", "flower_pot"),
			Map.entry("GRASS", "grass_block"),
			Map.entry("GRILLED_PORK", "cooked_porkchop"),
			Map.entry("HARD_CLAY", "terracotta"),
			Map.entry("HUGE_MUSHROOM_1", "brown_mushroom_block"),
			Map.entry("HUGE_MUSHROOM_2", "red_mushroom_block"),
			Map.entry("IRON_FENCE", "iron_bars"),
			Map.entry("LEASH", "lead"),
			Map.entry("MELON_BLOCK", "melon"),
			Map.entry("MOB_SPAWNER", "spawner"),
			Map.entry("MONSTER_EGG", "zombie_spawn_egg"),
			Map.entry("MUSHROOM_SOUP", "mushroom_stew"),
			Map.entry("MYCEL", "mycelium"),
			Map.entry("NETHER_BRICK_ITEM", "nether_brick"),
			Map.entry("NETHER_FENCE", "nether_brick_fence"),
			Map.entry("NETHER_STALK", "nether_wart"),
			Map.entry("PISTON_BASE", "piston"),
			Map.entry("PISTON_STICKY_BASE", "sticky_piston"),
			Map.entry("PORK", "porkchop"),
			Map.entry("POTATO_ITEM", "potato"),
			Map.entry("POWERED_MINECART", "furnace_minecart"),
			Map.entry("QUARTZ_ORE", "nether_quartz_ore"),
			Map.entry("RAILS", "rail"),
			Map.entry("RAW_BEEF", "beef"),
			Map.entry("RAW_CHICKEN", "chicken"),
			Map.entry("REDSTONE", "redstone"),
			Map.entry("REDSTONE_COMPARATOR", "comparator"),
			Map.entry("REDSTONE_COMPARATOR_OFF", "comparator"),
			Map.entry("REDSTONE_COMPARATOR_ON", "comparator"),
			Map.entry("REDSTONE_LAMP_OFF", "redstone_lamp"),
			Map.entry("REDSTONE_LAMP_ON", "redstone_lamp"),
			Map.entry("REDSTONE_TORCH_OFF", "redstone_torch"),
			Map.entry("REDSTONE_TORCH_ON", "redstone_torch"),
			Map.entry("SEEDS", "wheat_seeds"),
			Map.entry("SIGN", "oak_sign"),
			Map.entry("SIGN_POST", "oak_sign"),
			Map.entry("WALL_SIGN", "oak_sign"),
			Map.entry("SMOOTH_STAIRS", "stone_brick_stairs"),
			Map.entry("SNOW_BALL", "snowball"),
			Map.entry("SPECKLED_MELON", "glistering_melon_slice"),
			Map.entry("STONE_PLATE", "stone_pressure_plate"),
			Map.entry("STORAGE_MINECART", "chest_minecart"),
			Map.entry("STRING", "string"),
			Map.entry("SULPHUR", "gunpowder"),
			Map.entry("THIN_GLASS", "glass_pane"),
			Map.entry("TRAP_DOOR", "oak_trapdoor"),
			Map.entry("WATCH", "clock"),
			Map.entry("WATER_LILY", "lily_pad"),
			Map.entry("WEB", "cobweb"),
			Map.entry("WOOD_BUTTON", "oak_button"),
			Map.entry("WOOD_DOOR", "oak_door"),
			Map.entry("WOODEN_DOOR", "oak_door"),
			Map.entry("WOOD_PLATE", "oak_pressure_plate"),
			Map.entry("WOOD_STAIRS", "oak_stairs"),
			Map.entry("WORKBENCH", "crafting_table"),
			Map.entry("YELLOW_FLOWER", "dandelion"),
			// --- horse armor
			Map.entry("DIAMOND_BARDING", "diamond_horse_armor"),
			Map.entry("GOLD_BARDING", "golden_horse_armor"),
			Map.entry("IRON_BARDING", "iron_horse_armor"),
			// --- pressure plates
			Map.entry("GOLD_PLATE", "light_weighted_pressure_plate"),
			Map.entry("IRON_PLATE", "heavy_weighted_pressure_plate"),
			// --- records
			Map.entry("GOLD_RECORD", "music_disc_13"),
			Map.entry("GREEN_RECORD", "music_disc_cat"),
			Map.entry("RECORD_3", "music_disc_blocks"),
			Map.entry("RECORD_4", "music_disc_chirp"),
			Map.entry("RECORD_5", "music_disc_far"),
			Map.entry("RECORD_6", "music_disc_mall"),
			Map.entry("RECORD_7", "music_disc_mellohi"),
			Map.entry("RECORD_8", "music_disc_stal"),
			Map.entry("RECORD_9", "music_disc_strad"),
			Map.entry("RECORD_10", "music_disc_ward"),
			Map.entry("RECORD_11", "music_disc_11"),
			Map.entry("RECORD_12", "music_disc_wait"),
			// --- crops / seeds
			Map.entry("CARROT_STICK", "carrot_on_a_stick"),
			Map.entry("PUMPKIN_SEEDS", "pumpkin_seeds"),
			Map.entry("MELON_SEEDS", "melon_seeds")
	);

	private LegacyItemIds() {
	}

	/**
	 * Maps a legacy Bukkit material + data value to a modern vanilla item path (no namespace).
	 *
	 * @param material legacy material name such as {@code SKULL_ITEM}
	 * @param data     legacy data value, or a negative number when absent
	 * @return lower-case item id without namespace, never {@code null}
	 */
	public static String resolve(String material, int data) {
		if (material == null || material.isBlank()) {
			return null;
		}
		String mat = material.trim().toUpperCase(Locale.ROOT);

		switch (mat) {
			case "SKULL_ITEM":
				return switch (data) {
					case 0 -> "skeleton_skull";
					case 1 -> "wither_skeleton_skull";
					case 2 -> "zombie_head";
					case 4 -> "creeper_head";
					case 5 -> "dragon_head";
					default -> "player_head";
				};
			case "INK_SACK":
				return pick(DYE_ITEMS, data);
			case "WOOL":
				return colored(WOOL_COLORS, "wool", data);
			case "CARPET":
				return colored(WOOL_COLORS, "carpet", data);
			case "STAINED_GLASS":
				return colored(WOOL_COLORS, "stained_glass", data);
			case "STAINED_GLASS_PANE":
				return colored(WOOL_COLORS, "stained_glass_pane", data);
			case "STAINED_CLAY":
				return colored(WOOL_COLORS, "terracotta", data);
			case "BANNER":
				return colored(WOOL_COLORS, "banner", data);
			case "COAL":
				return data == 1 ? "charcoal" : "coal";
			case "GOLDEN_APPLE":
				return data == 1 ? "enchanted_golden_apple" : "golden_apple";
			case "SPONGE":
				return data == 1 ? "wet_sponge" : "sponge";
			case "POTION":
				return data >= 16384 ? "splash_potion" : "potion";
			case "RAW_FISH":
				return switch (data) {
					case 1 -> "salmon";
					case 2 -> "tropical_fish";
					case 3 -> "pufferfish";
					default -> "cod";
				};
			case "COOKED_FISH":
				return data == 1 ? "cooked_salmon" : "cooked_cod";
			case "DIRT":
				return switch (data) {
					case 1 -> "coarse_dirt";
					case 2 -> "podzol";
					default -> "dirt";
				};
			case "LOG":
				return pickWithSuffix(new String[]{"oak_log", "spruce_log", "birch_log", "jungle_log"}, data);
			case "LOG_2":
				return pickWithSuffix(new String[]{"acacia_log", "dark_oak_log"}, data);
			case "LEAVES":
				return pickWithSuffix(new String[]{"oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves"}, data);
			case "LEAVES_2":
				return pickWithSuffix(new String[]{"acacia_leaves", "dark_oak_leaves"}, data);
			case "SAPLING":
				return pickWithSuffix(new String[]{"oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling"}, data);
			case "WOOD":
				return pickWithSuffix(new String[]{"oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks"}, data);
			case "WOOD_STEP":
				return pickWithSuffix(new String[]{"oak_slab", "spruce_slab", "birch_slab", "jungle_slab", "acacia_slab", "dark_oak_slab"}, data);
			case "STEP":
				return switch (clampColor(data)) {
					case 1 -> "sandstone_slab";
					case 2 -> "petrified_oak_slab";
					case 3 -> "cobblestone_slab";
					case 4 -> "brick_slab";
					case 5 -> "stone_brick_slab";
					case 6 -> "nether_brick_slab";
					case 7 -> "quartz_slab";
					default -> "smooth_stone_slab";
				};
			case "SAND":
				return data == 1 ? "red_sand" : "sand";
			case "SANDSTONE":
				return switch (data) {
					case 1 -> "chiseled_sandstone";
					case 2 -> "cut_sandstone";
					default -> "sandstone";
				};
			case "RED_SANDSTONE":
				return switch (data) {
					case 1 -> "chiseled_red_sandstone";
					case 2 -> "cut_red_sandstone";
					default -> "red_sandstone";
				};
			case "STONE":
				return switch (clampColor(data)) {
					case 1 -> "granite";
					case 2 -> "polished_granite";
					case 3 -> "diorite";
					case 4 -> "polished_diorite";
					case 5 -> "andesite";
					case 6 -> "polished_andesite";
					default -> "stone";
				};
			case "SMOOTH_BRICK":
				return switch (data) {
					case 1 -> "mossy_stone_bricks";
					case 2 -> "cracked_stone_bricks";
					case 3 -> "chiseled_stone_bricks";
					default -> "stone_bricks";
				};
			case "PRISMARINE":
				return switch (data) {
					case 1 -> "prismarine_bricks";
					case 2 -> "dark_prismarine";
					default -> "prismarine";
				};
			case "LONG_GRASS":
				return switch (data) {
					case 1 -> "tall_grass";
					case 2 -> "fern";
					default -> "short_grass";
				};
			case "DOUBLE_PLANT":
				return switch (clampColor(data)) {
					case 1 -> "lilac";
					case 2 -> "tall_grass";
					case 3 -> "large_fern";
					case 4 -> "rose_bush";
					case 5 -> "peony";
					default -> "sunflower";
				};
			case "RED_ROSE":
				return switch (clampColor(data)) {
					case 1 -> "blue_orchid";
					case 2 -> "allium";
					case 3 -> "azure_bluet";
					case 4 -> "red_tulip";
					case 5 -> "orange_tulip";
					case 6 -> "white_tulip";
					case 7 -> "pink_tulip";
					case 8 -> "oxeye_daisy";
					default -> "poppy";
				};
			default:
				break;
		}

		if (mat.endsWith("_DOOR_ITEM")) {
			return mat.substring(0, mat.length() - "_DOOR_ITEM".length()).toLowerCase(Locale.ROOT) + "_door";
		}
		if (mat.endsWith("_WOOD_STAIRS")) {
			return mat.substring(0, mat.length() - "_WOOD_STAIRS".length()).toLowerCase(Locale.ROOT) + "_stairs";
		}
		if (mat.endsWith("_SPADE")) {
			mat = mat.substring(0, mat.length() - "_SPADE".length()) + "_SHOVEL";
		}
		if (GOLDEN_TOOLS_AND_ARMOR.contains(mat)) {
			return "golden_" + mat.substring("GOLD_".length()).toLowerCase(Locale.ROOT);
		}
		if (WOODEN_TOOLS.contains(mat)) {
			return "wooden_" + mat.substring("WOOD_".length()).toLowerCase(Locale.ROOT);
		}
		String alias = ALIASES.get(mat);
		if (alias != null) {
			return alias;
		}
		return mat.toLowerCase(Locale.ROOT);
	}

	private static int clampColor(int data) {
		return data >= 0 && data < 16 ? data : 0;
	}

	private static String pick(String[] values, int data) {
		return values[clampColor(data)];
	}

	private static String pickWithSuffix(String[] values, int data) {
		return values[data >= 0 && data < values.length ? data : 0];
	}

	private static String colored(String[] colors, String suffix, int data) {
		return colors[clampColor(data)] + "_" + suffix;
	}
}

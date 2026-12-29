package com.raccoonmod.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.HashMultimap;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.items.LegacyItemIds;
import com.raccoonmod.items.SkyblockItem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Picks the icon shown as trophy in the HUD animation.
 *
 * <p>Resolution order:</p>
 * <ol>
 *   <li><b>Real SkyBlock item</b> from the Hypixel SkyBlock item list (bundled snapshot, refreshed
 *       online): first the item model of the player's texture pack when it provides the standard
 *       {@code skyblock:<item id>} definition (FurfSky Reborn and similar packs), then the
 *       resource-pack item model from the API (e.g. Summoning Eye), then custom player heads
 *       rendered with their real skin texture, or the vanilla item matching the item's material
 *       (e.g. Overflux Capacitor → quartz). New SkyBlock items therefore get the right icon
 *       without a mod update.</li>
 *   <li><b>Keyword fallback</b> for things Hypixel does not list (dyes, pets, enchanted books…),
 *       with the enchantment glint so they still read as shiny trophies.</li>
 * </ol>
 */
public final class ItemIcons {
	private static final String TEXTURE_URL = "https://textures.minecraft.net/texture/";
	private static final String PET_HEADS_RESOURCE = "/assets/raccoonmod/skyblock_pets.tsv";
	private static final String DYE_HEADS_RESOURCE = "/assets/raccoonmod/skyblock_dyes.tsv";
	/** Bundled head table: lower-case name → skin hash, plus display names in file order. */
	private record HeadTable(Map<String, String> skins, List<String> names) {
	}

	private static final HeadTable PET_HEADS = loadHeads(PET_HEADS_RESOURCE);
	private static final HeadTable DYE_HEADS = loadHeads(DYE_HEADS_RESOURCE);
	private static final Map<String, String> PET_SKINS = PET_HEADS.skins();
	private static final Map<String, String> DYE_SKINS = DYE_HEADS.skins();
	/** Pet base names as written in the bundled table (without the " Pet" suffix). */
	private static final List<String> PET_NAMES = PET_HEADS.names();
	/** Dye names as written in the bundled table (with the " Dye" suffix). */
	private static final List<String> DYE_NAMES = DYE_HEADS.names();

	private ItemIcons() {
	}

	/** Reads a bundled {@code name<TAB>skinHash} table, keeping file order. */
	private static HeadTable loadHeads(String resource) {
		Map<String, String> skins = new LinkedHashMap<>();
		List<String> names = new ArrayList<>();
		try (InputStream in = ItemIcons.class.getResourceAsStream(resource)) {
			if (in == null) {
				return new HeadTable(Map.of(), List.of());
			}
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (line.isBlank() || line.charAt(0) == '#') {
						continue;
					}
					String[] parts = line.split("\t");
					if (parts.length >= 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
						String name = parts[0].trim();
						skins.put(name.toLowerCase(Locale.ROOT), parts[1].trim());
						names.add(name);
					}
				}
			}
		} catch (IOException ignored) {
			// Missing or unreadable table: those drops fall back to the keyword icons below.
		}
		return new HeadTable(Map.copyOf(skins), List.copyOf(names));
	}

	/** Pet base names known from the bundled table, for random Test Animation picks. */
	static List<String> petNames() {
		return PET_NAMES;
	}

	/** Dye names known from the bundled table, for random Test Animation picks. */
	static List<String> dyeNames() {
		return DYE_NAMES;
	}

	/** Resolves the icon of a parsed drop. */
	public static ItemStack resolve(DropEvent event, SkyblockItemRepository items) {
		return resolve(event.itemName(), event.tier(), event.source() == DropEvent.Source.DYE, items);
	}

	/** Resolves an icon from a raw item name and tier. */
	public static ItemStack resolve(String rawName, DropTier tier, boolean dyeBroadcast, SkyblockItemRepository items) {
		DropTier effectiveTier = tier == null ? DropTier.RARE : tier;
		String name = rawName == null ? "" : rawName.toLowerCase(Locale.ROOT).trim();
		Minecraft minecraft = Minecraft.getInstance();

		// SkyBlock dyes and pets are custom player heads: always try those tables first, so an
		// item-list entry can never hijack the icon with a vanilla item or a spawn egg.
		if (dyeBroadcast || name.contains("dye")) {
			ItemStack head = dyeHead(name);
			if (head != null) {
				warmUpSkin(head, minecraft);
				return head;
			}
			return glinted(new ItemStack(dyeItem(name)));
		}
		if (effectiveTier == DropTier.PET || isPetName(name)) {
			ItemStack head = petHead(name);
			if (head != null) {
				warmUpSkin(head, minecraft);
				return head;
			}
			return glinted(new ItemStack(petItem(name)));
		}

		if (items != null) {
			Optional<SkyblockItem> match = items.resolve(rawName);
			if (match.isPresent()) {
				ItemStack real = fromSkyblockItem(match.get(), minecraft);
				if (real != null) {
					warmUpSkin(real, minecraft);
					return real;
				}
			}
		}

		return glinted(new ItemStack(itemFor(name)));
	}

	private static ItemStack glinted(ItemStack stack) {
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	/** Short human-readable description of the resolved icon for debugging and logs. */
	public static String describe(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return "none";
		}
		if (stack.get(DataComponents.PROFILE) != null) {
			return "custom SkyBlock head";
		}
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (model != null) {
			return ("skyblock".equals(model.getNamespace()) ? "texture pack model " : "SkyBlock model ") + model;
		}
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return "item " + (key == null ? "?" : key.getPath());
	}

	private static boolean isPetName(String name) {
		return name.contains(" pet") || name.startsWith("pet ") || name.endsWith(" pet");
	}

	// ------------------------------------------------------------------ real SkyBlock items

	/**
	 * Builds the client-side stack for a SkyBlock item list entry, or {@code null} when the material
	 * cannot be mapped (the caller then falls back to the keyword table).
	 */
	private static ItemStack fromSkyblockItem(SkyblockItem item, Minecraft minecraft) {
		Item base = baseItem(item);

		// 0) Texture packs of the player (FurfSky Reborn, …) ship item definitions in the `skyblock`
		//    namespace keyed by the SkyBlock item id: assets/skyblock/items/<id lower-case>.json.
		//    When the loaded packs provide one, use it so the trophy matches the player's pack.
		String packModel = item.packModelId();
		if (packModel != null && minecraft != null) {
			Identifier packModelId = Identifier.tryParse(packModel);
			if (packModelId != null && itemModelAvailable(minecraft, packModelId)) {
				ItemStack stack = new ItemStack(base == null || base == Items.AIR ? Items.PAPER : base);
				stack.set(DataComponents.ITEM_MODEL, packModelId);
				return stack;
			}
		}

		// 1) Resource-pack item model (Hypixel pack or a vanilla model id): exact in-game look when available.
		if (item.hasItemModel() && minecraft != null) {
			Identifier modelId = Identifier.tryParse(item.itemModel());
			if (modelId != null && itemModelAvailable(minecraft, modelId)) {
				ItemStack stack = new ItemStack(base == null || base == Items.AIR ? Items.PAPER : base);
				stack.set(DataComponents.ITEM_MODEL, modelId);
				return stack;
			}
		}

		// 2) Custom player head: real 3D head with the item's skin texture.
		if (item.hasSkin()) {
			ItemStack head = headFor(item.skinHash());
			if (head != null) {
				return head;
			}
		}

		// 3) Plain vanilla material (e.g. Overflux Capacitor = QUARTZ, Scythe Blade = DIAMOND).
		if (base == null || base == Items.AIR) {
			return null;
		}
		return new ItemStack(base);
	}

	private static Item baseItem(SkyblockItem item) {
		String modernId = LegacyItemIds.resolve(item.material(), item.data());
		if (modernId == null) {
			return null;
		}
		Identifier id = Identifier.tryParse(modernId);
		return id == null ? null : BuiltInRegistries.ITEM.getValue(id);
	}

	private static boolean itemModelAvailable(Minecraft minecraft, Identifier modelId) {
		if ("minecraft".equals(modelId.getNamespace())) {
			return true;
		}
		ResourceManager resources = minecraft.getResourceManager();
		if (resources == null) {
			return false;
		}
		// Item model definitions live in assets/<namespace>/items/<path>.json.
		Identifier definition = Identifier.fromNamespaceAndPath(modelId.getNamespace(), "items/" + modelId.getPath() + ".json");
		return resources.getResource(definition).isPresent();
	}

	/** Builds an unsigned textures property pointing at the skin hash; vanilla downloads and renders it. */
	private static ResolvableProfile profileFor(String skinHash) {
		UUID uuid = UUID.nameUUIDFromBytes(("raccoonmod:" + skinHash).getBytes(StandardCharsets.UTF_8));
		String payload = "{\"timestamp\":" + System.currentTimeMillis()
				+ ",\"profileId\":\"" + uuid + "\",\"profileName\":\"SkyBlock\""
				+ ",\"signatureRequired\":false,\"textures\":{\"SKIN\":{\"url\":\""
				+ TEXTURE_URL + skinHash + "\"}}}";
		String encoded = Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
		// PropertyMap copies its input into an ImmutableMultimap (authlib 10): fill the multimap first.
		HashMultimap<String, Property> propertyMultimap = HashMultimap.create();
		propertyMultimap.put("textures", new Property("textures", encoded));
		PropertyMap properties = new PropertyMap(propertyMultimap);
		GameProfile profile = new GameProfile(uuid, "SkyBlock", properties);
		return ResolvableProfile.createResolved(profile);
	}

	/** Player-head stack for a bundled skin hash, or {@code null} when the head cannot be built. */
	private static ItemStack headFor(String skinHash) {
		if (skinHash == null || skinHash.isBlank()) {
			return null;
		}
		try {
			ItemStack head = new ItemStack(Items.PLAYER_HEAD);
			head.set(DataComponents.PROFILE, profileFor(skinHash.trim()));
			return head;
		} catch (RuntimeException e) {
			// A broken custom head must never stop the animation from launching.
			return null;
		}
	}

	/** Starts downloading the head skin right away so it is ready before the item reaches the sky. */
	private static void warmUpSkin(ItemStack stack, Minecraft minecraft) {
		if (minecraft == null) {
			return;
		}
		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		if (profile == null) {
			return;
		}
		try {
			minecraft.playerSkinRenderCache().lookup(profile);
		} catch (RuntimeException ignored) {
			// Prefetch is best effort; the renderer resolves the skin lazily anyway.
		}
	}

	// ------------------------------------------------------------------ dyes

	/** Renders a SkyBlock dye as its real player-head item when the bundled dye table knows it. */
	private static ItemStack dyeHead(String name) {
		if (DYE_SKINS.isEmpty()) {
			return null;
		}
		String key = name.trim().replaceAll("\\s+", " ");
		return headFor(DYE_SKINS.get(key));
	}

	private static Item dyeItem(String name) {
		DyeColor color;
		if (name.contains("carmine") || name.contains("brick red") || name.contains("sangria") || name.contains("strawberry")) {
			color = DyeColor.RED;
		} else if (name.contains("flame") || name.contains("copper") || name.contains("ember") || name.contains("sunset")) {
			color = DyeColor.ORANGE;
		} else if (name.contains("byzantium")) {
			color = DyeColor.PURPLE;
		} else if (name.contains("celeste") || name.contains("frost") || name.contains("aquamarine") || name.contains("ice") || name.contains("sky")) {
			color = DyeColor.LIGHT_BLUE;
		} else if (name.contains("jade")) {
			color = DyeColor.LIME;
		} else if (name.contains("matcha") || name.contains("emerald")) {
			color = DyeColor.GREEN;
		} else if (name.contains("necron") || name.contains("midnight") || name.contains("void") || name.contains("shadow")) {
			color = DyeColor.BLACK;
		} else if (name.contains("pearlescent") || name.contains("bone") || name.contains("milk") || name.contains("white")) {
			color = DyeColor.WHITE;
		} else if (name.contains("chocolate") || name.contains("mocha") || name.contains("bronze")) {
			color = DyeColor.BROWN;
		} else if (name.contains("periwinkle") || name.contains("ocean") || name.contains("sapphire")) {
			color = DyeColor.BLUE;
		} else if (name.contains("mythological") || name.contains("amethyst") || name.contains("violet")) {
			color = DyeColor.MAGENTA;
		} else if (name.contains("gold") || name.contains("honey") || name.contains("lemon")) {
			color = DyeColor.YELLOW;
		} else {
			color = DyeColor.PINK;
		}
		return Items.DYE.pick(color);
	}

	// ------------------------------------------------------------------ pets

	/** Renders a pet as its real player-head skin when the bundled pet table knows it. */
	private static ItemStack petHead(String name) {
		if (PET_SKINS.isEmpty()) {
			return null;
		}
		String base = name.trim();
		if (base.endsWith(" pet")) {
			base = base.substring(0, base.length() - 4).trim();
		} else if (base.startsWith("pet ")) {
			base = base.substring(4).trim();
		}
		return headFor(base.isEmpty() ? null : PET_SKINS.get(base));
	}

	private static Item petItem(String name) {
		if (name.contains("golden dragon")) {
			return Items.DRAGON_EGG;
		}
		if (name.contains("dragon")) {
			return Items.ENDER_DRAGON_SPAWN_EGG;
		}
		if (name.contains("yeti")) {
			return Items.SNOWBALL;
		}
		if (name.contains("griffin")) {
			return Items.FEATHER;
		}
		if (name.contains("enderman")) {
			return Items.ENDERMAN_SPAWN_EGG;
		}
		if (name.contains("zombie")) {
			return Items.ZOMBIE_SPAWN_EGG;
		}
		if (name.contains("skeleton")) {
			return Items.SKELETON_SPAWN_EGG;
		}
		if (name.contains("blaze")) {
			return Items.BLAZE_SPAWN_EGG;
		}
		if (name.contains("wither")) {
			return Items.WITHER_SPAWN_EGG;
		}
		if (name.contains("golem")) {
			return Items.IRON_GOLEM_SPAWN_EGG;
		}
		if (name.contains("snowman") || name.contains("snow")) {
			return Items.SNOW_GOLEM_SPAWN_EGG;
		}
		if (name.contains("cat") || name.contains("kitty") || name.contains("feline")) {
			return Items.CAT_SPAWN_EGG;
		}
		if (name.contains("chicken") || name.contains("bird") || name.contains("eagle") || name.contains("owl")) {
			return Items.CHICKEN_SPAWN_EGG;
		}
		if (name.contains("pig")) {
			return Items.PIG_SPAWN_EGG;
		}
		if (name.contains("sheep") || name.contains("ram")) {
			return Items.SHEEP_SPAWN_EGG;
		}
		if (name.contains("rabbit") || name.contains("bunny")) {
			return Items.RABBIT_SPAWN_EGG;
		}
		if (name.contains("turtle") || name.contains("tortoise")) {
			return Items.TURTLE_SPAWN_EGG;
		}
		if (name.contains("squid") || name.contains("jelly")) {
			return Items.GLOW_SQUID_SPAWN_EGG;
		}
		if (name.contains("wolf") || name.contains("hound") || name.contains("dog")) {
			return Items.WOLF_SPAWN_EGG;
		}
		return Items.WOLF_SPAWN_EGG;
	}

	// ------------------------------------------------------------------ everything else

	private static Item itemFor(String name) {
		// books & weapons
		if (name.contains("enchanted book") || name.contains("book")) {
			return Items.ENCHANTED_BOOK;
		}
		if (name.contains("hyperion") || name.contains("valkyrie") || name.contains("scylla") || name.contains("astraea")) {
			return Items.NETHERITE_SWORD;
		}
		if (name.contains("terminator")) {
			return Items.BOW;
		}
		if (name.contains("judgement core")) {
			return Items.END_CRYSTAL;
		}
		if (name.contains("warden heart") || name.contains("heart")) {
			return Items.TOTEM_OF_UNDYING;
		}
		if (name.contains("capacitor")) {
			return Items.HEART_OF_THE_SEA;
		}
		if (name.contains("divan's alloy") || name.contains("alloy")) {
			return Items.NETHERITE_INGOT;
		}
		if (name.contains("drill")) {
			return Items.NETHERITE_PICKAXE;
		}
		if (name.contains("scythe")) {
			return Items.NETHERITE_HOE;
		}
		if (name.contains("handle")) {
			return Items.STICK;
		}
		if (name.contains("recombobulator")) {
			return Items.NETHER_STAR;
		}
		if (name.contains("summoning eye") || name.contains("eye")) {
			return Items.ENDER_EYE;
		}
		if (name.contains("dragon egg")) {
			return Items.DRAGON_EGG;
		}
		if (name.contains("splash potion")) {
			return Items.SPLASH_POTION;
		}
		if (name.contains("potion")) {
			return Items.POTION;
		}
		if (name.contains("rune")) {
			return Items.FIREWORK_STAR;
		}
		if (name.contains("shelmet")) {
			return Items.TURTLE_HELMET;
		}
		if (name.contains("scute")) {
			return Items.ARMADILLO_SCUTE;
		}
		if (name.contains("remedies")) {
			return Items.HONEY_BOTTLE;
		}
		if (name.contains("plushie")) {
			return Items.WOOL.pick(DyeColor.ORANGE);
		}
		if (name.contains("horn")) {
			return Items.GOAT_HORN;
		}
		if (name.contains("skull")) {
			return Items.SKELETON_SKULL;
		}
		if (name.contains("head")) {
			return Items.PLAYER_HEAD;
		}
		if (name.contains("shell")) {
			return Items.NAUTILUS_SHELL;
		}
		if (name.contains("pearl")) {
			return Items.ENDER_PEARL;
		}
		if (name.contains("essence")) {
			return Items.EXPERIENCE_BOTTLE;
		}
		if (name.contains("scorched")) {
			return Items.BLAZE_POWDER;
		}
		if (name.contains("shard") || name.contains("fragment") || name.contains("crystal")) {
			return Items.AMETHYST_SHARD;
		}
		if (name.contains("core")) {
			return Items.NETHER_STAR;
		}
		if (name.contains("key")) {
			return Items.TRIAL_KEY;
		}
		if (name.contains("feather")) {
			return Items.FEATHER;
		}
		if (name.contains("leather") || name.contains("hide")) {
			return Items.LEATHER;
		}
		if (name.contains("bone")) {
			return Items.BONE;
		}
		if (name.contains("string") || name.contains("thread") || name.contains("silk")) {
			return Items.STRING;
		}
		if (name.contains("gunpowder")) {
			return Items.GUNPOWDER;
		}
		if (name.contains("slime")) {
			return Items.SLIME_BALL;
		}
		if (name.contains("ghast")) {
			return Items.GHAST_TEAR;
		}
		if (name.contains("rabbit")) {
			return Items.RABBIT_FOOT;
		}
		if (name.contains("star")) {
			return Items.NETHER_STAR;
		}

		// crops & food
		if (name.contains("pumpkin")) {
			return Items.PUMPKIN;
		}
		if (name.contains("melon")) {
			return Items.MELON_SLICE;
		}
		if (name.contains("wheat")) {
			return Items.WHEAT;
		}
		if (name.contains("carrot")) {
			return Items.CARROT;
		}
		if (name.contains("potato")) {
			return Items.POTATO;
		}
		if (name.contains("sugar cane") || name.contains("sugarcane") || name.contains("cane")) {
			return Items.SUGAR_CANE;
		}
		if (name.contains("sugar")) {
			return Items.SUGAR;
		}
		if (name.contains("cactus")) {
			return Items.CACTUS;
		}
		if (name.contains("cocoa")) {
			return Items.COCOA_BEANS;
		}
		if (name.contains("nether wart")) {
			return Items.NETHER_WART;
		}
		if (name.contains("mushroom")) {
			return Items.RED_MUSHROOM;
		}
		if (name.contains("sunflower")) {
			return Items.SUNFLOWER;
		}
		if (name.contains("rose")) {
			return Items.ROSE_BUSH;
		}
		if (name.contains("moonflower")) {
			return Items.POPPY;
		}
		if (name.contains("berry") || name.contains("berries")) {
			return Items.SWEET_BERRIES;
		}
		if (name.contains("beetroot")) {
			return Items.BEETROOT;
		}
		if (name.contains("seed")) {
			return Items.WHEAT_SEEDS;
		}

		// materials: checked from the most specific to the most generic
		if (name.contains("quartz")) {
			return Items.QUARTZ;
		}
		if (name.contains("emerald")) {
			return Items.EMERALD;
		}
		if (name.contains("diamond")) {
			return Items.DIAMOND;
		}
		if (name.contains("lapis")) {
			return Items.LAPIS_LAZULI;
		}
		if (name.contains("redstone")) {
			return Items.REDSTONE;
		}
		if (name.contains("copper")) {
			return Items.COPPER_INGOT;
		}
		if (name.contains("netherite")) {
			return Items.NETHERITE_INGOT;
		}
		if (name.contains("gold")) {
			return Items.GOLD_INGOT;
		}
		if (name.contains("iron")) {
			return Items.IRON_INGOT;
		}
		if (name.contains("coal")) {
			return Items.COAL;
		}
		if (name.contains("obsidian")) {
			return Items.OBSIDIAN;
		}
		if (name.contains("ice") || name.contains("frost") || name.contains("frozen") || name.contains("snow")) {
			return Items.BLUE_ICE;
		}
		if (name.contains("wither")) {
			return Items.WITHER_SKELETON_SKULL;
		}
		if (name.contains("flame") || name.contains("fire") || name.contains("blaze") || name.contains("scorched")
				|| name.contains("magma") || name.contains("lava") || name.contains("ember")) {
			return Items.BLAZE_POWDER;
		}
		if (name.contains("wood") || name.contains("log")) {
			return Items.OAK_LOG;
		}

		// unknown SkyBlock item: a shiny nether star reads as "rare treasure" whatever it is
		return Items.NETHER_STAR;
	}
}

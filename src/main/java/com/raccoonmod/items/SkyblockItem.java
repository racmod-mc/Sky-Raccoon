package com.raccoonmod.items;

import java.util.Locale;

/**
 * One entry of the public Hypixel SkyBlock item list ({@code api.hypixel.net/v2/resources/skyblock/items}).
 *
 * <p>The list describes (legacy) Bukkit material names plus item data values, a player-head skin
 * texture hash for custom heads and optionally a resource-pack item model id. Everything needed to
 * rebuild a matching client-side icon without shipping one texture per SkyBlock item.</p>
 *
 * @param name          display name as shown in-game (colour codes stripped)
 * @param id            SkyBlock item id, e.g. {@code JUDGEMENT_CORE}
 * @param material      legacy Bukkit material, e.g. {@code SKULL_ITEM} or {@code PAPER}
 * @param data          legacy data/durability value, or {@link #NO_DATA} when the item has none
 * @param skinHash      texture hash of the player-head skin on textures.minecraft.net, or {@code null}
 * @param itemModel     resource-pack item model id (e.g. {@code hypixel_skyblock:item/uncategorized/summoning_eye}), or {@code null}
 * @param npcSellPrice NPC sell price in coins, or {@code 0} when the item cannot be sold to an NPC
 */
public record SkyblockItem(String name, String id, String material, int data, String skinHash, String itemModel,
		long npcSellPrice) {
	public static final int NO_DATA = -1;

	public SkyblockItem(String name, String id, String material, int data, String skinHash, String itemModel) {
		this(name, id, material, data, skinHash, itemModel, 0L);
	}

	public SkyblockItem {
		name = name == null ? "" : name;
		id = id == null ? "" : id;
		material = material == null ? "" : material;
		skinHash = skinHash == null || skinHash.isBlank() ? null : skinHash;
		itemModel = itemModel == null || itemModel.isBlank() ? null : itemModel;
		npcSellPrice = Math.max(0L, npcSellPrice);
	}

	public boolean hasSkin() {
		return this.skinHash != null;
	}

	public boolean hasItemModel() {
		return this.itemModel != null;
	}

	public boolean hasNpcSellPrice() {
		return this.npcSellPrice > 0L;
	}

	/**
	 * Item model id used by modern SkyBlock resource packs (e.g. FurfSky Reborn): the {@code skyblock}
	 * namespace followed by the lower-cased SkyBlock item id, {@code skyblock:judgement_core}. Packs
	 * ship the matching definition in {@code assets/skyblock/items/<id>.json}; the client only uses it
	 * when that definition is actually present in the loaded resource packs.
	 *
	 * @return the model id, or {@code null} when the id is empty or contains characters unsafe for a
	 *         resource location path
	 */
	public String packModelId() {
		String normalized = this.id == null ? "" : this.id.trim().toLowerCase(Locale.ROOT);
		if (normalized.isEmpty()) {
			return null;
		}
		for (int i = 0; i < normalized.length(); i++) {
			char c = normalized.charAt(i);
			boolean safe = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
					|| c == '_' || c == '-' || c == '.' || c == '/';
			if (!safe) {
				return null;
			}
		}
		return "skyblock:" + normalized;
	}
}

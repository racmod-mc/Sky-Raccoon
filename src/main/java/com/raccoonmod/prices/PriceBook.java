package com.raccoonmod.prices;

import com.raccoonmod.items.SkyblockItem;
import com.raccoonmod.items.SkyblockItemIndex;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable snapshot of the SkyBlock market prices used to value drops:
 * <ul>
 *   <li>Bazaar lowest sell offer per product id;</li>
 *   <li>Auction House lowest Buy-It-Now price per item name.</li>
 * </ul>
 *
 * <p>NPC sell prices live in the item list itself ({@link SkyblockItem#npcSellPrice()}). Value
 * priority for a drop: Bazaar sell offer if the item is on the Bazaar, otherwise Auction House
 * lowest bin, otherwise NPC sell price. Pure data (no Minecraft imports) and unit tested.</p>
 */
public final class PriceBook {
	public static final PriceBook EMPTY = new PriceBook(Map.of(), Map.of(), 0L);

	private final Map<String, Long> bazaarSellOffers;
	private final Map<String, Long> auctionLowestBin;
	private final long fetchedAt;

	private PriceBook(Map<String, Long> bazaarSellOffers, Map<String, Long> auctionLowestBin, long fetchedAt) {
		this.bazaarSellOffers = bazaarSellOffers;
		this.auctionLowestBin = auctionLowestBin;
		this.fetchedAt = fetchedAt;
	}

	/**
	 * Builds a price snapshot, dropping non-positive prices and normalising lookup keys.
	 *
	 * @param bazaarSellOffers product id → lowest sell offer
	 * @param auctionLowestBin item name → lowest BIN (keys are sanitised/lower-cased here)
	 * @param fetchedAt        local epoch milliseconds of the download, or 0 when unknown
	 */
	public static PriceBook of(Map<String, Long> bazaarSellOffers, Map<String, Long> auctionLowestBin, long fetchedAt) {
		Map<String, Long> bazaar = new HashMap<>();
		if (bazaarSellOffers != null) {
			for (Map.Entry<String, Long> entry : bazaarSellOffers.entrySet()) {
				String key = entry.getKey() == null ? "" : entry.getKey().trim().toUpperCase(Locale.ROOT);
				Long value = entry.getValue();
				if (!key.isEmpty() && value != null && value > 0L) {
					bazaar.merge(key, value, Math::min);
				}
			}
		}
		Map<String, Long> auction = new HashMap<>();
		if (auctionLowestBin != null) {
			for (Map.Entry<String, Long> entry : auctionLowestBin.entrySet()) {
				String key = SkyblockItemIndex.normalizeName(entry.getKey());
				Long value = entry.getValue();
				if (!key.isEmpty() && value != null && value > 0L) {
					auction.merge(key, value, Math::min);
				}
			}
		}
		if (bazaar.isEmpty() && auction.isEmpty()) {
			return fetchedAt == 0L ? EMPTY : new PriceBook(Map.of(), Map.of(), fetchedAt);
		}
		return new PriceBook(Map.copyOf(bazaar), Map.copyOf(auction), fetchedAt);
	}

	/** Product id (upper case) → lowest Bazaar sell offer in coins. */
	public Map<String, Long> bazaarSellOffers() {
		return this.bazaarSellOffers;
	}

	/** Normalised item name → lowest Auction House Buy-It-Now price in coins. */
	public Map<String, Long> auctionLowestBin() {
		return this.auctionLowestBin;
	}

	public long fetchedAt() {
		return this.fetchedAt;
	}

	public boolean isEmpty() {
		return this.bazaarSellOffers.isEmpty() && this.auctionLowestBin.isEmpty();
	}

	public int bazaarSize() {
		return this.bazaarSellOffers.size();
	}

	public int auctionSize() {
		return this.auctionLowestBin.size();
	}

	/**
	 * Values a dropped item, applying the priority Bazaar sell offer → AH lowest bin → NPC sell
	 * price. Items in neither market and without an NPC sell price have no known value.
	 *
	 * @param items   the SkyBlock item list, used to map the drop name to its item id and NPC price
	 * @param rawName item name as parsed from the chat
	 */
	public Optional<ItemPrice> find(SkyblockItemIndex items, String rawName) {
		String nameKey = SkyblockItemIndex.normalizeName(rawName);
		if (nameKey.isEmpty()) {
			return Optional.empty();
		}
		SkyblockItem item = items == null ? null : items.find(rawName).orElse(null);
		if (item != null) {
			// 1) Bazaar: the item is on the Bazaar → use its lowest sell offer.
			Long bazaar = this.bazaarFor(item, rawName);
			if (bazaar != null) {
				return Optional.of(new ItemPrice(bazaar, PriceSource.BAZAAR_SELL_OFFER));
			}
			// 2) Not on the Bazaar → Auction House lowest bin (exact drop name first, then base name).
			Long auction = this.auctionLowestBin.get(nameKey);
			if (auction == null && !item.name().isEmpty()) {
				auction = this.auctionLowestBin.get(SkyblockItemIndex.normalizeName(item.name()));
			}
			if (auction != null) {
				return Optional.of(new ItemPrice(auction, PriceSource.AUCTION_LOWEST_BIN));
			}
			// 3) In neither market → NPC sell price when the item has one.
			if (item.npcSellPrice() > 0L) {
				return Optional.of(new ItemPrice(item.npcSellPrice(), PriceSource.NPC_SELL));
			}
			return Optional.empty();
		}
		// Unknown to the item list (dyes, pets…): only the Auction House can value it by name.
		Long auction = this.auctionLowestBin.get(nameKey);
		if (auction == null) {
			// Pets are listed by level on the Auction House: use the level 1 lowest BIN, or the
			// cheapest listing of any level when no level 1 pet is currently listed.
			String petKey = petBaseName(nameKey);
			if (petKey != null) {
				auction = this.auctionLowestBin.get("[lvl 1] " + petKey);
				if (auction == null) {
					auction = lowestPetAuction(petKey);
				}
			}
		}
		if (auction != null) {
			return Optional.of(new ItemPrice(auction, PriceSource.AUCTION_LOWEST_BIN));
		}
		return Optional.empty();
	}

	/** Cheapest Auction House listing of any level for a pet base name, or {@code null}. */
	private Long lowestPetAuction(String petKey) {
		String suffix = "] " + petKey;
		Long lowest = null;
		for (Map.Entry<String, Long> entry : this.auctionLowestBin.entrySet()) {
			String key = entry.getKey();
			if (key.startsWith("[lvl ") && key.endsWith(suffix)) {
				Long value = entry.getValue();
				if (value != null && (lowest == null || value < lowest)) {
					lowest = value;
				}
			}
		}
		return lowest;
	}

	/** Base pet name used by Auction House listings: "ender dragon pet" → "ender dragon". */
	static String petBaseName(String normalizedName) {
		if (normalizedName == null) {
			return null;
		}
		String base = normalizedName;
		if (base.endsWith(" pet")) {
			base = base.substring(0, base.length() - 4).trim();
		}
		return base.isEmpty() ? null : base;
	}

	private Long bazaarFor(SkyblockItem item, String rawName) {
		String id = item.id() == null ? "" : item.id().trim().toUpperCase(Locale.ROOT);
		// Enchanted books are sold on the Bazaar under ENCHANTMENT_<NAME>_<LEVEL> product ids
		// (e.g. "Enchanted Book (Ultimate Wise V)" → ENCHANTMENT_ULTIMATE_WISE_5), while the
		// item list only knows the generic ENCHANTED_BOOK entry: try the specific enchant first.
		if ("ENCHANTED_BOOK".equals(id)) {
			for (String candidate : enchantedBookBazaarIds(rawName)) {
				Long price = this.bazaarSellOffers.get(candidate);
				if (price != null) {
					return price;
				}
			}
		}
		if (!id.isEmpty()) {
			Long direct = this.bazaarSellOffers.get(id);
			if (direct != null) {
				return direct;
			}
		}
		return null;
	}

	/** Candidate Bazaar product ids for an "Enchanted Book (Name LEVEL)" drop. */
	static List<String> enchantedBookBazaarIds(String rawName) {
		String name = SkyblockItemIndex.sanitizeName(rawName);
		int open = name.indexOf('(');
		int close = name.lastIndexOf(')');
		if (open < 0 || close <= open + 1) {
			return List.of();
		}
		String inner = name.substring(open + 1, close).trim();
		int space = inner.lastIndexOf(' ');
		if (space <= 0 || space >= inner.length() - 1) {
			return List.of();
		}
		String enchant = inner.substring(0, space).trim();
		int level = romanOrArabic(inner.substring(space + 1).trim());
		if (level <= 0) {
			return List.of();
		}
		String key = enchant.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (key.isEmpty()) {
			return List.of();
		}
		List<String> candidates = new ArrayList<>(2);
		candidates.add("ENCHANTMENT_" + key + "_" + level);
		if (!key.startsWith("ULTIMATE_")) {
			candidates.add("ENCHANTMENT_ULTIMATE_" + key + "_" + level);
		}
		return candidates;
	}

	private static int romanOrArabic(String raw) {
		String text = raw.trim().toUpperCase(Locale.ROOT);
		if (text.isEmpty()) {
			return -1;
		}
		if (text.chars().allMatch(c -> c >= '0' && c <= '9')) {
			try {
				return Integer.parseInt(text);
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		int total = 0;
		int previous = 0;
		for (int i = text.length() - 1; i >= 0; i--) {
			int value = switch (text.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				case 'C' -> 100;
				default -> 0;
			};
			if (value == 0) {
				return -1;
			}
			if (value < previous) {
				total -= value;
			} else {
				total += value;
				previous = value;
			}
		}
		return total > 0 ? total : -1;
	}
}

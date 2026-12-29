package com.raccoonmod.prices;

/**
 * Where the coin value of a dropped SkyBlock item comes from, in priority order.
 */
public enum PriceSource {
	/** Lowest sell offer on the Bazaar ({@code /bz}, API {@code sell_summary[0]}). */
	BAZAAR_SELL_OFFER("Bazaar (sell offer)"),
	/** Lowest Buy-It-Now listing on the Auction House ({@code /ah}, API {@code bin=true}). */
	AUCTION_LOWEST_BIN("AH (lowest bin)"),
	/** NPC sell price from the SkyBlock item list, used when the item is in neither market. */
	NPC_SELL("NPC (sell price)");

	private final String label;

	PriceSource(String label) {
		this.label = label;
	}

	public String label() {
		return this.label;
	}
}

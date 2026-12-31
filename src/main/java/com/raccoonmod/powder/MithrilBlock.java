package com.raccoonmod.powder;

/**
 * The Mithril blocks mined in Dwarven Mines and Crystal Hollows, plus Titanium Ore, with the
 * base Mithril Powder each one gives and the splash color of that base amount.
 */
public enum MithrilBlock {
	/** Cyan Hardened Clay and Gray Wool. */
	ONE(1, 0x294F73),
	/** Prismarine, Prismarine Bricks and Dark Prismarine. */
	TWO(2, 0x29736E),
	/** Light Blue Wool. */
	FIVE(5, 0x297349),
	/**
	 * Titanium Ore (appears as a Polished Diorite block). It gives no Mithril Powder by itself:
	 * only the Dimensional armor reforge gives +10 Mithril Powder per Titanium mined for each worn
	 * piece (up to +40 with 4 pieces).
	 */
	TITANIUM(0, 0x7F9BB0);

	private final int basePowder;
	private final int rgb;

	MithrilBlock(int basePowder, int rgb) {
		this.basePowder = basePowder;
		this.rgb = rgb;
	}

	/** Base Mithril Powder given by one block, before any boost. */
	public int basePowder() {
		return this.basePowder;
	}

	/** RGB colour (no alpha) of the splash for this block type. */
	public int rgb() {
		return this.rgb;
	}
}

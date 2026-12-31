package com.raccoonmod.powder;

/**
 * Computes the Mithril Powder gained from one mined Mithril or Titanium block. Flat bonuses
 * (Core of the Mountain IV and Fallen Star) are added to the base amount of a Mithril block,
 * all percentage bonuses are added together, the 2x Powder event doubles the result and the final
 * amount is rounded down. Titanium Ore gives no powder by itself: only the Dimensional armor
 * reforge gives +10 Mithril Powder per Titanium mined for each worn piece (up to +40 with 4
 * pieces), with the percentage bonuses shown on the wiki for that bonus.
 */
public final class MithrilPowderCalculator {
	private MithrilPowderCalculator() {
	}

	/** Mithril Powder gained from one {@code block} with the given {@code boosts}. */
	public static int gain(MithrilBlock block, PowderBoosts boosts) {
		if (block == null || block == MithrilBlock.TITANIUM || boosts == null) {
			return 0;
		}
		double flat = boosts.flatBonus(block.basePowder());
		double amount = flat * (1.0 + boosts.totalPercent() / 100.0);
		if (boosts.doublePowder()) {
			amount *= 2.0;
		}
		return (int) Math.floor(amount + 1.0E-9);
	}

	/**
	 * Mithril Powder gained from one mined Titanium Ore with {@code armorPieces} worn pieces
	 * reforged to Dimensional. Returns 0 without a Dimensional piece.
	 */
	public static int dimensionalGain(int armorPieces, PowderBoosts boosts) {
		if (armorPieces <= 0 || boosts == null) {
			return 0;
		}
		int pieces = Math.min(armorPieces, DimensionalArmorParser.MAX_PIECES);
		double amount = pieces * (double) DimensionalArmorParser.POWDER_PER_PIECE;
		amount *= 1.0 + boosts.dimensionalPercent() / 100.0;
		if (boosts.doublePowder()) {
			amount *= 2.0;
		}
		return (int) Math.floor(amount + 1.0E-9);
	}
}

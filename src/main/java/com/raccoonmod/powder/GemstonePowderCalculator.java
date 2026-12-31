package com.raccoonmod.powder;

/**
 * Computes the Gemstone Powder gained from a Crystal Hollows treasure chest. The chat reward line
 * shows the base amount; every percentage bonus is added together, the 2x Powder event doubles
 * the result and the final amount is rounded down.
 */
public final class GemstonePowderCalculator {
	private GemstonePowderCalculator() {
	}

	/** Gemstone Powder gained from a reward line showing {@code basePowder}, with the given {@code boosts}. */
	public static int gain(long basePowder, GemstonePowderBoosts boosts) {
		if (basePowder <= 0L || boosts == null) {
			return 0;
		}
		double amount = basePowder * (1.0 + boosts.totalPercent() / 100.0);
		if (boosts.doublePowder()) {
			amount *= 2.0;
		}
		return (int) Math.min(Integer.MAX_VALUE, Math.floor(amount + 1.0E-9));
	}
}

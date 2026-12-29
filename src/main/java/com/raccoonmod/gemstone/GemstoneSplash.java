package com.raccoonmod.gemstone;

/**
 * Arcade-style splash tiers shown when Pristine drops Flawed Gemstones. Higher tiers need more
 * Flawed Gemstones in a single Pristine message.
 */
public enum GemstoneSplash {
	GOOD("Good!", 1, 0x55FF55),
	GREAT("Great!", 8, 0x55FFFF),
	WOW("Wow!", 16, 0xFFFF55),
	AWESOME("Awesome!", 32, 0xFF9800),
	AMAZING("Amazing!", 64, 0xFF55FF),
	PERFECT("Perfect!", 128, 0xFFD700);

	private final String label;
	private final int minimumCount;
	private final int rgb;

	GemstoneSplash(String label, int minimumCount, int rgb) {
		this.label = label;
		this.minimumCount = minimumCount;
		this.rgb = rgb;
	}

	/** The splash text, for example {@code "Perfect!"}. */
	public String label() {
		return this.label;
	}

	/** Smallest Flawed Gemstone count that shows this tier. */
	public int minimumCount() {
		return this.minimumCount;
	}

	/** RGB colour (no alpha) of this tier. */
	public int rgb() {
		return this.rgb;
	}

	/** The highest tier reached by {@code count}; counts below 1 still return {@link #GOOD}. */
	public static GemstoneSplash forCount(int count) {
		GemstoneSplash result = GOOD;
		for (GemstoneSplash tier : values()) {
			if (count >= tier.minimumCount) {
				result = tier;
			}
		}
		return result;
	}
}

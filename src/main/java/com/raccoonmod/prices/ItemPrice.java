package com.raccoonmod.prices;

import java.util.Objects;

/**
 * Value in coins of a dropped item, with the market it was read from.
 *
 * @param amount value in coins (see {@link PriceSource} for which price it is)
 * @param source where the price comes from
 */
public record ItemPrice(long amount, PriceSource source) {
	public ItemPrice {
		amount = Math.max(0L, amount);
		source = Objects.requireNonNull(source, "source");
	}

	/** True when the item is worth strictly more than {@code minimumCoins} coins. */
	public boolean isAbove(long minimumCoins) {
		return this.amount > minimumCoins;
	}

	/** Gold-line text shown under the item name, e.g. {@code "88 999 999 coins"}. */
	public String formattedCoins() {
		return formatCoins(this.amount);
	}

	/** Formats a coin amount with plain spaces as thousands separators ({@code 88 999 999 coins}). */
	public static String formatCoins(long coins) {
		long value = Math.max(0L, coins);
		String digits = Long.toString(value);
		StringBuilder out = new StringBuilder(digits.length() + digits.length() / 3 + 6);
		int firstGroup = digits.length() % 3;
		if (firstGroup == 0) {
			firstGroup = 3;
		}
		out.append(digits, 0, firstGroup);
		for (int i = firstGroup; i < digits.length(); i += 3) {
			out.append(' ').append(digits, i, i + 3);
		}
		out.append(" coins");
		return out.toString();
	}
}

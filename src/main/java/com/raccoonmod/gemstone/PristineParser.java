package com.raccoonmod.gemstone;

import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the Hypixel SkyBlock Pristine message, for example
 * {@code "PRISTINE! You found Flawed Ruby Gemstone x15!"} or
 * {@code "PRISTINE! You got x15 Flawed Ruby Gemstone."}.
 */
public final class PristineParser {
	private static final Pattern PRISTINE = Pattern.compile("(?i)PRISTINE!.*?\\bx\\s*(\\d+)\\b");

	private PristineParser() {
	}

	/** Returns the number of Flawed Gemstones in a Pristine message, or empty for other messages. */
	public static OptionalInt parse(String message) {
		if (message == null || message.isEmpty() || !message.toLowerCase(java.util.Locale.ROOT).contains("pristine!")) {
			return OptionalInt.empty();
		}
		Matcher matcher = PRISTINE.matcher(GemstoneAreas.stripFormatting(message));
		if (!matcher.find()) {
			return OptionalInt.empty();
		}
		try {
			return OptionalInt.of(Integer.parseInt(matcher.group(1)));
		} catch (NumberFormatException e) {
			return OptionalInt.empty();
		}
	}
}

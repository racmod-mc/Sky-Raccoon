package com.raccoonmod.gemstone;

import java.util.Locale;

/**
 * Reads the SkyBlock "Area:" line out of the tab list text and tells whether gemstone combo is
 * allowed there (Dwarven Mines, Crystal Hollows and Mineshafts).
 */
public final class GemstoneAreas {
	private GemstoneAreas() {
	}

	/** Removes Minecraft section sign formatting codes ({@code §a}, {@code §l}...) from text. */
	public static String stripFormatting(String text) {
		if (text == null) {
			return "";
		}
		StringBuilder out = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '\u00A7') {
				i++; // skip the code character after the section sign
				continue;
			}
			out.append(c);
		}
		return out.toString();
	}

	/** Returns the area name shown after "Area:" in the tab list text, or an empty string. */
	public static String parseArea(String tabText) {
		if (tabText == null) {
			return "";
		}
		String cleaned = stripFormatting(tabText);
		for (String rawLine : cleaned.split("\\R")) {
			String line = rawLine.strip();
			int idx = line.toLowerCase(Locale.ROOT).indexOf("area:");
			if (idx < 0) {
				continue;
			}
			String area = line.substring(idx + "area:".length()).strip();
			// Drop leading/trailing symbols such as the Hypixel area icon.
			while (!area.isEmpty() && !Character.isLetterOrDigit(area.charAt(0))) {
				area = area.substring(1).strip();
			}
			int end = area.length();
			while (end > 0 && !Character.isLetterOrDigit(area.charAt(end - 1))) {
				end--;
			}
			return area.substring(0, end).strip();
		}
		return "";
	}

	/** True when {@code text} contains {@code part}, ignoring case, without allocating a lowercase copy. */
	public static boolean containsIgnoreCase(String text, String part) {
		if (text == null || part == null) {
			return false;
		}
		int max = text.length() - part.length();
		for (int i = 0; i <= max; i++) {
			if (text.regionMatches(true, i, part, 0, part.length())) {
				return true;
			}
		}
		return false;
	}

	/** True for the Dwarven Mines only (not the Crystal Hollows or the Glacite Mineshafts). */
	public static boolean isDwarvenMines(String area) {
		return containsIgnoreCase(area, "dwarven mines");
	}

	/** True for the areas where gemstone blocks can be mined. */
	public static boolean isMiningArea(String area) {
		if (area == null || area.isEmpty()) {
			return false;
		}
		return containsIgnoreCase(area, "dwarven mines") || containsIgnoreCase(area, "crystal hollows")
				|| containsIgnoreCase(area, "mineshaft");
	}
}

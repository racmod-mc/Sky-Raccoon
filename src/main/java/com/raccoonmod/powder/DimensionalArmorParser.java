package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.List;
import java.util.Locale;

/**
 * Reads the Dimensional armor reforge (Titanium Tesseract reforge stone) from an armor piece.
 * The reforge puts {@code "Dimensional"} in front of the item name and adds the
 * {@code "Dimensional Bonus"} lore line. Each worn piece gives +10 Mithril Powder per Titanium
 * mined, up to 4 pieces (+40).
 */
public final class DimensionalArmorParser {
	/** Mithril Powder given per Titanium mined by each Dimensional armor piece. */
	public static final int POWDER_PER_PIECE = 10;
	/** Most armor pieces that can give the bonus (helmet, chestplate, leggings and boots). */
	public static final int MAX_PIECES = 4;

	private DimensionalArmorParser() {
	}

	/** True when the item name or lore shows the Dimensional armor reforge. */
	public static boolean isDimensional(String name, List<String> loreLines) {
		String cleanName = GemstoneAreas.stripFormatting(name == null ? "" : name).trim();
		if (cleanName.toLowerCase(Locale.ROOT).startsWith("dimensional ")) {
			return true;
		}
		if (loreLines != null) {
			for (String rawLine : loreLines) {
				String line = GemstoneAreas.stripFormatting(rawLine == null ? "" : rawLine);
				if (line.contains("Dimensional Bonus")) {
					return true;
				}
			}
		}
		return false;
	}
}

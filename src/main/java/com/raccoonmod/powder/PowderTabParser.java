package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads powder-related lines out of the SkyBlock tab list entries: the active pet widget line
 * (" [Lvl 100] Scatha", colored by rarity), the "Mining Event: 2x Powder" line and the
 * "Powder Pumpkin I" line of the active effects widget.
 */
public final class PowderTabParser {
	/** Gold color of legendary pets. */
	public static final int COLOR_LEGENDARY = 0xFFAA00;
	/** Light purple color of mythic pets. */
	public static final int COLOR_MYTHIC = 0xFF55FF;

	private static final Pattern MINING_EVENT = Pattern.compile("(?i)Mining Event:\\s*(.*)");
	private static final Pattern ACTIVE_EFFECTS = Pattern.compile("(?i)Active Effects:");
	private static final Pattern PET_LINE = Pattern.compile("^\\s*\\[Lvl ([\\d,]+)]\\s+(?:\\[\\d+\\s*\\u2726]\\s*)?(.+?)\\s*$");

	private PowderTabParser() {
	}

	/** Active pet as shown by the tab list Pet widget. */
	public record ActivePet(String petName, int level, int colorRgb) {
		/** True for a legendary pet (gold name). */
		public boolean isLegendary() {
			return this.colorRgb == COLOR_LEGENDARY;
		}

		/** True for a mythic pet (light purple name). */
		public boolean isMythic() {
			return this.colorRgb == COLOR_MYTHIC;
		}
	}

	/** Parsed pet widget line: pet name, level and where the name starts in the raw line. */
	public record PetLine(String petName, int level, int nameStartIndex) {
	}

	/** Values read from one tab list scan; {@code null} means the widget was not shown. */
	public record TabScan(Boolean doublePowder, Boolean powderPie, ActivePet pet) {
	}

	/**
	 * Reads the mining event line. Returns {@code true} when 2x Powder is running, {@code false}
	 * when another mining event (or none) is shown, and {@code null} when the widget is absent.
	 */
	public static Boolean parseMiningEvent(List<String> rawLines) {
		if (rawLines == null) {
			return null;
		}
		Boolean result = null;
		for (String raw : rawLines) {
			String line = GemstoneAreas.stripFormatting(raw == null ? "" : raw);
			Matcher matcher = MINING_EVENT.matcher(line);
			if (matcher.find()) {
				result = matcher.group(1).trim().equalsIgnoreCase("2x Powder");
			}
		}
		return result;
	}

	/**
	 * Reads the Powder Pumpkin (Powder Pie) active effect. Returns {@code null} when the active
	 * effects widget is absent, so the previous state is kept.
	 */
	public static Boolean parsePowderPie(List<String> rawLines) {
		if (rawLines == null) {
			return null;
		}
		boolean widgetShown = false;
		boolean pie = false;
		for (String raw : rawLines) {
			String line = GemstoneAreas.stripFormatting(raw == null ? "" : raw);
			if (ACTIVE_EFFECTS.matcher(line).find()) {
				widgetShown = true;
			}
			if (line.toLowerCase(java.util.Locale.ROOT).contains("powder pumpkin")) {
				pie = true;
			}
		}
		return widgetShown ? pie : null;
	}

	/**
	 * Parses a tab list pet line such as {@code " §7[Lvl 100] §6Scatha"} or
	 * {@code " [Lvl 100] Scatha"}. Returns {@code null} for other pets and other lines.
	 */
	public static PetLine parsePetLine(String rawLine) {
		if (rawLine == null) {
			return null;
		}
		String clean = GemstoneAreas.stripFormatting(rawLine);
		Matcher matcher = PET_LINE.matcher(clean);
		if (!matcher.matches()) {
			return null;
		}
		String name = matcher.group(2).trim();
		if (name.endsWith("\u2726")) {
			name = name.substring(0, name.length() - 1).trim();
		}
		String canonical;
		if (name.equalsIgnoreCase("Scatha")) {
			canonical = "Scatha";
		} else if (name.equalsIgnoreCase("Mithril Golem")) {
			canonical = "Mithril Golem";
		} else {
			return null;
		}
		int level;
		try {
			level = Integer.parseInt(matcher.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return null;
		}
		int rawNameStart = rawIndexForCleanIndex(rawLine, matcher.start(2));
		return new PetLine(canonical, level, rawNameStart);
	}

	/**
	 * Returns the color of the pet name: the nearest legacy color code ({@code "§6"}) before the
	 * name in the raw line, or {@code styleColorRgb} when the color is carried by the component
	 * style instead of a section sign code.
	 */
	public static int resolvePetColor(String rawLine, PetLine line, Integer styleColorRgb) {
		if (rawLine != null && line != null) {
			for (int i = Math.min(line.nameStartIndex() - 1, rawLine.length() - 2); i >= 0; i--) {
				if (rawLine.charAt(i) != '\u00A7') {
					continue;
				}
				Integer rgb = legacyColor(rawLine.charAt(i + 1));
				if (rgb != null) {
					return rgb;
				}
			}
		}
		return styleColorRgb != null ? styleColorRgb : 0xFFFFFF;
	}

	private static int rawIndexForCleanIndex(String raw, int cleanIndex) {
		int visible = 0;
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c == '\u00A7') {
				i++;
				continue;
			}
			if (visible == cleanIndex) {
				return i;
			}
			visible++;
		}
		return raw.length();
	}

	private static Integer legacyColor(char code) {
		return switch (Character.toLowerCase(code)) {
			case '0' -> 0x000000;
			case '1' -> 0x0000AA;
			case '2' -> 0x00AA00;
			case '3' -> 0x00AAAA;
			case '4' -> 0xAA00AA;
			case '5' -> 0xAA00AA;
			case '6' -> 0xFFAA00;
			case '7' -> 0xAAAAAA;
			case '8' -> 0x555555;
			case '9' -> 0x5555FF;
			case 'a' -> 0x55FF55;
			case 'b' -> 0x55FFFF;
			case 'c' -> 0xFF5555;
			case 'd' -> 0xFF55FF;
			case 'e' -> 0xFFFF55;
			case 'f' -> 0xFFFFFF;
			default -> null;
		};
	}
}

package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Heart of the Mountain menu (the /hotm screen, title "Heart of the Mountain"):
 * the Powder Buff perk level, the Core of the Mountain level and the current Sky Mall bonus.
 * Perk items have the perk name as display name and their level on the first lore line
 * ("Level 12/50"); locked perks end with a "Requires ..." or "Click to unlock!" line. The Sky
 * Mall item shows the current bonus after the line "Your Current Effect".
 */
public final class HotmMenuParser {
	/** Maximum Powder Buff perk level. */
	public static final int MAX_POWDER_BUFF = 50;
	/** Maximum Core of the Mountain level. */
	public static final int MAX_CORE_OF_THE_MOUNTAIN = 10;

	private static final Pattern LEVEL = Pattern.compile("(?i)Level\\s+(\\d+)");
	private static final Pattern LOCKED = Pattern.compile("(?i)Requires.*|.*Mountain!|Click to unlock!");

	private HotmMenuParser() {
	}

	/** One item of the opened HOTM menu. */
	public record Item(String name, List<String> lore) {
	}

	/** Values read from the menu; {@code null} means the item was not found. */
	public record Scan(Integer powderBuffLevel, Integer coreOfMountainLevel, Boolean skyMall) {
	}

	/** Reads the Powder Buff level, Core of the Mountain level and Sky Mall bonus of the menu. */
	public static Scan parse(List<Item> items) {
		Integer powderBuff = null;
		Integer coreOfMountain = null;
		Boolean skyMall = null;
		if (items == null) {
			return new Scan(null, null, null);
		}
		for (Item item : items) {
			if (item == null) {
				continue;
			}
			String name = GemstoneAreas.stripFormatting(item.name() == null ? "" : item.name()).trim();
			if (name.equalsIgnoreCase("Powder Buff")) {
				powderBuff = parsePerkLevel(cleanLore(item.lore()), MAX_POWDER_BUFF, false);
			} else if (name.equalsIgnoreCase("Core of the Mountain")) {
				coreOfMountain = parsePerkLevel(cleanLore(item.lore()), MAX_CORE_OF_THE_MOUNTAIN, true);
			} else if (name.equalsIgnoreCase("Sky Mall")) {
				skyMall = parseSkyMall(cleanLore(item.lore()));
			}
		}
		return new Scan(powderBuff, coreOfMountain, skyMall);
	}

	private static List<String> cleanLore(List<String> lore) {
		if (lore == null) {
			return List.of();
		}
		return lore.stream()
				.map(line -> GemstoneAreas.stripFormatting(line == null ? "" : line).trim())
				.filter(line -> !line.isEmpty())
				.toList();
	}

	private static Integer parsePerkLevel(List<String> lore, int maxLevel, boolean core) {
		if (lore.isEmpty()) {
			return null;
		}
		if (!core && LOCKED.matcher(lore.get(lore.size() - 1)).matches()) {
			return 0;
		}
		for (String line : lore) {
			Matcher matcher = LEVEL.matcher(line);
			if (matcher.find()) {
				try {
					int level = Integer.parseInt(matcher.group(1));
					return Math.max(0, Math.min(maxLevel, level));
				} catch (NumberFormatException e) {
					return null;
				}
			}
		}
		return null;
	}

	private static Boolean parseSkyMall(List<String> lore) {
		int index = -1;
		for (int i = 0; i < lore.size(); i++) {
			if (lore.get(i).contains("Your Current Effect")) {
				index = i;
				break;
			}
		}
		if (index < 0) {
			// Locked or not shown: no Sky Mall bonus active.
			return Boolean.FALSE;
		}
		StringBuilder effect = new StringBuilder();
		for (int i = index + 1; i < lore.size(); i++) {
			String line = lore.get(i);
			if (line.isEmpty()) {
				break;
			}
			if (effect.length() > 0) {
				effect.append(' ');
			}
			effect.append(line);
		}
		return effect.toString().toLowerCase(Locale.ROOT).contains("more powder while mining");
	}
}

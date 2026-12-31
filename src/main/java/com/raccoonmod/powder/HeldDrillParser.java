package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Mithril Powder bonuses of the held item from its name and lore. The drill lore
 * states {@code "Grants +40% Mithril Powder."} and names the installed upgrade module
 * ({@code "Spicy Goblin Omelette"} or {@code "Blue Cheese Goblin Omelette"}).
 */
public final class HeldDrillParser {
	/** Bonus Mithril Powder of the Spicy Goblin Omelette drill part. */
	public static final int SPICY_OMELETTE_PERCENT = 20;
	/** Powder Buff bonus given by the Blue Cheese Goblin Omelette drill part (+1 level). */
	public static final int BLUE_CHEESE_BUFF_PERCENT = 1;
	/** Bonus of the Mithril Drill SX-R226 loot table fallback (the lore line is preferred). */
	public static final int DRILL_R226_PERCENT = 20;
	/** Bonus of the Mithril Drill SX-R326 loot table fallback (the lore line is preferred). */
	public static final int DRILL_R326_PERCENT = 40;
	/** Gemstone Powder bonus of each gemstone drill (name fallback, the lore line is preferred). */
	public static final int RUBY_DRILL_TX15_PERCENT = 5;
	public static final int GEMSTONE_DRILL_LT522_PERCENT = 10;
	public static final int TOPAZ_DRILL_KGR12_PERCENT = 15;
	public static final int JASPER_DRILL_X_PERCENT = 20;

	private static final Pattern LORE_POWDER = Pattern.compile("(?i)Grants\\s+\\+\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*Mithril Powder");
	private static final Pattern LORE_GEMSTONE_POWDER = Pattern.compile("(?i)Grants\\s+\\+\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*Gemstone Powder");
	private static final Pattern LORE_ALL_SOURCES = Pattern.compile("(?i)Earn\\s+\\+\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*Powder\\s+from all sources");

	private HeldDrillParser() {
	}

	/** Returns the Mithril Powder bonuses of the item with this name and lore lines. */
	public static HeldDrill parse(String name, List<String> loreLines) {
		String cleanName = GemstoneAreas.stripFormatting(name == null ? "" : name);
		int drillPercent = 0;
		boolean spicy = false;
		boolean blueCheese = false;

		if (loreLines != null) {
			for (String rawLine : loreLines) {
				String line = GemstoneAreas.stripFormatting(rawLine == null ? "" : rawLine);
				if (drillPercent == 0) {
					Matcher matcher = LORE_POWDER.matcher(line);
					if (matcher.find()) {
						try {
							drillPercent = (int) Math.round(Double.parseDouble(matcher.group(1)));
						} catch (NumberFormatException e) {
							drillPercent = 0;
						}
					}
				}
				String lower = line.toLowerCase(Locale.ROOT);
				if (lower.contains("spicy goblin omelette")) {
					spicy = true;
				} else if (lower.contains("blue cheese goblin omelette")) {
					blueCheese = true;
				}
			}
		}
		if (drillPercent == 0) {
			String lowerName = cleanName.toLowerCase(Locale.ROOT);
			if (lowerName.contains("mithril drill sx-r326")) {
				drillPercent = DRILL_R326_PERCENT;
			} else if (lowerName.contains("mithril drill sx-r226")) {
				drillPercent = DRILL_R226_PERCENT;
			}
		}
		if (drillPercent == 0 && !spicy && !blueCheese) {
			return HeldDrill.NONE;
		}
		return new HeldDrill(drillPercent, spicy, blueCheese);
	}

	/** Returns the Gemstone Powder bonuses of the item with this name and lore lines. */
	public static HeldGemstoneDrill parseGemstone(String name, List<String> loreLines) {
		String cleanName = GemstoneAreas.stripFormatting(name == null ? "" : name);
		int drillPercent = 0;
		int omelettePercent = 0;
		boolean blueCheese = false;

		if (loreLines != null) {
			for (String rawLine : loreLines) {
				String line = GemstoneAreas.stripFormatting(rawLine == null ? "" : rawLine);
				if (drillPercent == 0) {
					drillPercent = parsePercent(LORE_GEMSTONE_POWDER, line);
				}
				int allSources = parsePercent(LORE_ALL_SOURCES, line);
				if (allSources > omelettePercent) {
					omelettePercent = allSources;
				}
				String lower = line.toLowerCase(Locale.ROOT);
				if (lower.contains("spicy goblin omelette")) {
					omelettePercent = Math.max(omelettePercent, SPICY_OMELETTE_PERCENT);
				} else if (lower.contains("blue cheese goblin omelette")) {
					blueCheese = true;
				}
			}
		}
		if (drillPercent == 0) {
			String lowerName = cleanName.toLowerCase(Locale.ROOT);
			if (lowerName.contains("jasper drill x")) {
				drillPercent = JASPER_DRILL_X_PERCENT;
			} else if (lowerName.contains("topaz drill kgr-12")) {
				drillPercent = TOPAZ_DRILL_KGR12_PERCENT;
			} else if (lowerName.contains("gemstone drill lt-522")) {
				drillPercent = GEMSTONE_DRILL_LT522_PERCENT;
			} else if (lowerName.contains("ruby drill tx-15")) {
				drillPercent = RUBY_DRILL_TX15_PERCENT;
			}
		}
		if (drillPercent == 0 && omelettePercent == 0 && !blueCheese) {
			return HeldGemstoneDrill.NONE;
		}
		return new HeldGemstoneDrill(drillPercent, omelettePercent, blueCheese);
	}

	private static int parsePercent(Pattern pattern, String line) {
		Matcher matcher = pattern.matcher(line);
		if (!matcher.find()) {
			return 0;
		}
		try {
			return (int) Math.round(Double.parseDouble(matcher.group(1)));
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}

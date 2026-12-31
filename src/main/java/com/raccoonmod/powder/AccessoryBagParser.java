package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the highest Powder accessory present in the opened Accessory Bag: Powder of One
 * (Mithril +2.5%), of the Few (+5%), of the Many (+7.5%) or of the People (+10% Mithril and
 * Gemstone). The Accessory Bag also shows missing accessories as gray dye placeholders with
 * the accessory name; the caller must skip gray dye stacks before calling this parser.
 */
public final class AccessoryBagParser {
	private static final Pattern POWDER_ACCESSORY = Pattern.compile("(?i)^Powder of (?:the )?(One|Few|Many|People)$");

	private AccessoryBagParser() {
	}

	/** Powder accessory bonuses in percent for Mithril Powder and for Gemstone Powder. */
	public record Scan(float mithrilPercent, float gemstonePercent) {
	}

	/** Returns the highest Powder accessory bonus found in the given item names. */
	public static Scan parse(List<String> itemNames) {
		int best = 0;
		if (itemNames != null) {
			for (String rawName : itemNames) {
				String name = GemstoneAreas.stripFormatting(rawName == null ? "" : rawName).trim();
				Matcher matcher = POWDER_ACCESSORY.matcher(name);
				if (!matcher.matches()) {
					continue;
				}
				int tier = switch (matcher.group(1).toLowerCase(Locale.ROOT)) {
					case "one" -> 1;
					case "few" -> 2;
					case "many" -> 3;
					case "people" -> 4;
					default -> 0;
				};
				best = Math.max(best, tier);
			}
		}
		return switch (best) {
			case 4 -> new Scan(10.0F, 10.0F);
			case 3 -> new Scan(7.5F, 7.5F);
			case 2 -> new Scan(5.0F, 5.0F);
			case 1 -> new Scan(2.5F, 0.0F);
			default -> new Scan(0.0F, 0.0F);
		};
	}
}

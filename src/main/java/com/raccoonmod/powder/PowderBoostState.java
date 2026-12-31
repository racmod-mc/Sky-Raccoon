package com.raccoonmod.powder;

/**
 * Powder bonuses the client detects by itself (no player input): Heart of the Mountain Powder
 * Buff and Core of the Mountain (read in the HOTM menu), the powder accessory (read in the
 * Accessory Bag), the active Scatha or Mithril Golem pet (read in the tab list), Powder Pie and
 * Sky Mall (tab list, chat, HOTM menu) and the 2x Powder event (tab list, chat). The held drill
 * and its Goblin Omelette are tracked separately by {@link HeldDrill}/{@link HeldGemstoneDrill}.
 */
public record PowderBoostState(
		int powderBuffLevel,
		int coreOfMountainLevel,
		boolean skyMall,
		boolean doublePowder,
		boolean powderPie,
		float mithrilAccessoryPercent,
		float gemstoneAccessoryPercent,
		float mithrilGolemPercent,
		float scathaPercent
) {
	public static final PowderBoostState EMPTY = new PowderBoostState(0, 0, false, false, false, 0.0F, 0.0F, 0.0F, 0.0F);

	/** True when Core of the Mountain is at least level 4 (+1 Mithril Powder per Mithril block). */
	public boolean coreOfTheMountain4() {
		return this.coreOfMountainLevel >= 4;
	}

	/** Short one-line summary of the detected boosts, for the config screen. */
	public String summary() {
		StringBuilder text = new StringBuilder();
		append(text, "Powder Buff " + this.powderBuffLevel + "%");
		if (this.coreOfMountainLevel > 0) {
			append(text, "Core " + this.coreOfMountainLevel);
		}
		if (this.mithrilAccessoryPercent > 0.0F) {
			append(text, "Mithril accessory +" + formatPercent(this.mithrilAccessoryPercent) + "%");
		}
		if (this.gemstoneAccessoryPercent > 0.0F) {
			append(text, "Gemstone accessory +" + formatPercent(this.gemstoneAccessoryPercent) + "%");
		}
		if (this.mithrilGolemPercent > 0.0F) {
			append(text, "Mithril Golem +" + formatPercent(this.mithrilGolemPercent) + "%");
		}
		if (this.scathaPercent > 0.0F) {
			append(text, "Scatha +" + formatPercent(this.scathaPercent) + "%");
		}
		if (this.powderPie) {
			append(text, "Powder Pie +15%");
		}
		if (this.skyMall) {
			append(text, "Sky Mall +15%");
		}
		if (this.doublePowder) {
			append(text, "2x Powder");
		}
		return text.length() == 0 ? "none" : text.toString();
	}

	private static void append(StringBuilder text, String part) {
		if (text.length() > 0) {
			text.append(", ");
		}
		text.append(part);
	}

	private static String formatPercent(float value) {
		if (Math.abs(value - Math.round(value)) < 0.0001F) {
			return Integer.toString(Math.round(value));
		}
		return Float.toString(Math.round(value * 100.0F) / 100.0F);
	}
}

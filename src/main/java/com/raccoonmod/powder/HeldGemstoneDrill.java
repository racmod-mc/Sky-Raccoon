package com.raccoonmod.powder;

/**
 * Gemstone Powder bonuses of the gemstone drill the player is holding: the drill itself (Ruby
 * Drill TX-15 +5%, Gemstone Drill LT-522 +10%, Topaz Drill KGR-12 +15%, Jasper Drill X +20%) and
 * its Goblin Omelette upgrade module (+20% for Spicy, +1% Powder Buff for Blue Cheese).
 */
public record HeldGemstoneDrill(int drillPercent, int omelettePercent, boolean blueCheeseOmelette) {
	public static final HeldGemstoneDrill NONE = new HeldGemstoneDrill(0, 0, false);

	/** True when the held item is a gemstone drill. */
	public boolean isGemstoneDrill() {
		return this.drillPercent > 0;
	}

	/** Total Gemstone Powder bonus of the held drill while held, in percent. */
	public int totalPercent() {
		return this.drillPercent + this.omelettePercent;
	}

	/** Short summary for the config screen, for example {@code "Gemstone Drill (+20%)"}. */
	public String summary() {
		if (!this.isGemstoneDrill() && this.omelettePercent <= 0 && !this.blueCheeseOmelette) {
			return "none";
		}
		StringBuilder text = new StringBuilder();
		if (this.isGemstoneDrill()) {
			text.append("Gemstone Drill (+").append(this.drillPercent).append("%)");
		}
		if (this.omelettePercent > 0) {
			if (text.length() > 0) {
				text.append(" + ");
			}
			text.append("Spicy Omelette (+").append(this.omelettePercent).append("%)");
		}
		if (this.blueCheeseOmelette) {
			if (text.length() > 0) {
				text.append(" + ");
			}
			text.append("Blue Cheese Omelette (+")
					.append(HeldDrillParser.BLUE_CHEESE_BUFF_PERCENT)
					.append("% Powder Buff)");
		}
		return text.toString();
	}
}

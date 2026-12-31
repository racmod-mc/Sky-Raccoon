package com.raccoonmod.powder;

/**
 * Mithril Powder bonuses of the drill the player is holding: the drill itself (Mithril Drill
 * SX-R226 +20%, SX-R326 +40%) and its Goblin Omelette upgrade module (+20% for Spicy, +1% Powder
 * Buff for Blue Cheese).
 */
public record HeldDrill(int drillPercent, boolean spicyOmelette, boolean blueCheeseOmelette) {
	public static final HeldDrill NONE = new HeldDrill(0, false, false);

	/** True when the held item is a Mithril Drill. */
	public boolean isMithrilDrill() {
		return this.drillPercent > 0;
	}

	/** Total Mithril Powder bonus of the held drill while held, in percent. */
	public int totalPercent() {
		return this.drillPercent + (this.spicyOmelette ? HeldDrillParser.SPICY_OMELETTE_PERCENT : 0);
	}

	/** Short summary for the config screen, for example {@code "Mithril Drill SX-R326 (+60%)"}. */
	public String summary() {
		if (!this.isMithrilDrill() && !this.spicyOmelette && !this.blueCheeseOmelette) {
			return "none";
		}
		StringBuilder text = new StringBuilder();
		if (this.isMithrilDrill()) {
			text.append("Mithril Drill (+").append(this.drillPercent).append("%)");
		}
		if (this.spicyOmelette) {
			if (text.length() > 0) {
				text.append(" + ");
			}
			text.append("Spicy Omelette (+").append(HeldDrillParser.SPICY_OMELETTE_PERCENT).append("%)");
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

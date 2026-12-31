package com.raccoonmod.powder;

/**
 * Bonuses that apply to Gemstone Powder gained from Crystal Hollows treasure chests. Per the wiki
 * Powder Sources table, only the Powder accessory, the held gemstone drill (and its Goblin
 * Omelette), Powder Buff, the legendary Scatha Pet, the 2x Powder event and the held Blue Cheese
 * Goblin Omelette (through Powder Buff) apply to treasure chests. All percentage bonuses are
 * additive, except the 2x Powder event which doubles the result.
 */
public record GemstonePowderBoosts(
		double powderBuffPercent,
		double accessoryPercent,
		int drillPercent,
		int omelettePercent,
		boolean blueCheeseOmelette,
		double scathaPercent,
		boolean doublePowder
) {
	/** Sum of every additive percentage bonus, including the held drill and its omelette. */
	public double totalPercent() {
		double total = Math.max(0.0, this.powderBuffPercent);
		if (this.blueCheeseOmelette && this.powderBuffPercent > 0.0) {
			total += HeldDrillParser.BLUE_CHEESE_BUFF_PERCENT;
		}
		total += Math.max(0.0, this.accessoryPercent);
		total += Math.max(0, this.drillPercent);
		total += Math.max(0, this.omelettePercent);
		total += Math.max(0.0, this.scathaPercent);
		return total;
	}
}

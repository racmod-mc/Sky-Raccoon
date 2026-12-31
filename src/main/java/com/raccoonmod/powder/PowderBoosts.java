package com.raccoonmod.powder;

/**
 * All Mithril Powder bonuses that apply to a mined Mithril block. Every bonus is additive,
 * except the 2x Powder event which doubles the final amount. The bonuses the client can read
 * itself (held Mithril Drill and its Goblin Omelette) come from {@link HeldDrill}; the others
 * come from the player's configuration.
 */
public record PowderBoosts(
		boolean coreOfTheMountain4,
		double powderBuffPercent,
		double accessoryPercent,
		int drillPercent,
		boolean spicyOmelette,
		boolean blueCheeseOmelette,
		boolean powderPie,
		boolean skyMall,
		double stellarPercent,
		boolean royal,
		double atomizedPercent,
		boolean mist,
		double powderHoarderPercent,
		boolean doublePowder,
		boolean fallenStar
) {
	/** Flat Mithril Powder added per block by Core of the Mountain IV. */
	public static final int CORE_OF_THE_MOUNTAIN_FLAT = 1;
	/** Flat Mithril Powder added per block while mining near a Fallen Star. */
	public static final int FALLEN_STAR_FLAT = 2;
	/** Bonus of the Powder Pie consumable. */
	public static final double POWDER_PIE_PERCENT = 15.0;
	/** Bonus of the Sky Mall Heart of the Mountain perk while its Powder buff is active. */
	public static final double SKY_MALL_PERCENT = 15.0;
	/** Bonus of the Royal equipment reforge during Mining Events. */
	public static final double ROYAL_PERCENT = 15.0;
	/** Bonus while Mist weather is active. */
	public static final double MIST_PERCENT = 10.0;

	/** Sum of every additive percentage bonus, including the held drill and its omelette. */
	public double totalPercent() {
		double total = Math.max(0.0, this.powderBuffPercent);
		if (this.blueCheeseOmelette && this.powderBuffPercent > 0.0) {
			total += HeldDrillParser.BLUE_CHEESE_BUFF_PERCENT;
		}
		total += Math.max(0.0, this.accessoryPercent);
		total += Math.max(0, this.drillPercent);
		if (this.spicyOmelette) {
			total += HeldDrillParser.SPICY_OMELETTE_PERCENT;
		}
		total += Math.max(0.0, this.stellarPercent);
		total += Math.max(0.0, this.atomizedPercent);
		total += Math.max(0.0, this.powderHoarderPercent);
		if (this.powderPie) {
			total += POWDER_PIE_PERCENT;
		}
		if (this.skyMall) {
			total += SKY_MALL_PERCENT;
		}
		if (this.royal) {
			total += ROYAL_PERCENT;
		}
		if (this.mist) {
			total += MIST_PERCENT;
		}
		return total;
	}

	/**
	 * Additive percentage bonus that applies to the Dimensional armor reforge bonus (+10 Mithril
	 * Powder per Titanium and piece), per the Mithril Powder wiki table: Powder Buff, held drill
	 * bonus, Powder accessory and Powder Pie. Flat bonuses and the other bonuses (Spicy Omelette,
	 * Sky Mall, Stellar, Royal, Atomized Mithril, Mist, Powder Hoarder, Mithril Golem, Fallen Star)
	 * do not apply to it.
	 */
	public double dimensionalPercent() {
		double total = Math.max(0.0, this.powderBuffPercent);
		if (this.blueCheeseOmelette && this.powderBuffPercent > 0.0) {
			total += HeldDrillParser.BLUE_CHEESE_BUFF_PERCENT;
		}
		total += Math.max(0.0, this.accessoryPercent);
		total += Math.max(0, this.drillPercent);
		if (this.powderPie) {
			total += POWDER_PIE_PERCENT;
		}
		return total;
	}

	/** Flat powder added to a block before the percentage bonus. */
	public double flatBonus(int basePowder) {
		double flat = basePowder;
		if (this.coreOfTheMountain4) {
			flat += CORE_OF_THE_MOUNTAIN_FLAT;
		}
		if (this.fallenStar) {
			flat += FALLEN_STAR_FLAT;
		}
		return flat;
	}
}

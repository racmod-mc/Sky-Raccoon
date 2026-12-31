package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.Locale;

/**
 * Collects the Powder bonuses detected automatically from the game: chat messages (2x Powder
 * event, Sky Mall daily bonus), tab list (active pet, mining event, active effects), HOTM menu
 * (Powder Buff, Core of the Mountain, Sky Mall) and Accessory Bag (Powder accessory). Produces
 * an immutable {@link PowderBoostState} snapshot for the splashes and the config screen.
 */
public final class PowderBoostTracker {
	/** Percentage of Mithril Powder or Gemstone Powder given per level by a legendary pet. */
	public static final float PET_PERCENT_PER_LEVEL = 0.2F;
	/** Highest pet bonus applied (level 100). */
	public static final float MAX_PET_PERCENT = 20.0F;

	private int powderBuffLevel;
	private int coreOfMountainLevel;
	private boolean skyMall;
	private boolean doublePowder;
	private boolean powderPie;
	private float mithrilAccessoryPercent;
	private float gemstoneAccessoryPercent;
	private float mithrilGolemPercent;
	private float scathaPercent;

	/** Feeds a game chat message (2x Powder start/end, Sky Mall daily buff). */
	public void onChatMessage(String message) {
		String clean = GemstoneAreas.stripFormatting(message == null ? "" : message).trim();
		if (clean.isEmpty()) {
			return;
		}
		String upper = clean.toUpperCase(Locale.ROOT);
		if (upper.contains("2X POWDER STARTED!")) {
			this.doublePowder = true;
			return;
		}
		if (upper.contains("2X POWDER ENDED!")) {
			this.doublePowder = false;
			return;
		}
		String effect = null;
		if (clean.startsWith("New buff: ")) {
			effect = clean.substring("New buff: ".length()).trim();
		} else if (clean.startsWith("\u25A0 ")) {
			effect = clean.substring(2).trim();
		}
		if (effect == null) {
			return;
		}
		String lower = effect.toLowerCase(Locale.ROOT);
		if (lower.contains("more powder while mining")) {
			this.skyMall = true;
		} else if ((lower.startsWith("gain +100") && lower.contains("mining speed"))
				|| (lower.startsWith("gain +50") && lower.contains("mining fortune"))
				|| (lower.startsWith("-20%") && lower.contains("pickaxe ability cooldown"))
				|| lower.contains("chance to find golden and")
				|| lower.contains("titanium drops")) {
			this.skyMall = false;
		}
	}

	/** Applies the values read from an opened Heart of the Mountain menu. */
	public void onHotmScan(HotmMenuParser.Scan scan) {
		if (scan == null) {
			return;
		}
		if (scan.powderBuffLevel() != null) {
			this.powderBuffLevel = Math.max(0, Math.min(HotmMenuParser.MAX_POWDER_BUFF, scan.powderBuffLevel()));
		}
		if (scan.coreOfMountainLevel() != null) {
			this.coreOfMountainLevel = Math.max(0,
					Math.min(HotmMenuParser.MAX_CORE_OF_THE_MOUNTAIN, scan.coreOfMountainLevel()));
		}
		if (scan.skyMall() != null) {
			this.skyMall = scan.skyMall();
		}
	}

	/** Applies the Powder accessory read from an opened Accessory Bag. */
	public void onAccessoryBagScan(AccessoryBagParser.Scan scan) {
		if (scan == null) {
			return;
		}
		this.mithrilAccessoryPercent = Math.max(0.0F, scan.mithrilPercent());
		this.gemstoneAccessoryPercent = Math.max(0.0F, scan.gemstonePercent());
	}

	/** Applies one tab list scan (mining event, active effects, active pet). */
	public void onTabScan(PowderTabParser.TabScan scan) {
		if (scan == null) {
			return;
		}
		if (scan.doublePowder() != null) {
			this.doublePowder = scan.doublePowder();
		}
		if (scan.powderPie() != null) {
			this.powderPie = scan.powderPie();
		}
		applyPet(scan.pet());
	}

	private void applyPet(PowderTabParser.ActivePet pet) {
		this.mithrilGolemPercent = 0.0F;
		this.scathaPercent = 0.0F;
		if (pet == null) {
			return;
		}
		float bonus = Math.min(MAX_PET_PERCENT, Math.max(0, pet.level()) * PET_PERCENT_PER_LEVEL);
		if (pet.petName().equals("Scatha") && pet.isLegendary()) {
			this.scathaPercent = bonus;
		} else if (pet.petName().equals("Mithril Golem") && (pet.isLegendary() || pet.isMythic())) {
			this.mithrilGolemPercent = bonus;
		}
	}

	/** Forgets every detected bonus (called when the player leaves the world). */
	public void reset() {
		this.powderBuffLevel = 0;
		this.coreOfMountainLevel = 0;
		this.skyMall = false;
		this.doublePowder = false;
		this.powderPie = false;
		this.mithrilAccessoryPercent = 0.0F;
		this.gemstoneAccessoryPercent = 0.0F;
		this.mithrilGolemPercent = 0.0F;
		this.scathaPercent = 0.0F;
	}

	/** Current bonuses as an immutable snapshot. */
	public PowderBoostState snapshot() {
		return new PowderBoostState(this.powderBuffLevel, this.coreOfMountainLevel, this.skyMall, this.doublePowder,
				this.powderPie, this.mithrilAccessoryPercent, this.gemstoneAccessoryPercent, this.mithrilGolemPercent,
				this.scathaPercent);
	}
}

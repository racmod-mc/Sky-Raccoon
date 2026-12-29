package com.raccoonmod.drop;

/**
 * One detected rare drop, ready to be played by the HUD animation.
 *
 * @param itemName cleaned item name ("Overflux Capacitor", "Enchanted Pumpkin"...)
 * @param tier     rarity tier of the drop message
 * @param count    stack size for multi-item drops (Crop Fever, "5x ..."), always at least 1
 * @param source   which chat format produced this event
 * @param rawLine  the original plain chat line (kept for debugging/logging)
 */
public record DropEvent(String itemName, DropTier tier, int count, Source source, String rawLine) {
	public enum Source {
		/** A "... DROP! &lt;item&gt; (+X Magic Find)" line. */
		DROP,
		/** Crop Fever's "... DROP! You dropped 12x Enchanted Pumpkin!". */
		CROP_FEVER,
		/** A "WOW! &lt;player&gt; found a ... Dye!" broadcast naming the local player. */
		DYE,
		/** A drop created by the GUI's Test Animation button. */
		MANUAL
	}

	public DropEvent {
		if (itemName == null || itemName.isBlank()) {
			throw new IllegalArgumentException("itemName must not be blank");
		}
		if (tier == null) {
			throw new IllegalArgumentException("tier must not be null");
		}
		if (source == null) {
			source = Source.DROP;
		}
		if (count < 1) {
			count = 1;
		}
		if (rawLine == null) {
			rawLine = "";
		}
	}

	/** A single manual drop (used by the test command and /give style feedback). */
	public DropEvent(String itemName, DropTier tier) {
		this(itemName, tier, 1, Source.MANUAL, "");
	}

	/** Name shown under the banner: "Overflux Capacitor" or "12x Enchanted Pumpkin". */
	public String displayName() {
		return this.count > 1 ? this.count + "x " + this.itemName : this.itemName;
	}
}

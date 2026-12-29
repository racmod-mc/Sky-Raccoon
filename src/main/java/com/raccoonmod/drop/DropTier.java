package com.raccoonmod.drop;

import java.util.List;
import java.util.Locale;

/**
 * The rarity tiers of Hypixel SkyBlock drop messages, from the most common to the rarest.
 *
 * <p>Pure data (no Minecraft classes) so it can be unit tested and shared with the config.</p>
 */
public enum DropTier {
	RARE("RARE DROP!", "Rare", 10, 0xFFAA00, 0xFFE08A, 4.6F, 1.00F),
	PET("PET DROP!", "Pet", 15, 0x55FF55, 0xB6FFB0, 4.8F, 1.15F),
	VERY_RARE("VERY RARE DROP!", "Very Rare", 20, 0x5555FF, 0xA9B6FF, 5.0F, 1.35F),
	LEGENDARY("LEGENDARY DROP!", "Legendary", 25, 0xFFB21A, 0xFFE6A3, 5.05F, 1.45F),
	CRAZY_RARE("CRAZY RARE DROP!", "Crazy Rare", 30, 0xFF55FF, 0xFFB8FF, 5.2F, 1.70F),
	INSANE("INSANE DROP!", "Insane", 40, 0xFF3B5C, 0xFFA3B1, 5.6F, 2.00F),
	RNGESUS("PRAY TO RNGESUS DROP!", "RNGesus", 45, 0xAA00AA, 0xEE8CFF, 6.0F, 2.30F),
	DYE("WOW! DYE!", "Dye", 60, 0xFF5FD0, 0x66E5FF, 6.2F, 2.50F);

	/** Tiers of item drops; pets and dyes have their own include toggles in the config. */
	private static final List<DropTier> ITEM_TIERS = List.of(RARE, VERY_RARE, LEGENDARY, CRAZY_RARE, INSANE, RNGESUS);

	private final String label;
	private final String displayName;
	private final int order;
	private final int primaryColor;
	private final int accentColor;
	private final float durationSeconds;
	private final float intensity;

	DropTier(String label, String displayName, int order, int primaryColor, int accentColor, float durationSeconds, float intensity) {
		this.label = label;
		this.displayName = displayName;
		this.order = order;
		this.primaryColor = primaryColor;
		this.accentColor = accentColor;
		this.durationSeconds = durationSeconds;
		this.intensity = intensity;
	}

	/** The words shown on the animation banner ("RARE DROP!", "PRAY TO RNGESUS DROP!"...). */
	public String label() {
		return this.label;
	}

	/** Short human-readable name for commands and feedback ("Rare", "Crazy Rare"...). */
	public String displayName() {
		return this.displayName;
	}

	/** Rarity rank used by the {@code minimumRarity} filter. */
	public int order() {
		return this.order;
	}

	/** Main RGB colour of the tier (rays, glow, plate). */
	public int primaryColor() {
		return this.primaryColor;
	}

	/** Lighter RGB colour used for text and sparkles. */
	public int accentColor() {
		return this.accentColor;
	}

	/** Total length of the animation in seconds (rummage + reveal + hold + exit). */
	public float durationSeconds() {
		return this.durationSeconds;
	}

	/** How loud the show is: 1.0 for a plain RARE DROP, up to 2.5 for a DYE. Drives confetti, sparkles and fanfare. */
	public float intensity() {
		return this.intensity;
	}

	public boolean atLeast(DropTier other) {
		return other == null || this.order >= other.order;
	}

	/** The item rarity tiers selectable in the config GUI (Rare up to RNGesus, no Pet or Dye). */
	public static List<DropTier> itemTiers() {
		return ITEM_TIERS;
	}

	/**
	 * Resolves a tier from a prefix ("RARE", "VERY RARE", "PRAY TO RNGESUS", "RARE CROP"...).
	 * "RARE CROP" (Overbloom) is shown as a regular RARE tier.
	 */
	public static DropTier fromPrefix(String prefix) {
		if (prefix == null) {
			return null;
		}
		return switch (prefix.trim().toUpperCase(Locale.ROOT)) {
			case "RARE", "RARE CROP" -> RARE;
			case "PET" -> PET;
			case "VERY RARE" -> VERY_RARE;
			case "LEGENDARY" -> LEGENDARY;
			case "CRAZY RARE" -> CRAZY_RARE;
			case "INSANE" -> INSANE;
			case "PRAY TO RNGESUS" -> RNGESUS;
			default -> null;
		};
	}

	/** Resolves a tier from a user typed id: "rare", "very_rare", "very-rare", "veryrare"... */
	public static DropTier byId(String id) {
		if (id == null) {
			return null;
		}
		String normalized = id.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
		for (DropTier tier : values()) {
			if (tier.name().equals(normalized) || tier.name().replace("_", "").equals(normalized.replace("_", ""))) {
				return tier;
			}
		}
		return null;
	}
}

package com.raccoonmod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The JSON configuration of Sky Raccoon ({@code config/raccoonmod.json}).
 *
 * <p>Pure data + Gson, no Minecraft classes, so loading, saving and filtering can be unit tested.</p>
 */
public final class RaccoonConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** Default value filter threshold: drops must be worth strictly more than 5 million coins. */
	public static final long DEFAULT_MINIMUM_VALUE = 5_000_000L;

	/** Master switch. When false nothing is triggered, but the GUI's Test Animation button still works. */
	public boolean enabled = true;

	/**
	 * Legacy rarity threshold, kept for old config files. When {@link #itemRarities} is absent it
	 * is converted to every item tier at or above this one.
	 */
	public DropTier minimumRarity = DropTier.RARE;

	/**
	 * Item rarity tiers that trigger the animation. {@code null} means "not set yet": it is then
	 * derived from {@link #minimumRarity}. Pet and Dye are never stored here, they follow
	 * {@link #includePets} and {@link #includeDyes}.
	 */
	public Set<DropTier> itemRarities;

	/** Play the animation for "PET DROP! ..." messages. */
	public boolean includePets = true;

	/** Play the animation for "WOW! &lt;player&gt; found a ... Dye!" messages that name the local player. */
	public boolean includeDyes = true;

	/** Play the animation for Crop Fever's "You dropped 12x ..." messages. */
	public boolean includeCrops = true;

	/** Sound volume of the animation cues, 0.0 (mute) to 1.0. */
	public float volume = 0.8F;

	/**
	 * Only trigger the animation for drops worth strictly more than {@link #minimumValue} coins.
	 * The value is the Bazaar sell offer when the item is on the Bazaar, else the Auction House
	 * lowest bin, else the NPC sell price; items with no known price are ignored while enabled.
	 */
	public boolean filterByValue = true;

	/** Exclusive minimum coin value applied when {@link #filterByValue} is enabled. */
	public long minimumValue = DEFAULT_MINIMUM_VALUE;

	/** Default sound played for a SkyBlock level up. */
	public static final String DEFAULT_LEVEL_UP_SOUND = "minecraft:entity.player.levelup";

	/** Show the SkyBlock level up animation when a level is gained. */
	public boolean levelUpAnimation = true;

	/** Sound id (for example {@code minecraft:entity.player.levelup}) played on level up. */
	public String levelUpSound = DEFAULT_LEVEL_UP_SOUND;

	/** Sound volume of the Level Up sound, 0.0 (mute) to 1.0. */
	public float levelUpVolume = 1.0F;

	/** Smallest allowed Gemstone Combo HUD size. */
	public static final float MIN_GEMSTONE_HUD_SCALE = 0.5F;
	/** Largest allowed Gemstone Combo HUD size. */
	public static final float MAX_GEMSTONE_HUD_SCALE = 2.5F;

	/** Count gemstone blocks broken in Dwarven Mines, Crystal Hollows and Mineshafts in a combo. */
	public boolean gemstoneCombo = true;

	/** Show the Pristine splash text (Good! ... Perfect!) based on the Flawed Gemstones dropped. */
	public boolean gemstoneSplash = true;

	/** Center X of the Gemstone Combo HUD as a fraction of the screen width (0.0 to 1.0). */
	public float gemstoneComboHudX = 0.5F;

	/** Center Y of the Gemstone Combo HUD as a fraction of the screen height (0.0 to 1.0). */
	public float gemstoneComboHudY = 0.30F;

	/** Size multiplier of the Gemstone Combo HUD, from {@link #MIN_GEMSTONE_HUD_SCALE} to {@link #MAX_GEMSTONE_HUD_SCALE}. */
	public float gemstoneComboHudScale = 1.0F;

	/** RGB colour (no alpha) of the Gemstone Combo HUD. */
	public int gemstoneComboHudColor = 0x55FFFF;

	/** Opacity of the Gemstone Combo HUD, 0.0 (invisible) to 1.0 (opaque). */
	public float gemstoneComboHudOpacity = 1.0F;

	/** When true the Gemstone Combo HUD cycles through a rainbow instead of using {@link #gemstoneComboHudColor}. */
	public boolean gemstoneComboHudChroma = false;

	/** Hide the white, yellow and orange dust around a full Armor of Divan with Divan's Powder Coating. */
	public boolean hideDivanCoatingParticles = false;

	/** Show the Mithril Powder splash text on each mined Mithril block (including Mining Spread blocks). */
	public boolean powderMiningSplash = true;

	/** Show the Gemstone Powder splash when a Crystal Hollows treasure chest gives Gemstone Powder. */
	public boolean gemstonePowderSplash = true;

	/** Replace :emoji_name: with emojis in chat and suggest emoji names with Tab. */
	public boolean chatEmojis = true;

	/** Show the Friends chat prefix as a badge. */
	public boolean chatPrefixFriends = true;

	/** RGB colour (no alpha) of the Friends chat prefix badge. */
	public int chatPrefixFriendsColor = 0xFF55FF;

	/** RGB colour (no alpha) of the Friends chat prefix badge text. */
	public int chatPrefixFriendsTextColor = 0xFFFFFF;

	/** Show the Guild chat prefix as a badge. */
	public boolean chatPrefixGuild = true;

	/** RGB colour (no alpha) of the Guild chat prefix badge. */
	public int chatPrefixGuildColor = 0x55FF55;

	/** RGB colour (no alpha) of the Guild chat prefix badge text. */
	public int chatPrefixGuildTextColor = 0xFFFFFF;

	/** Show the Party chat prefix as a badge. */
	public boolean chatPrefixParty = true;

	/** RGB colour (no alpha) of the Party chat prefix badge. */
	public int chatPrefixPartyColor = 0x5555FF;

	/** RGB colour (no alpha) of the Party chat prefix badge text. */
	public int chatPrefixPartyTextColor = 0xFFFFFF;

	/** Show the Officer chat prefix as a badge. */
	public boolean chatPrefixOfficer = true;

	/** RGB colour (no alpha) of the Officer chat prefix badge. */
	public int chatPrefixOfficerColor = 0x55FFFF;

	/** RGB colour (no alpha) of the Officer chat prefix badge text. */
	public int chatPrefixOfficerTextColor = 0xFFFFFF;

	/** Show the private message To/From prefix as a badge. */
	public boolean chatPrefixPrivate = true;

	/** RGB colour (no alpha) of the private message badge. */
	public int chatPrefixPrivateColor = 0xFFAA00;

	/** RGB colour (no alpha) of the private message badge text. */
	public int chatPrefixPrivateTextColor = 0xFFFFFF;

	/** A fresh default configuration. */
	public RaccoonConfig() {
	}

	/**
	 * Loads the configuration from {@code file}. Missing files, unreadable files and broken JSON all fall back
	 * to defaults; the file is (re)written afterwards so a valid template always exists on disk.
	 */
	public static RaccoonConfig load(Path file) {
		RaccoonConfig config = new RaccoonConfig();
		if (file != null && Files.isRegularFile(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				RaccoonConfig loaded = GSON.fromJson(reader, RaccoonConfig.class);
				if (loaded != null) {
					config = loaded;
				}
			} catch (IOException | JsonParseException e) {
				System.err.println("[raccoonmod] Could not read " + file + " (" + e.getMessage() + "), using defaults.");
			}
		}
		config.normalize();
		if (file != null) {
			try {
				config.save(file);
			} catch (IOException e) {
				System.err.println("[raccoonmod] Could not write " + file + ": " + e.getMessage());
			}
		}
		return config;
	}

	/** Writes this configuration as pretty-printed JSON, creating parent directories when needed. */
	public void save(Path file) throws IOException {
		normalize();
		Path parent = file.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (Writer writer = Files.newBufferedWriter(file)) {
			GSON.toJson(this, writer);
			writer.write(System.lineSeparator());
		}
	}

	/** The selected item rarity tiers, derived from the legacy threshold on first use. */
	public Set<DropTier> itemRarities() {
		if (itemRarities == null) {
			itemRarities = new LinkedHashSet<>();
			DropTier minimum = minimumRarity == null ? DropTier.RARE : minimumRarity;
			for (DropTier tier : DropTier.itemTiers()) {
				if (tier.order() >= minimum.order()) {
					itemRarities.add(tier);
				}
			}
		} else {
			itemRarities.removeIf(tier -> tier == null || !DropTier.itemTiers().contains(tier));
		}
		return itemRarities;
	}

	/** Clamps out-of-range values that may come from a hand-edited file. */
	public void normalize() {
		if (minimumRarity == null) {
			minimumRarity = DropTier.RARE;
		}
		itemRarities();
		if (Float.isNaN(volume) || volume < 0.0F) {
			volume = 0.0F;
		} else if (volume > 1.0F) {
			volume = 1.0F;
		}
		if (minimumValue < 0L) {
			minimumValue = 0L;
		}
		if (Float.isNaN(levelUpVolume) || levelUpVolume < 0.0F) {
			levelUpVolume = 0.0F;
		} else if (levelUpVolume > 1.0F) {
			levelUpVolume = 1.0F;
		}
		if (levelUpSound != null) {
			levelUpSound = levelUpSound.trim().toLowerCase(java.util.Locale.ROOT);
		}
		if (levelUpSound == null || !levelUpSound.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
			levelUpSound = DEFAULT_LEVEL_UP_SOUND;
		}
		if (Float.isNaN(gemstoneComboHudX)) {
			gemstoneComboHudX = 0.5F;
		}
		gemstoneComboHudX = Math.max(0.02F, Math.min(0.98F, gemstoneComboHudX));
		if (Float.isNaN(gemstoneComboHudY)) {
			gemstoneComboHudY = 0.30F;
		}
		gemstoneComboHudY = Math.max(0.02F, Math.min(0.98F, gemstoneComboHudY));
		if (Float.isNaN(gemstoneComboHudScale)) {
			gemstoneComboHudScale = 1.0F;
		}
		gemstoneComboHudScale = Math.max(MIN_GEMSTONE_HUD_SCALE, Math.min(MAX_GEMSTONE_HUD_SCALE, gemstoneComboHudScale));
		gemstoneComboHudColor &= 0xFFFFFF;
		chatPrefixFriendsColor &= 0xFFFFFF;
		chatPrefixGuildColor &= 0xFFFFFF;
		chatPrefixPartyColor &= 0xFFFFFF;
		chatPrefixOfficerColor &= 0xFFFFFF;
		chatPrefixPrivateColor &= 0xFFFFFF;
		chatPrefixFriendsTextColor &= 0xFFFFFF;
		chatPrefixGuildTextColor &= 0xFFFFFF;
		chatPrefixPartyTextColor &= 0xFFFFFF;
		chatPrefixOfficerTextColor &= 0xFFFFFF;
		chatPrefixPrivateTextColor &= 0xFFFFFF;
		if (Float.isNaN(gemstoneComboHudOpacity)) {
			gemstoneComboHudOpacity = 1.0F;
		}
		gemstoneComboHudOpacity = Math.max(0.0F, Math.min(1.0F, gemstoneComboHudOpacity));
	}

	private static float clampPercent(float value, float min, float max) {
		if (Float.isNaN(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	/** Snaps the Gemstone Powder accessory bonus to one of its values: 0, 5, 7.5 or 10. */
	private static float snapGemstonePowderAccessory(float value) {
		if (Float.isNaN(value)) {
			return 0.0F;
		}
		if (value >= 8.75F) {
			return 10.0F;
		}
		if (value >= 6.25F) {
			return 7.5F;
		}
		if (value > 2.5F) {
			return 5.0F;
		}
		return 0.0F;
	}

	/** Snaps the Powder accessory bonus to one of the four accessory values: 0, 2.5, 5, 7.5 or 10. */
	private static float snapPowderAccessory(float value) {
		if (Float.isNaN(value)) {
			return 0.0F;
		}
		if (value >= 8.75F) {
			return 10.0F;
		}
		if (value >= 6.25F) {
			return 7.5F;
		}
		if (value >= 3.75F) {
			return 5.0F;
		}
		if (value >= 1.25F) {
			return 2.5F;
		}
		return 0.0F;
	}

	/**
	 * Whether a drop with the given resolved price passes the value filter. Disabled filter accepts
	 * everything; an enabled filter rejects unknown prices (they cannot be proven above the threshold).
	 */
	public boolean acceptsValue(ItemPrice price) {
		if (!filterByValue) {
			return true;
		}
		return price != null && price.isAbove(minimumValue);
	}

	/**
	 * Whether this drop should trigger the animation under the current settings. Pets and dyes
	 * only follow their own include toggles; the item rarity selection applies to items only.
	 */
	public boolean accepts(DropEvent event) {
		if (!enabled || event == null) {
			return false;
		}
		if (event.tier() == DropTier.PET) {
			return includePets;
		}
		if (event.tier() == DropTier.DYE || event.source() == DropEvent.Source.DYE) {
			return includeDyes;
		}
		if (event.source() == DropEvent.Source.CROP_FEVER && !includeCrops) {
			return false;
		}
		return itemRarities().contains(event.tier());
	}
}

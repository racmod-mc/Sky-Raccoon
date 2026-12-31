package com.raccoonmod.powder;

import com.raccoonmod.gemstone.GemstoneAreas;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Gemstone Powder reward lines printed by Hypixel when a Crystal Hollows Treasure Chest
 * (dug chest with "CHEST LOCKPICKED" or structure chest with "LOOT CHEST COLLECTED") is opened.
 *
 * <p>The rewards are wrapped between two lines of 64 "▬" characters. Inside that block, the
 * Gemstone Powder reward line looks like {@code "    Gemstone Powder x537"} (with formatting
 * codes, four leading spaces and the count after a grey "x"). The count is the base amount before
 * the player's Powder multipliers.</p>
 */
public final class TreasureChestParser {
	/** A separator line made only of "▬" characters (64 on Hypixel, more is accepted). */
	private static final Pattern WRAPPER = Pattern.compile("^\u25AC{16,}$");
	/** Reward line inside the chest block, after the four leading spaces and formatting codes. */
	private static final Pattern GEMSTONE_POWDER = Pattern.compile("(?i)^Gemstone Powder(?:\\s*x\\s*([\\d,]+))?$");

	private boolean inRewards;

	/**
	 * Feeds one game chat message. Returns the base Gemstone Powder of a Gemstone Powder reward
	 * line inside an opened treasure chest block, or empty for every other message.
	 */
	public OptionalLong onMessage(String message) {
		if (message == null || message.isEmpty()) {
			return OptionalLong.empty();
		}
		String clean = GemstoneAreas.stripFormatting(message);
		String trimmed = clean.trim();
		if (WRAPPER.matcher(trimmed).matches()) {
			this.inRewards = !this.inRewards;
			return OptionalLong.empty();
		}
		if (!this.inRewards || !clean.startsWith("    ")) {
			return OptionalLong.empty();
		}
		String content = clean.substring(4).trim();
		Matcher matcher = GEMSTONE_POWDER.matcher(content);
		if (!matcher.matches()) {
			return OptionalLong.empty();
		}
		String digits = matcher.group(1);
		if (digits == null || digits.isEmpty()) {
			return OptionalLong.of(1L);
		}
		try {
			return OptionalLong.of(Long.parseLong(digits.replace(",", "")));
		} catch (NumberFormatException e) {
			return OptionalLong.empty();
		}
	}

	/** True while the parser is inside a treasure chest reward block. */
	public boolean inRewards() {
		return this.inRewards;
	}

	/** Forgets the current reward block (called when the player leaves the world). */
	public void reset() {
		this.inRewards = false;
	}
}

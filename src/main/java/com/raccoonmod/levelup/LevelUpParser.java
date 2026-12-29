package com.raccoonmod.levelup;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises the Hypixel SkyBlock level up chat line and extracts the new level.
 *
 * <p>Pure Java on purpose: no Minecraft imports, fully unit tested.</p>
 *
 * <p>Supported shapes (plain text after colour codes are stripped):</p>
 * <ul>
 *   <li>{@code SKYBLOCK LEVEL UP Level 239 ➡ [240]} (the new level is in the brackets)</li>
 *   <li>{@code SKYBLOCK LEVEL UP Level 240} (fallback when there is no bracket)</li>
 * </ul>
 */
public final class LevelUpParser {
	private LevelUpParser() {
	}

	/** "SKYBLOCK LEVEL UP Level <old> <arrow> [<new>]" or just "Level <level>". */
	private static final Pattern LEVEL_UP_LINE = Pattern.compile(
			"SKYBLOCK LEVEL UP\\s+Level\\s+(\\d{1,9})(?:\\s*\\S*\\s*\\[(\\d{1,9})\\])?");

	private static final Pattern FORMATTING = Pattern.compile("\u00a7.");

	/**
	 * Parses one plain chat line.
	 *
	 * @param rawMessage the message as plain text (colour codes are stripped here as a safety net)
	 * @return the level up event, or {@code null} when the line is not a SkyBlock level up
	 */
	public static LevelUpEvent parse(String rawMessage) {
		if (rawMessage == null) {
			return null;
		}
		String line = FORMATTING.matcher(rawMessage).replaceAll("").replace('\u00a0', ' ').trim();
		if (!line.startsWith("SKYBLOCK LEVEL UP")) {
			return null;
		}
		Matcher matcher = LEVEL_UP_LINE.matcher(line);
		if (!matcher.lookingAt()) {
			return null;
		}
		if (matcher.group(2) == null) {
			// A malformed bracket part ("➡ []" or "[abc]") must not fall back to the old level.
			String rest = line.substring(matcher.end()).trim();
			if (rest.indexOf('[') >= 0 || rest.contains("\u27a1") || rest.contains("\u2192") || rest.contains("->")) {
				return null;
			}
		}
		String digits = matcher.group(2) != null ? matcher.group(2) : matcher.group(1);
		try {
			return new LevelUpEvent(Integer.parseInt(digits));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}

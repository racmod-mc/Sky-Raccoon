package com.raccoonmod.levelup;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises the Hypixel SkyBlock level up chat message and extracts the new level.
 *
 * <p>Pure Java on purpose: no Minecraft imports, fully unit tested.</p>
 *
 * <p>The real Hypixel message is four lines: {@code SKYBLOCK LEVEL UP}, {@code Level 36 ➡ [37]},
 * {@code REWARDS} and a reward line. It can arrive as one chat message with line breaks or as
 * separate consecutive chat lines (see {@link LevelUpChatDetector}).</p>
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

	/** Level line of a level up message sent as separate chat lines: "Level <old> <arrow> [<new>]". */
	private static final Pattern LEVEL_LINE = Pattern.compile(
			"Level\\s+(\\d{1,9})(?:\\s*\\S*\\s*\\[(\\d{1,9})\\])?");

	/** Header line of the level up message. */
	private static final Pattern HEADER_LINE = Pattern.compile("SKYBLOCK LEVEL UP");

	private static final Pattern FORMATTING = Pattern.compile("\u00a7.");
	/** Unicode spaces Hypixel uses for centering (non-breaking, em, ideographic...). */
	private static final Pattern UNICODE_SPACES = Pattern.compile(
			"[\\u00a0\\u1680\\u2000-\\u200a\\u202f\\u205f\\u3000]");

	/**
	 * Cleans a raw chat message: removes colour codes and zero-width padding, turns Unicode
	 * spaces into normal spaces and trims the result.
	 */
	public static String clean(String rawMessage) {
		if (rawMessage == null) {
			return "";
		}
		String line = FORMATTING.matcher(rawMessage).replaceAll("");
		line = UNICODE_SPACES.matcher(line).replaceAll(" ");
		line = line.replace("\u200b", "").replace("\ufeff", "");
		return line.trim();
	}

	/**
	 * Parses one chat message (single line or several lines in one message).
	 *
	 * @param rawMessage the message as plain text (colour codes are stripped here as a safety net)
	 * @return the level up event, or {@code null} when the message is not a SkyBlock level up
	 */
	public static LevelUpEvent parse(String rawMessage) {
		if (rawMessage == null) {
			return null;
		}
		String line = clean(rawMessage);
		if (!line.startsWith("SKYBLOCK LEVEL UP")) {
			return null;
		}
		Matcher matcher = LEVEL_UP_LINE.matcher(line);
		if (!matcher.lookingAt()) {
			return null;
		}
		return toEvent(matcher, line, 1, 2);
	}

	/** True when the message is only the "SKYBLOCK LEVEL UP" header (the level line comes next). */
	public static boolean isHeaderOnly(String rawMessage) {
		return HEADER_LINE.matcher(clean(rawMessage)).matches();
	}

	/**
	 * Parses the "Level <old> <arrow> [<new>]" line of a level up message sent as separate chat
	 * lines, for example {@code "Level 36 ➡ [37]"}.
	 */
	public static LevelUpEvent parseLevelLine(String rawMessage) {
		if (rawMessage == null) {
			return null;
		}
		String line = clean(rawMessage);
		Matcher matcher = LEVEL_LINE.matcher(line);
		if (!matcher.lookingAt()) {
			return null;
		}
		return toEvent(matcher, line, 1, 2);
	}

	private static LevelUpEvent toEvent(Matcher matcher, String line, int oldGroup, int newGroup) {
		if (matcher.group(newGroup) == null) {
			// A malformed bracket part ("➡ []" or "[abc]") must not fall back to the old level.
			String rest = line.substring(matcher.end()).trim();
			if (rest.indexOf('[') >= 0 || rest.contains("\u27a1") || rest.contains("\u2192") || rest.contains("->")) {
				return null;
			}
		}
		String digits = matcher.group(newGroup) != null ? matcher.group(newGroup) : matcher.group(oldGroup);
		try {
			return new LevelUpEvent(Integer.parseInt(digits));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}

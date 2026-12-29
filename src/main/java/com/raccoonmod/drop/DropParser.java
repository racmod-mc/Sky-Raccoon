package com.raccoonmod.drop;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises Hypixel SkyBlock rare drop lines and turns them into {@link DropEvent}s.
 *
 * <p>Pure Java on purpose: no Minecraft imports, fully unit tested. Feed it the plain text of a
 * server chat message ({@code Component.getString()}) and the local player's name.</p>
 *
 * <p>Supported shapes (plain text after the colour codes are stripped):</p>
 * <ul>
 *   <li>{@code RARE DROP! Overflux Capacitor (+174 ✯ Magic Find)} (also VERY RARE / CRAZY RARE /
 *       PRAY TO RNGESUS / INSANE / PET; Hypixel has no LEGENDARY DROP! message)</li>
 *   <li>Slayer style with the item in parentheses: {@code CRAZY RARE DROP! (Overflux Capacitor) (+353% ✯ Magic Find)},
 *       including nested parentheses such as {@code (Enchanted Book (Duplex I))} and stack counts
 *       {@code (5x Wisp's Ice-Flavored Water I Splash Potion)}</li>
 *   <li>Crop Fever: {@code CRAZY RARE DROP! You dropped 110x Enchanted Pumpkin!}</li>
 *   <li>Overbloom: {@code RARE CROP! Wheat (+123.5 ☯ Overbloom)}</li>
 *   <li>Dyes, only when the broadcast names the local player: {@code WOW! [MVP+] Steve found a Carmine Dye!}</li>
 * </ul>
 *
 * <p>Lines that merely quote a drop (player chat, party chat...) never match because every pattern is
 * anchored at the start of the line. Narrative lines such as {@code RARE DROP! You dug out a Griffin Feather!}
 * are ignored as well.</p>
 */
public final class DropParser {
	private DropParser() {
	}

	/** "RARE DROP! <rest>", "PRAY TO RNGESUS DROP! <rest>"... (the item is in <rest>). */
	private static final Pattern DROP_LINE = Pattern.compile(
			"^(PRAY TO RNGESUS|CRAZY RARE|VERY RARE|RARE|INSANE|PET) DROP!\\s*(.*)$");

	/** Overbloom: "RARE CROP! Wheat (+12.5 ☯ Overbloom)". */
	private static final Pattern RARE_CROP_LINE = Pattern.compile("^RARE CROP!\\s*(.*)$");

	/** Crop Fever: "You dropped 12x Enchanted Pumpkin!" (the tier comes from the prefix). */
	private static final Pattern CROP_DROP = Pattern.compile("^You dropped (\\d+)x\\s+(.+?)\\s*!?$");

	/** Trailing stats: "(+174 ✯ Magic Find)", "(+353% ✯ Magic Find)", "(+1300 ✯ Pet Luck)", "(+12.5 ☯ Overbloom)". */
	private static final Pattern STAT_SUFFIX = Pattern.compile("\\s*\\(\\+\\s*[\\d.,]+\\s*%?[^()]*\\)\\s*$");

	/** Compact-chat repeat counters: " (2)", " (x2)". */
	private static final Pattern REPEAT_SUFFIX = Pattern.compile("\\s*\\((?:x\\d+|\\d+)\\)\\s*$");

	/** Stack counts inside an item name: "5x Wisp's ...". */
	private static final Pattern COUNT_PREFIX = Pattern.compile("^(\\d+)x\\s+(.+)$");

	/** "WOW! [MVP+] Player found a Carmine Dye!" (the "[MVP+]" rank tag is optional). */
	private static final Pattern DYE_NAMED = Pattern.compile(
			"^WOW!\\s+(?:\\[[^\\]]*\\]\\s*)?([A-Za-z0-9_]{1,16})\\s+(?:has\\s+)?found (?:a|an)\\s+(.+?)(?:\\s+in their\\b[^!]*)?!?$");

	/** Alternative self form: "WOW! You found a Carmine Dye!". */
	private static final Pattern DYE_SELF = Pattern.compile(
			"^WOW!\\s+(?:\\[[^\\]]*\\]\\s*)?You\\s+(?:have\\s+)?found (?:a|an)\\s+(.+?)(?:\\s+in their\\b[^!]*)?!?$");

	private static final Pattern FORMATTING = Pattern.compile("\u00a7.");

	private static final int MAX_NAME_LENGTH = 80;

	/**
	 * Parses one plain chat line.
	 *
	 * @param rawMessage      the message as plain text (colour codes are stripped here as a safety net)
	 * @param localPlayerName the local player's user name, used to tell whether a dye broadcast is ours;
	 *                        may be {@code null}, in which case dye broadcasts are ignored
	 * @return the drop, or {@code null} when the line is not a rare drop
	 */
	public static DropEvent parse(String rawMessage, String localPlayerName) {
		if (rawMessage == null) {
			return null;
		}
		// 1. Normalise: strip § codes, non breaking spaces, surrounding whitespace and compact-chat counters.
		String line = normalize(rawMessage);
		if (line.isEmpty()) {
			return null;
		}
		line = REPEAT_SUFFIX.matcher(line).replaceFirst("").trim();
		if (line.isEmpty()) {
			return null;
		}

		// 2. Dye broadcasts name the finder.
		if (line.startsWith("WOW!")) {
			return parseDye(line, rawMessage, localPlayerName);
		}

		// 3. Drop prefixes.
		String prefix;
		String rest;
		Matcher matcher = DROP_LINE.matcher(line);
		if (matcher.matches()) {
			prefix = matcher.group(1);
			rest = matcher.group(2).trim();
		} else if (line.startsWith("RARE CROP!")) {
			matcher = RARE_CROP_LINE.matcher(line);
			if (!matcher.matches()) {
				return null;
			}
			prefix = "RARE CROP";
			rest = matcher.group(1).trim();
		} else {
			return null;
		}

		DropTier tier = DropTier.fromPrefix(prefix);
		if (tier == null || rest.isEmpty()) {
			return null;
		}

		// 4. Narrative forms: Crop Fever drops are real, the other "You ..." lines are not.
		if (rest.startsWith("You ")) {
			Matcher crop = CROP_DROP.matcher(rest);
			if (!crop.matches()) {
				return null;
			}
			int count = parseInt(crop.group(1));
			String item = cleanName(crop.group(2));
			if (item.isEmpty() || count < 1) {
				return null;
			}
			return new DropEvent(item, tier, count, DropEvent.Source.CROP_FEVER, rawMessage);
		}

		// 5. Strip the trailing statistics, possibly several of them.
		String body = rest;
		String previous;
		do {
			previous = body;
			body = STAT_SUFFIX.matcher(body).replaceFirst("").trim();
		} while (!body.equals(previous));

		if (body.isEmpty()) {
			return null;
		}

		// 6. Slayer lines wrap the item in parentheses, possibly nested: "(Enchanted Book (Duplex I))".
		int count = 1;
		String item;
		if (body.startsWith("(")) {
			int close = matchingParen(body);
			if (close < 0) {
				return null;
			}
			item = body.substring(1, close);
		} else {
			item = body;
		}
		item = cleanName(item);

		// 7. Leading stack count: "5x Wisp's Ice-Flavored Water I Splash Potion".
		Matcher countMatcher = COUNT_PREFIX.matcher(item);
		if (countMatcher.matches()) {
			int parsed = parseInt(countMatcher.group(1));
			if (parsed < 1) {
				return null;
			}
			count = parsed;
			item = cleanName(countMatcher.group(2));
		}

		if (item.isEmpty() || item.length() > MAX_NAME_LENGTH) {
			return null;
		}
		if (item.regionMatches(true, 0, "You ", 0, 4)) {
			return null;
		}
		return new DropEvent(item, tier, count, DropEvent.Source.DROP, rawMessage);
	}

	private static DropEvent parseDye(String line, String rawMessage, String localPlayerName) {
		Matcher self = DYE_SELF.matcher(line);
		String item;
		if (self.matches()) {
			item = cleanName(self.group(1));
		} else {
			Matcher named = DYE_NAMED.matcher(line);
			if (!named.matches()) {
				return null;
			}
			// Someone else's dye broadcast: never ours.
			if (localPlayerName == null || localPlayerName.isBlank()
					|| !named.group(1).equalsIgnoreCase(localPlayerName.trim())) {
				return null;
			}
			item = cleanName(named.group(2));
		}
		if (item.isEmpty() || item.length() > MAX_NAME_LENGTH) {
			return null;
		}
		if (!item.toLowerCase(Locale.ROOT).contains("dye")) {
			return null;
		}
		return new DropEvent(item, DropTier.DYE, 1, DropEvent.Source.DYE, rawMessage);
	}

	/** Strips § formatting codes and normalises whitespace. */
	private static String normalize(String raw) {
		String s = FORMATTING.matcher(raw).replaceAll("");
		s = s.replace('\u00a0', ' ');
		return s.trim();
	}

	/** Removes decorative leading symbols (✯, ❋, ⚚ ...), trailing exclamation marks and stray whitespace. */
	private static String cleanName(String raw) {
		String s = normalize(raw);
		int start = 0;
		while (start < s.length() && !Character.isLetterOrDigit(s.charAt(start))) {
			start++;
		}
		s = s.substring(start);
		int end = s.length();
		while (end > 0) {
			char c = s.charAt(end - 1);
			if (c == '!' || Character.isWhitespace(c)) {
				end--;
			} else {
				break;
			}
		}
		return s.substring(0, end).trim();
	}

	/** Index of the ")" closing the "(" at index 0, or -1. Handles nested parentheses. */
	private static int matchingParen(String s) {
		int depth = 0;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '(') {
				depth++;
			} else if (c == ')') {
				depth--;
				if (depth == 0) {
					return i;
				}
			}
		}
		return -1;
	}

	private static int parseInt(String digits) {
		try {
			return Integer.parseInt(digits);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}

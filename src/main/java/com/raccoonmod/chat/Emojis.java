package com.raccoonmod.chat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catalog of chat emojis typed as {@code :name:} in Minecraft chat.
 *
 * <p>Each emoji is drawn as an 8x8 pixel-art glyph shipped by the mod's {@code raccoonmod:emoji}
 * bitmap font. The glyphs use the Unicode private-use area starting at {@link #BASE_CODEPOINT}.
 * The list of names is read from the bundled {@code assets/raccoonmod/emojis.txt}, which
 * {@code tools/generate_emojis.py} writes together with the sprites and the font. To add an emoji,
 * only add an entry to that script, run it again and rebuild the mod.</p>
 *
 * <p>Pure logic, no Minecraft classes.</p>
 */
public final class Emojis {
	/** Unicode private-use codepoint of the first emoji; emoji {@code i} uses {@code BASE_CODEPOINT + i}. */
	public static final int BASE_CODEPOINT = 0xE000;

	/** Bundled emoji names, one per line in sprite-sheet order (written by tools/generate_emojis.py). */
	public static final String NAMES_RESOURCE = "/assets/raccoonmod/emojis.txt";

	/** Emoji names in sprite-sheet order (see {@code tools/generate_emojis.py}). */
	private static final String[] NAMES = loadNames();

	/** One chat emoji: its name (without colons) and its position in the font. */
	public record Emoji(String name, int index) {
		/** Bitmap-font codepoint of this emoji. */
		public int codepoint() {
			return BASE_CODEPOINT + this.index;
		}

		/** The glyph character rendered with the {@code raccoonmod:emoji} font. */
		public String glyph() {
			return String.valueOf((char) codepoint());
		}

		/** The text token typed in chat, for example {@code :smile:}. */
		public String token() {
			return ":" + this.name + ":";
		}
	}

	/**
	 * A piece of chat text: either plain text ({@code emoji == null}) or one emoji
	 * ({@code emoji != null} and {@code text == null}).
	 */
	public record Segment(String text, Emoji emoji) {
		public boolean isEmoji() {
			return this.emoji != null;
		}
	}

	private static final List<Emoji> ALL;
	private static final Emoji[] BY_INDEX;
	private static final Map<String, Emoji> BY_NAME;
	private static final List<String> SUGGESTIONS;

	static {
		Emoji[] byIndex = new Emoji[NAMES.length];
		Map<String, Emoji> byName = new LinkedHashMap<>();
		List<Emoji> all = new ArrayList<>(NAMES.length);
		List<String> suggestions = new ArrayList<>(NAMES.length);
		for (int i = 0; i < NAMES.length; i++) {
			Emoji emoji = new Emoji(NAMES[i], i);
			byIndex[i] = emoji;
			byName.put(emoji.name(), emoji);
			all.add(emoji);
			suggestions.add(emoji.token());
		}
		ALL = List.copyOf(all);
		BY_INDEX = byIndex;
		BY_NAME = Collections.unmodifiableMap(byName);
		SUGGESTIONS = List.copyOf(suggestions);
	}

	private Emojis() {
	}

	private static String[] loadNames() {
		try (InputStream in = Emojis.class.getResourceAsStream(NAMES_RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("Missing bundled emoji list " + NAMES_RESOURCE);
			}
			List<String> names = new ArrayList<>();
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
				String name = line.trim();
				if (!name.isEmpty() && !name.startsWith("#")) {
					names.add(name);
				}
			}
			return names.toArray(String[]::new);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read bundled emoji list " + NAMES_RESOURCE, e);
		}
	}

	/** All emojis in sprite-sheet (and codepoint) order. */
	public static List<Emoji> all() {
		return ALL;
	}

	/** Number of available emojis. */
	public static int count() {
		return NAMES.length;
	}

	/** Looks up an emoji by name (without colons), case-insensitively; {@code null} when unknown. */
	public static Emoji find(String name) {
		if (name == null || name.isEmpty()) {
			return null;
		}
		return BY_NAME.get(name.toLowerCase(Locale.ROOT));
	}

	/** The emoji drawn at a codepoint of the emoji font, or {@code null}. */
	public static Emoji byCodepoint(int codepoint) {
		int index = codepoint - BASE_CODEPOINT;
		return index >= 0 && index < BY_INDEX.length ? BY_INDEX[index] : null;
	}

	/** All {@code :name:} tokens, used as chat tab-completion suggestions. */
	public static List<String> suggestionTokens() {
		return SUGGESTIONS;
	}

	/** Splits plain chat text into text and emoji segments; unknown {@code :names:} stay plain text. */
	public static List<Segment> tokenize(String text) {
		if (text == null || text.isEmpty()) {
			return List.of();
		}
		List<Segment> segments = new ArrayList<>();
		StringBuilder plain = new StringBuilder();
		int length = text.length();
		int i = 0;
		while (i < length) {
			char c = text.charAt(i);
			if (c == ':') {
				int end = i + 1;
				while (end < length && isNameChar(text.charAt(end))) {
					end++;
				}
				if (end > i + 1 && end < length && text.charAt(end) == ':') {
					Emoji emoji = find(text.substring(i + 1, end));
					if (emoji != null) {
						flushPlain(segments, plain);
						segments.add(new Segment(null, emoji));
						i = end + 1;
						continue;
					}
				}
			}
			plain.append(c);
			i++;
		}
		flushPlain(segments, plain);
		return segments;
	}

	/** Whether {@code text} contains at least one known {@code :emoji_name:} token. */
	public static boolean containsEmoji(String text) {
		if (text == null || text.indexOf(':') < 0) {
			return false;
		}
		for (Segment segment : tokenize(text)) {
			if (segment.isEmoji()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Returns the partial emoji token being typed at the cursor, for example {@code ":sm"} or
	 * {@code ":"}, or {@code null} when the cursor is not inside a {@code :name} word.
	 */
	public static String emojiQuery(String text, int cursor) {
		if (text == null || text.isEmpty()) {
			return null;
		}
		int end = Math.max(0, Math.min(cursor, text.length()));
		int start = end;
		while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
			start--;
		}
		if (start >= end || text.charAt(start) != ':') {
			return null;
		}
		for (int i = start + 1; i < end; i++) {
			if (!isNameChar(text.charAt(i))) {
				return null;
			}
		}
		return text.substring(start, end);
	}

	private static void flushPlain(List<Segment> segments, StringBuilder plain) {
		if (plain.length() > 0) {
			segments.add(new Segment(plain.toString(), null));
			plain.setLength(0);
		}
	}

	private static boolean isNameChar(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
	}
}

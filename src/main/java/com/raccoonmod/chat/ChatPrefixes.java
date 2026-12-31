package com.raccoonmod.chat;

import com.raccoonmod.config.RaccoonConfig;

/**
 * Hypixel chat channel prefixes ("Guild > ", "Party > ", "Officer > ", "Friends > ") and the
 * settings that turn them into colored badges. Pure logic, no Minecraft classes.
 */
public final class ChatPrefixes {
	/** The four chat prefixes that can be shown as a badge. */
	public enum Kind {
		FRIENDS("Friends", "Friends > ", "Friend > "),
		GUILD("Guild", "Guild > "),
		PARTY("Party", "Party > "),
		OFFICER("Officer", "Officer > "),
		PRIVATE_MESSAGE("Private Message", "From ", "To ");

		private final String label;
		private final String[] prefixes;

		Kind(String label, String... prefixes) {
			this.label = label;
			this.prefixes = prefixes;
		}

		/** Text shown inside the badge. */
		public String label() {
			return this.label;
		}

		/** The plain chat prefixes that map to this badge, longest first. */
		public String[] prefixes() {
			return this.prefixes.clone();
		}
	}

	/** A matched prefix at the start of a chat line. */
	public record Match(Kind kind, String prefix, String label) {
	}

	/** All prefixes in matching order, with their label precomputed (matches are immutable and shared). */
	private static final Match[] MATCHES = buildMatches();

	private ChatPrefixes() {
	}

	private static Match[] buildMatches() {
		java.util.List<Match> matches = new java.util.ArrayList<>();
		for (Kind kind : Kind.values()) {
			for (String prefix : kind.prefixes) {
				String label = kind == Kind.PRIVATE_MESSAGE ? prefix.trim() : kind.label;
				matches.add(new Match(kind, prefix, label));
			}
		}
		return matches.toArray(new Match[0]);
	}

	/** Finds the Hypixel chat prefix at the start of a plain chat line, or {@code null}. */
	public static Match match(String plain) {
		if (plain == null || plain.isEmpty()) {
			return null;
		}
		for (Match match : MATCHES) {
			if (plain.startsWith(match.prefix())) {
				return match;
			}
		}
		return null;
	}

	/** Whether the badge of this prefix is turned on. */
	public static boolean isEnabled(RaccoonConfig config, Kind kind) {
		if (config == null || kind == null) {
			return false;
		}
		return switch (kind) {
			case FRIENDS -> config.chatPrefixFriends;
			case GUILD -> config.chatPrefixGuild;
			case PARTY -> config.chatPrefixParty;
			case OFFICER -> config.chatPrefixOfficer;
			case PRIVATE_MESSAGE -> config.chatPrefixPrivate;
		};
	}

	/** RGB badge color (no alpha) of this prefix. */
	public static int color(RaccoonConfig config, Kind kind) {
		if (config == null || kind == null) {
			return 0xFFFFFF;
		}
		return switch (kind) {
			case FRIENDS -> config.chatPrefixFriendsColor & 0xFFFFFF;
			case GUILD -> config.chatPrefixGuildColor & 0xFFFFFF;
			case PARTY -> config.chatPrefixPartyColor & 0xFFFFFF;
			case OFFICER -> config.chatPrefixOfficerColor & 0xFFFFFF;
			case PRIVATE_MESSAGE -> config.chatPrefixPrivateColor & 0xFFFFFF;
		};
	}

	/** RGB color (no alpha) of the badge side shadow: a darker shade of the badge color. */
	public static int shadowColor(RaccoonConfig config, Kind kind) {
		return shade(color(config, kind), 0.55F);
	}

	/** Multiplies each RGB channel of {@code rgb} by {@code factor} (0.0 to 1.0). */
	static int shade(int rgb, float factor) {
		int red = Math.round(((rgb >> 16) & 0xFF) * factor);
		int green = Math.round(((rgb >> 8) & 0xFF) * factor);
		int blue = Math.round((rgb & 0xFF) * factor);
		return (Math.min(255, red) << 16) | (Math.min(255, green) << 8) | Math.min(255, blue);
	}

	/** RGB text color (no alpha) of this prefix badge. */
	public static int textColor(RaccoonConfig config, Kind kind) {
		if (config == null || kind == null) {
			return 0xFFFFFF;
		}
		return switch (kind) {
			case FRIENDS -> config.chatPrefixFriendsTextColor & 0xFFFFFF;
			case GUILD -> config.chatPrefixGuildTextColor & 0xFFFFFF;
			case PARTY -> config.chatPrefixPartyTextColor & 0xFFFFFF;
			case OFFICER -> config.chatPrefixOfficerTextColor & 0xFFFFFF;
			case PRIVATE_MESSAGE -> config.chatPrefixPrivateTextColor & 0xFFFFFF;
		};
	}
}

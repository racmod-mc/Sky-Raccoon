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

	private ChatPrefixes() {
	}

	/** Finds the Hypixel chat prefix at the start of a plain chat line, or {@code null}. */
	public static Match match(String plain) {
		if (plain == null || plain.isEmpty()) {
			return null;
		}
		for (Kind kind : Kind.values()) {
			for (String prefix : kind.prefixes()) {
				if (plain.startsWith(prefix)) {
					String label = kind == Kind.PRIVATE_MESSAGE ? prefix.trim() : kind.label();
					return new Match(kind, prefix, label);
				}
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

	/** RGB border color (no alpha) of this prefix badge. */
	public static int borderColor(RaccoonConfig config, Kind kind) {
		if (config == null || kind == null) {
			return 0xFFFFFF;
		}
		return switch (kind) {
			case FRIENDS -> config.chatPrefixFriendsBorderColor & 0xFFFFFF;
			case GUILD -> config.chatPrefixGuildBorderColor & 0xFFFFFF;
			case PARTY -> config.chatPrefixPartyBorderColor & 0xFFFFFF;
			case OFFICER -> config.chatPrefixOfficerBorderColor & 0xFFFFFF;
			case PRIVATE_MESSAGE -> config.chatPrefixPrivateBorderColor & 0xFFFFFF;
		};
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

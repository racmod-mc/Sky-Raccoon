package com.raccoonmod.levelup;

/**
 * Recognises the SkyBlock level up in chat, whether Hypixel sends the four lines in one chat
 * message (with line breaks) or as separate consecutive chat messages:
 * {@code SKYBLOCK LEVEL UP}, {@code Level 36 ➡ [37]}, {@code REWARDS}, reward lines.
 *
 * <p>Pure Java on purpose: no Minecraft imports, fully unit tested.</p>
 */
public final class LevelUpChatDetector {
	/** True after a bare "SKYBLOCK LEVEL UP" header, waiting for the "Level ..." line. */
	private boolean headerSeen;

	/**
	 * Feeds one game chat message in arrival order.
	 *
	 * @param rawMessage the message as plain text
	 * @return the level up event once the new level is known, or {@code null} otherwise
	 */
	public LevelUpEvent onMessage(String rawMessage) {
		String clean = LevelUpParser.clean(rawMessage);
		if (clean.isEmpty()) {
			return null;
		}
		if (clean.startsWith("SKYBLOCK LEVEL UP")) {
			LevelUpEvent event = LevelUpParser.parse(clean);
			if (event != null) {
				this.headerSeen = false;
				return event;
			}
			// Header alone (or header with lines that do not hold the level yet): wait for the next line.
			this.headerSeen = LevelUpParser.isHeaderOnly(clean);
			return null;
		}
		if (this.headerSeen) {
			this.headerSeen = false;
			return LevelUpParser.parseLevelLine(clean);
		}
		return null;
	}

	/** Forgets a pending header line (called when the player leaves the world). */
	public void reset() {
		this.headerSeen = false;
	}
}

package com.raccoonmod.levelup;

/**
 * Prefix colours of SkyBlock levels, matching the colours Hypixel uses in chat and tab
 * (grey below 40, then a new colour every 40 levels). Pure data, no Minecraft classes.
 */
public final class LevelUpColors {
	private LevelUpColors() {
	}

	/** Main RGB colour (0xRRGGBB) of the given SkyBlock level. */
	public static int primaryColor(int level) {
		if (level >= 480) {
			return 0xAA0000; // dark red
		}
		if (level >= 440) {
			return 0xFF5555; // red
		}
		if (level >= 400) {
			return 0xFFAA00; // gold
		}
		if (level >= 360) {
			return 0xAA00AA; // dark purple
		}
		if (level >= 320) {
			return 0xFF55FF; // light purple
		}
		if (level >= 280) {
			return 0x5555FF; // blue
		}
		if (level >= 240) {
			return 0x00AAAA; // dark aqua
		}
		if (level >= 200) {
			return 0x55FFFF; // aqua
		}
		if (level >= 160) {
			return 0x00AA00; // dark green
		}
		if (level >= 120) {
			return 0x55FF55; // green
		}
		if (level >= 80) {
			return 0xFFFF55; // yellow
		}
		if (level >= 40) {
			return 0xFFFFFF; // white
		}
		return 0xAAAAAA; // grey
	}
}

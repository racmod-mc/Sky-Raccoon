package com.raccoonmod.gemstone;

import java.util.Locale;

/**
 * Small pure HSV / RGB helpers used by the Gemstone Combo color picker. No Minecraft classes so the
 * conversions can be unit tested.
 */
public final class HsvColor {
	private HsvColor() {
	}

	/** Converts HSV (hue 0..1, saturation 0..1, value 0..1) to a 0xRRGGBB colour. */
	public static int toRgb(float hue, float saturation, float value) {
		float h = (hue % 1.0F + 1.0F) % 1.0F * 6.0F;
		float s = clamp01(saturation);
		float v = clamp01(value);
		int sector = (int) Math.floor(h) % 6;
		float f = h - (float) Math.floor(h);
		float p = v * (1.0F - s);
		float q = v * (1.0F - s * f);
		float t = v * (1.0F - s * (1.0F - f));
		float r;
		float g;
		float b;
		switch (sector) {
			case 0 -> {
				r = v;
				g = t;
				b = p;
			}
			case 1 -> {
				r = q;
				g = v;
				b = p;
			}
			case 2 -> {
				r = p;
				g = v;
				b = t;
			}
			case 3 -> {
				r = p;
				g = q;
				b = v;
			}
			case 4 -> {
				r = t;
				g = p;
				b = v;
			}
			default -> {
				r = v;
				g = p;
				b = q;
			}
		}
		return toByte(r) << 16 | toByte(g) << 8 | toByte(b);
	}

	/** Converts a 0xRRGGBB colour to {hue, saturation, value}, each between 0 and 1. */
	public static float[] fromRgb(int rgb) {
		float r = ((rgb >> 16) & 0xFF) / 255.0F;
		float g = ((rgb >> 8) & 0xFF) / 255.0F;
		float b = (rgb & 0xFF) / 255.0F;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;
		float hue = 0.0F;
		if (delta > 0.00001F) {
			if (max == r) {
				hue = ((g - b) / delta) / 6.0F;
			} else if (max == g) {
				hue = ((b - r) / delta + 2.0F) / 6.0F;
			} else {
				hue = ((r - g) / delta + 4.0F) / 6.0F;
			}
			hue = (hue % 1.0F + 1.0F) % 1.0F;
		}
		float saturation = max <= 0.0F ? 0.0F : delta / max;
		return new float[] {hue, saturation, max};
	}

	/** Uppercase six digit hex of a 0xRRGGBB colour, without the leading '#'. */
	public static String toHex(int rgb) {
		return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
	}

	private static int toByte(float channel) {
		int value = Math.round(clamp01(channel) * 255.0F);
		return Math.max(0, Math.min(255, value));
	}

	private static float clamp01(float v) {
		if (Float.isNaN(v)) {
			return 0.0F;
		}
		return Math.max(0.0F, Math.min(1.0F, v));
	}
}

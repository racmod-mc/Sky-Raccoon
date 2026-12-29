package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.gemstone.GemstoneSplash;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;

/**
 * Draws the Gemstone Combo HUD ("Combo xN" and a thin shrinking 5 second bar) and the Pristine
 * splash text that pops out of the gemstone block the player just broke.
 */
public final class GemstoneComboHudRenderer implements HudElement {
	/** Half width of the combo HUD in GUI pixels before the HUD size scale is applied. */
	public static final float HUD_HALF_WIDTH = 56.0F;
	/** Half height of the combo HUD in GUI pixels before the HUD size scale is applied. */
	public static final float HUD_HALF_HEIGHT = 21.0F;

	private final GemstoneComboManager manager;

	public GemstoneComboHudRenderer(GemstoneComboManager manager) {
		this.manager = manager;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || minecraft.font == null) {
			return;
		}
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null) {
			return;
		}
		boolean testing = this.manager.isTesting();
		if (!testing && !config.gemstoneCombo) {
			return;
		}
		Font font = minecraft.font;
		long now = System.nanoTime();
		int guiW = g.guiWidth();
		int guiH = g.guiHeight();
		if (guiW < 48 || guiH < 64) {
			return;
		}
		if (this.manager.isActive()) {
			float cx = Mth.clamp(config.gemstoneComboHudX, 0.02F, 0.98F) * guiW;
			float cy = Mth.clamp(config.gemstoneComboHudY, 0.02F, 0.98F) * guiH;
			drawCombo(g, font, config, this.manager.combo(), this.manager.progress(), now, cx, cy, 1.0F);
		}
		if (testing || config.gemstoneSplash) {
			for (GemstoneComboManager.Splash splash : this.manager.splashes()) {
				drawSplash(g, font, minecraft.gameRenderer, splash, splash.elapsedSeconds(now), guiW, guiH);
			}
		}
	}

	/** Resolved HUD colour: rainbow cycle when Chroma is on, else the selected RGB colour. */
	public static int hudColor(RaccoonConfig config, long nowNanos) {
		if (config.gemstoneComboHudChroma) {
			float hue = (float) ((nowNanos / 1_000_000_000.0 * 0.25) % 1.0);
			return Mth.hsvToRgb((hue + 1.0F) % 1.0F, 0.72F, 1.0F) & 0xFFFFFF;
		}
		return config.gemstoneComboHudColor & 0xFFFFFF;
	}

	/**
	 * Draws the combo HUD centered on ({@code cx}, {@code cy}) in GUI pixels. Also used by the
	 * config GUI to preview and drag the HUD. No background or border: only the text and the bar.
	 */
	public static void drawCombo(GuiGraphicsExtractor g, Font font, RaccoonConfig config, int combo, float progress,
			long nowNanos, float cx, float cy, float alpha) {
		alpha *= Mth.clamp(config.gemstoneComboHudOpacity, 0.0F, 1.0F);
		if (alpha <= 0.004F) {
			return;
		}
		float scale = Mth.clamp(config.gemstoneComboHudScale, RaccoonConfig.MIN_GEMSTONE_HUD_SCALE,
				RaccoonConfig.MAX_GEMSTONE_HUD_SCALE);
		int rgb = hudColor(config, nowNanos);
		float p = Mth.clamp(progress, 0.0F, 1.0F);
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.scale(scale, scale);
		try {
			// Text: "Combo x12", colored with a plain drop shadow.
			String text = "Combo x" + combo;
			float textScale = 1.6F;
			int half = font.width(text) / 2;
			pose.pushMatrix();
			pose.translate(0.0F, -17.0F);
			pose.scale(textScale, textScale);
			g.text(font, text, -half, 0, ARGB.color(alpha, rgb), true);
			pose.popMatrix();

			// Thin timer bar: shrinks from the right as the 5 seconds run out.
			int barLeft = -52;
			int barRight = 52;
			int barTop = 6;
			int barBottom = 10;
			g.fill(barLeft, barTop, barRight, barBottom, ARGB.color(0.45F * alpha, 0x000000));
			int filled = Math.round((barRight - barLeft) * p);
			if (filled > 0) {
				g.fill(barLeft, barTop, barLeft + filled, barBottom, ARGB.color(alpha, rgb));
			}
		} finally {
			pose.popMatrix();
		}
	}

	/**
	 * Draws a Pristine splash text at the world position of the broken gemstone block, projected
	 * onto the screen. The text pops out of the block, floats a little upward and fades away.
	 */
	public static void drawSplash(GuiGraphicsExtractor g, Font font, GameRenderer renderer,
			GemstoneComboManager.Splash splash, float t, float guiW, float guiH) {
		if (splash == null) {
			return;
		}
		float duration = GemstoneComboManager.SPLASH_DURATION_SECONDS;
		if (t < 0.0F || t >= duration) {
			return;
		}
		float alpha = clamp01(t / 0.05F) * clamp01((duration - t) / 0.30F);
		if (alpha <= 0.004F) {
			return;
		}
		float pop = 0.55F + 0.45F * easeOutBack(clamp01(t / 0.20F));
		float hop = easeOutCubic(clamp01(t / duration));
		float sx;
		float sy;
		if (splash.isOnScreen()) {
			// Test splash: fixed position as a fraction of the screen, no world projection.
			sx = splash.screenX() * guiW;
			sy = splash.screenY() * guiH - 30.0F * hop;
		} else {
			if (splash.anchor() == null || renderer == null) {
				return;
			}
			// Hologram: the text starts where the block was and jumps up one block in the world,
			// so it stays attached to that spot on screen when the camera moves.
			Vec3 ndc = renderer.projectPointToScreen(splash.anchor().add(0.0, 1.0 * hop, 0.0));
			if (ndc == null || ndc.z > 1.0 || ndc.z < -1.0) {
				return;
			}
			sx = (float) ((ndc.x * 0.5 + 0.5) * guiW);
			sy = (float) ((0.5 - ndc.y * 0.5) * guiH);
			if (sx < -80.0F || sx > guiW + 80.0F || sy < -40.0F || sy > guiH + 40.0F) {
				return;
			}
		}
		float scale = 1.3F * pop;
		int rgb = splash.tier().rgb();
		String label = splash.tier().label();
		String countText = "+" + splash.count();
		int labelWidth = font.width(label);
		int gap = 4;
		int total = labelWidth + gap + font.width(countText);
		int outline = ARGB.color(alpha * 0.85F, 0x000000);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(sx, sy);
		pose.scale(scale, scale);
		try {
			int startX = -total / 2;
			int countX = startX + labelWidth + gap;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					if (dx == 0 && dy == 0) {
						continue;
					}
					g.text(font, label, startX + dx, -4 + dy, outline, false);
					g.text(font, countText, countX + dx, -4 + dy, outline, false);
				}
			}
			g.text(font, label, startX, -4, ARGB.color(alpha, rgb), true);
			g.text(font, countText, countX, -4, ARGB.color(alpha, 0xFFFFFF), true);
		} finally {
			pose.popMatrix();
		}
	}

	private static float clamp01(float v) {
		return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
	}

	private static float easeOutCubic(float x) {
		float f = 1.0F - clamp01(x);
		return 1.0F - f * f * f;
	}

	private static float easeOutBack(float x) {
		float f = clamp01(x);
		float c1 = 1.70158F;
		float c3 = c1 + 1.0F;
		float g = f - 1.0F;
		return 1.0F + c3 * g * g * g + c1 * g * g;
	}
}

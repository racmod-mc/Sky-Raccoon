package com.raccoonmod.client;

import com.raccoonmod.levelup.LevelUpColors;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;

import java.util.Random;

/**
 * Draws the SkyBlock level up celebration on the HUD: rotating light rays and a soft glow in the
 * colour of the new level, behind a large "Level Up" title and the level number below it. The
 * whole show is centered and takes about three quarters of the screen height.
 *
 * <p>The animation is a pure function of the elapsed time, the level and the run's random seed:
 * nothing is mutated while drawing.</p>
 */
public final class LevelUpHudRenderer implements HudElement {
	private static final Identifier TEX_RAYS = texture("rays.png");
	private static final Identifier TEX_GLOW = texture("glow.png");
	private static final Identifier TEX_SPARKLE = texture("sparkle.png");
	/** Height of the show as a fraction of the GUI height. */
	private static final float AREA_HEIGHT_FRACTION = 0.38F;
	/** Vertical center of the show as a fraction of the GUI height (upper part of the screen). */
	private static final float CENTER_Y_FRACTION = 0.30F;
	private static final int SPARKLE_COUNT = 12;
	/** Reused random source of the seeded sparkles (render thread only). */
	private static final Random EFFECT_RANDOM = new Random();

	private final LevelUpAnimationManager manager;

	public LevelUpHudRenderer(LevelUpAnimationManager manager) {
		this.manager = manager;
	}

	private static Identifier texture(String name) {
		return Identifier.fromNamespaceAndPath(RaccoonModClient.MOD_ID, "textures/gui/" + name);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		LevelUpAnimationManager.Active anim = this.manager.current();
		if (anim == null) {
			return;
		}
		float duration = LevelUpAnimationManager.DURATION_SECONDS;
		float t = anim.elapsedSeconds(System.nanoTime());
		if (t < 0.0F || t >= duration) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || minecraft.font == null) {
			return;
		}
		int guiW = g.guiWidth();
		int guiH = g.guiHeight();
		if (guiW < 48 || guiH < 64) {
			return;
		}
		Font font = minecraft.font;
		float globalAlpha = clamp01((duration - t) / 0.45F);
		if (globalAlpha <= 0.004F) {
			return;
		}

		// ----- timeline -----
		float presence = easeOutCubic(clamp01(t / 0.40F));
		float intro = easeOutBack(clamp01(t / 0.55F));
		float exitStart = duration - 0.55F;
		float exit = clamp01((t - exitStart) / 0.55F);
		float textAlpha = easeOutCubic(clamp01(t / 0.25F)) * globalAlpha;

		float cx = guiW / 2.0F;
		float cy = guiH * CENTER_Y_FRACTION;
		float areaH = guiH * AREA_HEIGHT_FRACTION;
		int level = anim.level();
		int primary = LevelUpColors.primaryColor(level);
		int accent = lerpColor(primary, 0xFFFFFF, 0.50F);
		int glowRgb = lerpColor(0xFFFFFF, accent, 0.30F);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		try {
			// ----- backdrop: rays filling the 3/4-height band, soft glow, orbiting sparkles -----
			float raySize = Math.min(areaH * 1.35F, guiW * 0.85F) * (0.84F + 0.16F * presence) * (1.0F + 0.06F * exit);
			float rayPulse = 0.48F + 0.10F * Mth.sin(t * 2.4F);
			drawSprite(g, pose, TEX_RAYS, 0.0F, 0.0F, raySize, raySize, 0.28F * t + 0.4F,
					ARGB.color(Mth.clamp(rayPulse * presence * globalAlpha, 0.0F, 1.0F), primary));

			float glowSize = Math.min(areaH * 0.70F, guiW * 0.55F) * (1.0F + 0.05F * Mth.sin(t * 3.3F))
					* (0.75F + 0.25F * presence) * (1.0F + 0.08F * exit);
			float glowPulse = 0.62F + 0.12F * Mth.sin(t * 3.3F + 1.0F);
			drawSprite(g, pose, TEX_GLOW, 0.0F, 0.0F, glowSize, glowSize, 0.0F,
					ARGB.color(Mth.clamp(glowPulse * presence * globalAlpha, 0.0F, 1.0F), glowRgb));

			drawSparkles(g, pose, areaH, t, presence * globalAlpha, anim.seed(), accent);

			// ----- text: "Level Up" and the new level below it, in the level colour -----
			String title = "Level Up";
			String number = Integer.toString(level);
			int textRgb = isDark(primary) ? lerpColor(primary, 0xFFFFFF, 0.45F) : primary;
			float titleScale = Math.min(guiW * 0.50F / Math.max(1, font.width(title)), areaH * 0.24F / 9.0F);
			float numberScale = Math.min(guiW * 0.40F / Math.max(1, font.width(number)), areaH * 0.30F / 9.0F);
			float pop = 0.58F + 0.42F * intro;
			float breathe = 1.0F + 0.02F * Mth.sin(t * 3.1F);
			float scaleFx = pop * breathe * (1.0F + 0.07F * exit);
			float bob = 2.0F * Mth.sin(t * 2.2F);
			drawCenteredOutlined(g, pose, font, title, -areaH * 0.34F + bob, titleScale * scaleFx, textRgb, textAlpha);
			drawCenteredOutlined(g, pose, font, number, areaH * 0.00F + bob * 0.6F, numberScale * scaleFx, textRgb, textAlpha);
		} finally {
			pose.popMatrix();
		}
	}

	private static void drawSparkles(GuiGraphicsExtractor g, Matrix3x2fStack pose, float areaH, float t,
			float alphaBase, long seed, int accent) {
		Random rnd = EFFECT_RANDOM;
		rnd.setSeed(seed ^ 0x5A17C1E5L);
		for (int i = 0; i < SPARKLE_COUNT; i++) {
			float angle0 = rnd.nextFloat() * Mth.TWO_PI;
			float dir = rnd.nextBoolean() ? 1.0F : -1.0F;
			float speed = dir * (0.25F + rnd.nextFloat() * 0.45F);
			float twinkle = 2.0F + rnd.nextFloat() * 2.6F;
			float phase = rnd.nextFloat() * Mth.TWO_PI;
			float radius = areaH * (0.16F + rnd.nextFloat() * 0.20F);
			float flat = 0.55F + rnd.nextFloat() * 0.20F;
			float size = areaH * (0.025F + rnd.nextFloat() * 0.022F);

			float tw = Math.abs(Mth.sin(t * twinkle + phase));
			float alpha = alphaBase * (0.25F + 0.75F * tw);
			if (alpha <= 0.004F) {
				continue;
			}
			float ang = angle0 + speed * t;
			float sx = Mth.cos(ang) * radius;
			float sy = Mth.sin(ang) * radius * flat;
			int rgb = lerpColor(0xFFF7E6, accent, 0.55F);
			drawSprite(g, pose, TEX_SPARKLE, sx, sy, size, size, t * dir * 1.1F, ARGB.color(alpha, rgb));
		}
	}

	/** Draws text centered horizontally at local (0, topY), with a dark outline in the text hue. */
	private static void drawCenteredOutlined(GuiGraphicsExtractor g, Matrix3x2fStack pose, Font font,
			String text, float topY, float scale, int rgb, float alpha) {
		if (alpha <= 0.004F || scale <= 0.01F) {
			return;
		}
		int half = font.width(text) / 2;
		int outline = ARGB.color(alpha * 0.90F, lerpColor(rgb, 0x000000, 0.72F));
		pose.pushMatrix();
		pose.translate(0.0F, topY);
		pose.scale(scale, scale);
		g.text(font, text, -half - 1, 0, outline, false);
		g.text(font, text, -half + 1, 0, outline, false);
		g.text(font, text, -half, -1, outline, false);
		g.text(font, text, -half, 1, outline, false);
		g.text(font, text, -half, 0, ARGB.color(alpha, rgb), false);
		pose.popMatrix();
	}

	/** Draws a texture centered on (cx, cy) in the current local pose, optionally rotated. */
	private static void drawSprite(GuiGraphicsExtractor g, Matrix3x2fStack pose, Identifier tex,
			float cx, float cy, float w, float h, float rotation, int argb) {
		int iw = Math.max(1, Math.round(w));
		int ih = Math.max(1, Math.round(h));
		if ((argb >>> 24) == 0) {
			return;
		}
		pose.pushMatrix();
		pose.translate(cx, cy);
		if (rotation != 0.0F) {
			pose.rotate(rotation);
		}
		g.blit(RenderPipelines.GUI_TEXTURED, tex, -iw / 2, -ih / 2, 0.0F, 0.0F, iw, ih, iw, ih, argb);
		pose.popMatrix();
	}

	private static boolean isDark(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return (0.299F * r + 0.587F * g + 0.114F * b) < 105.0F;
	}

	private static int lerpColor(int rgbA, int rgbB, float k) {
		float f = clamp01(k);
		int r = Math.round(Mth.lerp(f, (rgbA >> 16) & 0xFF, (rgbB >> 16) & 0xFF));
		int g = Math.round(Mth.lerp(f, (rgbA >> 8) & 0xFF, (rgbB >> 8) & 0xFF));
		int b = Math.round(Mth.lerp(f, rgbA & 0xFF, rgbB & 0xFF));
		return (r << 16) | (g << 8) | b;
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

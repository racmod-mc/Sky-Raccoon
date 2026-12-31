package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Vector3fc;

/**
 * Draws the Gemstone Powder splash text ("+X ᠅", the powder icon being U+1805) in the pink of the
 * Gemstone Powder currency when a Crystal Hollows treasure chest gives Gemstone Powder.
 */
public final class GemstonePowderHudRenderer implements HudElement {
	/** Pink of the Gemstone Powder currency in SkyBlock. */
	public static final int GEMSTONE_POWDER_RGB = 0xFF55FF;

	private final GemstonePowderManager manager;

	public GemstonePowderHudRenderer(GemstonePowderManager manager) {
		this.manager = manager;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || minecraft.font == null) {
			return;
		}
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.gemstonePowderSplash) {
			return;
		}
		Font font = minecraft.font;
		long now = System.nanoTime();
		int guiW = g.guiWidth();
		int guiH = g.guiHeight();
		if (guiW < 48 || guiH < 64) {
			return;
		}
		for (GemstonePowderManager.Splash splash : this.manager.splashes()) {
			drawSplash(g, font, minecraft.gameRenderer, splash, splash.elapsedSeconds(now), guiW, guiH);
		}
	}

	/**
	 * Draws one Gemstone Powder splash at the world position of the opened chest, projected onto the
	 * screen, like the Mithril Powder splash. The text floats one block upward and fades away.
	 */
	public static void drawSplash(GuiGraphicsExtractor g, Font font, GameRenderer renderer,
			GemstonePowderManager.Splash splash, float t, float guiW, float guiH) {
		if (splash == null) {
			return;
		}
		float duration = GemstonePowderManager.SPLASH_DURATION_SECONDS;
		if (t < 0.0F || t >= duration) {
			return;
		}
		float alpha = clamp01(t / 0.05F) * clamp01((duration - t) / 0.35F);
		if (alpha <= 0.004F) {
			return;
		}
		float hop = easeOutCubic(clamp01(t / duration));
		float sx;
		float sy;
		if (splash.anchor() != null && renderer != null) {
			Vec3 point = splash.anchor().add(0.0, 1.0 * hop, 0.0);
			// The 26.3 projection is reverse-Z: a point behind the camera gives a z between -1 and 0
			// instead of being out of range, so check that the point is in front of the camera first.
			Camera camera = renderer.mainCamera();
			Vec3 relative = point.subtract(camera.position());
			Vector3fc forward = camera.forwardVector();
			if (relative.x * forward.x() + relative.y * forward.y() + relative.z * forward.z() <= 0.0) {
				return;
			}
			Vec3 ndc = renderer.projectPointToScreen(point);
			if (ndc == null || ndc.z > 1.0 || ndc.z < -1.0) {
				return;
			}
			sx = (float) ((ndc.x * 0.5 + 0.5) * guiW);
			sy = (float) ((0.5 - ndc.y * 0.5) * guiH);
			if (sx < -80.0F || sx > guiW + 80.0F || sy < -40.0F || sy > guiH + 40.0F) {
				return;
			}
		} else {
			// Fallback when the chest block is unknown: fixed screen position.
			sx = GemstonePowderManager.SPLASH_SCREEN_X * guiW;
			sy = GemstonePowderManager.SPLASH_SCREEN_Y * guiH - 30.0F * hop;
		}
		// Fixed size: the text must never grow, whatever the time or the distance.
		float scale = 1.3F;
		String text = "+" + splash.amount() + " " + PowderMiningHudRenderer.POWDER_ICON;
		int half = font.width(text) / 2;
		int outline = ARGB.color(alpha * 0.85F, 0x000000);

		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(sx, sy);
		pose.scale(scale, scale);
		try {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					if (dx == 0 && dy == 0) {
						continue;
					}
					g.text(font, text, -half + dx, -4 + dy, outline, false);
				}
			}
			g.text(font, text, -half, -4, ARGB.color(alpha, GEMSTONE_POWDER_RGB), true);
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
}

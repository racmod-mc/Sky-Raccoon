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
 * Draws the Mithril Powder splash text ("+X ᠅", the powder icon being U+1805) that pops out of each
 * mined Mithril or Titanium block in the color of the block base amount: #294F73 for 1,
 * #29736E for 2, #297349 for 5 and #7F9BB0 for Titanium Ore.
 */
public final class PowderMiningHudRenderer implements HudElement {
	/** SkyBlock powder icon glyph (U+1805), colored like the powder. */
	public static final String POWDER_ICON = "\u1805";
	private final PowderMiningManager manager;

	public PowderMiningHudRenderer(PowderMiningManager manager) {
		this.manager = manager;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || minecraft.font == null) {
			return;
		}
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.powderMiningSplash) {
			return;
		}
		Font font = minecraft.font;
		long now = System.nanoTime();
		int guiW = g.guiWidth();
		int guiH = g.guiHeight();
		if (guiW < 48 || guiH < 64) {
			return;
		}
		for (PowderMiningManager.Splash splash : this.manager.splashes()) {
			drawSplash(g, font, minecraft.gameRenderer, splash, splash.elapsedSeconds(now), guiW, guiH);
		}
	}

	/**
	 * Draws one Mithril Powder splash at the world position of the mined block, projected onto
	 * the screen. The text pops out of the block, floats one block upward and fades away.
	 */
	public static void drawSplash(GuiGraphicsExtractor g, Font font, GameRenderer renderer,
			PowderMiningManager.Splash splash, float t, float guiW, float guiH) {
		if (splash == null) {
			return;
		}
		float duration = PowderMiningManager.SPLASH_DURATION_SECONDS;
		if (t < 0.0F || t >= duration) {
			return;
		}
		float alpha = clamp01(t / 0.05F) * clamp01((duration - t) / 0.30F);
		if (alpha <= 0.004F) {
			return;
		}
		float hop = easeOutCubic(clamp01(t / duration));
		if (splash.anchor() == null || renderer == null) {
			return;
		}
		Vec3 point = splash.anchor().add(0.0, 1.0 * hop, 0.0);
		// The 26.3 projection is reverse-Z: a block behind the camera gives a z between -1 and 0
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
		float sx = (float) ((ndc.x * 0.5 + 0.5) * guiW);
		float sy = (float) ((0.5 - ndc.y * 0.5) * guiH);
		if (sx < -80.0F || sx > guiW + 80.0F || sy < -40.0F || sy > guiH + 40.0F) {
			return;
		}
		// Fixed size: the text must never grow, whatever the time or the distance to the block.
		float scale = 1.2F;
		int rgb = splash.block().rgb();
		String text = "+" + splash.amount() + " " + POWDER_ICON;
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
			g.text(font, text, -half, -4, ARGB.color(alpha, rgb), true);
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

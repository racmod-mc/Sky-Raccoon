package com.raccoonmod.client;

import com.raccoonmod.anim.AnimationTimeline;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.util.Random;

/**
 * Draws the rare drop celebration on the HUD: a raccoon pops out of a trash can, throws the item
 * trophy high into the sky and cheers for it while it floats in a halo of rays and sparkles.
 *
 * <p>Everything is drawn in a local coordinate system (origin = bottom centre of the trash can,
 * negative Y going up, one unit ≈ one pixel of the 48x42 head art) mapped to the screen with a
 * single translate + uniform scale pose. Only the sprites, soft glow, sparkles, confetti and the
 * semi-transparent banner plaque are drawn: the game stays visible behind the whole show.</p>
 *
 * <p>The animation is a pure function of the elapsed time, the tier and the run's random seed:
 * nothing is mutated while drawing, so frames stay in sync with the sound cues scheduled by
 * {@link DropAnimationManager}.</p>
 */
public final class RaccoonHudRenderer implements HudElement {
	// ------------------------------------------------------------------ textures

	private static final Identifier TEX_HEAD = texture("raccoon_head.png");
	private static final Identifier TEX_BODY = texture("raccoon_body.png");
	private static final Identifier TEX_PAWS = texture("raccoon_paws.png");
	private static final Identifier TEX_PEEK_PAWS = texture("raccoon_peek_paws.png");
	private static final Identifier TEX_TAIL = texture("raccoon_tail.png");
	private static final Identifier TEX_CAN = texture("trash_can.png");
	private static final Identifier TEX_LID = texture("trash_lid.png");
	private static final Identifier TEX_GLOW = texture("glow.png");
	private static final Identifier TEX_RAYS = texture("rays.png");
	private static final Identifier TEX_SPARKLE = texture("sparkle.png");
	private static final Identifier TEX_SHADOW = texture("shadow.png");

	// ------------------------------------------------------------------ scene geometry (local units)

	private static final float RUMMAGE_END = AnimationTimeline.RUMMAGE_END;
	private static final float HOLD_START = AnimationTimeline.HOLD_START;
	/** Centre of the floating trophy, far above the raccoon. */
	private static final float ITEM_Y = -192.0F;
	private static final float RAYS_DIAMETER = 224.0F;
	private static final float GLOW_DIAMETER = 132.0F;
	/** Local units per GUI pixel of the 16x16 item icon. */
	private static final float ITEM_BASE_SCALE = 3.2F;
	/** How far the standing raccoon is sunk below the can rim to hide behind the can. */
	private static final float HIDE_OFFSET = 108.0F;
	/** Top edge of the trash can sprite: everything of the rig below it is clipped away. */
	private static final float CAN_RIM_Y = -64.0F;
	private static final float SHADOW_WIDTH = 124.0F;
	private static final float SHADOW_HEIGHT = 23.0F;
	/** Frame geometry of the 3D rendered sprites (see tools/generate_assets.py). */
	private static final float TAIL_X = 25.0F;
	private static final float TAIL_Y = -45.0F;
	/**
	 * Sizes of the 3D sprites as drawn, in local units. The PNGs carry a transparent margin around
	 * the artwork (see {@code tools/generate_assets.py}) so the blur of the GUI atlas cannot sample
	 * the pixels of neighbouring sprites; the margin keeps the artwork centred at the same place.
	 */
	private static final float TAIL_W = 56.0F;
	private static final float TAIL_H = 80.0F;
	private static final float HEAD_CY = -111.0F;
	private static final float HEAD_W = 72.0F;
	private static final float HEAD_H = 68.0F;
	private static final float BODY_W = 112.0F;
	private static final float BODY_H = 136.0F;
	private static final float PEEK_PAWS_W = 80.0F;
	private static final float PEEK_PAWS_H = 34.0F;
	/** Where the lid lands next to the can, and its resting tilt. */
	private static final float LID_GROUND_X = -57.0F;
	private static final float LID_GROUND_Y = -9.0F;
	private static final float LID_GROUND_ROT = -0.10F;
	private static final float LID_SEATED_Y = -72.0F;

	// ------------------------------------------------------------------ banner geometry (GUI pixels)

	/** Room for the tier label, the item name and the gold coin-value line under it. */
	private static final float BANNER_HEIGHT = 54.0F;
	/** Gold colour of the coin value shown under the item name. */
	private static final int PRICE_GOLD = 0xFFD700;
	private static final float HOTBAR_RESERVE = 26.0F;
	private static final float SCENE_HEIGHT = AnimationTimeline.SCENE_TOP + AnimationTimeline.SCENE_BOTTOM;
	private static final float MAX_HUD_SCALE = 2.2F;
	/**
	 * Free space kept below the lowest part of the show (the banner), as a fraction of the GUI height:
	 * the whole animation floats well above the hotbar, in the upper part of the screen.
	 */
	private static final float BOTTOM_MARGIN_FRACTION = 0.30F;
	/** Gap in GUI pixels between the ground line of the scene and the top of the banner plaque. */
	private static final float SCENE_BANNER_GAP = 10.0F;
	/** Free space kept above the highest part of the show (top of the rays). */
	private static final float TOP_MARGIN = 8.0F;
	/** Local bounds used for the clip while the raccoon emerges from the can (in scene units). */
	private static final int CLIP_EXTENT = 4096;
	/** Reused random source of the seeded particle effects (render thread only). */
	private static final Random EFFECT_RANDOM = new Random();

	private final DropAnimationManager manager;

	public RaccoonHudRenderer(DropAnimationManager manager) {
		this.manager = manager;
	}

	private static Identifier texture(String name) {
		return Identifier.fromNamespaceAndPath(RaccoonModClient.MOD_ID, "textures/gui/" + name);
	}

	// ------------------------------------------------------------------ entry point

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		DropAnimationManager.ActiveAnimation anim = this.manager.current();
		if (anim == null) {
			return;
		}
		long now = System.nanoTime();
		float t = anim.elapsedSeconds(now);
		float duration = anim.duration();
		if (t < 0.0F || t >= duration) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || minecraft.font == null) {
			return;
		}

		DropEvent event = anim.event();
		DropTier tier = event.tier();
		float intensity = tier.intensity();
		int primary = tier.primaryColor() & 0xFFFFFF;
		int accent = tier.accentColor() & 0xFFFFFF;
		// (frames come from the 2x rendered 3D sprites; sizes below are in local units)
		float exitStart = AnimationTimeline.exitStart(duration);
		// Short fade-out over the last instants of the show so nothing pops out abruptly.
		float globalAlpha = clamp01((duration - t) / 0.28F);
		if (globalAlpha <= 0.004F) {
			return;
		}

		int guiW = g.guiWidth();
		int guiH = g.guiHeight();
		if (guiW < 48 || guiH < 64) {
			return;
		}

		// ----- layout: the whole show (diorama above its banner) floats in the upper part of the
		// screen, at least BOTTOM_MARGIN_FRACTION of the GUI height above the bottom edge -----
		float bottomInset = Math.max(guiH * BOTTOM_MARGIN_FRACTION, HOTBAR_RESERVE);
		float bannerBottom = guiH - bottomInset;
		float bannerTop = bannerBottom - BANNER_HEIGHT;
		float ox = guiW / 2.0F;
		float oy = bannerTop - SCENE_BANNER_GAP;
		float scale = Math.min((guiW - 16.0F) / RAYS_DIAMETER, (oy - TOP_MARGIN) / SCENE_HEIGHT);
		scale = Mth.clamp(scale, 0.05F, MAX_HUD_SCALE);

		// ================================================================ timeline -> pose state
		float lidX = 0.0F;
		float lidY = LID_SEATED_Y;
		float lidRot = 0.0F;
		float itemFly = 0.0F;
		float fxPresence = 0.0F;
		boolean showRig = false;
		float rigDy = HIDE_OFFSET;
		float cheer = 0.0F;
		float peekEase = 0.0F;

		if (t < RUMMAGE_END) {
			// --- RUMMAGE: the lid pops off and hovers above the can while the raccoon peeks & digs ---
			float pop = easeOutBack(clamp01(t / 0.26F));
			lidX = 3.5F * Mth.sin(t * 5.2F) * pop;
			lidY = LID_SEATED_Y - 40.0F * pop + 3.0F * Mth.sin(t * 8.5F) * pop + 1.6F * Mth.sin(t * 15.3F + 0.7F) * pop;
			lidRot = 0.13F * Mth.sin(t * 11.0F) * pop + 0.06F * Mth.sin(t * 19.0F + 1.3F) * pop;
			peekEase = easeOutCubic(clamp01((t - 0.24F) / 0.30F));
		} else if (t < HOLD_START) {
			// --- EMERGE: raccoon bursts out of the can, lid is knocked to the ground, item launches ---
			float popAtBurst = easeOutBack(clamp01(RUMMAGE_END / 0.26F));
			float startX = 3.5F * Mth.sin(RUMMAGE_END * 5.2F) * popAtBurst;
			float startY = LID_SEATED_Y - 40.0F * popAtBurst + 3.0F * Mth.sin(RUMMAGE_END * 8.5F) * popAtBurst
					+ 1.6F * Mth.sin(RUMMAGE_END * 15.3F + 0.7F) * popAtBurst;
			float startRot = 0.13F * Mth.sin(RUMMAGE_END * 11.0F) * popAtBurst + 0.06F * Mth.sin(RUMMAGE_END * 19.0F + 1.3F) * popAtBurst;
			float air = 0.30F;
			float v = clamp01((t - RUMMAGE_END) / air);
			float vf = easeOutCubic(v);
			lidX = Mth.lerp(vf, startX, LID_GROUND_X);
			lidY = Mth.lerp(v * v, startY, LID_GROUND_Y) - 14.0F * Mth.sin((float) Math.PI * v);
			lidRot = Mth.lerp(vf, startRot, LID_GROUND_ROT) + 0.35F * Mth.sin((float) Math.PI * v) * (1.0F - 0.5F * v);
			float sinceLanded = t - (RUMMAGE_END + air);
			if (sinceLanded > 0.0F) {
				float decay = (float) Math.exp(-sinceLanded * 11.0F);
				lidY -= 4.5F * Math.abs(Mth.sin(sinceLanded * 17.0F)) * decay;
				lidRot += 0.07F * Mth.sin(sinceLanded * 21.0F) * decay;
			}

			showRig = true;
			float rise = easeOutBack(clamp01((t - RUMMAGE_END) / 0.60F));
			rigDy = HIDE_OFFSET * (1.0F - rise);
			cheer = clamp01((t - (RUMMAGE_END + 0.35F)) / 0.40F);

			itemFly = clamp01((t - (RUMMAGE_END + 0.10F)) / 0.56F);
			fxPresence = easeOutCubic(clamp01((t - (RUMMAGE_END + 0.10F)) / 0.45F));
		} else if (t < exitStart) {
			// --- HOLD: trophy pose, cheering, rays, sparkles and confetti ---
			lidX = LID_GROUND_X;
			lidY = LID_GROUND_Y;
			lidRot = LID_GROUND_ROT;
			showRig = true;
			rigDy = 0.0F;
			cheer = 1.0F;
			itemFly = 1.0F;
			fxPresence = 1.0F;
		} else {
			// --- EXIT: raccoon dives back in, lid hops back onto the can, trophy shrinks away ---
			float dive = easeInCubic(clamp01((t - exitStart) / 0.42F));
			showRig = dive < 1.0F;
			rigDy = HIDE_OFFSET * dive;
			cheer = 1.0F - clamp01((t - exitStart) / 0.18F);

			float w = clamp01((t - exitStart) / 0.50F);
			float wf = easeInOutQuad(w);
			lidX = Mth.lerp(wf, LID_GROUND_X, 0.0F);
			lidY = Mth.lerp(wf, LID_GROUND_Y, LID_SEATED_Y) - 52.0F * Mth.sin((float) Math.PI * w);
			lidRot = Mth.lerp(wf, LID_GROUND_ROT, 0.0F) + 0.30F * Mth.sin((float) Math.PI * w);
			float sinceSeated = t - (exitStart + 0.50F);
			if (sinceSeated > 0.0F) {
				float decay = (float) Math.exp(-sinceSeated * 16.0F);
				lidY -= 2.0F * Math.abs(Mth.sin(sinceSeated * 30.0F)) * decay;
				lidRot += 0.05F * Mth.sin(sinceSeated * 38.0F) * decay;
			}

			itemFly = 1.0F;
			fxPresence = 1.0F - clamp01((t - exitStart - 0.06F) / 0.36F);
		}

		// ----- item trophy pose (sky) -----
		float itemCx = 0.0F;
		float itemCy = ITEM_Y;
		float itemTilt = 0.0F;
		float itemScale = 0.0F;
		if (itemFly > 0.0F) {
			float pop = easeOutBack(itemFly);
			itemCx = 10.0F * Mth.sin((float) Math.PI * itemFly) * (1.0F - itemFly);
			itemCy = Mth.lerp(Mth.clamp(pop, 0.0F, 1.15F), -58.0F, ITEM_Y);
			itemScale = ITEM_BASE_SCALE * Mth.clamp(0.22F + 0.78F * pop, 0.0F, 1.285F);
			itemTilt = (1.0F - itemFly) * Mth.TWO_PI;
			if (t >= HOLD_START) {
				float holdTime = t - HOLD_START;
				itemCy += 5.5F * Mth.sin(holdTime * 2.2F);
				itemTilt += 0.10F * Mth.sin(holdTime * 2.0F);
				itemScale *= 1.0F + 0.035F * Mth.sin(holdTime * 3.1F);
			}
			if (t >= exitStart) {
				float ex = clamp01((t - exitStart) / 0.50F);
				itemCy -= 40.0F * easeOutCubic(ex);
				itemTilt += ex * 2.4F;
				float shrink = clamp01((t - exitStart - 0.03F) / 0.40F);
				itemScale *= 1.0F - easeInCubic(shrink);
			}
		}
		boolean itemVisible = itemFly > 0.0F && itemScale > 0.02F;
		float fxVisible = itemVisible ? fxPresence * globalAlpha : 0.0F;

		// ================================================================ scene (local units)
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(ox, oy);
		pose.scale(scale, scale);

		try {
			// ground shadow under the can
			drawSprite(g, pose, TEX_SHADOW, 0.0F, 6.0F, SHADOW_WIDTH, SHADOW_HEIGHT, 0.0F, ARGB.color(0.55F * globalAlpha, 0xFFFFFF));

			// --- sky backdrop around the trophy: tinted rays, soft glow, big twinkling star ---
			if (fxVisible > 0.004F) {
				int rayRgb = raysTint(tier, t);
				float rayPulse = 0.46F + 0.10F * Mth.sin(t * 2.4F);
				drawSprite(g, pose, TEX_RAYS, itemCx, itemCy, RAYS_DIAMETER, RAYS_DIAMETER, 0.30F * t + 0.4F,
						ARGB.color(Mth.clamp(rayPulse * fxVisible, 0.0F, 1.0F), rayRgb));

				int glowRgb = glowTint(tier, t);
				float glowPulse = 0.70F + 0.12F * Mth.sin(t * 3.3F + 1.0F);
				float glowSize = GLOW_DIAMETER * (1.0F + 0.05F * Mth.sin(t * 3.3F));
				drawSprite(g, pose, TEX_GLOW, itemCx, itemCy, glowSize, glowSize, 0.0F,
						ARGB.color(Mth.clamp(glowPulse * fxVisible, 0.0F, 1.0F), glowRgb));

				int starRgb = starTint(tier, t, accent);
				float starSize = 54.0F + 8.0F * Math.abs(Mth.sin(t * 3.2F));
				drawSprite(g, pose, TEX_SPARKLE, itemCx, itemCy, starSize, starSize, 0.22F * Mth.sin(t * 1.7F),
						ARGB.color(0.85F * fxVisible, starRgb));
			}

			// --- standing raccoon rig (behind the can, clipped above the rim while it emerges/dives) ---
			if (showRig) {
				// GuiGraphicsExtractor.enableScissor transforms its rectangle by the current pose, so the
				// clip is given in scene (local) units: everything above the rim, full width.
				g.enableScissor(-CLIP_EXTENT, -CLIP_EXTENT, CLIP_EXTENT, Mth.floor(CAN_RIM_Y));
				float bodyDy = cheer * 1.8F * Mth.sin(t * 2.7F);
				float headBob = cheer * 0.8F * Mth.sin(t * 2.7F + 0.5F);
				float headRot = cheer * 0.035F * Mth.sin(t * 3.1F);
				float pawsDy = -1.6F * cheer * (0.5F - 0.5F * Mth.cos(t * 5.4F));
				float pawsRot = cheer * 0.025F * Mth.sin(t * 5.4F);
				float tailRot = cheer * (0.11F * Mth.sin(t * 4.6F) + 0.035F * Mth.sin(t * 7.7F))
						+ (1.0F - cheer) * 0.05F * Mth.sin(t * 9.0F);
				drawSprite(g, pose, TEX_TAIL, TAIL_X, TAIL_Y + rigDy + bodyDy, TAIL_W, TAIL_H, tailRot,
						ARGB.color(globalAlpha, 0xFFFFFF));
				drawSprite(g, pose, TEX_BODY, 0.0F, -94.0F + rigDy + bodyDy, BODY_W, BODY_H, 0.0F,
						ARGB.color(globalAlpha, 0xFFFFFF));
				drawSprite(g, pose, TEX_HEAD, 0.0F, HEAD_CY + rigDy + bodyDy + headBob, HEAD_W, HEAD_H, headRot,
						ARGB.color(globalAlpha, 0xFFFFFF));
				drawSprite(g, pose, TEX_PAWS, 0.0F, -94.0F + rigDy + bodyDy + pawsDy, BODY_W, BODY_H, pawsRot,
						ARGB.color(globalAlpha, 0xFFFFFF));
				g.disableScissor();
			}

			// --- RUMMAGE peek: head peeking over the rim, hidden below by the can drawn next ---
			if (t < RUMMAGE_END && peekEase > 0.0F) {
				float peekX = 4.5F * Mth.sin(t * 7.0F) * peekEase;
				float peekY = Mth.lerp(peekEase, -50.0F, -69.0F)
						- 3.2F * (0.5F - 0.5F * Mth.cos(t * 6.2F)) * peekEase
						+ 1.2F * Mth.sin(t * 10.5F) * peekEase;
				float peekRot = (0.11F * Mth.sin(t * 7.3F) + 0.05F * Mth.sin(t * 13.1F)) * peekEase;
				// The head is wider than the can: clip it at the rim line (local units, same as the
				// standing rig) so nothing of the raccoon shows beside or below the can while hidden.
				g.enableScissor(-CLIP_EXTENT, -CLIP_EXTENT, CLIP_EXTENT, Mth.floor(CAN_RIM_Y));
				drawSprite(g, pose, TEX_HEAD, peekX, peekY, HEAD_W, HEAD_H, peekRot, ARGB.color(globalAlpha, 0xFFFFFF));
				g.disableScissor();
			}

			// --- trash can (64 px wide sprite: the 56 px body plus room for both side handles) ---
			drawSprite(g, pose, TEX_CAN, 0.0F, -32.0F, 64.0F, 64.0F, 0.0F, ARGB.color(globalAlpha, 0xFFFFFF));

			// --- RUMMAGE peek: fuzzy paws gripping the rim, in front of the can ---
			if (t < RUMMAGE_END) {
				float pawEase = easeOutCubic(clamp01((t - 0.40F) / 0.18F));
				if (pawEase > 0.0F) {
					float pawX = 2.0F * Mth.sin(t * 10.0F) * pawEase;
					float pawY = Mth.lerp(pawEase, -56.0F, -63.0F) + 1.3F * Mth.sin(t * 12.4F + 0.8F) * pawEase;
					float pawRot = 0.035F * Mth.sin(t * 8.7F) * pawEase;
					drawSprite(g, pose, TEX_PEEK_PAWS, pawX, pawY, PEEK_PAWS_W, PEEK_PAWS_H, pawRot, ARGB.color(globalAlpha, 0xFFFFFF));
				}
			}

			// --- trash lid (hovering, resting on the ground, flying back onto the can) ---
			drawSprite(g, pose, TEX_LID, lidX, lidY, 64.0F, 24.0F, lidRot, ARGB.color(globalAlpha, 0xFFFFFF));

			// --- the floating trophy itself ---
			if (itemVisible) {
				ItemStack icon = anim.icon();
				pose.pushMatrix();
				pose.translate(itemCx, itemCy);
				pose.rotate(itemTilt);
				pose.scale(itemScale, itemScale);
				g.item(icon, -8, -8);
				pose.popMatrix();
			}

			// --- orbiting sparkles around the trophy ---
			if (fxVisible > 0.004F) {
				drawOrbitingSparkles(g, pose, itemCx, itemCy, t, fxVisible, intensity, anim.seed(), accent);
			}

			// --- confetti bursting from the trophy during the hold ---
			if (t > HOLD_START) {
				drawConfetti(g, pose, t, intensity, anim.seed(), primary, accent, globalAlpha);
			}
		} finally {
			pose.popMatrix();
		}

		// ================================================================ banner plaque (GUI pixels)
		float bannerIn = easeOutCubic(clamp01((t - HOLD_START) / 0.28F));
		float bannerOut = clamp01((t - exitStart) / 0.35F);
		float bannerAlpha = bannerIn * (1.0F - bannerOut) * globalAlpha;
		if (bannerAlpha > 0.004F) {
			drawBanner(g, minecraft.font, event, tier, anim.price(), ox, bannerTop, guiW, bannerIn, bannerOut, bannerAlpha);
		}
	}

	// ------------------------------------------------------------------ banner

	private static void drawBanner(GuiGraphicsExtractor g, Font font, DropEvent event, DropTier tier,
			ItemPrice price, float ox, float bannerTop, int guiW, float bannerIn, float bannerOut, float alpha) {
		String label = tier.label();
		String name = event.displayName();
		String priceText = price == null ? null : price.formattedCoins();
		float maxPlateW = Math.max(120.0F, guiW - 16.0F);
		float maxTextW = maxPlateW - 40.0F;

		float labelScale = Math.min(1.5F, Math.max(0.8F, maxTextW / Math.max(1, font.width(label))));
		float labelW = font.width(label) * labelScale;

		float nameScale = 1.0F;
		String nameText = name;
		float nameW = font.width(nameText);
		if (nameW > maxTextW) {
			nameScale = Math.max(0.8F, maxTextW / nameW);
			if (nameW * nameScale > maxTextW) {
				int allowed = Math.max(8, (int) (maxTextW / nameScale) - font.width("..."));
				nameText = font.plainSubstrByWidth(nameText, allowed) + "...";
				nameW = font.width(nameText);
			}
		}
		float priceScale = 1.0F;
		float priceW = 0.0F;
		if (priceText != null) {
			priceW = font.width(priceText);
			if (priceW > maxTextW) {
				priceScale = Math.max(0.8F, maxTextW / priceW);
			}
		}
		float contentW = Math.max(labelW, Math.max(nameW * nameScale, priceW * priceScale));
		float plateW = Mth.clamp(contentW + 40.0F, 170.0F, maxPlateW);

		// slides up from behind the hotbar while fading in, drifts up a bit on the way out
		float top = bannerTop + (1.0F - bannerIn) * 10.0F - bannerOut * 6.0F;
		float bottom = top + BANNER_HEIGHT;
		int x0 = Math.round(ox - plateW / 2.0F);
		int x1 = Math.round(ox + plateW / 2.0F);
		int y0 = Math.round(top);
		int y1 = Math.round(bottom);

		int borderCol = ARGB.color(alpha * 0.92F, tier.primaryColor() & 0xFFFFFF);
		int innerCol = ARGB.color(alpha * 0.74F, 0x0C0E1A);
		int accentCol = ARGB.color(alpha * 0.55F, tier.accentColor() & 0xFFFFFF);

		g.fill(x0, y0, x1, y1, borderCol);
		g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, innerCol);
		// soft inner highlight line at the top for a bit of depth
		g.fill(x0 + 2, y0 + 2, x1 - 2, y0 + 3, ARGB.color(alpha * 0.10F, 0xFFFFFF));

		int primary = tier.primaryColor() & 0xFFFFFF;
		int labelRgb = isDark(primary) ? (tier.accentColor() & 0xFFFFFF) : lerpColor(primary, 0xFFFFFF, 0.14F);
		Matrix3x2fStack pose = g.pose();

		// label ("CRAZY RARE DROP!"...)
		pose.pushMatrix();
		pose.translate(ox, top + 6.0F);
		pose.scale(labelScale, labelScale);
		g.centeredText(font, label, 0, 0, ARGB.color(alpha, labelRgb));
		pose.popMatrix();

		// little divider
		float dividerY = top + 6.0F + 9.0F * labelScale + 3.0F;
		g.fill(Math.round(ox - 22.0F), Math.round(dividerY), Math.round(ox + 22.0F), Math.round(dividerY) + 1, accentCol);

		// item name
		float nameTop = dividerY + 4.0F;
		pose.pushMatrix();
		pose.translate(ox, nameTop);
		pose.scale(nameScale, nameScale);
		g.centeredText(font, nameText, 0, 0, ARGB.color(alpha, 0xFFF6EE));
		pose.popMatrix();

		// coin value, in gold under the item name (omitted when the item has no known price)
		if (priceText != null) {
			pose.pushMatrix();
			pose.translate(ox, nameTop + 12.0F);
			pose.scale(priceScale, priceScale);
			g.centeredText(font, priceText, 0, 0, ARGB.color(alpha, PRICE_GOLD));
			pose.popMatrix();
		}
	}

	// ------------------------------------------------------------------ effects

	private static void drawOrbitingSparkles(GuiGraphicsExtractor g, Matrix3x2fStack pose, float itemX, float itemY,
			float t, float alphaBase, float intensity, long seed, int accent) {
		int count = 6 + Math.round(5.0F * intensity);
		Random rnd = EFFECT_RANDOM;
		rnd.setSeed(seed ^ 0x5A17C1E5L);
		for (int i = 0; i < count; i++) {
			float radius = 58.0F + rnd.nextFloat() * 52.0F;
			float angle0 = rnd.nextFloat() * Mth.TWO_PI;
			float dir = rnd.nextBoolean() ? 1.0F : -1.0F;
			float speed = dir * (0.35F + rnd.nextFloat() * 0.7F);
			float twinkle = 2.0F + rnd.nextFloat() * 2.6F;
			float phase = rnd.nextFloat() * Mth.TWO_PI;
			float size = 9.0F + rnd.nextFloat() * 8.0F;
			float flat = 0.58F + rnd.nextFloat() * 0.22F;

			float tw = Math.abs(Mth.sin(t * twinkle + phase));
			float alpha = alphaBase * (0.28F + 0.72F * tw);
			if (alpha <= 0.004F) {
				continue;
			}
			float ang = angle0 + speed * t;
			float sx = itemX + Mth.cos(ang) * radius;
			float sy = itemY + Mth.sin(ang) * radius * flat;
			int rgb = lerpColor(0xFFF7E6, accent, 0.55F);
			drawSprite(g, pose, TEX_SPARKLE, sx, sy, size, size, t * dir * 1.1F, ARGB.color(alpha, rgb));
		}
	}

	private static void drawConfetti(GuiGraphicsExtractor g, Matrix3x2fStack pose, float t, float intensity, long seed,
			int primary, int accent, float globalAlpha) {
		float sinceHold = t - HOLD_START;
		if (sinceHold <= 0.0F) {
			return;
		}
		int count = 10 + Math.round(12.0F * intensity);
		Random rnd = EFFECT_RANDOM;
		rnd.setSeed(seed ^ 0x0C0FFE77L);
		int[] palette = { primary, accent, 0xFFF4E8, 0xFFE066, 0xFFFFFF };
		for (int i = 0; i < count; i++) {
			float delay = rnd.nextFloat() * 0.85F;
			float angle = -2.55F + rnd.nextFloat() * 1.95F;          // upper half burst
			float speed = 55.0F + rnd.nextFloat() * 95.0F;
			float life = 1.25F + rnd.nextFloat() * 0.65F;
			int halfW = 2 + rnd.nextInt(3);                           // local units
			int halfH = 1 + rnd.nextInt(2);
			float rot0 = rnd.nextFloat() * Mth.TWO_PI;
			float spin = (rnd.nextFloat() * 2.0F - 1.0F) * 9.0F;
			int rgb = palette[rnd.nextInt(palette.length)] & 0xFFFFFF;
			float startX = (rnd.nextFloat() * 2.0F - 1.0F) * 14.0F;
			float startY = ITEM_Y + 8.0F + rnd.nextFloat() * 18.0F;

			float tau = sinceHold - delay;
			if (tau <= 0.0F || tau >= life) {
				continue;
			}
			float x = startX + Mth.cos(angle) * speed * tau;
			float y = startY + Mth.sin(angle) * speed * tau + 0.5F * 165.0F * tau * tau;
			float fade = tau < life - 0.45F ? 1.0F : (life - tau) / 0.45F;
			float alpha = fade * globalAlpha;
			if (alpha <= 0.01F) {
				continue;
			}
			pose.pushMatrix();
			pose.translate(x, y);
			pose.rotate(rot0 + spin * tau);
			g.fill(-halfW, -halfH, halfW, halfH, ARGB.color(alpha, rgb));
			pose.popMatrix();
		}
	}

	// ------------------------------------------------------------------ tints

	private static int raysTint(DropTier tier, float t) {
		if (tier == DropTier.DYE) {
			return Mth.hsvToRgb((t * 0.16F) % 1.0F, 0.78F, 1.0F) & 0xFFFFFF;
		}
		return tier.primaryColor() & 0xFFFFFF;
	}

	private static int glowTint(DropTier tier, float t) {
		if (tier == DropTier.DYE) {
			return Mth.hsvToRgb((t * 0.16F + 0.33F) % 1.0F, 0.42F, 1.0F) & 0xFFFFFF;
		}
		return lerpColor(0xFFFFFF, tier.accentColor() & 0xFFFFFF, 0.35F);
	}

	private static int starTint(DropTier tier, float t, int accent) {
		if (tier == DropTier.DYE) {
			return Mth.hsvToRgb((t * 0.16F + 0.66F) % 1.0F, 0.62F, 1.0F) & 0xFFFFFF;
		}
		return lerpColor(0xFFFFFF, accent, 0.55F);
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

	// ------------------------------------------------------------------ drawing helpers

	/** Draws a texture centred on (cx, cy) in the current local pose, optionally rotated. */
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

	// ------------------------------------------------------------------ easing

	private static float clamp01(float v) {
		return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
	}

	private static float easeOutCubic(float x) {
		float f = 1.0F - clamp01(x);
		return 1.0F - f * f * f;
	}

	private static float easeInCubic(float x) {
		float f = clamp01(x);
		return f * f * f;
	}

	private static float easeInOutQuad(float x) {
		float f = clamp01(x);
		return f < 0.5F ? 2.0F * f * f : 1.0F - 2.0F * (1.0F - f) * (1.0F - f);
	}

	private static float easeOutBack(float x) {
		float f = clamp01(x);
		float c1 = 1.70158F;
		float c3 = c1 + 1.0F;
		float g = f - 1.0F;
		return 1.0F + c3 * g * g * g + c1 * g * g;
	}
}

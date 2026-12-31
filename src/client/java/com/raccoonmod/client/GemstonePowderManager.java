package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.powder.GemstonePowderBoosts;
import com.raccoonmod.powder.GemstonePowderCalculator;
import com.raccoonmod.powder.HeldGemstoneDrill;
import com.raccoonmod.powder.PowderBoostState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

/**
 * Owns the Gemstone Powder splash texts shown when a Crystal Hollows treasure chest (dug chest or
 * loot chest) gives Gemstone Powder. The amount from the chat reward line is the base amount;
 * the splash shows it with the player's Powder bonuses applied.
 */
public final class GemstonePowderManager {
	/** How long a Gemstone Powder splash text stays visible. */
	public static final float SPLASH_DURATION_SECONDS = 1.6F;
	private static final int MAX_SPLASHES = 4;
	/** Fallback screen position of the splash (fraction of the GUI size) when the chest block is unknown. */
	public static final float SPLASH_SCREEN_X = 0.5F;
	public static final float SPLASH_SCREEN_Y = 0.42F;

	private final Supplier<RaccoonConfig> config;
	private final Supplier<PowderBoostState> autoBoosts;
	private final List<Splash> splashes = new ArrayList<>();
	private volatile HeldGemstoneDrill heldDrill = HeldGemstoneDrill.NONE;

	public GemstonePowderManager(Supplier<RaccoonConfig> config, Supplier<PowderBoostState> autoBoosts) {
		this.config = config;
		this.autoBoosts = autoBoosts;
	}

	/** Stores the Gemstone Powder bonuses of the drill the player is holding. */
	public void setHeldDrill(HeldGemstoneDrill drill) {
		this.heldDrill = drill == null ? HeldGemstoneDrill.NONE : drill;
	}

	/** Gemstone Powder bonuses of the currently held gemstone drill. */
	public HeldGemstoneDrill heldDrill() {
		return this.heldDrill;
	}

	/**
	 * Called when a treasure chest reward line gives {@code basePowder} Gemstone Powder.
	 * {@code anchor} is the world position of the opened chest, or {@code null} if unknown.
	 */
	public void onChestPowder(long basePowder, Vec3 anchor) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || !settings.gemstonePowderSplash || basePowder <= 0L) {
			return;
		}
		HeldGemstoneDrill drill = this.heldDrill;
		PowderBoostState state = this.autoBoosts == null ? null : this.autoBoosts.get();
		if (state == null) {
			state = PowderBoostState.EMPTY;
		}
		GemstonePowderBoosts boosts = new GemstonePowderBoosts(
				state.powderBuffLevel(),
				state.gemstoneAccessoryPercent(),
				drill.drillPercent(),
				drill.omelettePercent(),
				drill.blueCheeseOmelette(),
				state.scathaPercent(),
				state.doublePowder());
		int amount = GemstonePowderCalculator.gain(basePowder, boosts);
		if (amount <= 0) {
			return;
		}
		if (this.splashes.size() >= MAX_SPLASHES) {
			this.splashes.remove(0);
		}
		this.splashes.add(new Splash(amount, System.nanoTime(), anchor));
	}

	/** Drops the expired splash texts. */
	public void tick() {
		if (this.splashes.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		Iterator<Splash> it = this.splashes.iterator();
		while (it.hasNext()) {
			if (it.next().elapsedSeconds(now) >= SPLASH_DURATION_SECONDS) {
				it.remove();
			}
		}
	}

	/** Forgets the held drill and the splash texts (called when the player leaves the world). */
	public void clear() {
		this.splashes.clear();
		this.heldDrill = HeldGemstoneDrill.NONE;
	}

	/** Splash texts currently playing. */
	public List<Splash> splashes() {
		return Collections.unmodifiableList(this.splashes);
	}

	/** One running Gemstone Powder splash text, anchored at the opened chest. */
	public static final class Splash {
		private final int amount;
		private final long startNanos;
		private final Vec3 anchor;

		private Splash(int amount, long startNanos, Vec3 anchor) {
			this.amount = amount;
			this.startNanos = startNanos;
			this.anchor = anchor;
		}

		/** Gemstone Powder gained from the treasure chest. */
		public int amount() {
			return this.amount;
		}

		/** World position of the opened chest, or {@code null} when unknown. */
		public Vec3 anchor() {
			return this.anchor;
		}

		/** Seconds elapsed since the splash started. */
		public float elapsedSeconds(long nowNanos) {
			return Math.max(0.0F, (nowNanos - this.startNanos) / 1_000_000_000.0F);
		}
	}
}

package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.powder.DimensionalArmorParser;
import com.raccoonmod.powder.HeldDrill;
import com.raccoonmod.powder.MithrilBlock;
import com.raccoonmod.powder.MithrilPowderCalculator;
import com.raccoonmod.powder.PowderBoostState;
import com.raccoonmod.powder.PowderBoosts;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Owns the Mithril Powder splash texts. Every Mithril block the player mines (Cyan Hardened
 * Clay, Gray Wool, Prismarine, Prismarine Bricks, Dark Prismarine, Light Blue Wool), including
 * the blocks broken by the player's own Mining Spread, pops a splash showing the Mithril Powder
 * gained from it with the current bonuses. Blocks broken by other players do not pop a splash.
 * Titanium Ore (Polished Diorite) pops a splash of +10 Mithril Powder per worn Dimensional armor
 * piece (up to +40 with 4 pieces).
 */
public final class PowderMiningManager {
	/** How long a Mithril Powder splash text stays visible. */
	public static final float SPLASH_DURATION_SECONDS = 1.25F;
	private static final int MAX_SPLASHES = 16;

	private final Supplier<RaccoonConfig> config;
	private final Supplier<PowderBoostState> autoBoosts;
	private final List<Splash> splashes = new ArrayList<>();
	private final Random random = new Random();
	private volatile HeldDrill heldDrill = HeldDrill.NONE;
	/** Worn armor pieces reforged to Dimensional (0 to 4), for the Titanium splash. */
	private volatile int dimensionalArmorPieces;

	public PowderMiningManager(Supplier<RaccoonConfig> config, Supplier<PowderBoostState> autoBoosts) {
		this.config = config;
		this.autoBoosts = autoBoosts;
	}

	/** Returns the Mithril block type of this block state, or {@code null} for other blocks. */
	public static MithrilBlock mithrilBlock(BlockState state) {
		if (state == null) {
			return null;
		}
		Block block = state.getBlock();
		if (block == Blocks.DYED_TERRACOTTA.cyan() || block == Blocks.WOOL.gray()) {
			return MithrilBlock.ONE;
		}
		if (block == Blocks.PRISMARINE || block == Blocks.PRISMARINE_BRICKS || block == Blocks.DARK_PRISMARINE) {
			return MithrilBlock.TWO;
		}
		if (block == Blocks.WOOL.lightBlue()) {
			return MithrilBlock.FIVE;
		}
		return null;
	}

	/** Returns the tracked block type (Mithril or Titanium Ore), or {@code null} for other blocks. */
	public static MithrilBlock powderBlock(BlockState state) {
		if (state == null) {
			return null;
		}
		if (state.getBlock() == Blocks.POLISHED_DIORITE) {
			return MithrilBlock.TITANIUM;
		}
		return mithrilBlock(state);
	}

	/** Stores how many worn armor pieces have the Dimensional reforge. */
	public void setDimensionalArmorPieces(int pieces) {
		this.dimensionalArmorPieces = Math.max(0, Math.min(DimensionalArmorParser.MAX_PIECES, pieces));
	}

	/** Worn armor pieces reforged to Dimensional (0 to 4). */
	public int dimensionalArmorPieces() {
		return this.dimensionalArmorPieces;
	}

	/** Stores the Mithril Powder bonuses of the drill the player is holding. */
	public void setHeldDrill(HeldDrill drill) {
		this.heldDrill = drill == null ? HeldDrill.NONE : drill;
	}

	/** Mithril Powder bonuses of the currently held drill. */
	public HeldDrill heldDrill() {
		return this.heldDrill;
	}

	/** Called when the local player mined a Mithril block or Titanium Ore: starts its splash. */
	public void onBlockBroken(MithrilBlock block, BlockPos pos) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || !settings.powderMiningSplash || block == null || pos == null) {
			return;
		}
		HeldDrill drill = this.heldDrill;
		PowderBoostState state = this.autoBoosts == null ? null : this.autoBoosts.get();
		if (state == null) {
			state = PowderBoostState.EMPTY;
		}
		PowderBoosts boosts = new PowderBoosts(
				state.coreOfTheMountain4(),
				state.powderBuffLevel(),
				state.mithrilAccessoryPercent(),
				drill.drillPercent(),
				drill.spicyOmelette(),
				drill.blueCheeseOmelette(),
				state.powderPie(),
				state.skyMall(),
				0.0,
				false,
				0.0,
				false,
				0.0,
				state.doublePowder(),
				false);
		int amount = block == MithrilBlock.TITANIUM
				? MithrilPowderCalculator.dimensionalGain(this.dimensionalArmorPieces, boosts)
				: MithrilPowderCalculator.gain(block, boosts);
		if (amount <= 0) {
			return;
		}
		long now = System.nanoTime();
		if (this.splashes.size() >= MAX_SPLASHES) {
			this.splashes.remove(0);
		}
		this.splashes.add(new Splash(block, amount, now, this.anchor(pos)));
	}

	/** World position the splash starts from: the broken block, with a small random offset. */
	private Vec3 anchor(BlockPos pos) {
		return Vec3.atCenterOf(pos).add(
				(this.random.nextDouble() - 0.5) * 0.6,
				0.15 + this.random.nextDouble() * 0.3,
				(this.random.nextDouble() - 0.5) * 0.6);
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

	/** Forgets the held drill, the armor pieces and the splash texts (called when leaving the world). */
	public void clear() {
		this.splashes.clear();
		this.heldDrill = HeldDrill.NONE;
		this.dimensionalArmorPieces = 0;
	}

	/** Splash texts currently playing. */
	public List<Splash> splashes() {
		return Collections.unmodifiableList(this.splashes);
	}

	/** One running Mithril Powder splash text, anchored at the mined block. */
	public static final class Splash {
		private final MithrilBlock block;
		private final int amount;
		private final long startNanos;
		private final Vec3 anchor;

		private Splash(MithrilBlock block, int amount, long startNanos, Vec3 anchor) {
			this.block = block;
			this.amount = amount;
			this.startNanos = startNanos;
			this.anchor = anchor;
		}

		/** Mithril block that was mined; its base amount picks the splash color. */
		public MithrilBlock block() {
			return this.block;
		}

		/** Mithril Powder gained from this block. */
		public int amount() {
			return this.amount;
		}

		/** World position where the splash starts (center of the broken Mithril block). */
		public Vec3 anchor() {
			return this.anchor;
		}

		/** Seconds elapsed since the splash started. */
		public float elapsedSeconds(long nowNanos) {
			return Math.max(0.0F, (nowNanos - this.startNanos) / 1_000_000_000.0F);
		}
	}
}

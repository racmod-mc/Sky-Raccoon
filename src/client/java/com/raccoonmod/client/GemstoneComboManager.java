package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.gemstone.GemstoneComboState;
import com.raccoonmod.gemstone.GemstoneSplash;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Owns the running gemstone combo and the Pristine splash texts. Every broken gemstone block
 * (stained glass block or pane) counts, whatever the area.
 */
public final class GemstoneComboManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("raccoonmod");
	/** How long a Pristine splash text stays visible after the chat message arrives. */
	public static final float SPLASH_DURATION_SECONDS = 1.25F;
	/** A Pristine chat message waits this many seconds for its block break before it is dropped. */
	private static final float PRISTINE_WAIT_SECONDS = 0.6F;
	/** A detected break is used right away by a Pristine message only when it is this recent (seconds). */
	private static final float PRISTINE_RECENT_BREAK_SECONDS = 0.15F;
	private static final int MAX_SPLASHES = 8;
	/** How long the menu's Test button plays the fake combo and splash, in seconds. */
	public static final float TEST_DURATION_SECONDS = 3.5F;
	/** Highest combo count shown by the test. */
	private static final int TEST_COMBO_MAX = 10;
	/** Seconds between two fake block breaks of the test. */
	private static final float TEST_BREAK_INTERVAL = 0.25F;

	private final Supplier<RaccoonConfig> config;
	private final GemstoneComboState state = new GemstoneComboState();
	private final List<Splash> splashes = new ArrayList<>();
	private final Random random = new Random();
	private volatile String area = "";
	private BlockPos lastGemstonePos;
	private long lastGemstoneNanos;
	private boolean testActive;
	private long testStartNanos;
	private boolean testSplashShown;
	private boolean lastBreakUsed;
	private int pendingPristineCount;
	private long pendingPristineNanos;

	public GemstoneComboManager(Supplier<RaccoonConfig> config) {
		this.config = config;
	}

	/** Stores the current SkyBlock area, read from the "Area:" entry of the tab list. */
	public void setArea(String area) {
		if (area != null && !area.isEmpty()) {
			this.area = area;
		}
	}

	/** Current SkyBlock area name read from the tab list. */
	public String area() {
		return this.area;
	}

	/** True when the block is a gemstone block (stained glass block or pane used by SkyBlock). */
	public static boolean isGemstoneBlock(BlockState blockState) {
		if (blockState == null) {
			return false;
		}
		return blockState.getBlock() instanceof StainedGlassBlock
				|| blockState.getBlock() instanceof StainedGlassPaneBlock;
	}

	/** Called when a gemstone block the player mined disappeared, with the block and its position. */
	public void onBlockBroken(BlockState blockState, BlockPos pos) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || !settings.gemstoneCombo) {
			return;
		}
		if (!isGemstoneBlock(blockState)) {
			return;
		}
		long now = System.nanoTime();
		int combo = this.state.registerBreak(now);
		if (combo == 1) {
			LOGGER.info("[raccoonmod] Gemstone combo started (area: {})", this.area.isEmpty() ? "unknown" : this.area);
		}
		if (pos != null) {
			this.lastGemstonePos = pos.immutable();
			this.lastGemstoneNanos = now;
			this.lastBreakUsed = false;
			// A Pristine message can arrive a few milliseconds before or after the block disappears.
			if (this.pendingPristineCount > 0 && this.pendingAgeSeconds(now) <= PRISTINE_WAIT_SECONDS) {
				int count = this.pendingPristineCount;
				this.pendingPristineCount = 0;
				this.lastBreakUsed = true;
				this.spawnSplash(count, this.lastGemstonePos, now);
			}
		}
	}

	/** Called for each Pristine chat message; starts a splash text at the gemstone block just broken. */
	public boolean onPristine(int flawedGemstones) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || !settings.gemstoneCombo || !settings.gemstoneSplash || flawedGemstones <= 0) {
			return false;
		}
		long now = System.nanoTime();
		if (this.lastGemstonePos != null && !this.lastBreakUsed
				&& secondsSince(this.lastGemstoneNanos, now) <= PRISTINE_RECENT_BREAK_SECONDS) {
			// The block break was already seen: splash right away.
			this.lastBreakUsed = true;
			this.spawnSplash(flawedGemstones, this.lastGemstonePos, now);
			return true;
		}
		// The chat message came first: wait a moment for the block break it belongs to.
		this.pendingPristineCount = flawedGemstones;
		this.pendingPristineNanos = now;
		return true;
	}

	private void spawnSplash(int flawedGemstones, BlockPos pos, long nowNanos) {
		if (this.splashes.size() >= MAX_SPLASHES) {
			this.splashes.remove(0);
		}
		this.splashes.add(Splash.atWorld(GemstoneSplash.forCount(flawedGemstones), flawedGemstones, nowNanos,
				this.splashAnchor(pos)));
	}

	private float pendingAgeSeconds(long nowNanos) {
		return secondsSince(this.pendingPristineNanos, nowNanos);
	}

	private static float secondsSince(long startNanos, long nowNanos) {
		return Math.max(0.0F, (nowNanos - startNanos) / 1_000_000_000.0F);
	}

	/** Starts the menu's Test: a fake combo that climbs to 10, then a Perfect Pristine splash. */
	public void triggerTest() {
		this.testActive = true;
		this.testStartNanos = System.nanoTime();
		this.testSplashShown = false;
		this.splashes.clear();
	}

	/** True while the menu's Test is playing. */
	public boolean isTesting() {
		return this.testActive;
	}

	private float testElapsedSeconds() {
		return Math.max(0.0F, (System.nanoTime() - this.testStartNanos) / 1_000_000_000.0F);
	}

	private static int testCombo(float elapsed) {
		return Math.min(TEST_COMBO_MAX, 1 + (int) (elapsed / TEST_BREAK_INTERVAL));
	}

	private static float testProgress(float elapsed) {
		float climbEnd = TEST_COMBO_MAX * TEST_BREAK_INTERVAL;
		if (elapsed < climbEnd) {
			return 1.0F - 0.20F * ((elapsed % TEST_BREAK_INTERVAL) / TEST_BREAK_INTERVAL);
		}
		float drain = TEST_DURATION_SECONDS - climbEnd;
		return Math.max(0.0F, 1.0F - (elapsed - climbEnd) / drain);
	}

	/** World position the splash starts from: the broken block, with a small random offset. */
	private Vec3 splashAnchor(BlockPos pos) {
		return Vec3.atCenterOf(pos).add(
				(this.random.nextDouble() - 0.5) * 0.6,
				0.15 + this.random.nextDouble() * 0.3,
				(this.random.nextDouble() - 0.5) * 0.6);
	}

	/** Drops the finished combo and expired splash texts. */
	public void tick() {
		long now = System.nanoTime();
		if (!this.state.isActive(now)) {
			this.state.reset();
		}
		if (this.testActive) {
			float elapsed = Math.max(0.0F, (now - this.testStartNanos) / 1_000_000_000.0F);
			if (elapsed >= TEST_DURATION_SECONDS) {
				this.testActive = false;
			} else if (!this.testSplashShown && elapsed >= 0.9F) {
				this.testSplashShown = true;
				this.splashes.add(Splash.onScreen(GemstoneSplash.PERFECT, 128, now, 0.5F, 0.56F));
			}
		}
		if (this.pendingPristineCount > 0 && this.pendingAgeSeconds(now) > PRISTINE_WAIT_SECONDS) {
			this.pendingPristineCount = 0;
		}
		if (!this.splashes.isEmpty()) {
			this.splashes.removeIf(splash -> splash.elapsedSeconds(System.nanoTime()) >= SPLASH_DURATION_SECONDS);
		}
	}

	/** Forgets the area, combo and splash texts (called when the player leaves the world). */
	public void clear() {
		this.area = "";
		this.state.reset();
		this.splashes.clear();
		this.lastGemstonePos = null;
		this.lastGemstoneNanos = 0L;
		this.lastBreakUsed = false;
		this.pendingPristineCount = 0;
		this.testActive = false;
		this.testSplashShown = false;
	}

	public int combo() {
		if (this.testActive) {
			return testCombo(this.testElapsedSeconds());
		}
		return this.state.combo();
	}

	public boolean isActive() {
		return this.testActive || this.state.isActive(System.nanoTime());
	}

	public float progress() {
		if (this.testActive) {
			return testProgress(this.testElapsedSeconds());
		}
		return this.state.progress(System.nanoTime());
	}

	/** Splash texts currently playing. */
	public List<Splash> splashes() {
		return Collections.unmodifiableList(this.splashes);
	}

	/** One running Pristine splash text, anchored at a world position or at a screen position (test). */
	public static final class Splash {
		private final GemstoneSplash tier;
		private final int count;
		private final long startNanos;
		private final Vec3 anchor;
		private final boolean onScreen;
		private final float screenX;
		private final float screenY;

		private Splash(GemstoneSplash tier, int count, long startNanos, Vec3 anchor, boolean onScreen,
				float screenX, float screenY) {
			this.tier = tier;
			this.count = count;
			this.startNanos = startNanos;
			this.anchor = anchor;
			this.onScreen = onScreen;
			this.screenX = screenX;
			this.screenY = screenY;
		}

		private static Splash atWorld(GemstoneSplash tier, int count, long startNanos, Vec3 anchor) {
			return new Splash(tier, count, startNanos, anchor, false, 0.0F, 0.0F);
		}

		/** Splash drawn at a fraction of the screen (Test button), not at a world position. */
		private static Splash onScreen(GemstoneSplash tier, int count, long startNanos, float screenX, float screenY) {
			return new Splash(tier, count, startNanos, null, true, screenX, screenY);
		}

		public GemstoneSplash tier() {
			return this.tier;
		}

		public int count() {
			return this.count;
		}

		/** World position where the splash starts (center of the broken gemstone block). */
		public Vec3 anchor() {
			return this.anchor;
		}

		/** True when the splash is placed at a fraction of the screen instead of a world position. */
		public boolean isOnScreen() {
			return this.onScreen;
		}

		/** Screen X of the splash as a fraction of the GUI width (0.0 to 1.0), for screen splashes. */
		public float screenX() {
			return this.screenX;
		}

		/** Screen Y of the splash as a fraction of the GUI height (0.0 to 1.0), for screen splashes. */
		public float screenY() {
			return this.screenY;
		}

		/** Seconds elapsed since the splash started. */
		public float elapsedSeconds(long nowNanos) {
			return Math.max(0.0F, (nowNanos - this.startNanos) / 1_000_000_000.0F);
		}
	}
}

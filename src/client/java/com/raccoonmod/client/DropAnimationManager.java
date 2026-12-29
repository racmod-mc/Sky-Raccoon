package com.raccoonmod.client;

import com.raccoonmod.anim.AnimationCues;
import com.raccoonmod.anim.Cue;
import com.raccoonmod.anim.CueSound;
import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.prices.ItemPrice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;

/**
 * Owns the running drop animation and plays its sound cues.
 *
 * <p>When several drops arrive at once, or while an animation is playing, only the drop with the
 * highest coin value is kept: a more valuable drop replaces the one playing, a cheaper one is
 * ignored.</p>
 *
 * <p>Driven once per client tick ({@link #tick()}); the HUD renderer only reads {@link #current()}.</p>
 */
public final class DropAnimationManager {
	/** Two identical parsed chat lines arriving within this window are treated as one drop. */
	public static final float DUPLICATE_WINDOW_SECONDS = 1.5F;

	private final Supplier<RaccoonConfig> config;
	/** Best drop received since the last tick, waiting to start or to replace the current one. */
	private ActiveAnimation pending;
	private ActiveAnimation current;

	public DropAnimationManager(Supplier<RaccoonConfig> config) {
		this.config = config;
	}

	/**
	 * Offers an animation for a drop with an unknown price (value 0).
	 *
	 * @return true when the drop was accepted as a candidate, false when it was a duplicate or invalid
	 */
	public boolean enqueue(DropEvent event, ItemStack icon) {
		return enqueue(event, icon, null);
	}

	/**
	 * Offers an animation for a drop whose coin value is known ({@code price} may be {@code null} when
	 * the price could not be resolved; the banner then simply omits the gold price line). Between two
	 * ticks only the highest-value drop is kept, and {@link #tick()} replaces a playing animation only
	 * when the new drop is worth more.
	 *
	 * @return true when the drop was accepted as a candidate, false when it was a duplicate or invalid
	 */
	public boolean enqueue(DropEvent event, ItemStack icon, ItemPrice price) {
		if (event == null || icon == null || icon.isEmpty()) {
			return false;
		}
		if (isDuplicate(event)) {
			return false;
		}
		long now = System.nanoTime();
		ActiveAnimation candidate = new ActiveAnimation(event, icon, price, AnimationCues.forTier(event.tier()), now);
		if (this.pending == null || candidate.value() > this.pending.value()) {
			this.pending = candidate;
		}
		return true;
	}

	/** True when the exact same parsed line is already playing (just started) or waiting. */
	private boolean isDuplicate(DropEvent event) {
		if (event.source() == DropEvent.Source.MANUAL || event.rawLine().isEmpty()) {
			return false;
		}
		long now = System.nanoTime();
		if (this.current != null && this.current.event.rawLine().equals(event.rawLine())
				&& this.current.elapsedSeconds(now) < DUPLICATE_WINDOW_SECONDS) {
			return true;
		}
		return this.pending != null && this.pending.event.rawLine().equals(event.rawLine());
	}

	/** Starts the next animation when needed, retires the finished one and fires the due sound cues. */
	public void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null) {
			// Left the world: drop everything, never play sounds over the title screen / menus.
			this.clear();
			return;
		}
		long now = System.nanoTime();
		if (this.current != null) {
			float elapsed = this.current.elapsedSeconds(now);
			if (elapsed >= this.current.duration) {
				this.current = null;
			} else {
				this.playDueCues(this.current, elapsed);
			}
		}
		if (this.pending != null) {
			ActiveAnimation next = this.pending;
			this.pending = null;
			// Only the highest-value drop plays: a cheaper drop never interrupts the current show.
			if (this.current == null || next.value() > this.current.value()) {
				this.current = next;
				this.current.start(now);
				this.playDueCues(this.current, 0.0F);
			}
		}
	}

	private void playDueCues(ActiveAnimation animation, float elapsed) {
		RaccoonConfig settings = this.config.get();
		float masterVolume = settings == null ? 0.0F : settings.volume;
		List<Cue> cues = animation.cues;
		while (animation.nextCue < cues.size() && cues.get(animation.nextCue).time() <= elapsed) {
			Cue cue = cues.get(animation.nextCue++);
			if (elapsed - cue.time() > AnimationCues.LATE_TOLERANCE) {
				// A lag spike made this cue late: skip it instead of playing a burst of stale sounds.
				continue;
			}
			float volume = Mth.clamp(cue.volume() * masterVolume, 0.0F, 1.0F);
			if (volume <= 0.001F) {
				continue;
			}
			SoundEvent sound = soundFor(cue.sound());
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, cue.pitch(), volume));
		}
	}

	/** Drops the current animation and any waiting candidate. */
	public void clear() {
		this.pending = null;
		this.current = null;
	}

	/** The animation being rendered, or {@code null} when nothing is playing. */
	public ActiveAnimation current() {
		return this.current;
	}

	/** Number of drops waiting for the next tick (0 or 1: only the best one is kept). */
	public int pendingCount() {
		return this.pending == null ? 0 : 1;
	}

	/** Maps a logical cue to its vanilla sound. */
	static SoundEvent soundFor(CueSound sound) {
		return switch (sound) {
			case TRASH_OPEN -> SoundEvents.WOODEN_TRAPDOOR_OPEN;
			case TRASH_CLOSE -> SoundEvents.WOODEN_TRAPDOOR_CLOSE;
			case RUSTLE_LOW -> SoundEvents.GRAVEL_BREAK;
			case RUSTLE_HIGH -> SoundEvents.GRASS_BREAK;
			case GRAB -> SoundEvents.ITEM_PICKUP;
			case ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
			case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
			case CHIME -> SoundEvents.AMETHYST_BLOCK_CHIME;
			case RESONATE -> SoundEvents.AMETHYST_BLOCK_RESONATE;
			case TOAST -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
			case CELEBRATE -> SoundEvents.VILLAGER_CELEBRATE;
			case LAUNCH -> SoundEvents.FIREWORK_ROCKET_LAUNCH;
			case BLAST -> SoundEvents.FIREWORK_ROCKET_BLAST;
			case TWINKLE -> SoundEvents.FIREWORK_ROCKET_TWINKLE;
			case TOTEM -> SoundEvents.TOTEM_USE;
		};
	}

	/** One queued or playing animation. */
	public static final class ActiveAnimation {
		private final DropEvent event;
		private final ItemStack icon;
		private final ItemPrice price;
		private final float duration;
		private final List<Cue> cues;
		private long startNanos;
		private long seed;
		private int nextCue;

		private ActiveAnimation(DropEvent event, ItemStack icon, ItemPrice price, List<Cue> cues, long queuedAtNanos) {
			this.event = event;
			this.icon = icon;
			this.price = price;
			this.cues = cues;
			this.duration = event.tier().durationSeconds();
			this.startNanos = queuedAtNanos;
			this.seed = queuedAtNanos;
		}

		private void start(long now) {
			this.startNanos = now;
			this.seed = now ^ 0x9E3779B97F4A7C15L;
			this.nextCue = 0;
		}

		public DropEvent event() {
			return this.event;
		}

		public ItemStack icon() {
			return this.icon;
		}

		/** Coin value shown in gold under the item name, or {@code null} when it could not be resolved. */
		public ItemPrice price() {
			return this.price;
		}

		/** Coin value used to compare drops (0 when the price is unknown). */
		public long value() {
			return this.price == null ? 0L : this.price.amount();
		}

		public float duration() {
			return this.duration;
		}

		/** Stable random seed for the confetti and sparkles of this run. */
		public long seed() {
			return this.seed;
		}

		/** Seconds elapsed since the animation actually started. */
		public float elapsedSeconds(long nowNanos) {
			return Math.max(0.0F, (nowNanos - this.startNanos) / 1_000_000_000.0F);
		}
	}
}

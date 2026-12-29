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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/**
 * Owns the queue of running / pending drop animations and plays their sound cues.
 *
 * <p>Driven once per client tick ({@link #tick()}); the HUD renderer only reads {@link #current()}.</p>
 */
public final class DropAnimationManager {
	/** Maximum number of animations waiting behind the one currently playing. */
	public static final int MAX_QUEUED = 5;
	/** Two identical parsed chat lines arriving within this window are treated as one drop. */
	public static final float DUPLICATE_WINDOW_SECONDS = 1.5F;

	private final Supplier<RaccoonConfig> config;
	private final Deque<ActiveAnimation> pending = new ArrayDeque<>();
	private ActiveAnimation current;

	public DropAnimationManager(Supplier<RaccoonConfig> config) {
		this.config = config;
	}

	/**
	 * Queues an animation. When the queue is full the oldest waiting animation is dropped, so the most
	 * recent drops are the ones that get celebrated.
	 *
	 * @return true when the animation was queued, false when it was a duplicate or invalid
	 */
	public boolean enqueue(DropEvent event, ItemStack icon) {
		return enqueue(event, icon, null);
	}

	/**
	 * Queues an animation for a drop whose coin value is known ({@code price} may be {@code null} when
	 * the price could not be resolved; the banner then simply omits the gold price line).
	 */
	public boolean enqueue(DropEvent event, ItemStack icon, ItemPrice price) {
		if (event == null || icon == null || icon.isEmpty()) {
			return false;
		}
		if (isDuplicate(event)) {
			return false;
		}
		if (this.pending.size() >= MAX_QUEUED) {
			this.pending.pollFirst();
		}
		long now = System.nanoTime();
		this.pending.addLast(new ActiveAnimation(event, icon, price, AnimationCues.forTier(event.tier()), now));
		return true;
	}

	/** True when the exact same parsed line is already playing (just started) or waiting in the queue. */
	private boolean isDuplicate(DropEvent event) {
		if (event.source() == DropEvent.Source.MANUAL || event.rawLine().isEmpty()) {
			return false;
		}
		long now = System.nanoTime();
		if (this.current != null && this.current.event.rawLine().equals(event.rawLine())
				&& this.current.elapsedSeconds(now) < DUPLICATE_WINDOW_SECONDS) {
			return true;
		}
		for (ActiveAnimation waiting : this.pending) {
			if (waiting.event.rawLine().equals(event.rawLine())) {
				return true;
			}
		}
		return false;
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
		if (this.current == null && !this.pending.isEmpty()) {
			this.current = this.pending.pollFirst();
			this.current.start(now);
			this.playDueCues(this.current, 0.0F);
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

	/** Drops the current animation and everything queued. */
	public void clear() {
		this.pending.clear();
		this.current = null;
	}

	/** The animation being rendered, or {@code null} when nothing is playing. */
	public ActiveAnimation current() {
		return this.current;
	}

	/** Number of animations waiting (not counting the one playing). */
	public int pendingCount() {
		return this.pending.size();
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

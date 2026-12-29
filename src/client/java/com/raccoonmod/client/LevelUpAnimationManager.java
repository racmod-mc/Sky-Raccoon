package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/**
 * Owns the running SkyBlock level up animation and plays the configured sound once when it starts.
 *
 * <p>Driven once per client tick ({@link #tick()}); the HUD renderer only reads {@link #current()}.</p>
 */
public final class LevelUpAnimationManager {
	public static final float DURATION_SECONDS = 2.8F;

	private final Supplier<RaccoonConfig> config;
	private Active current;

	public LevelUpAnimationManager(Supplier<RaccoonConfig> config) {
		this.config = config;
	}

	/**
	 * Starts the level up animation and plays its sound when the feature is enabled.
	 *
	 * @return true when the animation was started
	 */
	public boolean trigger(int level) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || !settings.levelUpAnimation || level < 0) {
			return false;
		}
		this.current = new Active(level, System.nanoTime());
		playSound(settings);
		return true;
	}

	/** Starts the level up animation and its sound for the Test page, even when the toggle is off. */
	public boolean triggerTest(int level) {
		RaccoonConfig settings = this.config.get();
		if (settings == null || level < 0) {
			return false;
		}
		this.current = new Active(level, System.nanoTime());
		playSound(settings);
		return true;
	}

	/** Plays the configured level up sound once, without starting the animation. */
	public void playPreview() {
		RaccoonConfig settings = this.config.get();
		if (settings != null) {
			playSound(settings);
		}
	}

	/** Retires the finished animation, or drops it when the player left the world. */
	public void tick() {
		if (this.current == null) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null) {
			this.current = null;
			return;
		}
		if (this.current.elapsedSeconds(System.nanoTime()) >= DURATION_SECONDS) {
			this.current = null;
		}
	}

	public void clear() {
		this.current = null;
	}

	/** The animation being rendered, or {@code null} when nothing is playing. */
	public Active current() {
		return this.current;
	}

	private static void playSound(RaccoonConfig settings) {
		float volume = Math.max(0.0F, Math.min(1.0F, settings.levelUpVolume));
		if (volume <= 0.001F) {
			return;
		}
		SoundEvent sound = resolveSound(settings.levelUpSound);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, volume));
	}

	/** Resolves a sound id such as {@code minecraft:entity.player.levelup}, falling back to the vanilla level up sound. */
	static SoundEvent resolveSound(String id) {
		if (id != null) {
			Identifier location = Identifier.tryParse(id.trim());
			if (location != null) {
				SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(location).orElse(null);
				if (sound != null) {
					return sound;
				}
			}
		}
		return SoundEvents.PLAYER_LEVELUP;
	}

	/** One playing level up animation. */
	public static final class Active {
		private final int level;
		private final long startNanos;
		private final long seed;

		private Active(int level, long startNanos) {
			this.level = level;
			this.startNanos = startNanos;
			this.seed = startNanos ^ 0x51A7E5D3C2B1F0A9L;
		}

		public int level() {
			return this.level;
		}

		/** Stable random seed for the orbiting sparkles of this run. */
		public long seed() {
			return this.seed;
		}

		/** Seconds elapsed since the animation started. */
		public float elapsedSeconds(long nowNanos) {
			return Math.max(0.0F, (nowNanos - this.startNanos) / 1_000_000_000.0F);
		}
	}
}

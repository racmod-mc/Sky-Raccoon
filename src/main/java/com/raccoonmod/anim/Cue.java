package com.raccoonmod.anim;

/**
 * One scheduled sound of the animation.
 *
 * @param time   seconds after the animation started
 * @param sound  logical sound to play
 * @param pitch  playback pitch (1.0 = vanilla pitch)
 * @param volume relative volume, multiplied by the configured volume and clamped to 0..1
 */
public record Cue(float time, CueSound sound, float pitch, float volume) {
	public Cue {
		if (sound == null) {
			throw new IllegalArgumentException("sound must not be null");
		}
		if (time < 0.0F) {
			time = 0.0F;
		}
		if (pitch <= 0.0F) {
			pitch = 1.0F;
		}
		if (volume < 0.0F) {
			volume = 0.0F;
		}
	}

	/** Whether this cue should be played at {@code elapsed}, tolerating a small scheduling delay. */
	public boolean isDue(float elapsed, float lateTolerance) {
		return this.time <= elapsed && elapsed - this.time <= lateTolerance;
	}
}

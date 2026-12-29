package com.raccoonmod.anim;

import com.raccoonmod.drop.DropTier;

/**
 * Timing constants and phase helpers for the rare drop HUD animation.
 *
 * <p>The animation is a pure function of the elapsed time (in seconds) and the tier's total duration:</p>
 *
 * <pre>
 *  0.00           1.15        1.95                         duration - 0.6      duration
 *   |--- RUMMAGE --|--- EMERGE --|--------- HOLD -----------|------ EXIT ------|
 *   lid pops off,   raccoon bursts  trophy pose: rays, glow,  sinks back, lid
 *   raccoon peeks   out of the can, item held up, banner     returns, fade out
 *   &amp; rummages      item pops up
 * </pre>
 */
public final class AnimationTimeline {
	/** End of the rummaging phase: the raccoon ducks into the can, the lid pops off. */
	public static final float RUMMAGE_END = 1.15F;
	/** Start of the emerge phase: the raccoon bursts out and launches the item. */
	public static final float EMERGE_START = RUMMAGE_END;
	/** Start of the trophy hold phase: the pose is reached and the fanfare begins. */
	public static final float HOLD_START = 1.95F;
	/** Length of the exit phase (sinking back, lid closing, fade out). */
	public static final float EXIT_LENGTH = 0.6F;
	/** Top of the scene in local units (rays around the held item), measured upwards from the can bottom. */
	public static final float SCENE_TOP = 304.0F;
	/** Bottom of the scene in local units below the can bottom (shadow). */
	public static final float SCENE_BOTTOM = 17.0F;

	public enum Phase {
		RUMMAGE,
		EMERGE,
		HOLD,
		EXIT,
		DONE
	}

	private AnimationTimeline() {
	}

	/** When the hold phase ends and the exit starts. */
	public static float exitStart(float duration) {
		return Math.max(HOLD_START + 0.5F, duration - EXIT_LENGTH);
	}

	/** Current phase for an elapsed time. */
	public static Phase phaseAt(float elapsed, float duration) {
		if (elapsed < 0.0F) {
			return Phase.RUMMAGE;
		}
		if (elapsed < RUMMAGE_END) {
			return Phase.RUMMAGE;
		}
		if (elapsed < HOLD_START) {
			return Phase.EMERGE;
		}
		if (elapsed < exitStart(duration)) {
			return Phase.HOLD;
		}
		if (elapsed < duration) {
			return Phase.EXIT;
		}
		return Phase.DONE;
	}

	/** Convenience overload that uses the tier's own duration. */
	public static float exitStart(DropTier tier) {
		return exitStart(tier.durationSeconds());
	}
}

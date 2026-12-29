package com.raccoonmod.anim;

import com.raccoonmod.drop.DropTier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Builds the sound cue track of an animation for a given rarity tier.
 *
 * <p>Pure Java (no Minecraft classes), so the schedule can be unit tested.</p>
 */
public final class AnimationCues {
	/** Cues arriving later than this (seconds) are dropped instead of played in a burst after a lag spike. */
	public static final float LATE_TOLERANCE = 0.40F;

	private AnimationCues() {
	}

	/** All cues for one animation, sorted by time. Never empty. */
	public static List<Cue> forTier(DropTier tier) {
		List<Cue> cues = new ArrayList<>();

		// --- RUMMAGE: lid pops off, then digging noises in the trash can ---
		cues.add(new Cue(0.00F, CueSound.TRASH_OPEN, 1.55F, 0.55F));
		cues.add(new Cue(0.10F, CueSound.RUSTLE_LOW, 0.72F, 0.85F));
		cues.add(new Cue(0.32F, CueSound.RUSTLE_LOW, 0.86F, 0.72F));
		cues.add(new Cue(0.52F, CueSound.RUSTLE_HIGH, 0.92F, 0.78F));
		cues.add(new Cue(0.72F, CueSound.RUSTLE_LOW, 1.00F, 0.72F));
		cues.add(new Cue(0.92F, CueSound.RUSTLE_HIGH, 1.10F, 0.80F));

		// --- EMERGE: the item is grabbed, the lid clangs back to the ground ---
		cues.add(new Cue(AnimationTimeline.EMERGE_START, CueSound.GRAB, 0.80F, 0.90F));
		cues.add(new Cue(AnimationTimeline.EMERGE_START + 0.20F, CueSound.TRASH_CLOSE, 1.25F, 0.50F));

		// --- HOLD: fanfare, bigger for rarer drops ---
		for (Cue fanfare : fanfare(tier)) {
			cues.add(new Cue(AnimationTimeline.HOLD_START + fanfare.time(), fanfare.sound(), fanfare.pitch(), fanfare.volume()));
		}
		float exitStart = AnimationTimeline.exitStart(tier);
		if (tier.intensity() >= 1.3F) {
			float chimeVolume = 0.16F + 0.04F * tier.intensity();
			for (int i = 0; i < 4; i++) {
				float at = AnimationTimeline.HOLD_START + 0.70F + i * 0.55F;
				if (at > exitStart - 0.30F) {
					break;
				}
				cues.add(new Cue(at, CueSound.CHIME, 1.60F + 0.12F * (i % 2), chimeVolume));
			}
		}

		// --- EXIT: the lid is knocked open while the raccoon dives, then closes ---
		cues.add(new Cue(exitStart + 0.02F, CueSound.TRASH_OPEN, 0.90F, 0.35F));
		cues.add(new Cue(exitStart + 0.50F, CueSound.TRASH_CLOSE, 1.20F, 0.42F));

		cues.sort(Comparator.comparingDouble(Cue::time));
		return List.copyOf(cues);
	}

	/** Fanfare cues relative to the start of the hold phase. */
	public static List<Cue> fanfare(DropTier tier) {
		return switch (tier) {
			case RARE -> List.of(
					new Cue(0.00F, CueSound.ORB, 1.00F, 1.00F),
					new Cue(0.10F, CueSound.GRAB, 0.90F, 0.80F));
			case PET -> List.of(
					new Cue(0.00F, CueSound.ORB, 1.20F, 1.00F),
					new Cue(0.10F, CueSound.CELEBRATE, 1.35F, 0.85F),
					new Cue(0.22F, CueSound.CHIME, 1.50F, 0.65F));
			case VERY_RARE -> List.of(
					new Cue(0.00F, CueSound.LEVEL_UP, 1.20F, 0.90F),
					new Cue(0.10F, CueSound.CHIME, 1.40F, 0.80F),
					new Cue(0.20F, CueSound.GRAB, 1.10F, 0.90F));
			case LEGENDARY -> List.of(
					new Cue(0.00F, CueSound.LEVEL_UP, 1.10F, 1.00F),
					new Cue(0.08F, CueSound.LAUNCH, 1.00F, 0.85F),
					new Cue(0.18F, CueSound.CHIME, 1.60F, 0.75F),
					new Cue(0.34F, CueSound.TWINKLE, 1.20F, 0.85F));
			case CRAZY_RARE -> List.of(
					new Cue(0.00F, CueSound.TOAST, 1.00F, 1.00F),
					new Cue(0.08F, CueSound.LAUNCH, 1.05F, 0.90F),
					new Cue(0.16F, CueSound.RESONATE, 1.00F, 0.90F),
					new Cue(0.30F, CueSound.BLAST, 0.95F, 0.85F),
					new Cue(0.42F, CueSound.TWINKLE, 1.30F, 0.90F));
			case INSANE -> List.of(
					new Cue(0.00F, CueSound.TOAST, 1.05F, 1.00F),
					new Cue(0.06F, CueSound.TOTEM, 1.40F, 0.60F),
					new Cue(0.12F, CueSound.LAUNCH, 1.00F, 1.00F),
					new Cue(0.24F, CueSound.RESONATE, 0.90F, 1.00F),
					new Cue(0.34F, CueSound.BLAST, 1.00F, 1.00F),
					new Cue(0.48F, CueSound.TWINKLE, 1.15F, 1.00F),
					new Cue(0.62F, CueSound.ORB, 1.50F, 0.75F));
			case RNGESUS -> List.of(
					new Cue(0.00F, CueSound.TOAST, 1.00F, 1.00F),
					new Cue(0.05F, CueSound.TOTEM, 1.00F, 0.80F),
					new Cue(0.12F, CueSound.LEVEL_UP, 0.90F, 0.80F),
					new Cue(0.20F, CueSound.LAUNCH, 1.00F, 1.00F),
					new Cue(0.32F, CueSound.RESONATE, 0.80F, 1.00F),
					new Cue(0.42F, CueSound.BLAST, 0.90F, 1.00F),
					new Cue(0.54F, CueSound.CHIME, 1.20F, 0.90F),
					new Cue(0.66F, CueSound.TWINKLE, 1.00F, 1.00F),
					new Cue(0.82F, CueSound.TWINKLE, 1.35F, 0.90F));
			case DYE -> List.of(
					new Cue(0.00F, CueSound.TOAST, 1.10F, 1.00F),
					new Cue(0.05F, CueSound.TOTEM, 1.10F, 0.80F),
					new Cue(0.12F, CueSound.LEVEL_UP, 1.20F, 0.80F),
					new Cue(0.20F, CueSound.LAUNCH, 1.00F, 1.00F),
					new Cue(0.30F, CueSound.RESONATE, 1.10F, 1.00F),
					new Cue(0.40F, CueSound.BLAST, 1.00F, 1.00F),
					new Cue(0.52F, CueSound.CHIME, 1.50F, 0.90F),
					new Cue(0.64F, CueSound.TWINKLE, 1.00F, 1.00F),
					new Cue(0.78F, CueSound.TWINKLE, 1.30F, 1.00F),
					new Cue(0.92F, CueSound.ORB, 1.60F, 0.80F));
		};
	}
}

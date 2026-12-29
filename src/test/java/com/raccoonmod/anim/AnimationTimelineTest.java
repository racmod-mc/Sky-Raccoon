package com.raccoonmod.anim;

import com.raccoonmod.drop.DropTier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationTest {
	@Test
	void phasesFollowEachOtherInOrder() {
		float duration = DropTier.CRAZY_RARE.durationSeconds();
		assertEquals(AnimationTimeline.Phase.RUMMAGE, AnimationTimeline.phaseAt(-1.0F, duration));
		assertEquals(AnimationTimeline.Phase.RUMMAGE, AnimationTimeline.phaseAt(0.0F, duration));
		assertEquals(AnimationTimeline.Phase.RUMMAGE, AnimationTimeline.phaseAt(1.14F, duration));
		assertEquals(AnimationTimeline.Phase.EMERGE, AnimationTimeline.phaseAt(1.15F, duration));
		assertEquals(AnimationTimeline.Phase.EMERGE, AnimationTimeline.phaseAt(1.94F, duration));
		assertEquals(AnimationTimeline.Phase.HOLD, AnimationTimeline.phaseAt(1.95F, duration));
		assertEquals(AnimationTimeline.Phase.HOLD, AnimationTimeline.phaseAt(duration - 0.6F - 0.001F, duration));
		assertEquals(AnimationTimeline.Phase.EXIT, AnimationTimeline.phaseAt(duration - 0.6F, duration));
		assertEquals(AnimationTimeline.Phase.EXIT, AnimationTimeline.phaseAt(duration - 0.001F, duration));
		assertEquals(AnimationTimeline.Phase.DONE, AnimationTimeline.phaseAt(duration, duration));
		assertEquals(AnimationTimeline.Phase.DONE, AnimationTimeline.phaseAt(duration + 5.0F, duration));
	}

	@ParameterizedTest
	@EnumSource(DropTier.class)
	void everyTierLeavesRoomForAllPhases(DropTier tier) {
		float duration = tier.durationSeconds();
		float exitStart = AnimationTimeline.exitStart(tier);
		assertTrue(exitStart > AnimationTimeline.HOLD_START + 0.5F, tier.name());
		assertEquals(duration - AnimationTimeline.EXIT_LENGTH, exitStart, 1.0E-5F, tier.name());
		assertEquals(AnimationTimeline.Phase.HOLD, AnimationTimeline.phaseAt(AnimationTimeline.HOLD_START, duration));
	}

	@ParameterizedTest
	@EnumSource(DropTier.class)
	void cuesAreSortedInsideTheAnimationAndStartPromptly(DropTier tier) {
		List<Cue> cues = AnimationCues.forTier(tier);
		assertFalse(cues.isEmpty());
		assertTrue(cues.get(0).time() <= 0.01F, "the lid opens right away");
		float previous = -1.0F;
		for (Cue cue : cues) {
			assertTrue(cue.time() >= previous, "cues must be sorted for " + tier);
			assertTrue(cue.time() < tier.durationSeconds(), "cue after animation end for " + tier);
			assertTrue(cue.volume() > 0.0F && cue.volume() <= 1.0F, "cue volume for " + tier);
			assertTrue(cue.pitch() >= 0.5F && cue.pitch() <= 2.0F, "cue pitch for " + tier);
			previous = cue.time();
		}
	}

	@Test
	void rarerTiersHaveARicherFanfare() {
		int rare = AnimationCues.forTier(DropTier.RARE).size();
		int crazy = AnimationCues.forTier(DropTier.CRAZY_RARE).size();
		int rngesus = AnimationCues.forTier(DropTier.RNGESUS).size();
		assertTrue(crazy > rare);
		assertTrue(rngesus >= crazy);
		assertTrue(AnimationCues.fanfare(DropTier.DYE).size() > AnimationCues.fanfare(DropTier.RARE).size());
	}

	@Test
	void fanfareIsRelativeToHoldStart() {
		List<Cue> cues = AnimationCues.forTier(DropTier.RARE);
		assertTrue(cues.stream().anyMatch(c -> c.sound() == CueSound.TOAST || c.sound() == CueSound.ORB));
		for (Cue cue : AnimationCues.fanfare(DropTier.RARE)) {
			assertTrue(cues.stream().anyMatch(c -> c.sound() == cue.sound()
					&& Math.abs(c.time() - (AnimationTimeline.HOLD_START + cue.time())) < 1.0E-5F), cue.toString());
		}
	}

	@Test
	void lateToleranceWindow() {
		Cue cue = new Cue(1.0F, CueSound.ORB, 1.0F, 1.0F);
		assertFalse(cue.isDue(0.99F, AnimationCues.LATE_TOLERANCE));
		assertTrue(cue.isDue(1.0F, AnimationCues.LATE_TOLERANCE));
		assertTrue(cue.isDue(1.39F, AnimationCues.LATE_TOLERANCE));
		assertFalse(cue.isDue(1.5F, AnimationCues.LATE_TOLERANCE));
	}
}

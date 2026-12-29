package com.raccoonmod.gemstone;

/**
 * Combo counter of the gemstone block breaking chain. Each broken gemstone block adds one combo
 * point and restarts the 5 second countdown. When the countdown reaches zero the combo is over.
 */
public final class GemstoneComboState {
	/** Time in seconds allowed between two gemstone blocks before the combo resets. */
	public static final float WINDOW_SECONDS = 5.0F;

	private int combo;
	private long lastBreakNanos;
	private boolean started;

	/** Registers one broken gemstone block at {@code nowNanos} and returns the new combo count. */
	public int registerBreak(long nowNanos) {
		if (this.started && remainingSeconds(nowNanos) > 0.0F) {
			if (this.combo < Integer.MAX_VALUE) {
				this.combo++;
			}
		} else {
			this.combo = 1;
		}
		this.started = true;
		this.lastBreakNanos = nowNanos;
		return this.combo;
	}

	/** Current combo count (0 when idle). */
	public int combo() {
		return this.combo;
	}

	/** Seconds left on the 5 second bar at {@code nowNanos}; 0 when the combo is over. */
	public float remainingSeconds(long nowNanos) {
		if (!this.started || this.combo <= 0) {
			return 0.0F;
		}
		float elapsed = Math.max(0.0F, (nowNanos - this.lastBreakNanos) / 1_000_000_000.0F);
		return Math.max(0.0F, WINDOW_SECONDS - elapsed);
	}

	/** True while the combo is still running. */
	public boolean isActive(long nowNanos) {
		return this.combo > 0 && remainingSeconds(nowNanos) > 0.0F;
	}

	/** Remaining fraction of the bar, from 1.0 (just broken) down to 0.0 (over). */
	public float progress(long nowNanos) {
		return Math.max(0.0F, Math.min(1.0F, remainingSeconds(nowNanos) / WINDOW_SECONDS));
	}

	/** Clears the combo (for example after the countdown expires or when leaving the world). */
	public void reset() {
		this.combo = 0;
		this.started = false;
	}
}

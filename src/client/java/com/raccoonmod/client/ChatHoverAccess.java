package com.raccoonmod.client;

import net.minecraft.network.chat.Component;

/**
 * Duck interface implemented by the focused chat renderer ({@code ChatComponent$DrawingFocusedGraphicsAccess})
 * so the badge renderer can test whether the mouse is over the badge and show a tooltip for it.
 * Kept outside the mixin package: Mixin forbids referencing classes of a mixin package directly.
 */
public interface ChatHoverAccess {
	/** Whether the mouse is inside the given rectangle of the current chat drawing pose. */
	boolean raccoonmod$isMouseOver(int left, int top, int right, int bottom);

	/** Queues {@code text} as the tooltip of the current frame, next to the mouse. */
	void raccoonmod$showTooltip(Component text);
}

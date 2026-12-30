package com.raccoonmod.client.mixin;

import com.raccoonmod.client.ChatHoverAccess;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Exposes the mouse hit test and the tooltip call of the focused chat renderer through
 * {@link ChatHoverAccess}. The renderer only exists while the chat screen is open, so chat
 * badges only get a tooltip then, like vanilla chat hover text.
 */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess")
public abstract class ChatHoverAccessMixin implements ChatHoverAccess {
	@Shadow
	@Final
	private GuiGraphicsExtractor graphics;
	@Shadow
	@Final
	private Font font;
	@Shadow
	@Final
	private int globalMouseX;
	@Shadow
	@Final
	private int globalMouseY;
	@Shadow
	@Final
	private Vector2f localMousePos;

	@Override
	public boolean raccoonmod$isMouseOver(int left, int top, int right, int bottom) {
		float x = this.localMousePos.x;
		float y = this.localMousePos.y;
		return x >= left && x < right && y >= top && y < bottom;
	}

	@Override
	public void raccoonmod$showTooltip(Component text) {
		this.graphics.setTooltipForNextFrame(this.font, this.font.split(text, 210), this.globalMouseX, this.globalMouseY);
	}
}

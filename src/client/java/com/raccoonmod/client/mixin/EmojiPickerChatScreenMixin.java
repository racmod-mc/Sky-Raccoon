package com.raccoonmod.client.mixin;

import com.raccoonmod.chat.Emojis;
import com.raccoonmod.client.EmojiPicker;
import com.raccoonmod.client.RaccoonModClient;
import com.raccoonmod.config.RaccoonConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Adds the Sky Raccoon emoji picker to the chat screen: small smile-emoji buttons on both sides of
 * the chat bar open a searchable emoji panel with category tabs, on the left or aligned on the right;
 * clicking an emoji inserts its {@code :name:} token at the cursor of the chat message. The panel is only active while the chat screen is open and
 * only when chat emojis are enabled in the config.
 */
@Mixin(ChatScreen.class)
public abstract class EmojiPickerChatScreenMixin {
	@Shadow
	protected EditBox input;
	@Shadow
	private CommandSuggestions commandSuggestions;
	@Unique
	private @Nullable EmojiPicker raccoonmod$picker;
	@Unique
	private Emojis.@Nullable Emoji raccoonmod$buttonEmoji;

	@Inject(method = "init", at = @At("RETURN"))
	private void raccoonmod$initEmojiPicker(CallbackInfo ci) {
		this.raccoonmod$picker = null;
		this.raccoonmod$buttonEmoji = null;
		if (this.input == null || !emojisEnabled()) {
			return;
		}
		// Make room for the emoji buttons on both sides of the chat bar.
		this.input.setX(EmojiPicker.INPUT_X);
		this.input.setWidth(this.input.getWidth() - (EmojiPicker.INPUT_X - 4) - EmojiPicker.RIGHT_RESERVED);
		this.raccoonmod$picker = new EmojiPicker(Minecraft.getInstance().font, RaccoonModClient.currentEmojiUsage());
		this.raccoonmod$buttonEmoji = Emojis.find("smile");
		if (this.raccoonmod$buttonEmoji == null) {
			this.raccoonmod$buttonEmoji = Emojis.all().get(0);
		}
	}

	@Inject(
			method = "extractRenderState",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"
			)
	)
	private void raccoonmod$renderEmojiPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		EmojiPicker picker = this.raccoonmod$picker;
		if (picker == null || this.raccoonmod$buttonEmoji == null || !emojisEnabled()) {
			return;
		}
		int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
		int buttonY = screenHeight - 14;
		boolean hovered = EmojiPicker.isOverButton(mouseX, mouseY, screenHeight);
		EmojiPicker.renderButton(graphics, Minecraft.getInstance().font, EmojiPicker.BUTTON_X, buttonY, this.raccoonmod$buttonEmoji, hovered);
		boolean rightHovered = EmojiPicker.isOverRightButton(mouseX, mouseY, screenWidth, screenHeight);
		EmojiPicker.renderButton(graphics, Minecraft.getInstance().font, EmojiPicker.rightButtonX(screenWidth), buttonY,
				this.raccoonmod$buttonEmoji, rightHovered);
		if (picker.isOpen()) {
			picker.render(graphics, mouseX, mouseY, a);
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void raccoonmod$mouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		EmojiPicker picker = this.raccoonmod$picker;
		if (picker == null || this.input == null || !emojisEnabled()) {
			return;
		}
		int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			boolean leftButton = EmojiPicker.isOverButton(event.x(), event.y(), screenHeight);
			boolean rightButton = EmojiPicker.isOverRightButton(event.x(), event.y(), screenWidth, screenHeight);
			if (leftButton || rightButton) {
				AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
				if (picker.isOpen()) {
					this.raccoonmod$closePicker(picker);
				} else {
					this.raccoonmod$openPicker(picker, rightButton);
				}
				cir.setReturnValue(true);
				return;
			}
		}
		if (!picker.isOpen()) {
			return;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			Emojis.Category tab = picker.tabAt(event.x(), event.y());
			if (tab != null) {
				AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
				picker.selectCategory(tab);
				cir.setReturnValue(true);
				return;
			}
			if (picker.isOverSearch(event.x(), event.y())) {
				picker.search().mouseClicked(event, doubleClick);
				cir.setReturnValue(true);
				return;
			}
			int index = picker.cellAt(event.x(), event.y());
			if (index >= 0) {
				this.raccoonmod$pickEmoji(picker, picker.results().get(index));
				cir.setReturnValue(true);
				return;
			}
		}
		if (picker.contains(event.x(), event.y())) {
			cir.setReturnValue(true);
			return;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			// Click outside the panel: close it and let the chat screen handle the click normally.
			this.raccoonmod$closePicker(picker);
		}
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void raccoonmod$mouseScrolled(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		EmojiPicker picker = this.raccoonmod$picker;
		if (picker != null && emojisEnabled() && picker.contains(x, y)) {
			picker.scroll(scrollY, Minecraft.getInstance().hasShiftDown());
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void raccoonmod$keyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		EmojiPicker picker = this.raccoonmod$picker;
		if (picker == null || !picker.isOpen()) {
			return;
		}
		if (event.isEscape()) {
			this.raccoonmod$closePicker(picker);
			cir.setReturnValue(true);
			return;
		}
		if (event.isConfirmation()) {
			if (!picker.results().isEmpty()) {
				this.raccoonmod$pickEmoji(picker, picker.results().get(0));
			} else {
				this.raccoonmod$closePicker(picker);
			}
			cir.setReturnValue(true);
			return;
		}
		// The search field has the keyboard focus; keep every other key away from the chat input.
		picker.search().keyPressed(event);
		cir.setReturnValue(true);
	}

	@Unique
	private void raccoonmod$openPicker(EmojiPicker picker, boolean alignRight) {
		Minecraft minecraft = Minecraft.getInstance();
		picker.open(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(), alignRight);
		Screen screen = (Screen) (Object) this;
		this.input.setCanLoseFocus(true);
		screen.setFocused(picker.search());
		this.input.setCanLoseFocus(false);
		this.commandSuggestions.setAllowSuggestions(false);
		this.commandSuggestions.hide();
	}

	@Unique
	private void raccoonmod$closePicker(EmojiPicker picker) {
		picker.close();
		((Screen) (Object) this).setFocused(this.input);
		this.commandSuggestions.setAllowSuggestions(true);
		this.commandSuggestions.updateCommandInfo();
	}

	@Unique
	private void raccoonmod$pickEmoji(EmojiPicker picker, Emojis.Emoji emoji) {
		this.input.insertText(emoji.token());
		this.raccoonmod$closePicker(picker);
	}

	@Unique
	private static boolean emojisEnabled() {
		RaccoonConfig config = RaccoonModClient.currentConfig();
		return config != null && config.chatEmojis;
	}
}

package com.raccoonmod.client.mixin;

import com.raccoonmod.chat.Emojis;
import com.raccoonmod.client.RaccoonModClient;
import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opens the chat suggestion popup as soon as the player types a {@code :emoji} token, like
 * command suggestions appear while typing {@code /}. The list itself comes from the vanilla
 * {@link CommandSuggestions}, fed by {@link EmojiSuggestionsMixin}.
 */
@Mixin(ChatScreen.class)
public abstract class EmojiChatScreenMixin {
	@Shadow
	protected EditBox input;
	@Shadow
	private CommandSuggestions commandSuggestions;

	@Inject(method = "onEdited", at = @At("RETURN"))
	private void raccoonmod$showEmojiSuggestions(String value, CallbackInfo ci) {
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.chatEmojis || this.input == null || this.commandSuggestions == null) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.options != null && !minecraft.options.autoSuggestions().get()) {
			return;
		}
		String text = this.input.getValue();
		if (text.startsWith("/")) {
			return;
		}
		if (Emojis.emojiQuery(text, this.input.getCursorPosition()) == null) {
			return;
		}
		this.commandSuggestions.showSuggestions(false);
	}
}

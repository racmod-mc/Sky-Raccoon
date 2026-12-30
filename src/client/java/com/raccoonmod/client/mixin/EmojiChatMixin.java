package com.raccoonmod.client.mixin;

import com.raccoonmod.client.EmojiComponents;
import com.raccoonmod.client.RaccoonModClient;
import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Replaces {@code :emoji_name:} tokens with emoji glyphs when a message is added to the chat
 * (player chat, system messages and client messages all go through {@code addMessage}).
 */
@Mixin(ChatComponent.class)
public abstract class EmojiChatMixin {
	@ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
	private Component raccoonmod$replaceEmojis(Component contents) {
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.chatEmojis || contents == null) {
			return contents;
		}
		return EmojiComponents.apply(contents);
	}
}

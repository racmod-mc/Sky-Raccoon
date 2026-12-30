package com.raccoonmod.client.mixin;

import com.raccoonmod.chat.Emojis;
import com.raccoonmod.client.RaccoonModClient;
import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Adds the {@code :emoji_name:} tokens to the custom chat tab-completions. The chat screen
 * already filters these suggestions against the current word, so typing {@code :sm} only
 * suggests matching emojis, with the same popup, Tab cycling and mouse selection as commands.
 */
@Mixin(ClientSuggestionProvider.class)
public abstract class EmojiSuggestionsMixin {
	@Inject(method = "getCustomTabSuggestions", at = @At("RETURN"), cancellable = true)
	private void raccoonmod$addEmojiSuggestions(CallbackInfoReturnable<Collection<String>> cir) {
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.chatEmojis) {
			return;
		}
		Collection<String> base = cir.getReturnValue();
		List<String> result = new ArrayList<>((base == null ? 0 : base.size()) + Emojis.count());
		if (base != null) {
			result.addAll(base);
		}
		result.addAll(Emojis.suggestionTokens());
		cir.setReturnValue(result);
	}
}

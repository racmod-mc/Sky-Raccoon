package com.raccoonmod.client.mixin;

import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads the raw translation key, fallback and arguments of a translatable chat component, so
 * {@code EmojiComponents} can rewrite emoji tokens inside its arguments (player chat messages
 * are built as {@code Component.translatable("chat.type.text", sender, content)}).
 */
@Mixin(TranslatableContents.class)
public interface TranslatableContentsAccessor {
	@Accessor("key")
	String raccoonmod$getKey();

	@Accessor("fallback")
	String raccoonmod$getFallback();

	@Accessor("args")
	Object[] raccoonmod$getArgs();
}

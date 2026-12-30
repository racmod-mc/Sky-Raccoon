package com.raccoonmod.client;

import com.raccoonmod.chat.Emojis;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Tooltip shown when the mouse rests on a Sky Raccoon chat badge or a chat emoji in the open
 * chat screen: the raccoon emoji followed by the mod name, so players see where it comes from.
 */
public final class SkyRaccoonTooltip {
	private static final FontDescription EMOJI_FONT = new FontDescription.Resource(EmojiComponents.FONT_ID);

	/** Shared tooltip component (components are immutable). */
	private static final Component TEXT = build();

	private SkyRaccoonTooltip() {
	}

	/** The "Sky Raccoon" tooltip with the raccoon emoji in front. */
	public static Component text() {
		return TEXT;
	}

	private static Component build() {
		Emojis.Emoji raccoon = Emojis.find("raccoon");
		MutableComponent tooltip = Component.empty();
		if (raccoon != null) {
			tooltip.append(Component.literal(raccoon.glyph()).withStyle(Style.EMPTY.withFont(EMOJI_FONT)));
		}
		tooltip.append(Component.literal(" Sky Raccoon").withStyle(ChatFormatting.WHITE));
		return tooltip;
	}
}

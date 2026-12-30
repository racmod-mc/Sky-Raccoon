package com.raccoonmod.client;

import com.raccoonmod.chat.Emojis;
import com.raccoonmod.client.mixin.TranslatableContentsAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Rewrites chat messages so {@code :emoji_name:} tokens render as the pixel-art glyphs of the
 * mod's {@code raccoonmod:emoji} bitmap font. All other text keeps its original style. The
 * tokens can be in plain text parts, in siblings, or in the arguments of translatable
 * components (vanilla player chat lines are {@code chat.type.text} with the message as arg).
 */
public final class EmojiComponents {
	/** Identifier of the bundled emoji bitmap font ({@code assets/raccoonmod/font/emoji.json}). */
	public static final Identifier FONT_ID = Identifier.fromNamespaceAndPath(RaccoonModClient.MOD_ID, "emoji");
	private static final FontDescription FONT = new FontDescription.Resource(FONT_ID);

	private EmojiComponents() {
	}

	/** Returns the message with its emojis replaced, or the same component when it has none. */
	public static Component apply(Component message) {
		if (message == null || !containsEmoji(message)) {
			return message;
		}
		return transform(message, Style.EMPTY);
	}

	private static boolean containsEmoji(Component component) {
		ComponentContents contents = component.getContents();
		if (contents instanceof PlainTextContents plain && Emojis.containsEmoji(plain.text())) {
			return true;
		}
		if (contents instanceof TranslatableContents translatable) {
			for (Object arg : ((TranslatableContentsAccessor) translatable).raccoonmod$getArgs()) {
				if (arg instanceof Component argComponent && containsEmoji(argComponent)) {
					return true;
				}
				if (arg instanceof String argText && Emojis.containsEmoji(argText)) {
					return true;
				}
			}
		}
		for (Component sibling : component.getSiblings()) {
			if (containsEmoji(sibling)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Flattens a component into explicitly styled pieces: text pieces keep the effective style
	 * (parent style merged with their own) and emoji pieces use the emoji font without inheriting
	 * colours or text formats, but keep click and insertion actions. Emoji pieces show the
	 * Sky Raccoon tooltip when hovered in the open chat screen.
	 */
	private static Component transform(Component component, Style parentStyle) {
		Style style = component.getStyle().applyTo(parentStyle);
		ComponentContents contents = component.getContents();
		MutableComponent out;
		if (contents instanceof PlainTextContents plain) {
			out = MutableComponent.create(PlainTextContents.EMPTY);
			for (Emojis.Segment segment : Emojis.tokenize(plain.text())) {
				if (segment.isEmoji()) {
					out.append(Component.literal(segment.emoji().glyph()).withStyle(emojiStyle(style)));
				} else if (!segment.text().isEmpty()) {
					out.append(Component.literal(segment.text()).withStyle(style));
				}
			}
		} else if (contents instanceof TranslatableContents translatable) {
			TranslatableContentsAccessor accessor = (TranslatableContentsAccessor) translatable;
			Object[] args = accessor.raccoonmod$getArgs();
			Object[] newArgs = args;
			for (int i = 0; i < args.length; i++) {
				Object arg = args[i];
				Component replacement = null;
				if (arg instanceof Component argComponent) {
					Component transformed = transform(argComponent, style);
					if (transformed != argComponent) {
						replacement = transformed;
					}
				} else if (arg instanceof String argText && Emojis.containsEmoji(argText)) {
					replacement = transform(Component.literal(argText), style);
				}
				if (replacement != null) {
					if (newArgs == args) {
						newArgs = args.clone();
					}
					newArgs[i] = replacement;
				}
			}
			ComponentContents newContents = newArgs == args
					? contents
					: new TranslatableContents(accessor.raccoonmod$getKey(), accessor.raccoonmod$getFallback(), newArgs);
			out = MutableComponent.create(newContents).setStyle(style);
		} else {
			out = MutableComponent.create(contents).setStyle(style);
		}
		for (Component sibling : component.getSiblings()) {
			out.append(transform(sibling, style));
		}
		return out;
	}

	private static Style emojiStyle(Style base) {
		Style style = Style.EMPTY
				.withFont(FONT)
				.withColor((net.minecraft.network.chat.TextColor) null)
				.withBold(false)
				.withItalic(false)
				.withUnderlined(false)
				.withStrikethrough(false)
				.withObfuscated(false)
				.withHoverEvent(new HoverEvent.ShowText(SkyRaccoonTooltip.text()));
		if (base.getClickEvent() != null) {
			style = style.withClickEvent(base.getClickEvent());
		}
		if (base.getInsertion() != null) {
			style = style.withInsertion(base.getInsertion());
		}
		return style;
	}
}

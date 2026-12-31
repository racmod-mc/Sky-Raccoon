package com.raccoonmod.client.mixin;

import com.raccoonmod.chat.ChatPrefixes;
import com.raccoonmod.client.ChatHoverAccess;
import com.raccoonmod.client.RaccoonModClient;
import com.raccoonmod.client.SkyRaccoonTooltip;
import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent.ChatGraphicsAccess;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws a colored badge instead of the Hypixel chat prefix ("Guild > ", "Party > ", "Officer > ",
 * "Friends > ") on the first line of a chat message. Like the Hypixel badge, it is a rounded pill
 * of the badge color with a darker shadow on the right and bottom, and bold label text with no
 * shadow. The original prefix keeps its width in the wrapped line, so the remaining text is
 * redrawn at the same position after the badge.
 */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
public abstract class ChatPrefixRenderMixin {
	@Shadow
	@Final
	private ChatGraphicsAccess val$graphics;
	@Shadow
	@Final
	private int val$chatBottom;
	@Shadow
	@Final
	private int val$entryHeight;
	@Shadow
	@Final
	private int val$entryBottomToMessageY;
	@Shadow
	@Final
	private float val$textOpacity;
	@Shadow
	@Final
	private int val$messageHeight;
	@Shadow
	private boolean hoveredOverCurrentMessage;
	/** Prefix parsing of each chat line, cached by line instance so it is not redone every frame. */
	private static final Map<GuiMessage.Line, CachedPrefix> PREFIX_CACHE = new WeakHashMap<>();

	@Inject(method = "accept", at = @At("HEAD"), cancellable = true)
	private void raccoonmod$renderChatPrefixBadge(GuiMessage.Line line, int lineIndex, float alpha, CallbackInfo ci) {
		if (line == null) {
			return;
		}
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null) {
			return;
		}
		CachedPrefix cached = prefixFor(line);
		ChatPrefixes.Match match = cached.match;
		if (match == null || !ChatPrefixes.isEnabled(config, match.kind())) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		int entryBottom = this.val$chatBottom - lineIndex * this.val$entryHeight;
		int entryTop = entryBottom - this.val$entryHeight;
		int textTop = entryBottom - this.val$entryBottomToMessageY;
		float opacity = alpha * this.val$textOpacity;
		ChatGraphicsAccess graphics = this.val$graphics;

		int rgb = ChatPrefixes.color(config, match.kind());
		int alphaByte = Math.round(Math.max(0.0F, Math.min(1.0F, opacity)) * 255.0F);
		String label = cached.labelUpper;
		FormattedCharSequence labelSequence = cached.labelSequence(ChatPrefixes.textColor(config, match.kind()));
		float labelScale = 0.8F;
		int labelWidth = font.width(labelSequence);
		int scaledWidth = Math.round(labelWidth * labelScale);
		int badgeWidth = scaledWidth + 4;
		int badgeTop = textTop;
		int badgeHeight = 8;
		int shadowColor = (alphaByte << 24) | ChatPrefixes.shadowColor(config, match.kind());
		int fillColor = (alphaByte << 24) | rgb;
		fillRounded(graphics, 1, badgeTop + 1, badgeWidth, badgeHeight, 1, shadowColor);
		fillRounded(graphics, 0, badgeTop, badgeWidth, badgeHeight, 1, fillColor);

		float labelY = textTop + (badgeHeight - 8.0F * labelScale) / 2.0F;
		graphics.updatePose(pose -> {
			pose.translate(2, labelY);
			pose.scale(labelScale);
			pose.translate(0, -textTop);
		});
		graphics.handleMessage(textTop, opacity, labelSequence);
		graphics.updatePose(pose -> {
			pose.translate(0, textTop);
			pose.scale(1.0F / labelScale);
			pose.translate(-2, -labelY);
		});

		int textShift = badgeWidth + 3;
		FormattedCharSequence rest = cached.rest;
		graphics.updatePose(pose -> pose.translate(textShift, 0));
		boolean hovered = graphics.handleMessage(textTop, opacity, rest);
		graphics.updatePose(pose -> pose.translate(-textShift, 0));

		// Sky Raccoon tooltip on the whole badge while the chat screen is open.
		if (graphics instanceof ChatHoverAccess hover
				&& hover.raccoonmod$isMouseOver(0, badgeTop, badgeWidth, badgeTop + badgeHeight)) {
			hover.raccoonmod$showTooltip(SkyRaccoonTooltip.text());
		}

		this.hoveredOverCurrentMessage |= hovered;
		boolean forceIcon;
		if (line.endOfEntry()) {
			forceIcon = this.hoveredOverCurrentMessage;
			this.hoveredOverCurrentMessage = false;
		} else {
			forceIcon = false;
		}
		GuiMessageTag tag = line.tag();
		if (tag != null) {
			graphics.handleTag(-4, entryTop, -2, entryBottom, opacity, tag);
			if (tag.icon() != null) {
				int iconLeft = line.getTagIconLeft(font);
				graphics.handleTagIcon(iconLeft, textTop + this.val$messageHeight, forceIcon, tag, tag.icon());
			}
		}
		ci.cancel();
	}

	/** Draws a rounded rectangle with 1-pixel stepped corners. */
	private static void fillRounded(ChatGraphicsAccess graphics, int x, int y, int width, int height, int radius, int color) {
		for (int row = 0; row < height; row++) {
			int distance = Math.min(row, height - 1 - row);
			int inset = distance >= radius ? 0 : radius - distance;
			if (width - 2 * inset > 0) {
				graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
			}
		}
	}

	private static CachedPrefix prefixFor(GuiMessage.Line line) {
		CachedPrefix cached = PREFIX_CACHE.get(line);
		if (cached == null) {
			cached = new CachedPrefix(line, ChatPrefixes.match(plainStart(line.content(), 16)));
			PREFIX_CACHE.put(line, cached);
		}
		return cached;
	}

	/** Cached prefix data of one chat line: match, uppercase label, label sequence and text without the prefix. */
	private static final class CachedPrefix {
		private final ChatPrefixes.Match match;
		private final String labelUpper;
		private final FormattedCharSequence rest;
		private FormattedCharSequence labelSequence;
		private int labelSequenceColor;

		private CachedPrefix(GuiMessage.Line line, ChatPrefixes.Match match) {
			this.match = match;
			if (match == null) {
				this.labelUpper = null;
				this.rest = null;
			} else {
				this.labelUpper = match.label().toUpperCase(Locale.ROOT);
				this.rest = new SkipLeadingSequence(line.content(), match.prefix().length());
			}
		}

		private FormattedCharSequence labelSequence(int textColor) {
			if (this.labelSequence == null || this.labelSequenceColor != textColor) {
				this.labelSequence = FormattedCharSequence.forward(this.labelUpper,
						Style.EMPTY.withColor(textColor).withBold(true).withoutShadow());
				this.labelSequenceColor = textColor;
			}
			return this.labelSequence;
		}
	}

	/** Reads at most {@code maxChars} characters from the start of a formatted line. */
	private static String plainStart(FormattedCharSequence sequence, int maxChars) {
		StringBuilder text = new StringBuilder();
		sequence.accept((index, style, codepoint) -> {
			text.appendCodePoint(codepoint);
			return text.length() < maxChars;
		});
		return text.toString();
	}

	/** A formatted line with its first {@code skip} characters removed. */
	private static final class SkipLeadingSequence implements FormattedCharSequence {
		private final FormattedCharSequence delegate;
		private final int skip;

		private SkipLeadingSequence(FormattedCharSequence delegate, int skip) {
			this.delegate = delegate;
			this.skip = skip;
		}

		@Override
		public boolean accept(FormattedCharSink sink) {
			int[] seen = {0};
			return this.delegate.accept((index, style, codepoint) -> {
				if (seen[0] < this.skip) {
					seen[0]++;
					return true;
				}
				return sink.accept(index, style, codepoint);
			});
		}
	}
}

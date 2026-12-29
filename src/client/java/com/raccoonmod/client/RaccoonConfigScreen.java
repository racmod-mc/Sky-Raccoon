package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.prices.PriceBook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * The in-game configuration screen opened by {@code /raccoonsmod}.
 *
 * <p>Uses only vanilla widgets (cycle buttons, slider, text field and buttons) over the usual blurred
 * in-game menu background so it looks and feels like a standard Minecraft options screen. The options
 * live in the <b>Drop Animations</b> category, nested under <b>Miscellaneous</b> in the left category
 * sidebar. Every setting is written to {@code config/raccoonmod.json}. The Test Animation button
 * saves, closes the screen, plays the built-in test drop and asks the client to reopen this screen
 * once it is over.</p>
 */
public final class RaccoonConfigScreen extends Screen {
	private static final int PANEL_WIDTH = 500;
	private static final int PANEL_HEIGHT = 232;
	private static final int SIDEBAR_WIDTH = 136;
	private static final int ROW_HEIGHT = 20;
	private static final int ROW_GAP = 6;
	private static final int COLUMN_GAP = 8;
	private static final int PADDING = 12;

	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFA8A8A8;
	private static final int COLOR_GOLD = 0xFFFFD700;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;
	private static final int COLOR_AQUA = 0xFF55FFFF;

	private final RaccoonModClient mod;
	private int panelLeft;
	private int panelTop;
	private int panelWidth;
	private int mainX;
	private int mainWidth;
	private int editY;
	private EditBox minimumValueBox;
	private Component status;
	private int statusColor = COLOR_MUTED;
	/** True while the slider or the value field holds a change not written to disk yet. */
	private boolean dirty;

	public RaccoonConfigScreen(RaccoonModClient mod) {
		super(Component.literal("Raccoon Rare Drops"));
		this.mod = mod;
		this.status = summary();
	}

	@Override
	protected void init() {
		RaccoonConfig config = this.mod.config();
		this.panelWidth = Math.min(PANEL_WIDTH, Math.max(260, this.width - 12));
		this.panelLeft = (this.width - this.panelWidth) / 2;
		this.panelTop = Math.max(2, (this.height - PANEL_HEIGHT) / 2);

		// Left: category tree (Miscellaneous > Drop Animations). Right: the selected category's options.
		this.mainX = this.panelLeft + SIDEBAR_WIDTH + PADDING;
		this.mainWidth = this.panelWidth - SIDEBAR_WIDTH - 2 * PADDING;
		int contentX = this.mainX;
		int contentW = this.mainWidth;
		int halfW = (contentW - COLUMN_GAP) / 2;
		int rightX = contentX + halfW + COLUMN_GAP;

		int row1 = rowY(0);
		int row2 = rowY(1);
		int row3 = rowY(2);
		int row4 = rowY(3);
		this.editY = rowY(4);
		int row6 = rowY(5);
		int row7 = rowY(6);

		// --- row 1: master switch + minimum rarity ---
		addRenderableWidget(onOffButton(contentX, row1, halfW, "Animation", config.enabled,
				value -> config.enabled = value));
		addRenderableWidget(CycleButton.<DropTier>builder(
						tier -> Component.literal(tier.displayName()), config.minimumRarity)
				.withValues(DropTier.values())
				.create(rightX, row1, halfW, ROW_HEIGHT, Component.literal("Minimum rarity"),
						(button, tier) -> {
							config.minimumRarity = tier;
							saveNow();
						}));

		// --- row 2: message type switches ---
		addRenderableWidget(onOffButton(contentX, row2, halfW, "Pets", config.includePets,
				value -> config.includePets = value));
		addRenderableWidget(onOffButton(rightX, row2, halfW, "Dyes", config.includeDyes,
				value -> config.includeDyes = value));

		// --- row 3: crops + value filter switch ---
		addRenderableWidget(onOffButton(contentX, row3, halfW, "Crops", config.includeCrops,
				value -> config.includeCrops = value));
		addRenderableWidget(onOffButton(rightX, row3, halfW, "Value filter", config.filterByValue,
				value -> {
					config.filterByValue = value;
					saveNow();
				}));

		// --- row 4: sound volume ---
		addRenderableWidget(new VolumeSlider(contentX, row4, contentW, config.volume));

		// --- row 5: value threshold field (the label is drawn in extractRenderState) ---
		this.minimumValueBox = new EditBox(this.font, rightX, this.editY, halfW, ROW_HEIGHT,
				Component.literal("Minimum value"));
		this.minimumValueBox.setMaxLength(18);
		this.minimumValueBox.setTextColor(COLOR_TEXT);
		this.minimumValueBox.setValue(Long.toString(Math.max(0L, config.minimumValue)));
		this.minimumValueBox.setResponder(this::onMinimumValueEdited);
		addRenderableWidget(this.minimumValueBox);

		// --- row 6: test animation + done ---
		addRenderableWidget(Button.builder(Component.literal("Test Animation"), button -> testAnimation())
				.bounds(contentX, row6, halfW, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
				.bounds(rightX, row6, halfW, ROW_HEIGHT).build());

		// --- row 7: force refresh of the online data ---
		addRenderableWidget(Button.builder(Component.literal("Refresh Prices"), button -> refreshPrices())
				.bounds(contentX, row7, halfW, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Items"), button -> refreshItems())
				.bounds(rightX, row7, halfW, ROW_HEIGHT).build());
	}

	private int rowY(int row) {
		return this.panelTop + 38 + row * (ROW_HEIGHT + ROW_GAP);
	}

	private CycleButton<Boolean> onOffButton(int x, int y, int width, String label, boolean initial,
			Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(initial)
				.create(x, y, width, ROW_HEIGHT, Component.literal(label), (button, value) -> {
					setter.accept(value);
					saveNow();
				});
	}

	// ------------------------------------------------------------------ actions

	private void onMinimumValueEdited(String text) {
		if (text.isEmpty()) {
			this.minimumValueBox.setTextColor(COLOR_RED);
			setStatus("Enter a coin amount (0 or more).", COLOR_RED);
			return;
		}
		try {
			long value = Long.parseLong(text);
			this.mod.config().minimumValue = Math.max(0L, value);
			this.minimumValueBox.setTextColor(COLOR_TEXT);
			this.dirty = true;
			setStatus("Minimum value: " + ItemPrice.formatCoins(value), COLOR_GOLD);
		} catch (NumberFormatException e) {
			this.minimumValueBox.setTextColor(COLOR_RED);
			setStatus("Amount too large.", COLOR_RED);
		}
	}

	private void testAnimation() {
		if (!flush()) {
			return;
		}
		// The client queues the test drop and reopens a fresh screen once the animation has finished.
		this.mod.playTestAndReopen();
		this.minecraft.gui.setScreen(null);
	}

	private void refreshPrices() {
		if (this.mod.prices().refreshAsync()) {
			setStatus("Price refresh started in the background...", COLOR_AQUA);
		} else {
			setStatus("Price refresh already in progress.", COLOR_YELLOW);
		}
	}

	private void refreshItems() {
		if (this.mod.items().refreshAsync()) {
			setStatus("SkyBlock item list refresh started in the background...", COLOR_AQUA);
		} else {
			setStatus("Item list refresh already in progress.", COLOR_YELLOW);
		}
	}

	private void saveNow() {
		this.dirty = false;
		if (!this.mod.saveConfig()) {
			setStatus("Could not save the config (see the log).", COLOR_RED);
		}
	}

	/** Writes pending slider/text-field changes; returns false when saving failed. */
	private boolean flush() {
		if (!this.dirty) {
			return true;
		}
		this.dirty = false;
		if (this.mod.saveConfig()) {
			return true;
		}
		setStatus("Could not save the config (see the log).", COLOR_RED);
		return false;
	}

	private void setStatus(String text, int color) {
		this.status = Component.literal(text);
		this.statusColor = color;
	}

	private Component summary() {
		PriceBook book = this.mod.prices().book();
		int items = this.mod.items().index().size();
		return Component.literal("Prices: " + book.bazaarSize() + " Bazaar / " + book.auctionSize()
				+ " AH  |  Items: " + items);
	}

	@Override
	public void removed() {
		flush();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int left = this.panelLeft;
		int top = this.panelTop;
		int right = left + this.panelWidth;
		// A simple dark translucent panel with a thin gold accent, over the vanilla blurred background.
		g.fill(left - 2, top - 2, right + 2, top + PANEL_HEIGHT + 2, 0x80000000);
		g.fill(left, top, right, top + PANEL_HEIGHT, 0xC8101010);
		g.fill(left, top, left + SIDEBAR_WIDTH, top + PANEL_HEIGHT, 0xE0121212);
		g.fill(left + SIDEBAR_WIDTH, top, left + SIDEBAR_WIDTH + 1, top + PANEL_HEIGHT, 0xFF2E2E2E);
		g.fill(left, top, right, top + 2, COLOR_GOLD);

		// --- category sidebar: Miscellaneous > Drop Animations (selected) ---
		g.text(this.font, "Raccoon Rare Drops", left + 10, top + 11, COLOR_GOLD);
		g.fill(left + 10, top + 25, left + SIDEBAR_WIDTH - 10, top + 26, 0xFF3A3A3A);
		g.text(this.font, "- Miscellaneous", left + 10, top + 36, 0xFFE0E0E0);
		int selectedTop = top + 54;
		g.fill(left + 8, selectedTop, left + SIDEBAR_WIDTH - 8, selectedTop + 20, 0x40FFD700);
		g.fill(left + 8, selectedTop, left + 10, selectedTop + 20, COLOR_GOLD);
		g.text(this.font, "Drop Animations", left + 18, selectedTop + 6, COLOR_GOLD);

		// --- main pane: breadcrumb, subtitle, threshold label ---
		int mainCenter = this.mainX + this.mainWidth / 2;
		g.centeredText(this.font, "Miscellaneous  >  Drop Animations", mainCenter, top + 11, COLOR_GOLD);
		g.centeredText(this.font, "Drop animation settings", mainCenter, top + 22, COLOR_MUTED);
		g.text(this.font, "Minimum value (coins)", this.mainX + 6, this.editY + 6, 0xFFE0E0E0);

		// Widgets are drawn on top of the panel, then the one-line status at the bottom.
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.centeredText(this.font, this.status, mainCenter, top + 220, this.statusColor);
	}

	/** Vanilla-style volume slider bound to {@link RaccoonConfig#volume}. */
	private final class VolumeSlider extends AbstractSliderButton {
		private VolumeSlider(int x, int y, int width, float initialVolume) {
			super(x, y, width, ROW_HEIGHT, Component.empty(), Math.max(0.0, Math.min(1.0, initialVolume)));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal("Volume: " + Math.round(this.value * 100.0) + "%"));
		}

		@Override
		protected void applyValue() {
			RaccoonConfigScreen.this.mod.config().volume = (float) this.value;
			RaccoonConfigScreen.this.dirty = true;
		}
	}
}

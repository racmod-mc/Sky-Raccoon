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
 * <p>Styled like the classic Skyblocker / MoulConfig settings screen: the usual vanilla menu
 * background, a category tree on the left and a flat list of vanilla widgets on the right. No custom
 * panels or modern styling. The settings live in <b>Miscellaneous &gt; Drop Animations</b>; the
 * Miscellaneous menu can be collapsed and the Drop Animations page can be closed by clicking its
 * button again. {@code Done} or {@code Esc} closes the whole screen.</p>
 *
 * <p>Every setting is written to {@code config/raccoonmod.json}. The Test Animation button saves,
 * closes the screen, plays the built-in test drop and asks the client to reopen this screen once it
 * is over.</p>
 */
public final class RaccoonConfigScreen extends Screen {
	private static final int TOTAL_WIDTH = 620;
	private static final int SIDEBAR_WIDTH = 140;
	private static final int ROW_HEIGHT = 20;
	private static final int ROW_SPACING = 24;
	private static final int CONTROL_WIDTH = 150;
	private static final int CONTENT_TOP = 40;

	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFA8A8A8;
	private static final int COLOR_GOLD = 0xFFFFD700;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;
	private static final int COLOR_AQUA = 0xFF55FFFF;

	private final RaccoonModClient mod;
	private int panelLeft;
	private int mainX;
	private int mainWidth;
	private int rowsTop;
	private int actionY;
	private int statusY;
	private int doneY;
	private EditBox minimumValueBox;
	private Component status;
	private int statusColor = COLOR_MUTED;
	/** True while the slider or the value field holds a change not written to disk yet. */
	private boolean dirty;

	/** The Miscellaneous category is expanded in the sidebar. */
	private boolean miscExpanded = true;
	/** The Drop Animations page is open; clicking its button again closes the page. */
	private boolean dropAnimationsOpen = true;

	public RaccoonConfigScreen(RaccoonModClient mod) {
		super(Component.literal("RaccoonMod"));
		this.mod = mod;
		this.status = summary();
	}

	private boolean isPageOpen() {
		return this.miscExpanded && this.dropAnimationsOpen;
	}

	@Override
	protected void init() {
		RaccoonConfig config = this.mod.config();
		int totalWidth = Math.min(TOTAL_WIDTH, Math.max(320, this.width - 16));
		this.panelLeft = (this.width - totalWidth) / 2;
		this.mainX = this.panelLeft + SIDEBAR_WIDTH + 12;
		this.mainWidth = totalWidth - SIDEBAR_WIDTH - 12;
		this.rowsTop = CONTENT_TOP + 26;
		this.actionY = this.rowsTop + 8 * ROW_SPACING + 6;
		this.statusY = this.actionY + ROW_HEIGHT + 12;
		this.doneY = Math.min(this.height - 28, this.statusY + 12);

		// --- left: category tree (Miscellaneous > Drop Animations) ---
		addRenderableWidget(Button.builder(
						Component.literal((this.miscExpanded ? "v " : "> ") + "Miscellaneous"),
						button -> {
							this.miscExpanded = !this.miscExpanded;
							rebuildWidgets();
						})
				.bounds(this.panelLeft, CONTENT_TOP, SIDEBAR_WIDTH, ROW_HEIGHT).build());
		if (this.miscExpanded) {
			addRenderableWidget(Button.builder(
							Component.literal(this.dropAnimationsOpen ? "> Drop Animations" : "Drop Animations"),
							button -> {
								this.dropAnimationsOpen = !this.dropAnimationsOpen;
								rebuildWidgets();
							})
					.bounds(this.panelLeft, CONTENT_TOP + ROW_SPACING, SIDEBAR_WIDTH, ROW_HEIGHT).build());
		}

		// --- Done is always available, like the vanilla options screen ---
		int doneWidth = 120;
		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
				.bounds((this.width - doneWidth) / 2, this.doneY, doneWidth, ROW_HEIGHT).build());

		if (!isPageOpen()) {
			return;
		}

		int controlX = this.mainX + this.mainWidth - CONTROL_WIDTH;

		// --- Drop Animations settings: flat rows with the label on the left, control on the right ---
		addRow(0, "Animation", onOffButton(controlX, rowY(0), CONTROL_WIDTH, config.enabled,
				value -> config.enabled = value));
		addRow(1, "Minimum rarity", CycleButton.<DropTier>builder(
						tier -> Component.literal(tier.displayName()), config.minimumRarity)
				.withValues(DropTier.values())
				.create(controlX, rowY(1), CONTROL_WIDTH, ROW_HEIGHT, Component.literal("Minimum rarity"),
						(button, tier) -> {
							config.minimumRarity = tier;
							saveNow();
						}));
		addRow(2, "Pets", onOffButton(controlX, rowY(2), CONTROL_WIDTH, config.includePets,
				value -> config.includePets = value));
		addRow(3, "Dyes", onOffButton(controlX, rowY(3), CONTROL_WIDTH, config.includeDyes,
				value -> config.includeDyes = value));
		addRow(4, "Crops", onOffButton(controlX, rowY(4), CONTROL_WIDTH, config.includeCrops,
				value -> config.includeCrops = value));
		addRow(5, "Value filter", onOffButton(controlX, rowY(5), CONTROL_WIDTH, config.filterByValue,
				value -> {
					config.filterByValue = value;
					saveNow();
				}));

		this.minimumValueBox = new EditBox(this.font, controlX, rowY(6), CONTROL_WIDTH, ROW_HEIGHT,
				Component.literal("Minimum value"));
		this.minimumValueBox.setMaxLength(18);
		this.minimumValueBox.setTextColor(COLOR_TEXT);
		this.minimumValueBox.setValue(Long.toString(Math.max(0L, config.minimumValue)));
		this.minimumValueBox.setResponder(this::onMinimumValueEdited);
		addRow(6, "Minimum value (coins)", this.minimumValueBox);

		addRow(7, "Volume", new VolumeSlider(controlX, rowY(7), CONTROL_WIDTH, config.volume));

		// --- action buttons ---
		int buttonW = (this.mainWidth - 8) / 3;
		addRenderableWidget(Button.builder(Component.literal("Test Animation"), button -> testAnimation())
				.bounds(this.mainX, this.actionY, buttonW, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Prices"), button -> refreshPrices())
				.bounds(this.mainX + buttonW + 4, this.actionY, buttonW, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Items"), button -> refreshItems())
				.bounds(this.mainX + 2 * (buttonW + 4), this.actionY, buttonW, ROW_HEIGHT).build());
	}

	private int rowY(int row) {
		return this.rowsTop + row * ROW_SPACING;
	}

	private void addRow(int row, String label, net.minecraft.client.gui.components.AbstractWidget control) {
		control.setY(rowY(row));
		addRenderableWidget(control);
	}

	private CycleButton<Boolean> onOffButton(int x, int y, int width, boolean initial,
			Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(initial)
				.create(x, y, width, ROW_HEIGHT, Component.empty(), (button, value) -> {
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
		// Plain vanilla-style text, no custom panels: the default screen background is enough.
		g.centeredText(this.font, this.title, this.width / 2, 12, COLOR_TEXT);

		int mainCenter = this.mainX + this.mainWidth / 2;
		if (isPageOpen()) {
			g.text(this.font, "Miscellaneous > Drop Animations", this.mainX, CONTENT_TOP, COLOR_MUTED);
			// Draw the row labels to the left of their vanilla widgets.
			drawRowLabel(g, 0, "Animation");
			drawRowLabel(g, 1, "Minimum rarity");
			drawRowLabel(g, 2, "Pets");
			drawRowLabel(g, 3, "Dyes");
			drawRowLabel(g, 4, "Crops");
			drawRowLabel(g, 5, "Value filter");
			drawRowLabel(g, 6, "Minimum value (coins)");
			drawRowLabel(g, 7, "Volume");
			g.centeredText(this.font, this.status, mainCenter, this.statusY, this.statusColor);
		} else if (!this.miscExpanded) {
			g.centeredText(this.font, "The Miscellaneous menu is closed.", mainCenter, CONTENT_TOP + 4, COLOR_MUTED);
			g.centeredText(this.font, "Click Miscellaneous on the left to open it again.",
					mainCenter, CONTENT_TOP + 18, COLOR_MUTED);
		} else {
			g.centeredText(this.font, "The Drop Animations menu is closed.", mainCenter, CONTENT_TOP + 4, COLOR_MUTED);
			g.centeredText(this.font, "Click Drop Animations on the left to open it again.",
					mainCenter, CONTENT_TOP + 18, COLOR_MUTED);
		}

		// Widgets are drawn on top, like in any vanilla screen.
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private void drawRowLabel(GuiGraphicsExtractor g, int row, String label) {
		g.text(this.font, label, this.mainX, rowY(row) + 6, COLOR_TEXT);
	}

	/** Vanilla-style volume slider bound to {@link RaccoonConfig#volume}. */
	private final class VolumeSlider extends AbstractSliderButton {
		private VolumeSlider(int x, int y, int width, float initialVolume) {
			super(x, y, width, ROW_HEIGHT, Component.empty(), Math.max(0.0, Math.min(1.0, initialVolume)));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(Math.round(this.value * 100.0) + "%"));
		}

		@Override
		protected void applyValue() {
			RaccoonConfigScreen.this.mod.config().volume = (float) this.value;
			RaccoonConfigScreen.this.dirty = true;
		}
	}
}

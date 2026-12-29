package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.prices.PriceBook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * The in-game configuration screen opened by {@code /raccoonsmod}, drawn in the classic Skyblocker /
 * MoulConfig style: a dark screen, a "Categories" list on the left with expandable submenus, and a
 * bordered settings panel on the right with a placeholder until a submenu is chosen.
 *
 * <p>The only category is Miscellaneous, with the Drop Animations submenu. Clicking Miscellaneous
 * collapses or expands it; clicking Drop Animations opens or closes its settings page. {@code Esc}
 * (or the Done button) closes the whole screen.</p>
 *
 * <p>Every setting is written to {@code config/raccoonmod.json}. The Test Animation button saves,
 * closes the screen, plays the built-in test drop and asks the client to reopen this screen once it
 * is over.</p>
 */
public final class RaccoonConfigScreen extends Screen {
	private static final int ROW_HEIGHT = 20;
	private static final int ROW_SPACING = 24;
	private static final int CATEGORY_ROW_HEIGHT = 22;

	private static final int COLOR_SCREEN_BG = 0xFF1B1B1B;
	private static final int COLOR_PANEL_BG = 0xFF0A0A0A;
	private static final int COLOR_PANEL_BORDER = 0xFF3A3A3A;
	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFA8A8A8;
	private static final int COLOR_GRAY = 0xFF888888;
	private static final int COLOR_PURPLE = 0xFFAA44FF;
	private static final int COLOR_AQUA = 0xFF55FFFF;
	private static final int COLOR_GOLD = 0xFFFFD700;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;

	private final RaccoonModClient mod;

	// layout (computed in init)
	private int panelTop;
	private int panelBottom;
	private int leftX;
	private int leftWidth;
	private int rightX;
	private int rightWidth;
	private int rowsTop;
	private int actionY;
	private int statusY;
	private int miscRowY;
	private int dropRowY = -1;

	private EditBox minimumValueBox;
	private Component status;
	private int statusColor = COLOR_MUTED;
	/** True while the slider or the value field holds a change not written to disk yet. */
	private boolean dirty;

	/** The Miscellaneous category is expanded in the sidebar. */
	private boolean miscExpanded = true;
	/** The Drop Animations page is open; clicking its entry again closes the page. */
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

		this.leftWidth = Math.min(200, Math.max(140, this.width / 4));
		this.leftX = 12;
		this.rightX = this.leftX + this.leftWidth + 10;
		this.rightWidth = Math.max(120, this.width - this.rightX - 12);
		this.panelTop = 42;
		this.panelBottom = Math.max(this.panelTop + 60, this.height - 30);
		this.miscRowY = this.panelTop + 28;
		this.dropRowY = this.miscExpanded ? this.miscRowY + CATEGORY_ROW_HEIGHT : -1;

		this.rowsTop = this.panelTop + 34;
		this.actionY = this.rowsTop + 8 * ROW_SPACING + 6;
		this.statusY = this.actionY + ROW_HEIGHT + 12;

		// --- Done, always available, below the panels like a vanilla options screen ---
		int doneWidth = 100;
		addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
				.bounds((this.width - doneWidth) / 2, this.height - 24, doneWidth, ROW_HEIGHT).build());

		if (!isPageOpen()) {
			return;
		}

		int controlWidth = Math.min(150, Math.max(90, this.rightWidth / 3));
		int controlX = this.rightX + this.rightWidth - controlWidth - 12;

		// --- Drop Animations settings: flat rows, label on the left, vanilla widget on the right ---
		addRow(rowY(0), onOffButton(controlX, controlWidth, config.enabled,
				value -> config.enabled = value));
		addRow(rowY(1), CycleButton.<DropTier>builder(
						tier -> Component.literal(tier.displayName()), config.minimumRarity)
				.withValues(DropTier.values())
				.create(controlX, rowY(1), controlWidth, ROW_HEIGHT, Component.literal("Minimum rarity"),
						(button, tier) -> {
							config.minimumRarity = tier;
							saveNow();
						}));
		addRow(rowY(2), onOffButton(controlX, controlWidth, config.includePets,
				value -> config.includePets = value));
		addRow(rowY(3), onOffButton(controlX, controlWidth, config.includeDyes,
				value -> config.includeDyes = value));
		addRow(rowY(4), onOffButton(controlX, controlWidth, config.includeCrops,
				value -> config.includeCrops = value));
		addRow(rowY(5), onOffButton(controlX, controlWidth, config.filterByValue,
				value -> {
					config.filterByValue = value;
					saveNow();
				}));

		this.minimumValueBox = new EditBox(this.font, controlX, rowY(6), controlWidth, ROW_HEIGHT,
				Component.literal("Minimum value"));
		this.minimumValueBox.setMaxLength(18);
		this.minimumValueBox.setTextColor(COLOR_TEXT);
		this.minimumValueBox.setValue(Long.toString(Math.max(0L, config.minimumValue)));
		this.minimumValueBox.setResponder(this::onMinimumValueEdited);
		addRow(rowY(6), this.minimumValueBox);

		addRow(rowY(7), new VolumeSlider(controlX, rowY(7), controlWidth, config.volume));

		// --- action buttons inside the settings panel ---
		int buttonWidth = (this.rightWidth - 24 - 8) / 3;
		int buttonX = this.rightX + 12;
		addRenderableWidget(Button.builder(Component.literal("Test Animation"), button -> testAnimation())
				.bounds(buttonX, this.actionY, buttonWidth, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Prices"), button -> refreshPrices())
				.bounds(buttonX + buttonWidth + 4, this.actionY, buttonWidth, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Items"), button -> refreshItems())
				.bounds(buttonX + 2 * (buttonWidth + 4), this.actionY, buttonWidth, ROW_HEIGHT).build());
	}

	private int rowY(int row) {
		return this.rowsTop + row * ROW_SPACING;
	}

	private void addRow(int y, AbstractWidget control) {
		control.setY(y);
		addRenderableWidget(control);
	}

	private CycleButton<Boolean> onOffButton(int x, int width, boolean initial, Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(initial)
				.create(x, 0, width, ROW_HEIGHT, Component.empty(), (button, value) -> {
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

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			double x = event.x();
			double y = event.y();
			if (insideRow(x, y, this.miscRowY)) {
				this.miscExpanded = !this.miscExpanded;
				rebuildWidgets();
				return true;
			}
			if (this.dropRowY >= 0 && insideRow(x, y, this.dropRowY)) {
				this.dropAnimationsOpen = !this.dropAnimationsOpen;
				rebuildWidgets();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private boolean insideRow(double x, double y, int rowY) {
		return x >= this.leftX && x < this.leftX + this.leftWidth
				&& y >= rowY && y < rowY + CATEGORY_ROW_HEIGHT;
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Solid dark background, like the classic Skyblocker / MoulConfig settings screen.
		g.fill(0, 0, this.width, this.height, COLOR_SCREEN_BG);
		g.centeredText(this.font, this.title, this.width / 2, 14, COLOR_TEXT);

		// --- left panel: Categories with expandable submenu ---
		drawPanel(g, this.leftX, this.panelTop, this.leftWidth, this.panelBottom - this.panelTop);
		int leftCenter = this.leftX + this.leftWidth / 2;
		g.centeredText(this.font, "Categories", leftCenter, this.panelTop + 10, COLOR_PURPLE);

		boolean miscHovered = isMouseOver(mouseX, mouseY, this.miscRowY);
		g.text(this.font, this.miscExpanded ? "▼" : "▶", this.leftX + 10, this.miscRowY + 6,
				COLOR_TEXT, true);
		if (miscHovered) {
			g.fill(this.leftX + 2, this.miscRowY, this.leftX + this.leftWidth - 2,
					this.miscRowY + CATEGORY_ROW_HEIGHT, 0x30FFFFFF);
		}
		g.centeredText(this.font, "Miscellaneous", leftCenter, this.miscRowY + 6, COLOR_TEXT);

		if (this.miscExpanded) {
			boolean dropHovered = isMouseOver(mouseX, mouseY, this.dropRowY);
			if (dropHovered) {
				g.fill(this.leftX + 2, this.dropRowY, this.leftX + this.leftWidth - 2,
						this.dropRowY + CATEGORY_ROW_HEIGHT, 0x30FFFFFF);
			}
			g.text(this.font, "Drop Animations", this.leftX + 24, this.dropRowY + 6,
					this.dropAnimationsOpen ? COLOR_AQUA : COLOR_GRAY, true);
		}

		// --- right panel: settings ---
		drawPanel(g, this.rightX, this.panelTop, this.rightWidth, this.panelBottom - this.panelTop);
		g.text(this.font, "Drop Animations settings.", this.rightX + 10, this.panelTop + 10, COLOR_MUTED);

		if (isPageOpen()) {
			int labelX = this.rightX + 12;
			drawRowLabel(g, labelX, 0, "Animation");
			drawRowLabel(g, labelX, 1, "Minimum rarity");
			drawRowLabel(g, labelX, 2, "Pets");
			drawRowLabel(g, labelX, 3, "Dyes");
			drawRowLabel(g, labelX, 4, "Crops");
			drawRowLabel(g, labelX, 5, "Value filter");
			drawRowLabel(g, labelX, 6, "Minimum value (coins)");
			drawRowLabel(g, labelX, 7, "Volume");
			int center = this.rightX + this.rightWidth / 2;
			g.centeredText(this.font, this.status, center, this.statusY, this.statusColor);
		} else {
			int center = this.rightX + this.rightWidth / 2;
			int centerY = (this.panelTop + this.panelBottom) / 2;
			scaledText(g, "Choose a subcategory", center, centerY - 12, COLOR_TEXT, 2.0F);
			g.centeredText(this.font, "Select a subcategory on the left to view its settings.",
					center, centerY + 10, COLOR_MUTED);
		}

		// Widgets are drawn on top of the panel, like in any vanilla screen.
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private void drawPanel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
		g.fill(x - 2, y - 2, x + width + 2, y + height + 2, COLOR_PANEL_BORDER);
		g.fill(x, y, x + width, y + height, COLOR_PANEL_BG);
	}

	private void drawRowLabel(GuiGraphicsExtractor g, int x, int row, String label) {
		g.text(this.font, label, x, rowY(row) + 6, COLOR_TEXT);
	}

	private boolean isMouseOver(double mouseX, double mouseY, int rowY) {
		return rowY >= 0 && insideRow(mouseX, mouseY, rowY);
	}

	private void scaledText(GuiGraphicsExtractor g, String text, int centerX, int centerY, int color,
			float scale) {
		g.pose().pushMatrix();
		g.pose().translate(centerX, centerY);
		g.pose().scale(scale, scale);
		int width = this.font.width(text);
		g.text(this.font, text, -width / 2, -5, color, true);
		g.pose().popMatrix();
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

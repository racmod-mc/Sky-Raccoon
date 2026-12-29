package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.prices.PriceBook;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Set;
import java.util.function.Consumer;

/**
 * The in-game configuration screen opened by {@code /raccoonsmod}, drawn in the classic Skyblocker /
 * MoulConfig style: a dark screen, a "Categories" list on the left with expandable submenus, and a
 * bordered settings panel on the right with a placeholder until a submenu is chosen.
 *
 * <p>The sidebar lists two categories: About (selected by default, shows the mod name and its
 * version) and Miscellaneous, collapsed at first, with the Drop Animations submenu. Clicking
 * Miscellaneous collapses or expands it; clicking Drop Animations opens or closes its settings
 * page. {@code Esc} or the X button in the top-right corner closes the whole screen. There is no
 * Done button: every change is saved immediately.</p>
 *
 * <p>The whole interface takes about 70% of the window and is centered, instead of filling the
 * screen: the dark backdrop only covers that centered area, so the live game stays visible on
 * all four sides. The title and the Categories heading are fuchsia, the About entry is pale
 * pink.</p>
 *
 * <p>The layout adapts to the GUI size: on tall windows the eight settings are a single column
 * (label on the left, widget on the right); on short windows (for example 427x240 at GUI scale 2)
 * they switch to a compact two-column layout so that every widget, the action buttons and the
 * status line stay inside the panel and on screen.</p>
 *
 * <p>Every setting is written to {@code config/raccoonmod.json}. The Test Animation button opens a
 * list of rarities to test, then saves, closes the screen, plays the test drop and asks the client
 * to reopen this screen on the same page once the animation is over.</p>
 */
public final class RaccoonConfigScreen extends Screen {
	private static final int ROW_HEIGHT = 20;
	private static final int ROW_SPACING = 24;
	private static final int CATEGORY_ROW_HEIGHT = 22;
	private static final int ROW_COUNT = 8;
	private static final int OUTER_PADDING = 6;
	private static final int TITLE_BAR_HEIGHT = 18;
	private static final int CLOSE_SIZE = 14;
	private static final int RARITY_ROW_HEIGHT = 14;
	private static final int RARITY_LIST_MIN_WIDTH = 92;
	private static final int TEST_ROW_HEIGHT = 16;

	/** Dark fill of the outer window frame; the two inner panels are pure black. */
	private static final int COLOR_OUTER_BG = 0xFF0A0A0A;
	private static final int COLOR_PANEL_BG = 0xFF000000;
	private static final int COLOR_PANEL_BORDER = 0xFF3A3A3A;
	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFA8A8A8;
	private static final int COLOR_GRAY = 0xFF888888;
	private static final int COLOR_PALE_PINK = 0xFFFFB6C1;
	private static final int COLOR_PALE_RED = 0xFFFFA0A0;
	private static final int COLOR_AQUA = 0xFF55FFFF;
	private static final int COLOR_GOLD = 0xFFFFD700;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;

	private static final String[] LABELS_FULL = {
			"Animation", "Item rarities", "Pets", "Dyes", "Crops", "Value filter",
			"Minimum value (coins)", "Volume"
	};
	private static final String[] LABELS_COMPACT = {
			"Animation", "Rarities", "Pets", "Dyes", "Crops", "Value filter",
			"Min value (coins)", "Volume"
	};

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
	private int aboutRowY;
	private int miscRowY;
	private int dropRowY = -1;
	private int closeX;
	private int closeY;
	/** Single-column layout when the window is tall enough, two compact columns otherwise. */
	private boolean compact;
	private int controlWidth;
	private int controlX;
	private int widgetHeight;
	private int cellHeight;

	private EditBox minimumValueBox;
	private Button rarityButton;
	/** True while the item rarity checklist dropdown is open. */
	private boolean rarityOpen;
	/** True while the Test Animation rarity picker is open. */
	private boolean testMenuOpen;
	private Component status;
	private int statusColor = COLOR_MUTED;
	/** True while the slider or the value field holds a change not written to disk yet. */
	private boolean dirty;

	private final String modName;
	private final String modVersion;

	/** The right panel shows exactly one page, or the placeholder when none is selected. */
	enum Page { ABOUT, NONE, DROP_ANIMATIONS }

	/** The Miscellaneous category is collapsed when the screen opens. */
	private boolean miscExpanded = false;
	/** The page shown on the right; About is selected when the screen opens. */
	private Page page = Page.ABOUT;

	public RaccoonConfigScreen(RaccoonModClient mod) {
		this(mod, Page.ABOUT, false);
	}

	/** Opens the screen directly on the given page and category state (used after a test animation). */
	RaccoonConfigScreen(RaccoonModClient mod, Page initialPage, boolean miscExpanded) {
		super(Component.literal("RaccoonMod"));
		this.mod = mod;
		this.page = initialPage == null ? Page.ABOUT : initialPage;
		this.miscExpanded = miscExpanded;
		this.status = summary();
		String name = "RaccoonMod";
		String version = "dev";
		ModContainer container = FabricLoader.getInstance().getModContainer(RaccoonModClient.MOD_ID).orElse(null);
		if (container != null) {
			name = container.getMetadata().getName();
			version = container.getMetadata().getVersion().getFriendlyString();
		}
		this.modName = name;
		this.modVersion = version;
		this.mod.config().itemRarities();
	}

	private boolean isPageOpen() {
		return this.page == Page.DROP_ANIMATIONS;
	}

	@Override
	protected void init() {
		RaccoonConfig config = this.mod.config();

		// The whole interface takes about 70% of the window, centered.
		int contentWidth = Math.max(240, Math.round(this.width * 0.70F));
		int contentHeight = Math.max(160, Math.round(this.height * 0.70F));
		int contentX = (this.width - contentWidth) / 2;
		int contentY = (this.height - contentHeight) / 2;
		this.leftWidth = Math.min(200, Math.max(120, contentWidth / 4));
		this.leftX = contentX;
		this.rightX = this.leftX + this.leftWidth + 10;
		this.rightWidth = Math.max(120, contentX + contentWidth - this.rightX);
		this.panelTop = contentY;
		this.panelBottom = contentY + contentHeight;
		this.aboutRowY = this.panelTop + 26;
		this.miscRowY = this.aboutRowY + CATEGORY_ROW_HEIGHT;
		this.dropRowY = this.miscExpanded ? this.miscRowY + CATEGORY_ROW_HEIGHT : -1;
		this.rarityOpen = false;
		// Close X button in the top-right corner of the outer frame's title bar.
		this.closeX = this.rightX + this.rightWidth + OUTER_PADDING - CLOSE_SIZE - 4;
		this.closeY = this.panelTop - TITLE_BAR_HEIGHT + 1;

		// The single-column page needs ~260 px inside the panel; short windows (such as
		// 427x240 at GUI scale 2) use two compact columns instead so nothing ends up off screen.
		this.compact = this.panelBottom - this.panelTop < 280;
		if (this.compact) {
			this.controlWidth = Math.max(40, (this.rightWidth - 24 - 8) / 2);
			this.controlX = this.rightX + 12;
			this.rowsTop = this.panelTop + 22;
			int footer = 6 + 9 + 2 + ROW_HEIGHT;
			this.actionY = this.panelBottom - footer;
			int rowsAvailable = Math.max(4 * 14, this.actionY - 4 - this.rowsTop);
			this.cellHeight = rowsAvailable / 4;
			this.widgetHeight = Math.max(10, Math.min(ROW_HEIGHT, this.cellHeight - 10));
			this.statusY = this.actionY + ROW_HEIGHT + 2;
		} else {
			this.rowsTop = this.panelTop + 34;
			this.cellHeight = ROW_SPACING;
			this.widgetHeight = ROW_HEIGHT;
			this.controlWidth = Math.min(150, Math.max(90, this.rightWidth / 3));
			this.controlX = this.rightX + this.rightWidth - this.controlWidth - 12;
			this.actionY = this.rowsTop + ROW_COUNT * ROW_SPACING + 4;
			this.statusY = this.actionY + ROW_HEIGHT + 4;
		}

		if (!isPageOpen()) {
			return;
		}

		if (this.testMenuOpen) {
			// Real buttons for the rarity picker: they draw above the panel and win mouse clicks.
			int menuX = testMenuX();
			int menuY = testMenuY();
			int menuW = testMenuWidth();
			DropTier[] tiers = DropTier.values();
			for (int i = 0; i < tiers.length; i++) {
				DropTier tier = tiers[i];
				Component label = Component.literal(tier.displayName())
						.withStyle(style -> style.withColor(tier.accentColor() & 0xFFFFFF));
				addRenderableWidget(Button.builder(label, button -> testAnimation(tier))
						.bounds(menuX + 2, menuY + i * TEST_ROW_HEIGHT + 1, menuW - 4, TEST_ROW_HEIGHT - 2).build());
			}
			addActionButtons();
			return;
		}

		// --- Drop Animations settings: vanilla widget on the right (or under its label when compact) ---
		int w = this.controlWidth;
		int h = this.widgetHeight;
		addRow(0, onOffButton(controlX(0), controlY(0), w, h, config.enabled,
				value -> config.enabled = value));
		this.rarityButton = Button.builder(Component.literal(raritySummary()),
				button -> {
					this.rarityOpen = !this.rarityOpen;
					this.testMenuOpen = false;
				})
				.bounds(controlX(1), controlY(1), w, h).build();
		addRow(1, this.rarityButton);
		addRow(2, onOffButton(controlX(2), controlY(2), w, h, config.includePets,
				value -> config.includePets = value));
		addRow(3, onOffButton(controlX(3), controlY(3), w, h, config.includeDyes,
				value -> config.includeDyes = value));
		addRow(4, onOffButton(controlX(4), controlY(4), w, h, config.includeCrops,
				value -> config.includeCrops = value));
		addRow(5, onOffButton(controlX(5), controlY(5), w, h, config.filterByValue,
				value -> {
					config.filterByValue = value;
					saveNow();
				}));

		this.minimumValueBox = new EditBox(this.font, controlX(6), controlY(6), w, h,
				Component.literal("Minimum value"));
		this.minimumValueBox.setMaxLength(18);
		this.minimumValueBox.setTextColor(COLOR_TEXT);
		this.minimumValueBox.setValue(Long.toString(Math.max(0L, config.minimumValue)));
		this.minimumValueBox.setResponder(this::onMinimumValueEdited);
		addRow(6, this.minimumValueBox);

		addRow(7, new VolumeSlider(controlX(7), controlY(7), w, h, config.volume));

		addActionButtons();
	}

	/** Action buttons at the bottom of the settings panel. */
	private void addActionButtons() {
		int buttonWidth = testButtonWidth();
		int buttonX = this.rightX + 12;
		addRenderableWidget(Button.builder(Component.literal("Test Animation"), button -> {
			this.testMenuOpen = !this.testMenuOpen;
			this.rarityOpen = false;
			rebuildWidgets();
		}).bounds(buttonX, this.actionY, buttonWidth, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Prices"), button -> refreshPrices())
				.bounds(buttonX + buttonWidth + 4, this.actionY, buttonWidth, ROW_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh Items"), button -> refreshItems())
				.bounds(buttonX + 2 * (buttonWidth + 4), this.actionY, buttonWidth, ROW_HEIGHT).build());
	}

	private int rowY(int row) {
		return this.rowsTop + row * this.cellHeight;
	}

	/** X of the control of a settings row (compact mode: two columns of four rows). */
	private int controlX(int row) {
		return this.compact ? this.controlX + (row / 4) * (this.controlWidth + 8) : this.controlX;
	}

	/** Y of the control of a settings row (compact mode: widget sits under its label). */
	private int controlY(int row) {
		return this.compact ? rowY(row % 4) + 10 : rowY(row);
	}

	/** Bottom of the control of a settings row, clamped so it never leaves the panel. */
	private int controlBottom(int row) {
		return Math.min(controlY(row) + this.widgetHeight, this.panelBottom - 2);
	}

	private void addRow(int row, AbstractWidget control) {
		control.setY(controlY(row));
		addRenderableWidget(control);
	}

	private CycleButton<Boolean> onOffButton(int x, int y, int width, int height, boolean initial,
			Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(initial)
				.displayState(CycleButton.DisplayState.VALUE)
				.create(x, y, width, height, Component.empty(), (button, value) -> {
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
			setStatus("Minimum value: " + ItemPrice.formatCoins(value), COLOR_GOLD);
			saveNow();
		} catch (NumberFormatException e) {
			this.minimumValueBox.setTextColor(COLOR_RED);
			setStatus("Amount too large.", COLOR_RED);
		}
	}

	private void testAnimation(DropTier tier) {
		if (!flush()) {
			return;
		}
		// The client queues the test drop and reopens the screen on the same page once it is over.
		this.mod.playTestAndReopen(tier, this.page, this.miscExpanded);
		this.minecraft.gui.setScreen(null);
		if (this.minecraft.gui.screen() instanceof ChatScreen) {
			// setScreen(null) can hand the chat screen back in 26.3; close it so the test is visible.
			this.minecraft.gui.setScreen(null);
		}
	}

	private void refreshPrices() {
		if (this.mod.prices().refreshAsync()) {
			setStatus("Refreshing prices...", COLOR_AQUA);
		} else {
			setStatus("Price refresh already running.", COLOR_YELLOW);
		}
	}

	private void refreshItems() {
		if (this.mod.items().refreshAsync()) {
			setStatus("Refreshing SkyBlock item list...", COLOR_AQUA);
		} else {
			setStatus("Item list refresh already running.", COLOR_YELLOW);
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
		return Component.literal("Prices: " + book.bazaarSize() + " BZ / " + book.auctionSize()
				+ " AH  |  Items: " + items);
	}

	@Override
	public void removed() {
		flush();
		// Keep the current page and category state so /rm reopens the same menu this session.
		this.mod.rememberScreenState(this.page, this.miscExpanded);
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// Minecraft 26.3 numbers mouse buttons from 1: 1 is the left button.
		if (event.button() == 1) {
			double x = event.x();
			double y = event.y();
			if (this.rarityOpen && this.rarityButton != null) {
				if (insideRarityList(x, y) && !insideActionRow(x, y)) {
					int index = (int) ((y - rarityListY()) / RARITY_ROW_HEIGHT);
					toggleRarity(DropTier.itemTiers().get(index));
					return true;
				}
				if (!insideRarityButton(x, y)) {
					// Click outside the open dropdown only closes it, except on an action button:
					// the dropdown closes and the button click still goes through.
					this.rarityOpen = false;
					if (!insideActionRow(x, y)) {
						return true;
					}
				}
			}
			if (this.testMenuOpen) {
				if (!insideTestPopup(x, y) && !insideTestButton(x, y)) {
					// Click outside the open picker closes it; action buttons still get the click.
					this.testMenuOpen = false;
					rebuildWidgets();
					if (!insideActionRow(x, y)) {
						return true;
					}
				}
			}
			if (x >= this.closeX && x < this.closeX + CLOSE_SIZE
					&& y >= this.closeY && y < this.closeY + CLOSE_SIZE) {
				onClose();
				return true;
			}
			if (insideRow(x, y, this.aboutRowY)) {
				// About always opens its page and collapses the categories; clicking it again keeps it open.
				this.page = Page.ABOUT;
				this.miscExpanded = false;
				rebuildWidgets();
				return true;
			}
			if (insideRow(x, y, this.miscRowY)) {
				this.miscExpanded = !this.miscExpanded;
				if (!this.miscExpanded && this.page == Page.DROP_ANIMATIONS) {
					this.page = Page.NONE;
				}
				rebuildWidgets();
				return true;
			}
			if (this.dropRowY >= 0 && insideRow(x, y, this.dropRowY)) {
				this.page = this.page == Page.DROP_ANIMATIONS ? Page.NONE : Page.DROP_ANIMATIONS;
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

	// ------------------------------------------------------------------ item rarities dropdown

	private int rarityListWidth() {
		return Math.max(this.rarityButton.getWidth(), RARITY_LIST_MIN_WIDTH);
	}

	private int rarityListX() {
		return Math.max(this.rightX + 4,
				Math.min(this.rarityButton.getX(), this.rightX + this.rightWidth - rarityListWidth() - 4));
	}

	private int rarityListY() {
		int below = this.rarityButton.getY() + this.rarityButton.getHeight();
		int height = DropTier.itemTiers().size() * RARITY_ROW_HEIGHT;
		return Math.max(this.panelTop + 2, Math.min(below, this.panelBottom - height - 4));
	}

	private boolean insideRarityButton(double x, double y) {
		return x >= this.rarityButton.getX() && x < this.rarityButton.getX() + this.rarityButton.getWidth()
				&& y >= this.rarityButton.getY() && y < this.rarityButton.getY() + this.rarityButton.getHeight();
	}

	private boolean insideRarityList(double x, double y) {
		int listX = rarityListX();
		int listY = rarityListY();
		return x >= listX && x < listX + rarityListWidth()
				&& y >= listY && y < listY + DropTier.itemTiers().size() * RARITY_ROW_HEIGHT;
	}

	private void toggleRarity(DropTier tier) {
		Set<DropTier> selected = this.mod.config().itemRarities();
		if (!selected.remove(tier)) {
			selected.add(tier);
		}
		this.rarityButton.setMessage(Component.literal(raritySummary()));
		saveNow();
	}

	private String raritySummary() {
		Set<DropTier> selected = this.mod.config().itemRarities();
		if (selected.size() >= DropTier.itemTiers().size()) {
			return "All";
		}
		if (selected.isEmpty()) {
			return "None";
		}
		if (selected.size() == 1) {
			return selected.iterator().next().displayName();
		}
		return selected.size() + " selected";
	}

	// ------------------------------------------------------------------ test animation picker

	private int testButtonWidth() {
		return Math.max(24, (this.rightWidth - 24 - 8) / 3);
	}

	private int testMenuWidth() {
		return Math.max(testButtonWidth(), 96);
	}

	private int testMenuX() {
		return Math.max(this.rightX + 4,
				Math.min(this.rightX + 12, this.rightX + this.rightWidth - testMenuWidth() - 4));
	}

	private int testMenuY() {
		int height = DropTier.values().length * TEST_ROW_HEIGHT;
		return Math.max(this.panelTop + 2, this.actionY - height - 2);
	}

	private boolean insideTestButton(double x, double y) {
		return x >= this.rightX + 12 && x < this.rightX + 12 + testButtonWidth()
				&& y >= this.actionY && y < this.actionY + ROW_HEIGHT;
	}

	private boolean insideActionRow(double x, double y) {
		int left = this.rightX + 12;
		int right = left + 3 * testButtonWidth() + 8;
		return x >= left && x < right && y >= this.actionY && y < this.actionY + ROW_HEIGHT;
	}

	private boolean insideTestPopup(double x, double y) {
		int menuX = testMenuX();
		int menuY = testMenuY();
		return x >= menuX && x < menuX + testMenuWidth()
				&& y >= menuY && y < menuY + DropTier.values().length * TEST_ROW_HEIGHT;
	}

	private void drawTestPopupFrame(GuiGraphicsExtractor g) {
		drawFrame(g, testMenuX(), testMenuY(), testMenuWidth(),
				DropTier.values().length * TEST_ROW_HEIGHT, 2, COLOR_OUTER_BG);
	}

	private void drawRarityDropdown(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = rarityListX();
		int y = rarityListY();
		int width = rarityListWidth();
		int height = DropTier.itemTiers().size() * RARITY_ROW_HEIGHT;
		drawFrame(g, x, y, width, height, 2, COLOR_OUTER_BG);
		Set<DropTier> selected = this.mod.config().itemRarities();
		for (int i = 0; i < DropTier.itemTiers().size(); i++) {
			DropTier tier = DropTier.itemTiers().get(i);
			int rowY = y + i * RARITY_ROW_HEIGHT;
			if (mouseX >= x && mouseX < x + width && mouseY >= rowY && mouseY < rowY + RARITY_ROW_HEIGHT) {
				g.fill(x + 1, rowY, x + width - 1, rowY + RARITY_ROW_HEIGHT, 0x30FFFFFF);
			}
			boolean checked = selected.contains(tier);
			int textX = x + 5;
			if (checked) {
				g.text(this.font, "\u2714", textX, rowY + 3, COLOR_GREEN, true);
			}
			int labelX = textX + this.font.width("\u2714") + 3;
			g.text(this.font, tier.displayName(), labelX, rowY + 3,
					0xFF000000 | (tier.accentColor() & 0xFFFFFF), true);
		}
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Outer grey-bordered frame around the title and both panels (70% centered area only).
		// A margin keeps the thicker outer border visible on the left, right and bottom too.
		int outerTop = this.panelTop - TITLE_BAR_HEIGHT;
		drawFrame(g, this.leftX - OUTER_PADDING, outerTop,
				this.rightX + this.rightWidth - this.leftX + 2 * OUTER_PADDING,
				this.panelBottom - outerTop + OUTER_PADDING, 3, COLOR_OUTER_BG);
		String titleText = this.title.getString();
		g.text(this.font, titleText, (this.width - this.font.width(titleText)) / 2,
				outerTop + 5, COLOR_PALE_PINK, true);
		boolean closeHovered = mouseX >= this.closeX && mouseX < this.closeX + CLOSE_SIZE
				&& mouseY >= this.closeY && mouseY < this.closeY + CLOSE_SIZE;
		if (closeHovered) {
			g.fill(this.closeX, this.closeY, this.closeX + CLOSE_SIZE, this.closeY + CLOSE_SIZE, 0x40FFFFFF);
		}
		g.centeredText(this.font, "X", this.closeX + CLOSE_SIZE / 2, this.closeY + 3,
				closeHovered ? COLOR_RED : COLOR_MUTED);

		// --- left panel: Categories with expandable submenu ---
		drawPanel(g, this.leftX, this.panelTop, this.leftWidth, this.panelBottom - this.panelTop);
		int leftCenter = this.leftX + this.leftWidth / 2;
		g.centeredText(this.font, "Categories", leftCenter, this.panelTop + 9, COLOR_PALE_PINK);

		// Expanded Miscellaneous category and its subcategory get a grey background.
		if (this.miscExpanded) {
			g.fill(this.leftX + 2, this.miscRowY, this.leftX + this.leftWidth - 2,
					this.dropRowY + CATEGORY_ROW_HEIGHT, COLOR_PANEL_BORDER);
		}

		boolean aboutHovered = isMouseOver(mouseX, mouseY, this.aboutRowY);
		if (aboutHovered) {
			g.fill(this.leftX + 2, this.aboutRowY, this.leftX + this.leftWidth - 2,
					this.aboutRowY + CATEGORY_ROW_HEIGHT, 0x30FFFFFF);
		}
		g.centeredText(this.font, "About", leftCenter, this.aboutRowY + 6, COLOR_TEXT);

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
					this.page == Page.DROP_ANIMATIONS ? COLOR_PALE_RED : COLOR_MUTED, true);
		}

		// --- right panel: settings ---
		drawPanel(g, this.rightX, this.panelTop, this.rightWidth, this.panelBottom - this.panelTop);

		if (this.page == Page.ABOUT) {
			int center = this.rightX + this.rightWidth / 2;
			int centerY = (this.panelTop + this.panelBottom) / 2;
			float nameScale = Math.min(2.0F, Math.max(1.0F, (this.rightWidth - 16.0F) / Math.max(1, this.font.width(this.modName))));
			scaledText(g, this.modName, center, centerY - 12, COLOR_PALE_PINK, nameScale);
			g.centeredText(this.font, "Version " + this.modVersion, center, centerY + 12, COLOR_PALE_PINK);
		} else if (isPageOpen()) {
			String[] labels = this.compact ? LABELS_COMPACT : LABELS_FULL;
			for (int row = 0; row < ROW_COUNT; row++) {
				if (this.compact) {
					g.text(this.font, labels[row], controlX(row), rowY(row % 4), COLOR_TEXT);
				} else {
					g.text(this.font, labels[row], this.rightX + 12, rowY(row) + 6, COLOR_TEXT);
				}
			}
			int center = this.rightX + this.rightWidth / 2;
			int statusTextY = this.compact ? this.statusY : this.statusY;
			if (statusTextY + 9 <= this.panelBottom) {
				g.centeredText(this.font, this.status, center, statusTextY, this.statusColor);
			}
		} else {
			int center = this.rightX + this.rightWidth / 2;
			int centerY = (this.panelTop + this.panelBottom) / 2;
			String title = "Choose a subcategory";
			float titleScale = Math.min(2.0F, Math.max(1.0F, (this.rightWidth - 16.0F) / Math.max(1, this.font.width(title))));
			scaledText(g, title, center, centerY - 10, COLOR_TEXT, titleScale);
			g.centeredText(this.font, "Pick a subcategory on the left.", center, centerY + 10, COLOR_MUTED);
		}

		if (this.testMenuOpen) {
			// Dark backing behind the picker buttons, drawn before the widgets so they sit on top.
			drawTestPopupFrame(g);
		}
		// Widgets are drawn on top of the panel, like in any vanilla screen.
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (this.rarityOpen && this.rarityButton != null) {
			drawRarityDropdown(g, mouseX, mouseY);
		}
	}

	private void drawPanel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
		drawFrame(g, x, y, width, height, 2, COLOR_PANEL_BG);
	}

	/** Draws a filled box with a grey border of the given thickness. */
	private void drawFrame(GuiGraphicsExtractor g, int x, int y, int width, int height, int thickness,
			int background) {
		g.fill(x - thickness, y - thickness, x + width + thickness, y + height + thickness,
				COLOR_PANEL_BORDER);
		g.fill(x, y, x + width, y + height, background);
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
		private VolumeSlider(int x, int y, int width, int height, float initialVolume) {
			super(x, y, width, height, Component.empty(), Math.max(0.0, Math.min(1.0, initialVolume)));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(Math.round(this.value * 100.0) + "%"));
		}

		@Override
		protected void applyValue() {
			RaccoonConfigScreen.this.mod.config().volume = (float) this.value;
			RaccoonConfigScreen.this.saveNow();
		}
	}
}

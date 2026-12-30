package com.raccoonmod.client;

import com.raccoonmod.chat.EmojiUsage;
import com.raccoonmod.chat.Emojis;
import com.raccoonmod.chat.Emojis.Category;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;

/**
 * Client-side emoji picker of the chat screen. A small button on each side of the chat bar (showing
 * the smile emoji) opens a panel with a search field, a row of category tabs (like a phone or Discord
 * emoji keyboard) and a scrollable grid of the Sky Raccoon emojis. The left button opens the panel
 * on the left, the right button opens it aligned on the right. Clicking an emoji inserts its
 * {@code :name:} token at the cursor of the chat message.
 *
 * <p>The first tab, {@link Category#FREQUENTLY_USED}, shows the emojis sent most often in chat
 * (from {@link EmojiUsage}); each other tab shows the emojis of one category, in catalog order.
 * Typing in the search field shows the matching emojis of every category instead. The search field
 * is an {@link EditBox} that is not registered as a screen widget: the chat screen mixin renders it
 * and gives it the keyboard focus while the panel is open.</p>
 */
public final class EmojiPicker {
	/** Emoji button left of the chat bar. */
	public static final int BUTTON_X = 4;
	public static final int BUTTON_WIDTH = 14;
	public static final int BUTTON_HEIGHT = 12;
	/** Left edge of the chat input once the emoji button is in front of it. */
	public static final int INPUT_X = BUTTON_X + BUTTON_WIDTH + 2;
	/** Space taken from the chat input on the right for the right emoji button and its gap. */
	public static final int RIGHT_RESERVED = BUTTON_X + BUTTON_WIDTH + 2;
	public static final int COLUMNS = 9;
	public static final int ROWS = 5;
	public static final int CELL = 20;
	public static final int PADDING = 6;
	public static final int SEARCH_HEIGHT = 14;
	/** Panel width: grid plus a small padding on each side. */
	public static final int WIDTH = COLUMNS * CELL + PADDING * 2;
	/** Category tabs: one cell below the search field, one per emoji category. */
	private static final int TABS_TOP = PADDING + SEARCH_HEIGHT + 2;
	private static final int TAB_HEIGHT = 16;
	private static final int TAB_WIDTH = COLUMNS * CELL / Category.values().length;
	private static final int GRID_TOP = TABS_TOP + TAB_HEIGHT + 2;
	/** Panel height: search field, category tabs, grid and padding. */
	public static final int HEIGHT = GRID_TOP + ROWS * CELL + PADDING;

	private static final FontDescription EMOJI_FONT = new FontDescription.Resource(EmojiComponents.FONT_ID);
	private static final int COLOR_PANEL = 0xFF14141A;
	private static final int COLOR_BORDER = 0xFF4A4A5A;
	private static final int COLOR_CELL_HOVER = 0xFF32323E;
	private static final int COLOR_SCROLL_TRACK = 0x30FFFFFF;
	private static final int COLOR_SCROLL_THUMB = 0xFF8A8A9A;
	private static final int COLOR_TAB_HOVER = 0x22FFFFFF;
	private static final int COLOR_TAB_ACCENT = 0xFF55FFFF;
	private static final int COLOR_HINT = 0xFF707078;

	private final Font font;
	private final EmojiUsage usage;
	private final EditBox search;
	private boolean open;
	private int x;
	private int y;
	private int scrollRow;
	private Category category;
	private List<Emojis.Emoji> results;

	public EmojiPicker(Font font, EmojiUsage usage) {
		this.font = font;
		this.usage = usage;
		// Like phone and Discord keyboards, start on Frequently Used once some emojis were used.
		this.category = this.frequentlyUsed().isEmpty() ? Category.SMILEYS : Category.FREQUENTLY_USED;
		this.results = this.emojisFor(this.category);
		this.search = new EditBox(font, 0, 0, WIDTH - PADDING * 2, SEARCH_HEIGHT, Component.literal("Search emojis"));
		this.search.setMaxLength(32);
		this.search.setResponder(value -> {
			this.results = value.trim().isEmpty() ? this.emojisFor(this.category) : Emojis.search(value);
			this.scrollRow = 0;
		});
		this.search.setVisible(false);
	}

	public EditBox search() {
		return this.search;
	}

	public boolean isOpen() {
		return this.open;
	}

	/** Emojis shown in the grid: the selected category, or the search matches of every category. */
	public List<Emojis.Emoji> results() {
		return this.results;
	}

	/** Selected tab, or {@code null} while a search shows results from every category. */
	public Category category() {
		return this.isSearching() ? null : this.category;
	}

	/** Emojis shown for a tab: the runtime Frequently Used list, or the catalog category. */
	private List<Emojis.Emoji> emojisFor(Category category) {
		return category == Category.FREQUENTLY_USED ? this.frequentlyUsed() : Emojis.byCategory(category);
	}

	private List<Emojis.Emoji> frequentlyUsed() {
		return this.usage == null ? List.of() : this.usage.frequentlyUsed();
	}

	/** Whether the search field currently filters the whole catalog. */
	public boolean isSearching() {
		return !this.search.getValue().trim().isEmpty();
	}

	/** Shows the emojis of a tab and clears the search text. */
	public void selectCategory(Category category) {
		this.category = category;
		this.search.setValue("");
		this.results = this.emojisFor(category);
		this.scrollRow = 0;
	}

	/** Category tab under the mouse, or {@code null} when the mouse is not on the tab row. */
	public Category tabAt(double mouseX, double mouseY) {
		if (!this.open) {
			return null;
		}
		int tabsX = this.x + PADDING;
		int tabsY = this.y + TABS_TOP;
		if (mouseY < tabsY || mouseY >= tabsY + TAB_HEIGHT
				|| mouseX < tabsX || mouseX >= tabsX + TAB_WIDTH * Category.values().length) {
			return null;
		}
		return Category.values()[(int) ((mouseX - tabsX) / TAB_WIDTH)];
	}

	/** X of the emoji button right of the chat bar. */
	public static int rightButtonX(int screenWidth) {
		return screenWidth - BUTTON_X - BUTTON_WIDTH;
	}

	/** Whether the mouse is on the emoji button left of the chat bar. */
	public static boolean isOverButton(double mouseX, double mouseY, int screenHeight) {
		int buttonY = screenHeight - 14;
		return mouseX >= BUTTON_X && mouseX < BUTTON_X + BUTTON_WIDTH
				&& mouseY >= buttonY && mouseY < buttonY + BUTTON_HEIGHT;
	}

	/** Whether the mouse is on the emoji button right of the chat bar. */
	public static boolean isOverRightButton(double mouseX, double mouseY, int screenWidth, int screenHeight) {
		int buttonX = rightButtonX(screenWidth);
		int buttonY = screenHeight - 14;
		return mouseX >= buttonX && mouseX < buttonX + BUTTON_WIDTH
				&& mouseY >= buttonY && mouseY < buttonY + BUTTON_HEIGHT;
	}

	/**
	 * Opens the panel above the chat bar, on the left or aligned on the right of the screen.
	 */
	public void open(int screenWidth, int screenHeight, boolean alignRight) {
		this.open = true;
		this.scrollRow = 0;
		this.search.setWidth(WIDTH - PADDING * 2);
		this.x = alignRight ? Math.max(BUTTON_X, screenWidth - BUTTON_X - WIDTH) : BUTTON_X;
		this.y = Math.max(4, screenHeight - 14 - 4 - HEIGHT);
		this.search.setX(this.x + PADDING);
		this.search.setY(this.y + PADDING);
		this.search.setValue("");
		this.results = this.emojisFor(this.category);
		this.search.setVisible(true);
	}

	public void close() {
		this.open = false;
		this.search.setVisible(false);
	}

	/** Whether the mouse is inside the open panel. */
	public boolean contains(double mouseX, double mouseY) {
		return this.open && mouseX >= this.x && mouseX < this.x + WIDTH && mouseY >= this.y && mouseY < this.y + HEIGHT;
	}

	/** Whether the mouse is on the search field. */
	public boolean isOverSearch(double mouseX, double mouseY) {
		return this.open
				&& mouseX >= this.search.getX() && mouseX < this.search.getX() + this.search.getWidth()
				&& mouseY >= this.search.getY() && mouseY < this.search.getY() + this.search.getHeight();
	}

	/** Index in {@link #results()} of the emoji cell under the mouse, or -1. */
	public int cellAt(double mouseX, double mouseY) {
		int gridX = this.x + PADDING;
		int gridY = this.y + GRID_TOP;
		if (mouseX < gridX || mouseX >= gridX + COLUMNS * CELL || mouseY < gridY || mouseY >= gridY + ROWS * CELL) {
			return -1;
		}
		int col = (int) ((mouseX - gridX) / CELL);
		int row = (int) ((mouseY - gridY) / CELL);
		int index = (this.scrollRow + row) * COLUMNS + col;
		return index < this.results.size() ? index : -1;
	}

	/** Scrolls the grid by one row (or one page while Shift is held). */
	public void scroll(double scrollY, boolean fast) {
		if (scrollY == 0.0) {
			return;
		}
		int step = fast ? ROWS : 1;
		int next = this.scrollRow + (scrollY > 0.0 ? -step : step);
		this.scrollRow = Math.max(0, Math.min(this.maxScrollRow(), next));
	}

	private int maxScrollRow() {
		int rows = (this.results.size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows - ROWS);
	}

	/** Draws the panel, the emoji grid, the scrollbar and the search field. */
	public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		fillRounded(graphics, this.x - 1, this.y - 1, WIDTH + 2, HEIGHT + 2, 3, COLOR_BORDER);
		fillRounded(graphics, this.x, this.y, WIDTH, HEIGHT, 2, COLOR_PANEL);

		int gridX = this.x + PADDING;
		int gridY = this.y + GRID_TOP;
		this.renderTabs(graphics, mouseX, mouseY);
		int hovered = this.cellAt(mouseX, mouseY);
		if (this.results.isEmpty()) {
			boolean noUsage = this.category == Category.FREQUENTLY_USED && !this.isSearching();
			Component empty = Component.literal(noUsage ? "No emojis used yet" : "No emoji found");
			int textX = gridX + (COLUMNS * CELL - this.font.width(empty)) / 2;
			int textY = gridY + (ROWS * CELL - 8) / 2;
			graphics.text(this.font, empty, textX, textY, COLOR_HINT, false);
		}
		for (int row = 0; row < ROWS; row++) {
			for (int col = 0; col < COLUMNS; col++) {
				int index = (this.scrollRow + row) * COLUMNS + col;
				if (index >= this.results.size()) {
					break;
				}
				int cellX = gridX + col * CELL;
				int cellY = gridY + row * CELL;
				if (index == hovered) {
					graphics.fill(cellX + 1, cellY + 1, cellX + CELL - 1, cellY + CELL - 1, COLOR_CELL_HOVER);
				}
				drawEmoji(graphics, this.font, this.results.get(index), cellX + 6, cellY + 6);
			}
		}
		int maxScroll = this.maxScrollRow();
		if (maxScroll > 0) {
			int trackX = this.x + WIDTH - 4;
			int trackTop = gridY;
			int trackBottom = gridY + ROWS * CELL;
			graphics.fill(trackX, trackTop, trackX + 2, trackBottom, COLOR_SCROLL_TRACK);
			int totalRows = maxScroll + ROWS;
			int thumbHeight = Math.max(8, (trackBottom - trackTop) * ROWS / totalRows);
			int thumbY = trackTop + (trackBottom - trackTop - thumbHeight) * this.scrollRow / maxScroll;
			graphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbHeight, COLOR_SCROLL_THUMB);
		}

		// The search field draws its own vanilla text-field background; the hint goes on top.
		this.search.extractRenderState(graphics, mouseX, mouseY, a);
		if (this.search.getValue().isEmpty()) {
			Component hint = Component.literal("Search emojis...").withStyle(Style.EMPTY.withItalic(true));
			graphics.text(this.font, hint, this.search.getX() + 7, this.search.getY() + 3, COLOR_HINT, false);
		}
	}

	/** Draws the row of category tabs and the name tooltip of the hovered tab. */
	private void renderTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Category[] categories = Category.values();
		int tabsX = this.x + PADDING;
		int tabsY = this.y + TABS_TOP;
		Category selected = this.category();
		Category hovered = this.tabAt(mouseX, mouseY);
		for (int i = 0; i < categories.length; i++) {
			Category tab = categories[i];
			int tabX = tabsX + i * TAB_WIDTH;
			if (tab == selected) {
				graphics.fill(tabX + 1, tabsY, tabX + TAB_WIDTH - 1, tabsY + TAB_HEIGHT, COLOR_CELL_HOVER);
				graphics.fill(tabX + 4, tabsY + TAB_HEIGHT - 2, tabX + TAB_WIDTH - 4, tabsY + TAB_HEIGHT, COLOR_TAB_ACCENT);
			} else if (tab == hovered) {
				graphics.fill(tabX + 1, tabsY, tabX + TAB_WIDTH - 1, tabsY + TAB_HEIGHT, COLOR_TAB_HOVER);
			}
			Emojis.Emoji icon = tab.icon();
			if (icon != null) {
				drawEmoji(graphics, this.font, icon, tabX + (TAB_WIDTH - 8) / 2, tabsY + (TAB_HEIGHT - 8) / 2);
			}
		}
		if (hovered != null) {
			graphics.setTooltipForNextFrame(this.font, Component.literal(hovered.label()), mouseX, mouseY);
		}
	}

	/** Draws the small emoji button left of the chat bar. */
	public static void renderButton(GuiGraphicsExtractor graphics, Font font, int x, int y, Emojis.Emoji emoji, boolean hovered) {
		graphics.fill(x, y, x + BUTTON_WIDTH, y + BUTTON_HEIGHT, hovered ? 0xFF55FFFF : COLOR_BORDER);
		graphics.fill(x + 1, y + 1, x + BUTTON_WIDTH - 1, y + BUTTON_HEIGHT - 1, hovered ? COLOR_CELL_HOVER : COLOR_PANEL);
		drawEmoji(graphics, font, emoji, x + 3, y + 2);
	}

	private static void drawEmoji(GuiGraphicsExtractor graphics, Font font, Emojis.Emoji emoji, int x, int y) {
		MutableComponent glyph = Component.literal(emoji.glyph()).withStyle(Style.EMPTY.withFont(EMOJI_FONT));
		graphics.text(font, glyph, x, y, 0xFFFFFFFF, false);
	}

	/** Draws a rectangle with small stepped rounded corners. */
	private static void fillRounded(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
		for (int row = 0; row < height; row++) {
			int distance = Math.min(row, height - 1 - row);
			int inset = distance >= radius ? 0 : radius - distance;
			if (width - 2 * inset > 0) {
				graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
			}
		}
	}
}

package com.raccoonmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated HUD editor for the Gemstone Combo HUD, opened by {@code /rm edit}.
 * Styled after Skysoft's Position Editor: a light snapping grid over the game,
 * drag to move, scroll to resize, Shift to snap to the screen center, and a
 * help panel with the shortcuts (G grid, R reset, arrows, Ctrl+Z / Ctrl+Y).
 */
final class GemstoneHudEditScreen extends Screen {
	private static final int GRID_SPACING = 5;
	private static final int GRID_COLOR = 0x2855FFFF;
	private static final int EDITOR_VEIL = 0x60000000;
	private static final int OUTLINE_COLOR = 0xFF55FFFF;
	private static final int FAINT_OUTLINE = 0x8055FFFF;
	private static final int OUTLINE_BORDER = 2;
	private static final int HIT_PADDING = 3;
	private static final int GUIDE_COLOR = 0xFF55FFFF;
	private static final int HIT_COLOR = 0x33000000;

	private static final int COLOR_TITLE = 0xFF5555;
	private static final int COLOR_SUBJECT = 0x55FFFF;
	private static final int COLOR_KEY = 0xFFFF55;
	private static final int COLOR_TEXT = 0xAAAAAA;
	private static final int HELP_LINE_HEIGHT = 10;
	private static final int HELP_PADDING = 5;

	private static final int MAX_HISTORY = 50;
	private static final float SCROLL_STEP = 0.1F;
	private static final long SCROLL_BURST_NANOS = 400_000_000L;
	private static final float CENTER_SNAP_DISTANCE = 10.0F;

	private final RaccoonModClient mod;
	private final Deque<Snapshot> undoStack = new ArrayDeque<>();
	private final Deque<Snapshot> redoStack = new ArrayDeque<>();

	private boolean gridEnabled = true;
	private boolean hovered;
	private boolean selected;
	private boolean dragging;
	private float dragOffsetX;
	private float dragOffsetY;
	private boolean guideX;
	private boolean guideY;

	private Snapshot scrollBefore;
	private long lastScrollNanos;

	private record Snapshot(float x, float y, float scale) {
	}

	private record Rect(int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
		}
	}

	private record Tip(String key, String text, int keyColor, int textColor) {
	}

	GemstoneHudEditScreen(RaccoonModClient mod) {
		super(Component.literal("Sky Raccoon HUD Editor"));
		this.mod = mod;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		flushScrollHistory();
		this.mod.saveConfig();
		super.removed();
	}

	// ------------------------------------------------------------------ layout

	private Rect hudRect() {
		RaccoonConfig config = this.mod.config();
		float scale = Mth.clamp(config.gemstoneComboHudScale, RaccoonConfig.MIN_GEMSTONE_HUD_SCALE,
				RaccoonConfig.MAX_GEMSTONE_HUD_SCALE);
		float cx = Mth.clamp(config.gemstoneComboHudX, 0.02F, 0.98F) * this.width;
		float cy = Mth.clamp(config.gemstoneComboHudY, 0.02F, 0.98F) * this.height;
		int halfW = Math.round(GemstoneComboHudRenderer.HUD_HALF_WIDTH * scale);
		int halfH = Math.round(GemstoneComboHudRenderer.HUD_HALF_HEIGHT * scale);
		return new Rect(Math.round(cx) - halfW, Math.round(cy) - halfH, halfW * 2, halfH * 2);
	}

	private boolean isOverHud(double mouseX, double mouseY) {
		Rect r = hudRect();
		return mouseX >= r.x - HIT_PADDING && mouseX < r.x + r.w + HIT_PADDING
				&& mouseY >= r.y - HIT_PADDING && mouseY < r.y + r.h + HIT_PADDING;
	}

	// ------------------------------------------------------------------ render

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (this.scrollBefore != null && System.nanoTime() - this.lastScrollNanos > SCROLL_BURST_NANOS) {
			flushScrollHistory();
		}
		this.hovered = isOverHud(mouseX, mouseY);
		RaccoonConfig config = this.mod.config();

		// Translucent veil over the game, like Skysoft's editor.
		g.fill(0, 0, this.width, this.height, EDITOR_VEIL);
		if (this.gridEnabled) {
			drawGrid(g);
		}

		// HUD outline: faint when idle, cyan when hovered, dragged or selected.
		Rect rect = hudRect();
		boolean active = this.hovered || this.dragging || this.selected;
		if (active) {
			g.fill(rect.x - 2, rect.y - 2, rect.x + rect.w + 2, rect.y + rect.h + 2, HIT_COLOR);
			drawOutline(g, rect.x - 2, rect.y - 2, rect.w + 4, rect.h + 4, OUTLINE_BORDER, OUTLINE_COLOR);
		} else {
			drawOutline(g, rect.x - 2, rect.y - 2, rect.w + 4, rect.h + 4, 1, FAINT_OUTLINE);
		}

		// The real HUD, exactly as it looks in game (sample values when no combo is active).
		GemstoneComboManager manager = this.mod.gemstoneManager();
		int combo = Math.max(1, manager == null ? 12 : manager.combo());
		float progress = manager != null && manager.isActive() ? manager.progress() : 1.0F;
		float cx = Mth.clamp(config.gemstoneComboHudX, 0.02F, 0.98F) * this.width;
		float cy = Mth.clamp(config.gemstoneComboHudY, 0.02F, 0.98F) * this.height;
		GemstoneComboHudRenderer.drawCombo(g, this.font, config, combo, progress, System.nanoTime(), cx, cy, 1.0F);

		// Shift snap guides while dragging.
		if (this.dragging) {
			if (this.guideX) {
				g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, GUIDE_COLOR);
			}
			if (this.guideY) {
				g.fill(0, this.height / 2, this.width, this.height / 2 + 1, GUIDE_COLOR);
			}
		}

		drawHelp(g, config);
	}

	private void drawGrid(GuiGraphicsExtractor g) {
		for (int x = 0; x < this.width; x += GRID_SPACING) {
			g.fill(x, 0, x + 1, this.height, GRID_COLOR);
		}
		for (int y = 0; y < this.height; y += GRID_SPACING) {
			g.fill(0, y, this.width, y + 1, GRID_COLOR);
		}
	}

	private static void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int thickness, int color) {
		int right = x + w;
		int bottom = y + h;
		g.fill(x, y, right, y + thickness, color);
		g.fill(x, bottom - thickness, right, bottom, color);
		g.fill(x, y + thickness, x + thickness, bottom - thickness, color);
		g.fill(right - thickness, y + thickness, right, bottom - thickness, color);
	}

	private void drawHelp(GuiGraphicsExtractor g, RaccoonConfig config) {
		int px = Math.round(Mth.clamp(config.gemstoneComboHudX, 0.02F, 0.98F) * this.width);
		int py = Math.round(Mth.clamp(config.gemstoneComboHudY, 0.02F, 0.98F) * this.height);
		String position = "x: " + px + ", y: " + py + ", scale: "
				+ String.format(Locale.ROOT, "%.2f", config.gemstoneComboHudScale);

		List<Tip> tips = new ArrayList<>();
		tips.add(new Tip("Left-click drag", " to move", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Scroll-Wheel", " to resize", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Arrow Keys", " to move one pixel", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Hold Shift", " to snap to the center", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Double-click", " to select", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Right-click", " to open settings", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("R", " to reset", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("G", this.gridEnabled ? " to hide the snapping grid" : " to show the snapping grid",
				COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Ctrl+Z / Ctrl+Y", " to undo or redo", COLOR_KEY, COLOR_TEXT));
		tips.add(new Tip("Esc", " to close and save", COLOR_KEY, COLOR_TEXT));

		// 3 header lines (title, subject, position) + the shortcut lines.
		int lineCount = 3 + tips.size();
		int maxWidth = Math.max(this.font.width("Sky Raccoon HUD Editor"),
				Math.max(this.font.width("Gemstone Combo"), this.font.width(position)));
		for (Tip tip : tips) {
			int width = this.font.width(tip.key()) + this.font.width(tip.text());
			if (width > maxWidth) {
				maxWidth = width;
			}
		}
		int boxX = 6;
		int boxY = 6;
		int boxW = maxWidth + HELP_PADDING * 2;
		int boxH = lineCount * HELP_LINE_HEIGHT + HELP_PADDING * 2 - 1;
		g.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xC0000000);
		drawOutline(g, boxX, boxY, boxW, boxH, 1, FAINT_OUTLINE);
		int textX = boxX + HELP_PADDING;
		int textY = boxY + HELP_PADDING;
		g.text(this.font, "Sky Raccoon HUD Editor", textX, textY, COLOR_TITLE, false);
		textY += HELP_LINE_HEIGHT;
		g.text(this.font, "Gemstone Combo", textX, textY, COLOR_SUBJECT, false);
		textY += HELP_LINE_HEIGHT;
		drawPositionLine(g, textX, textY, position);
		textY += HELP_LINE_HEIGHT;
		for (Tip tip : tips) {
			int keyWidth = this.font.width(tip.key());
			g.text(this.font, tip.key(), textX, textY, tip.keyColor(), false);
			g.text(this.font, tip.text(), textX + keyWidth, textY, tip.textColor(), false);
			textY += HELP_LINE_HEIGHT;
		}
	}

	/** Draws the position line with grey labels and yellow values, like Skysoft's editor. */
	private void drawPositionLine(GuiGraphicsExtractor g, int x, int y, String position) {
		int next = x;
		String[] parts = position.split(", ");
		for (int i = 0; i < parts.length; i++) {
			if (i > 0) {
				g.text(this.font, ", ", next, y, COLOR_TEXT, false);
				next += this.font.width(", ");
			}
			String part = parts[i];
			int colon = part.indexOf(':');
			if (colon >= 0) {
				String name = part.substring(0, colon + 1);
				g.text(this.font, name, next, y, COLOR_TEXT, false);
				next += this.font.width(name);
				String value = part.substring(colon + 1);
				g.text(this.font, value, next, y, COLOR_KEY, false);
				next += this.font.width(value);
			} else {
				g.text(this.font, part, next, y, COLOR_KEY, false);
				next += this.font.width(part);
			}
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		flushScrollHistory();
		int mx = (int) event.x();
		int my = (int) event.y();
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (isOverHud(mx, my)) {
				RaccoonConfig config = this.mod.config();
				this.dragging = true;
				this.dragOffsetX = config.gemstoneComboHudX * this.width - (float) event.x();
				this.dragOffsetY = config.gemstoneComboHudY * this.height - (float) event.y();
				if (doubleClick) {
					this.selected = true;
				}
				return true;
			}
			// Clicking empty space clears the selection, like Skysoft's editor.
			this.dragging = false;
			this.selected = false;
			return super.mouseClicked(event, doubleClick);
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && isOverHud(mx, my)) {
			// Right-click opens the Gemstone Combo settings page.
			this.dragging = false;
			if (this.minecraft != null) {
				this.minecraft.gui.setScreen(new RaccoonConfigScreen(this.mod,
						RaccoonConfigScreen.Page.GEMSTONE_COMBO, false));
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !this.dragging) {
			return super.mouseDragged(event, dragX, dragY);
		}
		RaccoonConfig config = this.mod.config();
		float cx = (float) event.x() + this.dragOffsetX;
		float cy = (float) event.y() + this.dragOffsetY;
		this.guideX = false;
		this.guideY = false;
		if (event.hasShiftDown()) {
			// Snap to the screen center lines while Shift is held.
			if (Math.abs(cx - this.width / 2.0F) <= CENTER_SNAP_DISTANCE) {
				cx = this.width / 2.0F;
				this.guideX = true;
			}
			if (Math.abs(cy - this.height / 2.0F) <= CENTER_SNAP_DISTANCE) {
				cy = this.height / 2.0F;
				this.guideY = true;
			}
		} else if (this.gridEnabled) {
			cx = Math.round(cx / GRID_SPACING) * GRID_SPACING;
			cy = Math.round(cy / GRID_SPACING) * GRID_SPACING;
		}
		config.gemstoneComboHudX = Mth.clamp(cx / Math.max(1, this.width), 0.02F, 0.98F);
		config.gemstoneComboHudY = Mth.clamp(cy / Math.max(1, this.height), 0.02F, 0.98F);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.dragging) {
			this.dragging = false;
			this.guideX = false;
			this.guideY = false;
			this.mod.saveConfig();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!this.dragging && !isOverHud(mouseX, mouseY)) {
			return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}
		if (scrollY == 0.0) {
			return true;
		}
		RaccoonConfig config = this.mod.config();
		long now = System.nanoTime();
		if (this.scrollBefore == null) {
			this.scrollBefore = snapshot();
		}
		this.lastScrollNanos = now;
		float scale = Math.round((config.gemstoneComboHudScale + (float) scrollY * SCROLL_STEP) * 100.0F) / 100.0F;
		scale = Mth.clamp(scale, RaccoonConfig.MIN_GEMSTONE_HUD_SCALE, RaccoonConfig.MAX_GEMSTONE_HUD_SCALE);
		if (Math.abs(scale - config.gemstoneComboHudScale) > 0.0001F) {
			config.gemstoneComboHudScale = scale;
			this.mod.saveConfig();
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			// Default Screen behaviour: closes the screen; removed() saves the config.
			return super.keyPressed(event);
		}
		int key = event.key();
		// Ctrl+Z / Ctrl+Y (or Ctrl+Shift+Z) undo and redo.
		if (event.hasControlDown() && (key == InputConstants.KEY_Z || key == InputConstants.KEY_Y)) {
			flushScrollHistory();
			if (key == InputConstants.KEY_Y || event.hasShiftDown()) {
				redo();
			} else {
				undo();
			}
			return true;
		}
		if (key == InputConstants.KEY_G) {
			this.gridEnabled = !this.gridEnabled;
			return true;
		}
		boolean target = this.dragging || this.hovered || this.selected;
		if (target && key == InputConstants.KEY_R) {
			flushScrollHistory();
			reset();
			return true;
		}
		if (target && (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT
				|| key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN)) {
			flushScrollHistory();
			RaccoonConfig config = this.mod.config();
			Snapshot before = snapshot();
			int dx = key == InputConstants.KEY_LEFT ? -1 : key == InputConstants.KEY_RIGHT ? 1 : 0;
			int dy = key == InputConstants.KEY_UP ? -1 : key == InputConstants.KEY_DOWN ? 1 : 0;
			float cx = config.gemstoneComboHudX * this.width + dx;
			float cy = config.gemstoneComboHudY * this.height + dy;
			config.gemstoneComboHudX = Mth.clamp(cx / Math.max(1, this.width), 0.02F, 0.98F);
			config.gemstoneComboHudY = Mth.clamp(cy / Math.max(1, this.height), 0.02F, 0.98F);
			recordUndo(before);
			this.mod.saveConfig();
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------ history

	private Snapshot snapshot() {
		RaccoonConfig config = this.mod.config();
		return new Snapshot(config.gemstoneComboHudX, config.gemstoneComboHudY, config.gemstoneComboHudScale);
	}

	private void apply(Snapshot snapshot) {
		RaccoonConfig config = this.mod.config();
		config.gemstoneComboHudX = snapshot.x();
		config.gemstoneComboHudY = snapshot.y();
		config.gemstoneComboHudScale = snapshot.scale();
		this.mod.saveConfig();
	}

	private static boolean same(Snapshot a, Snapshot b) {
		return Math.abs(a.x() - b.x()) < 0.0001F && Math.abs(a.y() - b.y()) < 0.0001F
				&& Math.abs(a.scale() - b.scale()) < 0.0001F;
	}

	private void recordUndo(Snapshot before) {
		if (before == null || same(before, snapshot())) {
			return;
		}
		this.undoStack.push(before);
		while (this.undoStack.size() > MAX_HISTORY) {
			this.undoStack.removeLast();
		}
		this.redoStack.clear();
	}

	/** Groups a burst of scroll-wheel resizes into one undo step. */
	private void flushScrollHistory() {
		if (this.scrollBefore != null) {
			recordUndo(this.scrollBefore);
			this.scrollBefore = null;
		}
	}

	private void undo() {
		if (this.undoStack.isEmpty()) {
			return;
		}
		this.redoStack.push(snapshot());
		apply(this.undoStack.pop());
	}

	private void redo() {
		if (this.redoStack.isEmpty()) {
			return;
		}
		this.undoStack.push(snapshot());
		apply(this.redoStack.pop());
	}

	private void reset() {
		Snapshot before = snapshot();
		RaccoonConfig config = this.mod.config();
		config.gemstoneComboHudX = 0.5F;
		config.gemstoneComboHudY = 0.30F;
		config.gemstoneComboHudScale = 1.0F;
		recordUndo(before);
		this.mod.saveConfig();
	}
}

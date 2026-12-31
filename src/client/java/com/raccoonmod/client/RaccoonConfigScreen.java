package com.raccoonmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.gemstone.HsvColor;
import com.raccoonmod.powder.HeldDrill;
import com.raccoonmod.powder.HeldGemstoneDrill;
import com.raccoonmod.powder.PowderBoostState;
import com.raccoonmod.prices.ItemPrice;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The in-game configuration screen opened by {@code /raccoonsmod}, styled after Skysoft's
 * (MoulConfig) settings menu: a dark dimmed backdrop, a centered dark window with a title bar,
 * a "Categories" panel with an expandable tree on the left and a scrollable list of option cards
 * on the right.
 *
 * <p>Each option is a dark bordered card with its name in the left third, a grey description in
 * the right two thirds and its control below the name: a green/red toggle switch, a dropdown, a
 * text field, a slider, or a button row. Single and double quotes in descriptions are kept short.
 * The left tree holds About, Edit GUI, Chat (Prefix), Fun (Gemstone Combo), Mining,
 * Miscellaneous (Drop Animations) and Test; only one main category is open at a time. Every change
 * is saved immediately to {@code config/raccoonmod.json}.</p>
 *
 * <p>The Test Animation button opens a colored rarity picker; clicking a rarity saves, closes the
 * screen, plays the test drop and asks the client to reopen this screen on the same page once the
 * animation is over.</p>
 */
public final class RaccoonConfigScreen extends Screen {
	// --- MoulConfig-style layout constants ---
	private static final int BASE_WINDOW_WIDTH = 500;
	private static final int BASE_LEFT_PANEL_WIDTH = 140;
	private static final int MAX_WINDOW_HEIGHT = 400;
	private static final int CATEGORY_ROW_HEIGHT = 15;
	private static final int CARD_HEIGHT = 45;
	private static final int ACCORDION_HEIGHT = 20;
	private static final int CARD_SPACING = 5;
	private static final int CLOSE_SIZE = 14;
	private static final int SWITCH_WIDTH = 48;
	private static final int SWITCH_HEIGHT = 14;
	private static final int DROPDOWN_WIDTH = 80;
	private static final int DROPDOWN_HEIGHT = 14;
	private static final int FIELD_HEIGHT = 14;
	private static final int SLIDER_WIDTH = 55;
	private static final int SLIDER_HEIGHT = 16;
	private static final int COLOR_CARD_HEIGHT = 112;
	private static final int PICKER_TOP = 24;
	private static final int PICKER_DISC_SIZE = 64;
	private static final int PICKER_BAR_W = 10;
	private static final int PICKER_BAR_H = 64;
	private static final int PICKER_HEX_W = 68;
	private static final int PICKER_SWATCH = 16;
	private static final int SEARCH_ICON_SIZE = 18;
	private static final int POPUP_ROW_HEIGHT = 12;
	private static final int SOUND_POPUP_ROW_HEIGHT = 11;
	private static final long SWITCH_ANIMATION_MS = 500L;

	// --- MoulConfig-style colours ---
	private static final int COLOR_TEXT = 0xFFFFFFFF;
	private static final int COLOR_MUTED = 0xFFA8A8A8;
	private static final int COLOR_GRAY = 0xFF888888;
	private static final int COLOR_PALE_PINK = 0xFFFFB6C1;
	private static final int COLOR_AQUA = 0xFF55FFFF;
	private static final int COLOR_GOLD = 0xFFFFD700;
	private static final int COLOR_GREEN = 0xFF55FF55;
	private static final int COLOR_YELLOW = 0xFFFFFF55;
	private static final int COLOR_RED = 0xFFFF5555;
	private static final int COLOR_TITLE = 0xFFA0A0A0;
	private static final int COLOR_OPTION_NAME = 0xFFE0E0E0;
	private static final int COLOR_DESCRIPTION = 0xFFC0C0C0;
	private static final int COLOR_CATEGORY_DESCRIPTION = 0xFFB0B0B0;
	private static final int COLOR_CATEGORIES_HEADER = 0xFFA368EF;
	private static final int COLOR_CATEGORY = 0xFFAAAAAA;
	private static final int COLOR_SUBCATEGORY = 0xFF555555;
	private static final int COLOR_CATEGORY_SELECTED = 0xFF55FFFF;
	private static final int COLOR_SEPARATOR = 0xFF444444;

	/** Pixel art of MoulConfig's magnifier search icon (18x18). */
	private static final String[] SEARCH_ICON = {
			"          ####    ",
			"        ##abba##  ",
			"       #abccbbba# ",
			"       #bcbbbbbb# ",
			"      #bbbbbbbbbb#",
			"      #bbbbbbbbba#",
			"      #abbbbbbbbde",
			"      #dbbbbbcbafe",
			"       #abbccbade ",
			"      ghdaaaaadfe ",
			"     ghhgeddffee  ",
			"    ghhgi eeee    ",
			"   jhhgi          ",
			"  jhhgi           ",
			" jhhgi            ",
			"jhgji             ",
			"igji              ",
			"iii               "
	};

	private static final Identifier TEX_COLOR_WHEEL = Identifier.fromNamespaceAndPath(RaccoonModClient.MOD_ID,
			"textures/gui/color_wheel.png");

	private final RaccoonModClient mod;
	private final String modName;
	private final String modVersion;

	// layout (computed in init)
	private int windowX;
	private int windowY;
	private int windowWidth;
	private int windowHeight;
	private int leftPanelWidth;
	private int innerPadding;
	private int catsInnerLeft;
	private int catsInnerRight;
	private int optsInnerLeft;
	private int optsInnerRight;
	private int innerTop;
	private int innerBottom;
	private int searchX;
	private int searchY;
	private int closeX;
	private int closeY;

	// state
	private Page page = Page.ABOUT;
	private boolean miscExpanded = false;
	private boolean funExpanded = false;
	private boolean chatExpanded = false;
	private boolean miningExpanded = false;
	private boolean gemstoneComboOpen = true;
	private boolean valueFilterOpen = false;
	private boolean rarityOpen = false;
	private boolean testMenuOpen = false;
	private boolean levelUpOpen = false;
	private final java.util.Set<String> openChatPrefixes = new java.util.HashSet<>();
	private boolean soundPopupOpen = false;
	private String soundSearch = "";
	private int soundScroll = 0;
	private int soundMaxScroll = 0;
	private List<String> allSounds;
	private List<String> soundResults = List.of();
	private Focus focus = Focus.NONE;
	private String searchText = "";
	private String minValueText = "";
	private boolean minValueValid = true;
	private int optionsScroll = 0;
	private int maxOptionsScroll = 0;
	private int optionsTotalHeight = 0;
	/** Wrapped option descriptions, kept so each card does not re-wrap its text every frame. */
	private final Map<String, WrappedDescription> descriptionCache = new HashMap<>();
	/** Cached page description (recomputed at most twice a second and on page change). */
	private String cachedDescription;
	private Page cachedDescriptionPage;
	private boolean cachedDescriptionSearching;
	private long cachedDescriptionExpiryNanos;

	private record WrappedDescription(float scale, List<String> lines) {
	}

	private String draggingSlider = null;
	private boolean draggingOptionsBar = false;
	/** "disc", "value" or "opacity" while a color picker control is dragged. */
	private String draggingPicker = null;
	/** Option id of the color picker card being dragged. */
	private String draggingPickerId = null;
	private float pickerHue = 0.0F;
	private float pickerSat = 0.0F;
	private float pickerVal = 1.0F;
	private String pickerInitId = null;
	private int pickerLastRgb = -1;
	private String hexEdit = "";
	private Component status;
	private int statusColor = COLOR_MUTED;

	private final List<PlacedOpt> placedOptions = new ArrayList<>();
	/** Animated position (0 = off, 1 = on) of each toggle switch, keyed by option id. */
	private final Map<String, SwitchAnim> switchAnimations = new HashMap<>();

	private final String modTitle = "Sky Raccoon";

	/** The right panel shows exactly one page, or the placeholder when none is selected. */
	enum Page { ABOUT, NONE, MISC, DROP_ANIMATIONS, GEMSTONE_COMBO, POWDER_MINING, MINING, CHAT, CHAT_PREFIX, TEST }

	private enum Focus { NONE, SEARCH, MIN_VALUE, SOUND_SEARCH, COLOR_HEX }

	private enum OptKind { ACCORDION, BOOL, DROPDOWN, SOUND, VALUE, SLIDER, BUTTONS, TEST, COLOR }

	private static final int KIND_ABOUT = 0;
	private static final int KIND_MISC = 1;
	private static final int KIND_DROP = 2;
	private static final int KIND_TEST = 3;
	private static final int KIND_FUN = 4;
	private static final int KIND_GEMSTONE = 5;
	private static final int KIND_MINING = 6;
	private static final int KIND_CHAT = 7;
	private static final int KIND_CHAT_PREFIX = 8;
	private static final int KIND_EDIT_GUI = 9;
	private static final int KIND_POWDER_MINING = 10;
	private static final int TEST_BUTTON_WIDTH = 100;
	private static final int ABOUT_BUTTON_WIDTH = 130;
	private static final int ABOUT_BUTTON_HEIGHT = 18;
	private static final int ABOUT_BUTTON_GAP = 8;

	private static final class Opt {
		final OptKind kind;
		final String id;
		final String title;
		final String description;
		final int height;
		int depth;

		Opt(OptKind kind, String id, String title, String description, int height, int depth) {
			this.kind = kind;
			this.id = id;
			this.title = title;
			this.description = description;
			this.height = height;
			this.depth = depth;
		}
	}

	private static final class PlacedOpt {
		final Opt opt;
		final int x;
		final int y;
		final int w;
		final int h;

		PlacedOpt(Opt opt, int x, int y, int w, int h) {
			this.opt = opt;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}
	}

	private static final class CatRow {
		final int kind;
		final String label;
		final int indent;
		final boolean selected;
		final boolean hasChildren;
		final boolean expanded;
		final int centerY;

		CatRow(int kind, String label, int indent, boolean selected, boolean hasChildren, boolean expanded, int centerY) {
			this.kind = kind;
			this.label = label;
			this.indent = indent;
			this.selected = selected;
			this.hasChildren = hasChildren;
			this.expanded = expanded;
			this.centerY = centerY;
		}
	}

	private record Rect(int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
		}
	}

	private static final class SwitchAnim {
		float progress;
		long lastUpdateNanos;

		SwitchAnim(float progress) {
			this.progress = progress;
			this.lastUpdateNanos = System.nanoTime();
		}
	}

	public RaccoonConfigScreen(RaccoonModClient mod) {
		this(mod, Page.ABOUT, false);
	}

	/** Opens the screen directly on the given page and category state (used after a test animation). */
	RaccoonConfigScreen(RaccoonModClient mod, Page initialPage, boolean miscExpanded) {
		super(Component.literal("Sky Raccoon"));
		this.mod = mod;
		this.page = initialPage == null ? Page.ABOUT : initialPage;
		this.miscExpanded = miscExpanded || this.page == Page.MISC || this.page == Page.DROP_ANIMATIONS;
		this.funExpanded = this.page == Page.GEMSTONE_COMBO;
		this.miningExpanded = this.page == Page.MINING || this.page == Page.POWDER_MINING;
		this.chatExpanded = this.page == Page.CHAT || this.page == Page.CHAT_PREFIX;
		String name = "Sky Raccoon";
		String version = "dev";
		ModContainer container = FabricLoader.getInstance().getModContainer(RaccoonModClient.MOD_ID).orElse(null);
		if (container != null) {
			name = container.getMetadata().getName();
			version = container.getMetadata().getVersion().getFriendlyString();
		}
		this.modName = name;
		this.modVersion = version;
		RaccoonConfig config = this.mod.config();
		config.itemRarities();
		this.minValueText = Long.toString(Math.max(0L, config.minimumValue));
	}

	@Override
	protected void init() {
		RaccoonConfig config = this.mod.config();
		config.itemRarities();
		int guiScale = this.minecraft == null ? 2 : this.minecraft.getWindow().getGuiScale();
		int pad = 100 / Math.max(2, guiScale);
		pad = Math.min(pad, Math.max(8, Math.min(this.width, this.height) / 8));
		this.windowWidth = Math.max(120, Math.min(BASE_WINDOW_WIDTH, this.width - pad));
		this.windowHeight = Math.max(90, Math.min(MAX_WINDOW_HEIGHT, this.height - pad));
		this.windowX = (this.width - this.windowWidth) / 2;
		this.windowY = (this.height - this.windowHeight) / 2;
		this.innerPadding = Math.max(3, 20 / Math.max(2, guiScale));
		this.leftPanelWidth = this.windowWidth >= 320
				? BASE_LEFT_PANEL_WIDTH
				: Math.max(66, Math.min(BASE_LEFT_PANEL_WIDTH, this.windowWidth * 36 / 100));
		int x = this.windowX;
		int y = this.windowY;
		this.catsInnerLeft = x + 4 + this.innerPadding;
		this.catsInnerRight = x + this.leftPanelWidth + 4 - this.innerPadding;
		this.innerTop = y + 49 + this.innerPadding;
		this.innerBottom = y + this.windowHeight - 5 - this.innerPadding;
		this.optsInnerLeft = x + this.leftPanelWidth + 9 + this.innerPadding;
		this.optsInnerRight = x + this.windowWidth - 5 - this.innerPadding;
		this.searchX = this.optsInnerRight - 20;
		this.searchY = this.innerTop - (20 + this.innerPadding) / 2 - 9;
		this.closeX = x + this.windowWidth - 4 - CLOSE_SIZE - 4;
		this.closeY = y + 8;

		// transient state resets when the screen opens or resizes
		this.switchAnimations.clear();
		this.rarityOpen = false;
		this.testMenuOpen = false;
		this.soundPopupOpen = false;
		this.soundSearch = "";
		this.soundScroll = 0;
		setFocus(Focus.NONE);
		this.draggingSlider = null;
		this.draggingOptionsBar = false;
		this.draggingPicker = null;
		this.draggingPickerId = null;
		this.hexEdit = "";
		this.pickerInitId = null;
		this.descriptionCache.clear();
		this.cachedDescription = null;
		layoutOptions();
	}

	// ------------------------------------------------------------------ model

	private boolean isSearching() {
		return !this.searchText.trim().isEmpty();
	}

	private List<Opt> coreOptions() {
		return List.of(
				new Opt(OptKind.BOOL, "anim", "Animation",
						"Master switch. When off, no drop triggers the animation.", CARD_HEIGHT, 0),
				new Opt(OptKind.DROPDOWN, "rarities", "Item rarities",
						"Item rarities that trigger the animation.", CARD_HEIGHT, 0),
				new Opt(OptKind.BOOL, "pets", "Pets",
						"Play the animation for PET DROP messages.", CARD_HEIGHT, 0),
				new Opt(OptKind.BOOL, "dyes", "Dyes",
						"Play the animation for dye drops.", CARD_HEIGHT, 0),
				new Opt(OptKind.BOOL, "crops", "Crops",
						"Play the animation for Crop Fever drops.", CARD_HEIGHT, 0),
				new Opt(OptKind.SLIDER, "volume", "Volume",
						"Sound volume of the animation.", CARD_HEIGHT, 0)
		);
	}

	private record ChatPrefixGroup(String id, String title, String description, List<Opt> options) {
	}

	private List<ChatPrefixGroup> chatPrefixGroups() {
		return List.of(
				new ChatPrefixGroup("prefixfriends", "Friends", "Friends chat prefix badge.", List.of(
						new Opt(OptKind.BOOL, "chatfriend", "Enabled",
								"Show the Friends chat prefix as a badge.", CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatfriendcolor", "Color",
								"Badge color for Friends chat.", COLOR_CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatfriendtextcolor", "Text Color",
								"Badge text color for Friends chat.", COLOR_CARD_HEIGHT, 1))),
				new ChatPrefixGroup("prefixguild", "Guild", "Guild chat prefix badge.", List.of(
						new Opt(OptKind.BOOL, "chatguild", "Enabled",
								"Show the Guild chat prefix as a badge.", CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatguildcolor", "Color",
								"Badge color for Guild chat.", COLOR_CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatguildtextcolor", "Text Color",
								"Badge text color for Guild chat.", COLOR_CARD_HEIGHT, 1))),
				new ChatPrefixGroup("prefixparty", "Party", "Party chat prefix badge.", List.of(
						new Opt(OptKind.BOOL, "chatparty", "Enabled",
								"Show the Party chat prefix as a badge.", CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatpartycolor", "Color",
								"Badge color for Party chat.", COLOR_CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatpartytextcolor", "Text Color",
								"Badge text color for Party chat.", COLOR_CARD_HEIGHT, 1))),
				new ChatPrefixGroup("prefixofficer", "Officer", "Officer chat prefix badge.", List.of(
						new Opt(OptKind.BOOL, "chatofficer", "Enabled",
								"Show the Officer chat prefix as a badge.", CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatofficercolor", "Color",
								"Badge color for Officer chat.", COLOR_CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatofficertextcolor", "Text Color",
								"Badge text color for Officer chat.", COLOR_CARD_HEIGHT, 1))),
				new ChatPrefixGroup("prefixprivate", "Private Message", "Private message To/From badge.", List.of(
						new Opt(OptKind.BOOL, "chatprivate", "Enabled",
								"Show the private message To/From prefix as a badge.", CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatprivatecolor", "Color",
								"Badge color for private messages.", COLOR_CARD_HEIGHT, 1),
						new Opt(OptKind.COLOR, "chatprivatetextcolor", "Text Color",
								"Badge text color for private messages.", COLOR_CARD_HEIGHT, 1)))
		);
	}

	private List<Opt> chatPrefixOptions() {
		List<Opt> all = new ArrayList<>();
		for (ChatPrefixGroup group : chatPrefixGroups()) {
			all.add(new Opt(OptKind.ACCORDION, group.id(), group.title(), group.description(), ACCORDION_HEIGHT, 0));
			for (Opt opt : group.options()) {
				opt.depth = 0;
				all.add(opt);
			}
		}
		return all;
	}

	private Opt chatEmojiOption() {
		return new Opt(OptKind.BOOL, "emojis", "Emojis",
				"Show :emoji_name: as emojis in chat. Press Tab for suggestions.", CARD_HEIGHT, 0);
	}

	private List<Opt> valueFilterOptions() {
		return List.of(
				new Opt(OptKind.BOOL, "value", "Value filter",
						"Only animate drops worth more than the minimum value.", CARD_HEIGHT, 0),
				new Opt(OptKind.VALUE, "minvalue", "Minimum value",
						"Minimum coin value for the value filter.", CARD_HEIGHT, 0)
		);
	}

	private List<Opt> levelUpOptions() {
		return List.of(
				new Opt(OptKind.BOOL, "levelup", "Level Up animation",
						"Play the animation when you gain a SkyBlock level.", CARD_HEIGHT, 0),
				new Opt(OptKind.SOUND, "levelupsound", "Level Up sound",
						"Sound played when the Level Up animation starts.", CARD_HEIGHT, 0),
				new Opt(OptKind.SLIDER, "levelupvolume", "Level Up volume",
						"Sound volume of the Level Up sound.", CARD_HEIGHT, 0),
				new Opt(OptKind.TEST, "levelupsoundtest", "Sound Test",
						"Play the selected Level Up sound.", CARD_HEIGHT, 0)
		);
	}

	private List<Opt> gemstoneComboOptions() {
		return List.of(
				new Opt(OptKind.BOOL, "gemcombo", "Gemstone Combo",
						"Count gemstone blocks broken in Dwarven Mines, Crystal Hollows and Mineshafts. The combo resets after 5 seconds.", CARD_HEIGHT, 0),
				new Opt(OptKind.BOOL, "gemsplash", "Splash Text",
						"Show a Good, Great, Wow, Awesome, Amazing or Perfect splash on Pristine drops.", CARD_HEIGHT, 0),
				new Opt(OptKind.COLOR, "gemcolor", "Color",
						"HUD color. Click the square for Chroma.", COLOR_CARD_HEIGHT, 0),
				new Opt(OptKind.SLIDER, "gemsize", "HUD Size",
						"Size of the Gemstone Combo HUD, from 0.5x to 2.5x.", CARD_HEIGHT, 0),
				new Opt(OptKind.TEST, "testGemstone", "Gemstone Test",
						"Play a test Gemstone Combo and a Pristine splash.", CARD_HEIGHT, 0)
		);
	}

	private List<Opt> powderMiningOptions() {
		return List.of(
				new Opt(OptKind.BOOL, "powdersplash", "Mithril Powder Splash",
						"Show a Mithril Powder splash on each Mithril block mined in the Dwarven Mines, including Mining Spread blocks. The color shows the block base amount.", CARD_HEIGHT, 0),
				new Opt(OptKind.BOOL, "gempowdersplash", "Gemstone Powder Splash",
						"Show a Gemstone Powder splash when a Crystal Hollows treasure chest gives Gemstone Powder.", CARD_HEIGHT, 0)
		);
	}

	private Opt divanParticlesOption() {
		return new Opt(OptKind.BOOL, "divanparticles", "Divan Particles",
				"Hide the white, yellow and orange coating dust particles around a full Armor of Divan.", CARD_HEIGHT, 0);
	}

	private List<Opt> actionOptions() {
		return List.of(
				new Opt(OptKind.BUTTONS, "actions", "Actions",
						"Play a test animation, or refresh prices and the item list.", CARD_HEIGHT, 0)
		);
	}

	private List<Opt> testOptions() {
		return List.of(
				new Opt(OptKind.TEST, "testDrops", "Drop Animation",
						"Play a random drop animation.", CARD_HEIGHT, 0),
				new Opt(OptKind.TEST, "testLevelUp", "Level Up Animation",
						"Play the Level Up animation for a random level.", CARD_HEIGHT, 0),
				new Opt(OptKind.TEST, "testLevelUpSound", "Level Up Sound",
						"Play the selected Level Up sound.", CARD_HEIGHT, 0)
		);
	}

	private List<Opt> searchableOptions() {
		List<Opt> all = new ArrayList<>();
		all.addAll(coreOptions());
		all.addAll(valueFilterOptions());
		all.addAll(actionOptions());
		all.addAll(testOptions());
		all.addAll(levelUpOptions());
		all.addAll(gemstoneComboOptions());
		all.add(chatEmojiOption());
		all.addAll(chatPrefixOptions());
		all.add(divanParticlesOption());
		all.addAll(powderMiningOptions());
		all.add(new Opt(OptKind.ACCORDION, "levelUp", "Level Up",
				"SkyBlock level up animation and sound.", ACCORDION_HEIGHT, 0));
		all.add(new Opt(OptKind.ACCORDION, "gemstoneCombo", "Gemstone Combo",
				"Gemstone mining combo HUD, color, size and Pristine splash text.", ACCORDION_HEIGHT, 0));
		return all;
	}

	private List<Opt> buildOptionDefs() {
		List<Opt> defs = new ArrayList<>();
		if (isSearching()) {
			String[] words = this.searchText.trim().toLowerCase(Locale.ROOT).split(" +");
			for (Opt opt : searchableOptions()) {
				if (matchesSearch(opt, words)) {
					opt.depth = 0;
					defs.add(opt);
				}
			}
			return defs;
		}
		if (this.page == Page.MISC) {
			defs.add(new Opt(OptKind.ACCORDION, "levelUp", "Level Up", null, ACCORDION_HEIGHT, 0));
			if (this.levelUpOpen) {
				for (Opt opt : levelUpOptions()) {
					opt.depth = 1;
					defs.add(opt);
				}
			}
			return defs;
		}
		if (this.page == Page.MINING) {
			defs.add(divanParticlesOption());
			return defs;
		}
		if (this.page == Page.POWDER_MINING) {
			// The two splash switches are shown directly, without an accordion.
			for (Opt opt : powderMiningOptions()) {
				opt.depth = 0;
				defs.add(opt);
			}
			return defs;
		}
		if (this.page == Page.CHAT) {
			defs.add(chatEmojiOption());
			return defs;
		}
		if (this.page == Page.CHAT_PREFIX) {
			for (ChatPrefixGroup group : chatPrefixGroups()) {
				defs.add(new Opt(OptKind.ACCORDION, group.id(), group.title(), null, ACCORDION_HEIGHT, 0));
				if (this.openChatPrefixes.contains(group.id())) {
					for (Opt opt : group.options()) {
						opt.depth = 1;
						defs.add(opt);
					}
				}
			}
			return defs;
		}
		if (this.page == Page.GEMSTONE_COMBO) {
			defs.add(new Opt(OptKind.ACCORDION, "gemstoneCombo", "Gemstone Combo", null, ACCORDION_HEIGHT, 0));
			if (this.gemstoneComboOpen) {
				for (Opt opt : gemstoneComboOptions()) {
					opt.depth = 1;
					defs.add(opt);
				}
			}
			return defs;
		}
		if (this.page == Page.TEST) {
			for (Opt opt : testOptions()) {
				opt.depth = 0;
				defs.add(opt);
			}
			return defs;
		}
		if (this.page != Page.DROP_ANIMATIONS) {
			return defs;
		}
		for (Opt opt : coreOptions()) {
			opt.depth = 0;
			defs.add(opt);
		}
		defs.add(new Opt(OptKind.ACCORDION, "valueFilter", "Value Filter", null, ACCORDION_HEIGHT, 0));
		if (this.valueFilterOpen) {
			for (Opt opt : valueFilterOptions()) {
				opt.depth = 1;
				defs.add(opt);
			}
		}
		for (Opt opt : actionOptions()) {
			opt.depth = 0;
			defs.add(opt);
		}
		return defs;
	}

	private boolean matchesSearch(Opt opt, String[] words) {
		String haystack = (opt.title + " " + (opt.description == null ? "" : opt.description))
				.toLowerCase(Locale.ROOT);
		for (String word : words) {
			if (!word.isEmpty() && !haystack.contains(word)) {
				return false;
			}
		}
		return true;
	}

	private void layoutOptions() {
		List<Opt> defs = buildOptionDefs();
		int optionWidthDefault = this.optsInnerRight - this.optsInnerLeft - 20;
		int total = 0;
		for (Opt opt : defs) {
			total += opt.height + CARD_SPACING;
		}
		this.optionsTotalHeight = total;
		int visibleHeight = this.innerBottom - this.innerTop;
		this.maxOptionsScroll = Math.max(0, total - visibleHeight + 6);
		if (this.optionsScroll > this.maxOptionsScroll) {
			this.optionsScroll = this.maxOptionsScroll;
		}
		if (this.optionsScroll < 0) {
			this.optionsScroll = 0;
		}
		this.placedOptions.clear();
		int y = this.innerTop + 5 - this.optionsScroll;
		for (Opt opt : defs) {
			int w = optionWidthDefault - (opt.depth > 0 ? 2 * this.innerPadding * opt.depth : 0);
			int x = (this.optsInnerLeft + this.optsInnerRight - w) / 2 - 5;
			this.placedOptions.add(new PlacedOpt(opt, x, y, w, opt.height));
			y += opt.height + CARD_SPACING;
		}
	}

	private PlacedOpt placedOption(String id) {
		for (PlacedOpt placed : this.placedOptions) {
			if (placed.opt.id.equals(id)) {
				return placed;
			}
		}
		return null;
	}

	private boolean boolValue(String id) {
		RaccoonConfig config = this.mod.config();
		return switch (id) {
			case "anim" -> config.enabled;
			case "pets" -> config.includePets;
			case "dyes" -> config.includeDyes;
			case "crops" -> config.includeCrops;
			case "value" -> config.filterByValue;
			case "levelup" -> config.levelUpAnimation;
			case "gemcombo" -> config.gemstoneCombo;
			case "gemsplash" -> config.gemstoneSplash;
			case "divanparticles" -> config.hideDivanCoatingParticles;
			case "powdersplash" -> config.powderMiningSplash;
			case "gempowdersplash" -> config.gemstonePowderSplash;
			case "emojis" -> config.chatEmojis;
			case "chatfriend" -> config.chatPrefixFriends;
			case "chatguild" -> config.chatPrefixGuild;
			case "chatparty" -> config.chatPrefixParty;
			case "chatofficer" -> config.chatPrefixOfficer;
			case "chatprivate" -> config.chatPrefixPrivate;
			default -> false;
		};
	}

	private void toggleBool(String id) {
		RaccoonConfig config = this.mod.config();
		switch (id) {
			case "anim" -> config.enabled = !config.enabled;
			case "pets" -> config.includePets = !config.includePets;
			case "dyes" -> config.includeDyes = !config.includeDyes;
			case "crops" -> config.includeCrops = !config.includeCrops;
			case "value" -> config.filterByValue = !config.filterByValue;
			case "levelup" -> config.levelUpAnimation = !config.levelUpAnimation;
			case "gemcombo" -> config.gemstoneCombo = !config.gemstoneCombo;
			case "gemsplash" -> config.gemstoneSplash = !config.gemstoneSplash;
			case "divanparticles" -> config.hideDivanCoatingParticles = !config.hideDivanCoatingParticles;
			case "powdersplash" -> config.powderMiningSplash = !config.powderMiningSplash;
			case "gempowdersplash" -> config.gemstonePowderSplash = !config.gemstonePowderSplash;
			case "emojis" -> config.chatEmojis = !config.chatEmojis;
			case "chatfriend" -> config.chatPrefixFriends = !config.chatPrefixFriends;
			case "chatguild" -> config.chatPrefixGuild = !config.chatPrefixGuild;
			case "chatparty" -> config.chatPrefixParty = !config.chatPrefixParty;
			case "chatofficer" -> config.chatPrefixOfficer = !config.chatPrefixOfficer;
			case "chatprivate" -> config.chatPrefixPrivate = !config.chatPrefixPrivate;
			default -> {
				return;
			}
		}
		saveNow();
	}

	private List<CatRow> categoryRows() {
		List<CatRow> rows = new ArrayList<>();
		int y = this.windowY + 70;
		rows.add(new CatRow(KIND_ABOUT, "About", 0, this.page == Page.ABOUT, false, false, y));
		y += CATEGORY_ROW_HEIGHT;
		rows.add(new CatRow(KIND_EDIT_GUI, "Edit GUI", 0, false, false, false, y));
		y += CATEGORY_ROW_HEIGHT;
		rows.add(new CatRow(KIND_CHAT, "Chat", 1, this.page == Page.CHAT, true, this.chatExpanded, y));
		y += CATEGORY_ROW_HEIGHT;
		if (this.chatExpanded) {
			rows.add(new CatRow(KIND_CHAT_PREFIX, "Prefix", 2, this.page == Page.CHAT_PREFIX,
					false, false, y));
			y += CATEGORY_ROW_HEIGHT;
		}
		rows.add(new CatRow(KIND_FUN, "Fun", 1, false, true, this.funExpanded, y));
		y += CATEGORY_ROW_HEIGHT;
		if (this.funExpanded) {
			rows.add(new CatRow(KIND_GEMSTONE, "Gemstone Combo", 2, this.page == Page.GEMSTONE_COMBO,
					false, false, y));
			y += CATEGORY_ROW_HEIGHT;
		}
		rows.add(new CatRow(KIND_MINING, "Mining", 1, this.page == Page.MINING, true, this.miningExpanded, y));
		y += CATEGORY_ROW_HEIGHT;
		if (this.miningExpanded) {
			rows.add(new CatRow(KIND_POWDER_MINING, "Powder Mining", 2, this.page == Page.POWDER_MINING,
					false, false, y));
			y += CATEGORY_ROW_HEIGHT;
		}
		rows.add(new CatRow(KIND_MISC, "Miscellaneous", 1, this.page == Page.MISC, true, this.miscExpanded, y));
		y += CATEGORY_ROW_HEIGHT;
		if (this.miscExpanded) {
			rows.add(new CatRow(KIND_DROP, "Drop Animations", 2, this.page == Page.DROP_ANIMATIONS,
					false, false, y));
			y += CATEGORY_ROW_HEIGHT;
		}
		rows.add(new CatRow(KIND_TEST, "Test", 1, this.page == Page.TEST, false, false, y));
		return rows;
	}

	private String categoryDescription() {
		long now = System.nanoTime();
		boolean searching = isSearching();
		if (this.cachedDescription != null && now < this.cachedDescriptionExpiryNanos
				&& this.cachedDescriptionPage == this.page && this.cachedDescriptionSearching == searching) {
			return this.cachedDescription;
		}
		String description;
		if (searching) {
			description = "Search results across all settings.";
		} else {
			description = switch (this.page) {
				case ABOUT -> "Information about Sky Raccoon.";
				case MISC -> "Other Sky Raccoon settings.";
				case MINING -> "Mining settings.";
				case CHAT -> "Emojis in chat.";
				case CHAT_PREFIX -> "Replace Hypixel chat prefixes with colored badges.";
				case DROP_ANIMATIONS -> "Choose which drops trigger the animation.";
				case GEMSTONE_COMBO -> {
					String area = this.mod.gemstoneManager() == null ? "" : this.mod.gemstoneManager().area();
					yield "Gemstone combo and Pristine splash. Use /rm edit to move and resize the HUD. Area: "
							+ (area.isEmpty() ? "not detected" : area);
				}
				case POWDER_MINING -> {
					HeldDrill drill = this.mod.powderManager() == null ? HeldDrill.NONE : this.mod.powderManager().heldDrill();
					HeldGemstoneDrill gemDrill = this.mod.gemstonePowderManager() == null ? HeldGemstoneDrill.NONE
							: this.mod.gemstonePowderManager().heldDrill();
					PowderBoostState state = this.mod.powderBoosts() == null ? PowderBoostState.EMPTY
							: this.mod.powderBoosts().snapshot();
					yield "Auto boosts: " + state.summary() + ". Drill: " + drill.summary()
							+ ". Gemstone drill: " + gemDrill.summary();
				}
				case TEST -> "Play a test for each feature.";
				case NONE -> "Pick a subcategory on the left.";
			};
		}
		this.cachedDescription = description;
		this.cachedDescriptionPage = this.page;
		this.cachedDescriptionSearching = searching;
		this.cachedDescriptionExpiryNanos = now + 500_000_000L;
		return description;
	}

	// ------------------------------------------------------------------ actions

	/** Closes every expandable category, so only one main category stays open at a time. */
	private void collapseCategories() {
		this.chatExpanded = false;
		this.funExpanded = false;
		this.miningExpanded = false;
		this.miscExpanded = false;
	}

	/** Opens the HUD position editor, same screen as {@code /rm edit}. */
	private void openHudEditor() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(new GemstoneHudEditScreen(this.mod));
		}
	}

	private void onCategoryClick(int kind, boolean arrowClick) {
		setFocus(Focus.NONE);
		this.rarityOpen = false;
		this.testMenuOpen = false;
		this.soundPopupOpen = false;
		this.searchText = "";
		if (kind == KIND_EDIT_GUI) {
			openHudEditor();
			return;
		}
		if (kind == KIND_ABOUT) {
			collapseCategories();
			this.page = Page.ABOUT;
			this.optionsScroll = 0;
		} else if (kind == KIND_CHAT) {
			if (arrowClick) {
				boolean expand = !this.chatExpanded;
				collapseCategories();
				this.chatExpanded = expand;
				if (!expand && (this.page == Page.CHAT || this.page == Page.CHAT_PREFIX)) {
					this.page = Page.NONE;
				}
			} else {
				// Opening Chat also unfolds its Prefix subcategory.
				collapseCategories();
				this.chatExpanded = true;
				this.page = Page.CHAT;
			}
			this.optionsScroll = 0;
		} else if (kind == KIND_CHAT_PREFIX) {
			collapseCategories();
			this.chatExpanded = true;
			this.page = Page.CHAT_PREFIX;
			this.optionsScroll = 0;
		} else if (kind == KIND_MISC) {
			if (arrowClick) {
				boolean expand = !this.miscExpanded;
				collapseCategories();
				this.miscExpanded = expand;
				if (!expand && (this.page == Page.DROP_ANIMATIONS || this.page == Page.MISC)) {
					this.page = Page.NONE;
				}
			} else {
				collapseCategories();
				this.miscExpanded = true;
				this.page = Page.MISC;
			}
			this.optionsScroll = 0;
		} else if (kind == KIND_DROP) {
			collapseCategories();
			this.miscExpanded = true;
			this.page = Page.DROP_ANIMATIONS;
			this.optionsScroll = 0;
		} else if (kind == KIND_FUN) {
			if (arrowClick) {
				boolean expand = !this.funExpanded;
				collapseCategories();
				this.funExpanded = expand;
				if (!expand && this.page == Page.GEMSTONE_COMBO) {
					this.page = Page.NONE;
				}
			} else {
				collapseCategories();
				this.funExpanded = true;
				this.page = Page.GEMSTONE_COMBO;
			}
			this.optionsScroll = 0;
		} else if (kind == KIND_GEMSTONE) {
			collapseCategories();
			this.funExpanded = true;
			this.page = Page.GEMSTONE_COMBO;
			this.optionsScroll = 0;
		} else if (kind == KIND_MINING) {
			if (arrowClick) {
				boolean expand = !this.miningExpanded;
				collapseCategories();
				this.miningExpanded = expand;
				if (!expand && (this.page == Page.MINING || this.page == Page.POWDER_MINING)) {
					this.page = Page.NONE;
				}
			} else {
				collapseCategories();
				this.miningExpanded = true;
				this.page = Page.MINING;
			}
			this.optionsScroll = 0;
		} else if (kind == KIND_POWDER_MINING) {
			collapseCategories();
			this.miningExpanded = true;
			this.page = Page.POWDER_MINING;
			this.optionsScroll = 0;
		} else if (kind == KIND_TEST) {
			collapseCategories();
			this.page = Page.TEST;
			this.optionsScroll = 0;
		}
		layoutOptions();
	}

	private void onSearchChanged() {
		this.optionsScroll = 0;
		this.rarityOpen = false;
		this.testMenuOpen = false;
		this.soundPopupOpen = false;
		layoutOptions();
	}

	private void onMinValueChanged() {
		if (this.minValueText.isEmpty()) {
			this.minValueValid = false;
			setStatus("Enter a coin amount (0 or more).", COLOR_RED);
			return;
		}
		try {
			long value = Math.max(0L, Long.parseLong(this.minValueText));
			this.mod.config().minimumValue = value;
			this.minValueValid = true;
			setStatus("Minimum value: " + ItemPrice.formatCoins(value), COLOR_GOLD);
			saveNow();
		} catch (NumberFormatException e) {
			this.minValueValid = false;
			setStatus("Amount too large.", COLOR_RED);
		}
	}

	private float sliderValue(String id) {
		RaccoonConfig config = this.mod.config();
		return switch (id) {
			case "levelupvolume" -> config.levelUpVolume;
			case "gemsize" -> (config.gemstoneComboHudScale - RaccoonConfig.MIN_GEMSTONE_HUD_SCALE)
					/ (RaccoonConfig.MAX_GEMSTONE_HUD_SCALE - RaccoonConfig.MIN_GEMSTONE_HUD_SCALE);
			default -> config.volume;
		};
	}

	private String sliderDisplayText(String id) {
		RaccoonConfig config = this.mod.config();
		return switch (id) {
			case "gemsize" -> String.format(Locale.ROOT, "%.2fx", config.gemstoneComboHudScale);
			default -> Math.round(sliderValue(id) * 100.0F) + "%";
		};
	}

	private void setVolumeFromMouse(String id, double mouseX, int sliderX) {
		float value = (float) ((mouseX - sliderX) / (double) SLIDER_WIDTH);
		value = Math.max(0.0F, Math.min(1.0F, value));
		RaccoonConfig config = this.mod.config();
		switch (id) {
			case "levelupvolume" -> {
				float v = Math.round(value * 100.0F) / 100.0F;
				if (Math.abs(v - config.levelUpVolume) > 0.0001F) {
					config.levelUpVolume = v;
					saveNow();
				}
			}
			case "gemsize" -> {
				float scale = RaccoonConfig.MIN_GEMSTONE_HUD_SCALE
						+ value * (RaccoonConfig.MAX_GEMSTONE_HUD_SCALE - RaccoonConfig.MIN_GEMSTONE_HUD_SCALE);
				scale = Math.round(scale * 100.0F) / 100.0F;
				if (Math.abs(scale - config.gemstoneComboHudScale) > 0.0001F) {
					config.gemstoneComboHudScale = scale;
					saveNow();
				}
			}
			default -> {
				float v = Math.round(value * 100.0F) / 100.0F;
				if (Math.abs(v - config.volume) > 0.0001F) {
					config.volume = v;
					saveNow();
				}
			}
		}
	}

	private void scrollFromBar(double mouseY) {
		int top = this.innerTop + 6;
		int bottom = this.innerBottom - 6;
		float frac = (float) ((mouseY - top) / (double) Math.max(1, bottom - top));
		frac = Math.max(0.0F, Math.min(1.0F, frac));
		this.optionsScroll = Math.round(frac * this.maxOptionsScroll);
		layoutOptions();
	}

	private void toggleRarity(DropTier tier) {
		Set<DropTier> selected = this.mod.config().itemRarities();
		if (!selected.remove(tier)) {
			selected.add(tier);
		}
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

	private void testAnimation(DropTier tier) {
		// The client queues the test drop and reopens the screen on the same page once it is over.
		this.mod.playTestAndReopen(tier, this.page, this.miscExpanded);
		this.minecraft.gui.setScreen(null);
		if (this.minecraft.gui.screen() instanceof ChatScreen) {
			// setScreen(null) can hand the chat screen back in 26.3; close it so the test is visible.
			this.minecraft.gui.setScreen(null);
		}
	}

	private void onTestButton(String id) {
		switch (id) {
			case "testDrops" -> {
				this.testMenuOpen = true;
				this.rarityOpen = false;
				closeSoundPopup();
				setFocus(Focus.NONE);
			}
			case "testLevelUp" -> {
				this.mod.playLevelUpTestAndReopen(this.page, this.miscExpanded);
				this.minecraft.gui.setScreen(null);
				if (this.minecraft.gui.screen() instanceof ChatScreen) {
					this.minecraft.gui.setScreen(null);
				}
			}
			case "testLevelUpSound", "levelupsoundtest" -> {
				this.mod.levelUpManager().playPreview();
				setStatus("Playing Level Up sound: " + this.mod.config().levelUpSound, COLOR_AQUA);
			}
			case "testGemstone" -> {
				this.mod.playGemstoneTestAndReopen(this.page, this.miscExpanded);
				this.minecraft.gui.setScreen(null);
				if (this.minecraft.gui.screen() instanceof ChatScreen) {
					// setScreen(null) can hand the chat screen back in 26.3; close it so the test is visible.
					this.minecraft.gui.setScreen(null);
				}
			}
			default -> {
			}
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
		if (!this.mod.saveConfig()) {
			setStatus("Could not save the config (see the log).", COLOR_RED);
		}
		// A setting change can show or hide other options, so refresh the layout.
		layoutOptions();
	}

	private List<String> allSoundIds() {
		if (this.allSounds == null) {
			List<String> ids = new ArrayList<>();
			for (Identifier id : BuiltInRegistries.SOUND_EVENT.keySet()) {
				ids.add(id.toString());
			}
			ids.sort(String::compareTo);
			this.allSounds = ids;
		}
		return this.allSounds;
	}

	private void refreshSoundResults() {
		String query = this.soundSearch.trim().toLowerCase(Locale.ROOT);
		List<String> results = new ArrayList<>();
		for (String id : allSoundIds()) {
			if (query.isEmpty() || id.toLowerCase(Locale.ROOT).contains(query)) {
				results.add(id);
			}
		}
		this.soundResults = results;
		this.soundScroll = 0;
	}

	private void openSoundPopup() {
		this.soundPopupOpen = true;
		this.rarityOpen = false;
		this.testMenuOpen = false;
		this.soundSearch = "";
		refreshSoundResults();
		setFocus(Focus.SOUND_SEARCH);
	}

	private void closeSoundPopup() {
		this.soundPopupOpen = false;
		if (this.focus == Focus.SOUND_SEARCH) {
			setFocus(Focus.NONE);
		}
	}

	private void selectSound(String id) {
		this.mod.config().levelUpSound = id;
		saveNow();
		setStatus("Level Up sound: " + id, COLOR_AQUA);
		closeSoundPopup();
	}

	private void setStatus(String text, int color) {
		this.status = Component.literal(text);
		this.statusColor = color;
	}

	/** Moves keyboard focus and starts or stops Minecraft's text input so typed characters arrive. */
	private void setFocus(Focus newFocus) {
		if (this.focus == newFocus) {
			return;
		}
		this.focus = newFocus;
		if (this.minecraft != null) {
			if (newFocus == Focus.NONE) {
				this.minecraft.textInputManager().stopTextInput(this);
			} else {
				this.minecraft.textInputManager().startTextInput(this);
			}
		}
	}

	@Override
	public void removed() {
		if (this.minecraft != null) {
			this.minecraft.textInputManager().stopTextInput(this);
		}
		// Keep the current page and category state so /rm reopens the same menu this session.
		this.mod.rememberScreenState(this.page, this.miscExpanded);
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ input

	private static boolean inside(double x, double y, int rx, int ry, int rw, int rh) {
		return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
	}

	private int searchFieldWidth() {
		return Math.max(60, this.font.width(this.searchText) + 12);
	}

	private int searchFieldX() {
		return this.searchX - 5 - searchFieldWidth();
	}

	private int controlX(PlacedOpt placed, int width) {
		int regionW = Math.max(0, placed.w / 3 - 10);
		int offset = width > regionW ? 0 : (regionW - width) / 2;
		return placed.x + 5 + offset;
	}

	private int sliderX(PlacedOpt placed) {
		return placed.x + 5 + 10;
	}

	private int buttonWidth(PlacedOpt placed) {
		return Math.max(16, (placed.w - 10 - 8) / 3);
	}

	private Rect rarityPopupRect() {
		PlacedOpt placed = placedOption("rarities");
		if (placed == null) {
			return null;
		}
		int w = 124;
		int h = DropTier.itemTiers().size() * POPUP_ROW_HEIGHT + 2;
		int cx = controlX(placed, DROPDOWN_WIDTH);
		int x = Math.max(2, Math.min(cx, this.width - w - 2));
		int controlY = placed.y + 23;
		int y = controlY + DROPDOWN_HEIGHT;
		if (y + h > this.height - 2) {
			y = controlY - h;
		}
		y = Math.max(2, Math.min(y, Math.max(2, this.height - h - 2)));
		return new Rect(x, y, w, h);
	}

	private Rect testPopupRect() {
		PlacedOpt testPlaced = placedOption("testDrops");
		PlacedOpt placed = testPlaced != null ? testPlaced : placedOption("actions");
		if (placed == null) {
			return null;
		}
		int w = Math.max(testPlaced != null ? TEST_BUTTON_WIDTH : buttonWidth(placed), 112);
		int h = DropTier.values().length * POPUP_ROW_HEIGHT + 2;
		int bx = placed.x + 5;
		int by = placed.y + 23;
		int x = Math.max(2, Math.min(bx, this.width - w - 2));
		int y;
		if (testPlaced != null) {
			y = by + 16 + 2;
			if (y + h > this.height - 2) {
				y = by - h - 2;
			}
		} else {
			y = by - h - 2;
			if (y < 2) {
				y = by + 16 + 2;
			}
		}
		y = Math.max(2, Math.min(y, Math.max(2, this.height - h - 2)));
		return new Rect(x, y, w, h);
	}

	private Rect testButtonRect(PlacedOpt placed) {
		return new Rect(placed.x + 5, placed.y + 23, TEST_BUTTON_WIDTH, 16);
	}

	/** About page button 0 is "turn all features on", button 1 is "turn all features off". */
	private Rect aboutButtonRect(int index) {
		int panelWidth = this.optsInnerRight - this.optsInnerLeft;
		int bw = Math.min(ABOUT_BUTTON_WIDTH, Math.max(30, (panelWidth - 24 - ABOUT_BUTTON_GAP) / 2));
		int total = bw * 2 + ABOUT_BUTTON_GAP;
		int x = (this.optsInnerLeft + this.optsInnerRight - total) / 2 + index * (bw + ABOUT_BUTTON_GAP);
		int y = (this.innerTop + this.innerBottom) / 2 + 24;
		return new Rect(x, y, bw, ABOUT_BUTTON_HEIGHT);
	}

	/** Sets every feature switch to on or off, then saves the config. */
	private void setAllFeatures(boolean on) {
		RaccoonConfig config = this.mod.config();
		config.enabled = on;
		config.includePets = on;
		config.includeDyes = on;
		config.includeCrops = on;
		config.levelUpAnimation = on;
		config.gemstoneCombo = on;
		config.gemstoneSplash = on;
		config.hideDivanCoatingParticles = on;
		config.powderMiningSplash = on;
		config.gemstonePowderSplash = on;
		config.chatEmojis = on;
		config.chatPrefixFriends = on;
		config.chatPrefixGuild = on;
		config.chatPrefixParty = on;
		config.chatPrefixOfficer = on;
		config.chatPrefixPrivate = on;
		saveNow();
		setStatus(on ? "All features turned on." : "All features turned off.", on ? COLOR_GREEN : COLOR_YELLOW);
	}

	private Rect soundPopupRect() {
		PlacedOpt placed = placedOption("levelupsound");
		if (placed == null) {
			return null;
		}
		int w = Math.max(140, Math.min(240, this.width - 8));
		int h = Math.max(70, Math.min(210, this.height - 8));
		int cx = controlX(placed, DROPDOWN_WIDTH);
		int x = Math.max(2, Math.min(cx, this.width - w - 2));
		int controlY = placed.y + 23;
		int y = controlY + DROPDOWN_HEIGHT + 2;
		if (y + h > this.height - 2) {
			y = controlY - h - 2;
		}
		y = Math.max(2, Math.min(y, Math.max(2, this.height - h - 2)));
		return new Rect(x, y, w, h);
	}

	private Rect soundSearchBoxRect(Rect popup) {
		return new Rect(popup.x + 4, popup.y + 4, popup.w - 8, FIELD_HEIGHT);
	}

	private int soundListTop(Rect popup) {
		return popup.y + 4 + FIELD_HEIGHT + 3;
	}

	private int soundListBottom(Rect popup) {
		return popup.y + popup.h - 3;
	}

	private int soundVisibleRows(Rect popup) {
		return Math.max(1, (soundListBottom(popup) - soundListTop(popup)) / SOUND_POPUP_ROW_HEIGHT);
	}

	private void updateSoundScroll(Rect popup) {
		int content = this.soundResults.size() * SOUND_POPUP_ROW_HEIGHT;
		int view = soundListBottom(popup) - soundListTop(popup);
		this.soundMaxScroll = Math.max(0, content - view);
		this.soundScroll = Math.max(0, Math.min(this.soundMaxScroll, this.soundScroll));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		layoutOptions();
		if (this.rarityOpen && rarityPopupRect() == null) {
			this.rarityOpen = false;
		}
		if (this.testMenuOpen && testPopupRect() == null) {
			this.testMenuOpen = false;
		}
		if (this.soundPopupOpen && soundPopupRect() == null) {
			closeSoundPopup();
		}
		if (event.button() != 1) {
			return super.mouseClicked(event, doubleClick);
		}
		// Close button in the title bar.
		if (inside(mx, my, this.closeX - 2, this.closeY - 2, CLOSE_SIZE + 4, CLOSE_SIZE + 4)) {
			onClose();
			return true;
		}
		// Level Up sound picker popup.
		if (this.soundPopupOpen) {
			Rect popup = soundPopupRect();
			if (popup != null && popup.contains(mx, my)) {
				if (soundSearchBoxRect(popup).contains(mx, my)) {
					setFocus(Focus.SOUND_SEARCH);
					return true;
				}
				int listTop = soundListTop(popup);
				int listBottom = soundListBottom(popup);
				if (my >= listTop && my < listBottom) {
					updateSoundScroll(popup);
					int index = (int) ((my - listTop + this.soundScroll) / SOUND_POPUP_ROW_HEIGHT);
					if (index >= 0 && index < this.soundResults.size()) {
						selectSound(this.soundResults.get(index));
					}
				}
			} else {
				closeSoundPopup();
			}
			return true;
		}
		// Item rarities checklist popup.
		if (this.rarityOpen) {
			Rect popup = rarityPopupRect();
			if (popup != null && popup.contains(mx, my)) {
				int index = (int) ((my - (popup.y + 1)) / POPUP_ROW_HEIGHT);
				List<DropTier> tiers = DropTier.itemTiers();
				if (index >= 0 && index < tiers.size()) {
					toggleRarity(tiers.get(index));
				}
			} else {
				this.rarityOpen = false;
			}
			return true;
		}
		// Test Animation rarity picker popup.
		if (this.testMenuOpen) {
			Rect popup = testPopupRect();
			if (popup != null && popup.contains(mx, my)) {
				int index = (int) ((my - (popup.y + 1)) / POPUP_ROW_HEIGHT);
				DropTier[] tiers = DropTier.values();
				if (index >= 0 && index < tiers.length) {
					this.testMenuOpen = false;
					testAnimation(tiers[index]);
				}
			} else {
				this.testMenuOpen = false;
			}
			return true;
		}
		// Search icon and field.
		if (inside(mx, my, this.searchX, this.searchY, SEARCH_ICON_SIZE, SEARCH_ICON_SIZE)) {
			setFocus(Focus.SEARCH);
			return true;
		}
		boolean searchActive = this.focus == Focus.SEARCH || !this.searchText.isEmpty();
		if (searchActive && inside(mx, my, searchFieldX(), this.searchY + 2, searchFieldWidth(), FIELD_HEIGHT)) {
			setFocus(Focus.SEARCH);
			return true;
		}
		// Categories panel.
		for (CatRow row : categoryRows()) {
			if (mx >= this.windowX && mx < this.catsInnerRight
					&& my >= row.centerY - 7 && my < row.centerY + 8) {
				boolean arrowClick = row.hasChildren && mx >= this.windowX + 16 && mx < this.windowX + 40;
				onCategoryClick(row.kind, arrowClick);
				return true;
			}
		}
		// About page: turn every feature on or off.
		if (this.page == Page.ABOUT && !isSearching()) {
			if (aboutButtonRect(0).contains(mx, my)) {
				setFocus(Focus.NONE);
				setAllFeatures(true);
				return true;
			}
			if (aboutButtonRect(1).contains(mx, my)) {
				setFocus(Focus.NONE);
				setAllFeatures(false);
				return true;
			}
		}
		// Options panel.
		boolean inOptions = mx > this.optsInnerLeft && mx < this.optsInnerRight
				&& my > this.innerTop && my < this.innerBottom;
		if (inOptions) {
			if (mx >= this.optsInnerRight - 12 && mx <= this.optsInnerRight - 4
					&& my >= this.innerTop + 5 && my <= this.innerBottom - 5
					&& this.maxOptionsScroll > 0) {
				this.draggingOptionsBar = true;
				scrollFromBar(my);
				return true;
			}
			for (PlacedOpt placed : this.placedOptions) {
				if (mx < placed.x || mx >= placed.x + placed.w || my < placed.y || my >= placed.y + placed.h) {
					continue;
				}
				switch (placed.opt.kind) {
					case ACCORDION -> {
						if ("valueFilter".equals(placed.opt.id)) {
							this.valueFilterOpen = !this.valueFilterOpen;
						} else if ("levelUp".equals(placed.opt.id)) {
							this.levelUpOpen = !this.levelUpOpen;
						} else if ("gemstoneCombo".equals(placed.opt.id)) {
							this.gemstoneComboOpen = !this.gemstoneComboOpen;
						} else if (placed.opt.id != null && placed.opt.id.startsWith("prefix")) {
							if (!this.openChatPrefixes.remove(placed.opt.id)) {
								this.openChatPrefixes.add(placed.opt.id);
							}
						}
						layoutOptions();
						return true;
					}
					case BOOL -> {
						toggleBool(placed.opt.id);
						return true;
					}
					case DROPDOWN -> {
						this.rarityOpen = true;
						this.testMenuOpen = false;
						setFocus(Focus.NONE);
						return true;
					}
					case SOUND -> {
						openSoundPopup();
						return true;
					}
					case VALUE -> {
						setFocus(Focus.MIN_VALUE);
						return true;
					}
					case SLIDER -> {
						int sx = sliderX(placed);
						if (mx >= sx - 3 && mx <= sx + SLIDER_WIDTH + 3
								&& my >= placed.y + 21 && my <= placed.y + 39) {
							this.draggingSlider = placed.opt.id;
							setVolumeFromMouse(placed.opt.id, mx, sx);
						}
						setFocus(Focus.NONE);
						return true;
					}
					case COLOR -> {
						handlePickerClick(placed, mx, my);
						return true;
					}
					case TEST -> {
						Rect button = testButtonRect(placed);
						if (button.contains(mx, my)) {
							onTestButton(placed.opt.id);
						}
						setFocus(Focus.NONE);
						return true;
					}
					case BUTTONS -> {
						int bw = buttonWidth(placed);
						int bx = placed.x + 5;
						int by = placed.y + 23;
						if (my >= by && my < by + 16) {
							if (mx >= bx && mx < bx + bw) {
								this.testMenuOpen = true;
								this.rarityOpen = false;
								setFocus(Focus.NONE);
								return true;
							}
							if (mx >= bx + bw + 4 && mx < bx + 2 * bw + 4) {
								refreshPrices();
								return true;
							}
							if (mx >= bx + 2 * (bw + 4) && mx < bx + 3 * bw + 8) {
								refreshItems();
								return true;
							}
						}
						return true;
					}
				}
			}
			setFocus(Focus.NONE);
			return true;
		}
		setFocus(Focus.NONE);
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (event.button() == 1) {
			if (this.draggingPicker != null && this.draggingPickerId != null) {
				updatePickerFromMouse(this.draggingPickerId, this.draggingPicker, event.x(), event.y());
				return true;
			}
			if (this.draggingSlider != null) {
				PlacedOpt placed = placedOption(this.draggingSlider);
				if (placed != null) {
					setVolumeFromMouse(this.draggingSlider, event.x(), sliderX(placed));
					return true;
				}
			}
			if (this.draggingOptionsBar) {
				scrollFromBar(event.y());
				return true;
			}
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean wasDragging = this.draggingSlider != null || this.draggingOptionsBar
				|| this.draggingPicker != null;
		if (this.draggingPicker != null) {
			this.draggingPicker = null;
			this.draggingPickerId = null;
			saveNow();
		}
		this.draggingSlider = null;
		this.draggingOptionsBar = false;
		return wasDragging || super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (this.soundPopupOpen) {
			Rect popup = soundPopupRect();
			if (popup != null && popup.contains(mouseX, mouseY)) {
				updateSoundScroll(popup);
				if (this.soundMaxScroll > 0) {
					this.soundScroll = Math.max(0, Math.min(this.soundMaxScroll,
							this.soundScroll - (int) Math.round(scrollY * 20)));
				}
				return true;
			}
			closeSoundPopup();
		}
		if (mouseX > this.optsInnerLeft && mouseX < this.optsInnerRight
				&& mouseY > this.innerTop && mouseY < this.innerBottom && this.maxOptionsScroll > 0) {
			this.rarityOpen = false;
			this.testMenuOpen = false;
			this.optionsScroll -= (int) Math.round(scrollY * 20);
			this.optionsScroll = Math.max(0, Math.min(this.maxOptionsScroll, this.optionsScroll));
			layoutOptions();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.focus != Focus.NONE) {
			if (event.isEscape() || event.key() == InputConstants.KEY_RETURN
					|| event.key() == InputConstants.KEY_NUMPADENTER) {
				if (this.focus == Focus.SOUND_SEARCH) {
					closeSoundPopup();
				} else if (this.focus == Focus.COLOR_HEX) {
					this.hexEdit = "";
					setFocus(Focus.NONE);
				} else {
					setFocus(Focus.NONE);
				}
				return true;
			}
			if (event.key() == InputConstants.KEY_BACKSPACE) {
				if (this.focus == Focus.SEARCH) {
					if (!this.searchText.isEmpty()) {
						this.searchText = this.searchText.substring(0, this.searchText.length() - 1);
						onSearchChanged();
					}
				} else if (this.focus == Focus.MIN_VALUE) {
					if (!this.minValueText.isEmpty()) {
						this.minValueText = this.minValueText.substring(0, this.minValueText.length() - 1);
						onMinValueChanged();
					}
				} else if (this.focus == Focus.SOUND_SEARCH) {
					if (!this.soundSearch.isEmpty()) {
						this.soundSearch = this.soundSearch.substring(0, this.soundSearch.length() - 1);
						refreshSoundResults();
					}
				} else if (this.focus == Focus.COLOR_HEX) {
					if (!this.hexEdit.isEmpty()) {
						this.hexEdit = this.hexEdit.substring(0, this.hexEdit.length() - 1);
						applyHexEditIfComplete();
					}
				}
				return true;
			}
			return true;
		}
		if (event.isEscape()) {
			if (this.soundPopupOpen) {
				closeSoundPopup();
				return true;
			}
			if (this.testMenuOpen) {
				this.testMenuOpen = false;
				return true;
			}
			if (this.rarityOpen) {
				this.rarityOpen = false;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (this.focus == Focus.NONE) {
			return super.charTyped(event);
		}
		if (event.isAllowedChatCharacter()) {
			String typed = event.codepointAsString();
			if (typed.length() == 1) {
				char c = typed.charAt(0);
				if (this.focus == Focus.SEARCH) {
					if (!Character.isISOControl(c) && this.searchText.length() < 50) {
						this.searchText += c;
						onSearchChanged();
					}
				} else if (this.focus == Focus.MIN_VALUE) {
					if (c >= '0' && c <= '9' && this.minValueText.length() < 18) {
						this.minValueText += c;
						onMinValueChanged();
					}
				} else if (this.focus == Focus.SOUND_SEARCH) {
					if (!Character.isISOControl(c) && this.soundSearch.length() < 40) {
						this.soundSearch += c;
						refreshSoundResults();
					}
				} else if (this.focus == Focus.COLOR_HEX) {
					if (isHexChar(c) && this.hexEdit.length() < 6) {
						this.hexEdit += Character.toUpperCase(c);
						applyHexEditIfComplete();
					}
				}
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ rendering

	private boolean scissorOn(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		if (x1 <= x0 || y1 <= y0) {
			return false;
		}
		g.enableScissor(x0, y0, x1, y1);
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (this.rarityOpen && rarityPopupRect() == null) {
			this.rarityOpen = false;
		}
		if (this.testMenuOpen && testPopupRect() == null) {
			this.testMenuOpen = false;
		}
		if (this.soundPopupOpen && soundPopupRect() == null) {
			closeSoundPopup();
		}

		int x = this.windowX;
		int y = this.windowY;

		// Dimmed full-screen backdrop like MoulConfig.
		g.fillGradient(0, 0, this.width, this.height, 0x80101010, 0x90101010);
		// Window frame and title bar.
		drawDarkRect(g, x, y, this.windowWidth, this.windowHeight, false);
		drawDarkRect(g, x + 4, y + 5, this.windowWidth - 9, 20, false);
		drawCenteredScaledMaxWidth(g, this.modTitle, x + this.windowWidth / 2F, y + 10, COLOR_TITLE,
				Math.max(40, this.windowWidth - 130), false);
		boolean closeHovered = inside(mouseX, mouseY, this.closeX - 2, this.closeY - 2,
				CLOSE_SIZE + 4, CLOSE_SIZE + 4);
		if (closeHovered) {
			g.fill(this.closeX, this.closeY, this.closeX + CLOSE_SIZE, this.closeY + CLOSE_SIZE, 0x30FFFFFF);
		}
		g.centeredText(this.font, "X", this.closeX + CLOSE_SIZE / 2, this.closeY + 3,
				closeHovered ? COLOR_RED : COLOR_TITLE);
		int titleWidth = this.font.width(this.modTitle);
		if (this.status != null && !this.status.getString().isEmpty()) {
			int statusRight = this.closeX - 6;
			int statusLeft = x + this.windowWidth / 2 + titleWidth / 2 + 8;
			drawRightScaledMaxWidth(g, this.status.getString(), statusRight, y + 10, this.statusColor,
					statusRight - statusLeft, false);
		}

		// --- left panel: Categories ---
		drawDarkRect(g, x + 4, y + 29, this.leftPanelWidth, this.windowHeight - 34, false);
		drawCenteredScaledMaxWidth(g, "Categories", x + 4 + this.leftPanelWidth / 2F, y + 40,
				COLOR_CATEGORIES_HEADER, Math.max(20, this.leftPanelWidth - 8), false);
		drawInnerBox(g, this.catsInnerLeft, this.innerTop, this.catsInnerRight, this.innerBottom, 0xFF28282E);
		boolean catClipped = scissorOn(g, this.catsInnerLeft + 1, this.innerTop + 1,
				this.catsInnerRight - 1, this.innerBottom - 1);
		drawCategories(g);
		if (catClipped) {
			g.disableScissor();
		}
		// Category scrollbar.
		g.fill(this.catsInnerLeft + 2, this.innerTop + 5, this.catsInnerLeft + 7, this.innerBottom - 5,
				0xFF101010);
		int catDist = Math.max(0, this.innerBottom - this.innerTop - 12);
		g.fill(this.catsInnerLeft + 3, this.innerTop + 6, this.catsInnerLeft + 6,
				this.innerTop + 6 + catDist, 0xFF303030);

		// --- right panel: settings ---
		drawDarkRect(g, x + this.leftPanelWidth + 9, y + 29, this.windowWidth - this.leftPanelWidth - 14,
				this.windowHeight - 34, false);
		boolean searchActive = this.focus == Focus.SEARCH || !this.searchText.isEmpty();
		int searchLen = searchFieldWidth();
		int rightStuff = 20 + (searchActive ? 5 + searchLen : 0);
		drawLeftScaledMaxWidth(g, categoryDescription(), this.optsInnerLeft + 1, y + 40,
				COLOR_CATEGORY_DESCRIPTION, this.optsInnerRight - this.optsInnerLeft - rightStuff - 10, false);
		drawSearchIcon(g, this.searchX, this.searchY);
		if (searchActive) {
			drawTextBox(g, searchFieldX(), this.searchY + 2, searchLen, FIELD_HEIGHT, this.searchText,
					this.focus == Focus.SEARCH, true);
		}
		drawInnerBox(g, this.optsInnerLeft, this.innerTop, this.optsInnerRight, this.innerBottom, 0xFF303036);

		boolean optionsClipped = scissorOn(g, this.optsInnerLeft + 1, this.innerTop + 1,
				this.optsInnerRight - 1, this.innerBottom - 1);
		if (isSearching()) {
			if (this.placedOptions.isEmpty()) {
				drawPlaceholder(g, "No options found.", "Try a different search.");
			} else {
				drawPlacedOptions(g, mouseX, mouseY);
			}
		} else if (this.page == Page.ABOUT) {
			drawAboutPage(g, mouseX, mouseY);
		} else if (this.page == Page.DROP_ANIMATIONS || this.page == Page.MISC || this.page == Page.GEMSTONE_COMBO
				|| this.page == Page.POWDER_MINING || this.page == Page.MINING || this.page == Page.CHAT
				|| this.page == Page.CHAT_PREFIX || this.page == Page.TEST) {
			drawPlacedOptions(g, mouseX, mouseY);
		} else {
			drawPlaceholder(g, "Choose a subcategory", "Select a subcategory on the left to view its settings.");
		}
		if (optionsClipped) {
			g.disableScissor();
		}
		drawOptionsScrollbar(g);

		// Popups are drawn above everything else.
		if (this.rarityOpen) {
			drawRarityPopup(g, mouseX, mouseY);
		}
		if (this.testMenuOpen) {
			drawTestPopup(g, mouseX, mouseY);
		}
		if (this.soundPopupOpen) {
			drawSoundPopup(g, mouseX, mouseY);
		}
	}

	private void drawCategories(GuiGraphicsExtractor g) {
		List<CatRow> rows = categoryRows();
		float textScale = 1.0F;
		for (CatRow row : rows) {
			int textWidth = this.font.width(row.label);
			int maxText = Math.max(30, 100 - row.indent * 10 + (this.leftPanelWidth - BASE_LEFT_PANEL_WIDTH));
			if (textWidth > 0) {
				textScale = Math.min(textScale, maxText / (float) textWidth);
			}
		}
		for (CatRow row : rows) {
			int color = row.selected ? COLOR_CATEGORY_SELECTED
					: (row.kind == KIND_DROP || row.kind == KIND_GEMSTONE || row.kind == KIND_POWDER_MINING
							|| row.kind == KIND_CHAT_PREFIX ? COLOR_SUBCATEGORY : COLOR_CATEGORY);
			float anchorX = this.windowX + (this.leftPanelWidth + 20 + Math.max(0, row.indent - 1) * 10) / 2F;
			int textWidth = this.font.width(row.label);
			g.pose().pushMatrix();
			g.pose().translate(anchorX, row.centerY - 4);
			g.pose().scale(textScale, textScale);
			g.text(this.font, row.label, -textWidth / 2, 0, color, false);
			g.pose().popMatrix();
			if (row.selected) {
				int half = (int) (textWidth * textScale / 2);
				g.fill((int) anchorX - half, row.centerY + 6, (int) anchorX + half, row.centerY + 7, color);
			}
			if (row.hasChildren) {
				int indentOffset = Math.max(0, row.indent - 1) * 10;
				drawTriangle(g, this.windowX + 24 + indentOffset, row.centerY - 3, 6, row.expanded, COLOR_TEXT);
				if (row.expanded) {
					int lineX = this.windowX + 27 + indentOffset;
					g.fill(lineX, row.centerY + 6, lineX + 1, row.centerY + 6 + CATEGORY_ROW_HEIGHT,
							COLOR_SEPARATOR);
				}
			}
		}
	}

	/** MoulConfig dark panel: 1px light top/left border, 1px dark bottom/right border, dark body. */
	private void drawDarkRect(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean shadow) {
		if (width <= 0 || height <= 0) {
			return;
		}
		g.fill(x, y, x + 1, y + height, 0xFF303036);
		g.fill(x + 1, y, x + width, y + 1, 0xFF303036);
		g.fill(x + width - 1, y + 1, x + width, y + height, 0xFF101016);
		g.fill(x + 1, y + height - 1, x + width - 1, y + height, 0xFF101016);
		g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF202026);
		if (shadow) {
			g.fill(x + width, y + 2, x + width + 2, y + height + 2, 0x70000000);
			g.fill(x + 2, y + height, x + width, y + height + 2, 0x70000000);
		}
	}

	/** Recessed inner box of the category and options panels. */
	private void drawInnerBox(GuiGraphicsExtractor g, int left, int top, int right, int bottom,
			int rightBottomColor) {
		if (right - left < 2 || bottom - top < 2) {
			return;
		}
		g.fill(left, top, left + 1, bottom, 0xFF08080E);
		g.fill(left + 1, top, right, top + 1, 0xFF08080E);
		g.fill(right - 1, top + 1, right, bottom, rightBottomColor);
		g.fill(left + 1, bottom - 1, right - 1, bottom, rightBottomColor);
		g.fill(left + 1, top + 1, right - 1, bottom - 1, 0x6008080E);
	}

	private void drawOptionsScrollbar(GuiGraphicsExtractor g) {
		int trackX = this.optsInnerRight - 10;
		g.fill(trackX, this.innerTop + 5, trackX + 5, this.innerBottom - 5, 0xFF101010);
		int dist = Math.max(0, this.innerBottom - this.innerTop - 12);
		float size = this.optionsTotalHeight <= 0 ? 1.0F
				: Math.min(1.0F, (this.innerBottom - this.innerTop - 2)
						/ (float) Math.max(1, this.optionsTotalHeight + 5));
		float start = this.optionsTotalHeight <= 0 ? 0.0F
				: Math.min(1.0F, this.optionsScroll / (float) Math.max(1, this.optionsTotalHeight));
		float end = Math.min(1.0F, start + size);
		int y0 = this.innerTop + 6 + (int) (dist * start);
		int y1 = this.innerTop + 6 + (int) (dist * end);
		if (y1 - y0 < 4) {
			y1 = Math.min(this.innerBottom - 6, y0 + 4);
		}
		g.fill(trackX + 1, y0, trackX + 4, y1, 0xFF303030);
	}

	private void drawPlacedOptions(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		for (PlacedOpt placed : this.placedOptions) {
			if (placed.y + placed.h < this.innerTop || placed.y > this.innerBottom) {
				continue;
			}
			drawOption(g, placed, mouseX, mouseY);
		}
	}

	private void drawOption(GuiGraphicsExtractor g, PlacedOpt placed, int mouseX, int mouseY) {
		Opt opt = placed.opt;
		if (opt.kind == OptKind.ACCORDION) {
			drawDarkRect(g, placed.x, placed.y, placed.w, placed.h, true);
			if (inside(mouseX, mouseY, placed.x, placed.y, placed.w, placed.h)) {
				g.fill(placed.x + 1, placed.y + 1, placed.x + placed.w - 1, placed.y + placed.h - 1, 0x18FFFFFF);
			}
			drawTriangle(g, placed.x + 6, placed.y + 6, 7, isAccordionOpen(opt.id), COLOR_TEXT);
			g.text(this.font, opt.title, placed.x + 18, placed.y + 6, COLOR_DESCRIPTION, false);
			return;
		}
		drawDarkRect(g, placed.x, placed.y, placed.w, placed.h - 2, true);
		if (opt.kind == OptKind.BUTTONS) {
			drawCenteredScaledMaxWidth(g, opt.title, placed.x + placed.w / 2F, placed.y + 5,
					COLOR_OPTION_NAME, placed.w - 10, true);
			int bw = buttonWidth(placed);
			int bx = placed.x + 5;
			int by = placed.y + 23;
			drawButton(g, bx, by, bw, 16, "Test Animation",
					inside(mouseX, mouseY, bx, by, bw, 16) || this.testMenuOpen, false);
			drawButton(g, bx + bw + 4, by, bw, 16, "Refresh Prices",
					inside(mouseX, mouseY, bx + bw + 4, by, bw, 16), false);
			drawButton(g, bx + 2 * (bw + 4), by, bw, 16, "Refresh Items",
					inside(mouseX, mouseY, bx + 2 * (bw + 4), by, bw, 16), false);
			return;
		}
		drawCenteredScaledMaxWidth(g, opt.title, placed.x + placed.w / 6F, placed.y + 5,
				COLOR_OPTION_NAME, Math.max(20, placed.w / 3 - 10), true);
		drawDescription(g, opt.description, placed.x + 5 + placed.w / 3, placed.y + 5,
				placed.w * 2 / 3, opt.kind == OptKind.COLOR ? 22 : placed.h - 5);
		if (opt.kind == OptKind.TEST) {
			Rect button = testButtonRect(placed);
			drawButton(g, button.x, button.y, button.w, button.h, "Test", button.contains(mouseX, mouseY),
					false);
			return;
		}
		switch (opt.kind) {
			case BOOL -> {
				float progress = switchProgress(opt.id, boolValue(opt.id));
				drawSwitch(g, controlX(placed, SWITCH_WIDTH), placed.y + 23, progress);
			}
			case DROPDOWN -> {
				int cx = controlX(placed, DROPDOWN_WIDTH);
				int cy = placed.y + 23;
				drawDarkRect(g, cx, cy, DROPDOWN_WIDTH, DROPDOWN_HEIGHT, false);
				drawTriangle(g, cx + DROPDOWN_WIDTH - 12, cy + 4, 6, true, COLOR_TEXT);
				String summary = raritySummary();
				drawLeftScaledMaxWidth(g, summary, cx + 3, cy + 3, 0xFFA0A0A0,
						DROPDOWN_WIDTH - 16, false);
			}
			case SOUND -> {
				int cx = controlX(placed, DROPDOWN_WIDTH);
				int cy = placed.y + 23;
				drawDarkRect(g, cx, cy, DROPDOWN_WIDTH, DROPDOWN_HEIGHT, false);
				drawTriangle(g, cx + DROPDOWN_WIDTH - 12, cy + 4, 6, true, COLOR_TEXT);
				String current = this.mod.config().levelUpSound;
				drawLeftScaledMaxWidth(g, current == null ? "" : current, cx + 3, cy + 3, 0xFFA0A0A0,
						DROPDOWN_WIDTH - 16, false);
			}
			case VALUE -> {
				int cx = controlX(placed, DROPDOWN_WIDTH);
				drawTextBox(g, cx, placed.y + 23, DROPDOWN_WIDTH, FIELD_HEIGHT, this.minValueText,
						this.focus == Focus.MIN_VALUE, this.minValueValid);
			}
			case SLIDER -> {
				int sx = sliderX(placed);
				int sy = placed.y + 22;
				float value = sliderValue(opt.id);
				drawSlider(g, sx, sy, value);
				int fx = sx + SLIDER_WIDTH + 8;
				int fy = sy + 1;
				g.fill(fx, fy, fx + 24, fy + FIELD_HEIGHT, 0xFFFFFFFF);
				g.fill(fx + 1, fy + 1, fx + 23, fy + FIELD_HEIGHT - 1, 0xFF000000);
				drawCenteredScaledMaxWidth(g, sliderDisplayText(opt.id),
						fx + 12F, fy + 3, COLOR_OPTION_NAME, 20, true);
			}
			case COLOR -> drawColorPicker(g, placed, mouseX, mouseY);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ color picker

	private Rect pickerDiscRect(PlacedOpt placed) {
		return new Rect(placed.x + 10, placed.y + PICKER_TOP, PICKER_DISC_SIZE, PICKER_DISC_SIZE);
	}

	private Rect pickerBarRect(PlacedOpt placed, boolean opacity) {
		int barX = placed.x + 10 + PICKER_DISC_SIZE + 10 + (opacity ? PICKER_BAR_W + 10 : 0);
		return new Rect(barX, placed.y + PICKER_TOP, PICKER_BAR_W, PICKER_BAR_H);
	}

	private Rect pickerSwatchRect(PlacedOpt placed) {
		int swatchX = placed.x + 10 + PICKER_DISC_SIZE + 10 + PICKER_BAR_W + 10 + PICKER_BAR_W + 10;
		return new Rect(swatchX, placed.y + PICKER_TOP + (PICKER_BAR_H - PICKER_SWATCH) / 2, PICKER_SWATCH,
				PICKER_SWATCH);
	}

	private Rect pickerHexRect(PlacedOpt placed) {
		return new Rect(placed.x + 10, placed.y + PICKER_TOP + PICKER_DISC_SIZE + 4, PICKER_HEX_W, FIELD_HEIGHT);
	}

	/** Config RGB color behind a color card: the HUD color or a chat prefix badge color. */
	private int colorValue(String id) {
		RaccoonConfig config = this.mod.config();
		return switch (id) {
			case "chatfriendcolor" -> config.chatPrefixFriendsColor;
			case "chatguildcolor" -> config.chatPrefixGuildColor;
			case "chatpartycolor" -> config.chatPrefixPartyColor;
			case "chatofficercolor" -> config.chatPrefixOfficerColor;
			case "chatprivatecolor" -> config.chatPrefixPrivateColor;
			case "chatfriendtextcolor" -> config.chatPrefixFriendsTextColor;
			case "chatguildtextcolor" -> config.chatPrefixGuildTextColor;
			case "chatpartytextcolor" -> config.chatPrefixPartyTextColor;
			case "chatofficertextcolor" -> config.chatPrefixOfficerTextColor;
			case "chatprivatetextcolor" -> config.chatPrefixPrivateTextColor;
			default -> config.gemstoneComboHudColor;
		};
	}

	private void setColorValue(String id, int rgb) {
		RaccoonConfig config = this.mod.config();
		switch (id) {
			case "chatfriendcolor" -> config.chatPrefixFriendsColor = rgb;
			case "chatguildcolor" -> config.chatPrefixGuildColor = rgb;
			case "chatpartycolor" -> config.chatPrefixPartyColor = rgb;
			case "chatofficercolor" -> config.chatPrefixOfficerColor = rgb;
			case "chatprivatecolor" -> config.chatPrefixPrivateColor = rgb;
			case "chatfriendtextcolor" -> config.chatPrefixFriendsTextColor = rgb;
			case "chatguildtextcolor" -> config.chatPrefixGuildTextColor = rgb;
			case "chatpartytextcolor" -> config.chatPrefixPartyTextColor = rgb;
			case "chatofficertextcolor" -> config.chatPrefixOfficerTextColor = rgb;
			case "chatprivatetextcolor" -> config.chatPrefixPrivateTextColor = rgb;
			default -> config.gemstoneComboHudColor = rgb;
		}
	}

	/** True for the Gemstone Combo HUD color, which also has opacity and Chroma. */
	private static boolean isHudColor(String id) {
		return "gemcolor".equals(id);
	}

	/** Keeps the picker HSV values in sync with the config color of this card. */
	private void syncPicker(String id) {
		int rgb = colorValue(id) & 0xFFFFFF;
		if (!id.equals(this.pickerInitId) || rgb != this.pickerLastRgb) {
			float[] hsv = HsvColor.fromRgb(rgb);
			this.pickerHue = hsv[0];
			this.pickerSat = hsv[1];
			this.pickerVal = hsv[2];
			this.pickerLastRgb = rgb;
			this.pickerInitId = id;
		}
	}

	private void applyPicker(String id) {
		int rgb = HsvColor.toRgb(this.pickerHue, this.pickerSat, this.pickerVal);
		this.pickerLastRgb = rgb;
		if (rgb != (colorValue(id) & 0xFFFFFF)) {
			setColorValue(id, rgb);
			saveNow();
		}
	}

	private void handlePickerClick(PlacedOpt placed, double mx, double my) {
		String id = placed.opt.id;
		boolean hudColor = isHudColor(id);
		syncPicker(id);
		RaccoonConfig config = this.mod.config();
		if (hudColor && pickerSwatchRect(placed).contains(mx, my)) {
			config.gemstoneComboHudChroma = !config.gemstoneComboHudChroma;
			saveNow();
			setStatus("Chroma: " + (config.gemstoneComboHudChroma ? "ON" : "OFF"), COLOR_AQUA);
			setFocus(Focus.NONE);
			return;
		}
		if (pickerHexRect(placed).contains(mx, my)) {
			this.hexEdit = HsvColor.toHex(colorValue(id));
			setFocus(Focus.COLOR_HEX);
			this.draggingPicker = null;
			this.draggingPickerId = id;
			return;
		}
		Rect disc = pickerDiscRect(placed);
		double dx = mx - (disc.x + disc.w / 2.0);
		double dy = my - (disc.y + disc.h / 2.0);
		if (Math.hypot(dx, dy) <= disc.w / 2.0 + 1.0) {
			setFocus(Focus.NONE);
			this.draggingPicker = "disc";
			this.draggingPickerId = id;
			updatePickerFromMouse(id, "disc", mx, my);
			return;
		}
		Rect valueBar = pickerBarRect(placed, false);
		if (inside(mx, my, valueBar.x - 2, valueBar.y - 2, valueBar.w + 4, valueBar.h + 4)) {
			setFocus(Focus.NONE);
			this.draggingPicker = "value";
			this.draggingPickerId = id;
			updatePickerFromMouse(id, "value", mx, my);
			return;
		}
		if (hudColor) {
			Rect opacityBar = pickerBarRect(placed, true);
			if (inside(mx, my, opacityBar.x - 2, opacityBar.y - 2, opacityBar.w + 4, opacityBar.h + 4)) {
				setFocus(Focus.NONE);
				this.draggingPicker = "opacity";
				this.draggingPickerId = id;
				updatePickerFromMouse(id, "opacity", mx, my);
				return;
			}
		}
		setFocus(Focus.NONE);
		this.draggingPicker = null;
		this.draggingPickerId = null;
	}

	private void updatePickerFromMouse(String id, String kind, double mx, double my) {
		PlacedOpt placed = placedOption(id);
		if (placed == null) {
			return;
		}
		syncPicker(id);
		RaccoonConfig config = this.mod.config();
		switch (kind) {
			case "disc" -> {
				Rect disc = pickerDiscRect(placed);
				float cx = disc.x + disc.w / 2.0F;
				float cy = disc.y + disc.h / 2.0F;
				float dx = (float) mx - cx;
				float dy = (float) my - cy;
				float distance = (float) Math.sqrt(dx * dx + dy * dy);
				this.pickerHue = (float) ((Math.atan2(dy, dx) / (Math.PI * 2.0) + 1.0) % 1.0);
				this.pickerSat = Math.max(0.0F, Math.min(1.0F, distance / (disc.w / 2.0F)));
				applyPicker(id);
			}
			case "value" -> {
				Rect bar = pickerBarRect(placed, false);
				float t = (float) ((my - bar.y) / (double) Math.max(1, bar.h - 1));
				float value = 1.0F - Math.max(0.0F, Math.min(1.0F, t));
				this.pickerVal = Math.round(value * 100.0F) / 100.0F;
				applyPicker(id);
			}
			case "opacity" -> {
				Rect bar = pickerBarRect(placed, true);
				float t = (float) ((my - bar.y) / (double) Math.max(1, bar.h - 1));
				float opacity = 1.0F - Math.max(0.0F, Math.min(1.0F, t));
				opacity = Math.round(opacity * 100.0F) / 100.0F;
				if (Math.abs(opacity - config.gemstoneComboHudOpacity) > 0.0001F) {
					config.gemstoneComboHudOpacity = opacity;
					saveNow();
				}
			}
			default -> {
			}
		}
	}

	private static boolean isHexChar(char c) {
		return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
	}

	private void applyHexEditIfComplete() {
		if (this.hexEdit.length() != 6) {
			return;
		}
		int rgb;
		try {
			rgb = Integer.parseInt(this.hexEdit, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return;
		}
		String id = this.pickerInitId == null ? "gemcolor" : this.pickerInitId;
		if (rgb != (colorValue(id) & 0xFFFFFF)) {
			setColorValue(id, rgb);
			saveNow();
		}
		this.pickerInitId = null;
	}

	private void drawColorPicker(GuiGraphicsExtractor g, PlacedOpt placed, int mouseX, int mouseY) {
		String id = placed.opt.id;
		boolean hudColor = isHudColor(id);
		syncPicker(id);
		RaccoonConfig config = this.mod.config();
		int top = placed.y + PICKER_TOP;
		Rect disc = pickerDiscRect(placed);
		g.blit(RenderPipelines.GUI_TEXTURED, TEX_COLOR_WHEEL, disc.x, disc.y, 0.0F, 0.0F,
				PICKER_DISC_SIZE, PICKER_DISC_SIZE, PICKER_DISC_SIZE, PICKER_DISC_SIZE, 0xFFFFFFFF);
		float angle = this.pickerHue * (float) (Math.PI * 2.0);
		float radius = PICKER_DISC_SIZE / 2.0F;
		int sx = Math.round(disc.x + radius + (float) Math.cos(angle) * this.pickerSat * radius);
		int sy = Math.round(disc.y + radius + (float) Math.sin(angle) * this.pickerSat * radius);
		fillPixelCircle(g, sx, sy, 4.0F, 0xFF101014);
		fillPixelCircle(g, sx, sy, 2.6F, 0xFFFFFFFF);

		Rect valueBar = pickerBarRect(placed, false);
		fillRoundedRect(g, valueBar.x - 1, valueBar.y - 1, valueBar.w + 2, valueBar.h + 2, 4, 0xFF101014);
		drawValueBar(g, valueBar);
		Rect opacityBar = null;
		if (hudColor) {
			opacityBar = pickerBarRect(placed, true);
			fillRoundedRect(g, opacityBar.x - 1, opacityBar.y - 1, opacityBar.w + 2, opacityBar.h + 2, 4, 0xFF101014);
			drawOpacityBar(g, opacityBar);
		}

		// Small square: current color preview and, for the HUD color, the Chroma toggle.
		Rect swatch = pickerSwatchRect(placed);
		boolean chroma = hudColor && config.gemstoneComboHudChroma;
		boolean hovered = swatch.contains(mouseX, mouseY);
		int frame = chroma ? COLOR_AQUA : (hovered && hudColor ? 0xFFE0E0E0 : 0xFF101014);
		fillRoundedRect(g, swatch.x - 1, swatch.y - 1, swatch.w + 2, swatch.h + 2, 4, frame);
		int swatchColor;
		if (chroma) {
			float hue = (float) ((System.nanoTime() / 1_000_000_000.0 * 0.25) % 1.0);
			swatchColor = 0xFF000000 | HsvColor.toRgb(hue, 0.72F, 1.0F);
		} else {
			swatchColor = 0xFF000000 | (colorValue(id) & 0xFFFFFF);
		}
		fillRoundedRect(g, swatch.x, swatch.y, swatch.w, swatch.h, 3, swatchColor);

		int numberY = top + PICKER_BAR_H + 3;
		drawCenteredSmall(g, Integer.toString(Math.round(this.pickerVal * 100.0F)),
				valueBar.x + valueBar.w / 2.0F, numberY, COLOR_GRAY);
		if (opacityBar != null) {
			drawCenteredSmall(g, Integer.toString(Math.round(config.gemstoneComboHudOpacity * 100.0F)),
					opacityBar.x + opacityBar.w / 2.0F, numberY, COLOR_GRAY);
		}

		Rect hex = pickerHexRect(placed);
		boolean hexFocused = this.focus == Focus.COLOR_HEX;
		String hexText = "#" + (hexFocused ? this.hexEdit : HsvColor.toHex(colorValue(id)));
		drawTextBox(g, hex.x, hex.y, hex.w, hex.h, hexText, hexFocused, true);
	}

	private void drawCenteredSmall(GuiGraphicsExtractor g, String text, float centerX, int y, int color) {
		g.text(this.font, text, Math.round(centerX - this.font.width(text) / 2.0F), y, color, false);
	}

	private void drawValueBar(GuiGraphicsExtractor g, Rect bar) {
		for (int row = 0; row < bar.h; row++) {
			int inset = roundedInset(row, bar.h, 3);
			float t = bar.h <= 1 ? 0.0F : row / (float) (bar.h - 1);
			int gray = Math.round((1.0F - t) * 255.0F);
			g.fill(bar.x + inset, bar.y + row, bar.x + bar.w - inset, bar.y + row + 1,
					0xFF000000 | gray << 16 | gray << 8 | gray);
		}
	}

	private void drawOpacityBar(GuiGraphicsExtractor g, Rect bar) {
		int cell = 4;
		for (int row = 0; row < bar.h; row++) {
			int inset = roundedInset(row, bar.h, 3);
			int x0 = bar.x + inset;
			int x1 = bar.x + bar.w - inset;
			if (x1 <= x0) {
				continue;
			}
			for (int x = x0; x < x1; x += cell) {
				int col = (x - bar.x) / cell;
				int rowCell = row / cell;
				int shade = ((col + rowCell) & 1) == 0 ? 0xFFB8B8B8 : 0xFF6E6E6E;
				int end = Math.min(x1, bar.x + (col + 1) * cell);
				g.fill(x, bar.y + row, end, bar.y + row + 1, shade);
			}
			float t = bar.h <= 1 ? 0.0F : row / (float) (bar.h - 1);
			int alpha = Math.round((1.0F - t) * 255.0F);
			g.fill(x0, bar.y + row, x1, bar.y + row + 1, alpha << 24 | 0xFFFFFF);
		}
	}

	private static int roundedInset(int row, int height, int radius) {
		int r = Math.max(0, Math.min(radius, height / 2));
		int d = Math.min(row, height - 1 - row);
		if (d >= r || r == 0) {
			return 0;
		}
		float dy = r - d - 0.5F;
		float span = (float) Math.sqrt(Math.max(0.0F, (float) r * r - dy * dy));
		return Math.max(0, r - Math.round(span));
	}

	private void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
		int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
		for (int row = 0; row < h; row++) {
			int inset = roundedInset(row, h, r);
			if (inset * 2 >= w) {
				continue;
			}
			g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
		}
	}

	private void fillPixelCircle(GuiGraphicsExtractor g, int cx, int cy, float radius, int color) {
		int r = (int) Math.ceil(radius);
		for (int dy = -r; dy <= r; dy++) {
			for (int dx = -r; dx <= r; dx++) {
				if (dx * dx + dy * dy <= radius * radius) {
					g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
				}
			}
		}
	}

	private boolean isAccordionOpen(String id) {
		if ("valueFilter".equals(id)) {
			return this.valueFilterOpen;
		}
		if ("gemstoneCombo".equals(id)) {
			return this.gemstoneComboOpen;
		}
		if (id != null && id.startsWith("prefix")) {
			return this.openChatPrefixes.contains(id);
		}
		return "levelUp".equals(id) && this.levelUpOpen;
	}

	/** Advances the toggle animation of one switch over {@link #SWITCH_ANIMATION_MS} and returns its position (0..1). */
	private float switchProgress(String id, boolean value) {
		float target = value ? 1.0F : 0.0F;
		SwitchAnim anim = this.switchAnimations.get(id);
		if (anim == null) {
			anim = new SwitchAnim(target);
			this.switchAnimations.put(id, anim);
		}
		long now = System.nanoTime();
		float elapsedSeconds = Math.max(0.0F, (now - anim.lastUpdateNanos) / 1_000_000_000.0F);
		anim.lastUpdateNanos = now;
		float step = elapsedSeconds / (SWITCH_ANIMATION_MS / 1000.0F);
		if (anim.progress < target) {
			anim.progress = Math.min(target, anim.progress + step);
		} else if (anim.progress > target) {
			anim.progress = Math.max(target, anim.progress - step);
		}
		return anim.progress;
	}

	private void drawSwitch(GuiGraphicsExtractor g, int x, int y, float progress) {
		float p = Math.max(0.0F, Math.min(1.0F, progress));
		float eased = p * p * (3.0F - 2.0F * p);
		// Track (48x14, from MoulConfig bar.png).
		g.fill(x, y + 2, x + SWITCH_WIDTH, y + 11, 0xFF151517);
		g.fill(x + 1, y + 3, x + SWITCH_WIDTH - 1, y + 10, 0xFF282828);
		for (int i = 1; i < 4; i++) {
			int nx = x + i * 12 - 1;
			g.fill(nx, y + 4, nx + 1, y + 9, 0xFF151517);
		}
		g.fill(x, y + 11, x + SWITCH_WIDTH, y + 12, 0xFF09090B);
		int knobX = x + Math.round(eased * (SWITCH_WIDTH - 12));
		int main;
		int side;
		if (eased < 0.2F) {
			main = 0xFFC42430;
			side = 0xFF891E2B;
		} else if (eased < 0.4F) {
			main = 0xFFC46924;
			side = 0xFF944A12;
		} else if (eased < 0.6F) {
			main = 0xFFC4A924;
			side = 0xFF85710E;
		} else if (eased < 0.8F) {
			main = 0xFFA3C424;
			side = 0xFF6E870E;
		} else {
			main = 0xFF5AC54F;
			side = 0xFF33984B;
		}
		// Knob (12x14, from MoulConfig toggle_on/off.png).
		g.fill(knobX + 2, y, knobX + 10, y + 1, 0xFF151517);
		g.fill(knobX + 1, y + 1, knobX + 11, y + 13, 0xFF151517);
		g.fill(knobX + 2, y + 1, knobX + 10, y + 13, side);
		g.fill(knobX + 3, y + 2, knobX + 9, y + 12, main);
		g.fill(knobX + 2, y + 13, knobX + 10, y + 14, 0xFF09090B);
	}

	private void drawSlider(GuiGraphicsExtractor g, int x, int y, float value) {
		int w = SLIDER_WIDTH;
		int pos = Math.round(Math.max(0.0F, Math.min(1.0F, value)) * w);
		// Left and right caps.
		g.fill(x, y + 4, x + 4, y + 11, 0xFF151517);
		g.fill(x + 1, y + 5, x + 4, y + 10, 0xFF353535);
		g.fill(x, y + 11, x + 4, y + 12, 0xFF09090B);
		g.fill(x + w - 4, y + 4, x + w, y + 11, 0xFF151517);
		g.fill(x + w - 4, y + 5, x + w - 1, y + 10, 0xFF282828);
		g.fill(x + w - 4, y + 11, x + w, y + 12, 0xFF09090B);
		// Filled (on) and empty (off) segments.
		int onTo = x + Math.min(pos, w - 4);
		if (onTo > x + 4) {
			g.fill(x + 4, y + 4, onTo, y + 5, 0xFF151517);
			g.fill(x + 4, y + 5, onTo, y + 10, 0xFF353535);
			g.fill(x + 4, y + 10, onTo, y + 11, 0xFF151517);
			g.fill(x + 4, y + 11, onTo, y + 12, 0xFF09090B);
		}
		int offFrom = x + Math.max(4, pos);
		int offTo = x + w - 4;
		if (offFrom < offTo) {
			g.fill(offFrom, y + 4, offTo, y + 5, 0xFF151517);
			g.fill(offFrom, y + 5, offTo, y + 10, 0xFF282828);
			g.fill(offFrom, y + 10, offTo, y + 11, 0xFF151517);
			g.fill(offFrom, y + 11, offTo, y + 12, 0xFF09090B);
		}
		// Notches.
		for (int i = 0; i < 4; i++) {
			int nx = x + w * i / 4 - 1;
			int color = (nx - x) > pos ? 0xFF353535 : 0xFF282828;
			g.fill(nx, y + 6, nx + 2, y + 10, color);
		}
		// Green thumb (6x16, from MoulConfig slider_button.png).
		int tx = x + pos - 3;
		g.fill(tx, y, tx + 6, y + 15, 0xFF151517);
		g.fill(tx + 1, y + 1, tx + 5, y + 14, 0xFF33984B);
		g.fill(tx + 2, y + 2, tx + 4, y + 13, 0xFF5AC54F);
		g.fill(tx, y + 15, tx + 6, y + 16, 0xFF09090B);
	}

	private void drawButton(GuiGraphicsExtractor g, int x, int y, int w, int h, String label,
			boolean hovered, boolean active) {
		int face = active ? 0xFFA6A6B8 : (hovered ? 0xFFD8D8D8 : 0xFFC6C6C6);
		g.fill(x, y, x + w, y + h, 0xFF000000);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFFFFFFFF);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF585658);
		g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, 0xFF585658);
		drawCenteredScaledMaxWidth(g, label, x + w / 2F, y + (h - 9) / 2F, 0xFF303030, w - 6, false);
	}

	private void drawTextBox(GuiGraphicsExtractor g, int x, int y, int w, int h, String text,
			boolean focused, boolean valid) {
		int border = !valid ? COLOR_RED : (focused ? 0xFF00FF00 : 0xFFFFFFFF);
		g.fill(x, y, x + w, y + h, border);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
		String shown = text == null ? "" : text;
		int maxTextW = Math.max(4, w - 9);
		while (shown.length() > 1 && this.font.width(shown) > maxTextW) {
			shown = shown.substring(1);
		}
		g.text(this.font, shown, x + 4, y + 3, COLOR_OPTION_NAME, true);
		if (focused && this.minecraft != null) {
			this.minecraft.textInputManager().setTextInputArea(x, y, x + w, y + h);
		}
		if (focused && (System.currentTimeMillis() / 500L) % 2 == 0) {
			int cx = x + 4 + this.font.width(shown) + 1;
			if (cx > x + w - 3) {
				cx = x + w - 3;
			}
			g.fill(cx, y + 3, cx + 1, y + h - 3, COLOR_OPTION_NAME);
		}
	}

	private void drawDescription(GuiGraphicsExtractor g, String description, int x, int y, int width,
			int height) {
		if (description == null || description.isEmpty()) {
			return;
		}
		String key = width + "x" + height + ":" + description;
		WrappedDescription wrapped = this.descriptionCache.get(key);
		if (wrapped == null) {
			float computedScale = 1.0F;
			List<String> computedLines;
			while (true) {
				computedLines = wrapText(description, (int) (width / computedScale) - 10);
				if (computedLines.size() * computedScale * (this.font.lineHeight + 1) < height || computedScale <= 0.2F) {
					break;
				}
				computedScale -= 0.125F;
			}
			wrapped = new WrappedDescription(computedScale, computedLines);
			this.descriptionCache.put(key, wrapped);
		}
		float scale = wrapped.scale();
		List<String> lines = wrapped.lines();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		int lineHeight = this.font.lineHeight + 1;
		for (int i = 0; i < lines.size(); i++) {
			g.text(this.font, lines.get(i), 0, i * lineHeight, COLOR_DESCRIPTION, false);
		}
		g.pose().popMatrix();
	}

	private List<String> wrapText(String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		int limit = Math.max(8, maxWidth);
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (word.isEmpty()) {
				continue;
			}
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (this.font.width(candidate) <= limit) {
				line.setLength(0);
				line.append(candidate);
				continue;
			}
			if (line.length() > 0) {
				lines.add(line.toString());
				line.setLength(0);
			}
			String rest = word;
			while (this.font.width(rest) > limit && rest.length() > 1) {
				int cut = rest.length() - 1;
				while (cut > 1 && this.font.width(rest.substring(0, cut)) > limit) {
					cut--;
				}
				lines.add(rest.substring(0, cut));
				rest = rest.substring(cut);
			}
			line.append(rest);
		}
		if (line.length() > 0) {
			lines.add(line.toString());
		}
		if (lines.isEmpty()) {
			lines.add("");
		}
		return lines;
	}

	private void drawAboutPage(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int center = (this.optsInnerLeft + this.optsInnerRight) / 2;
		int centerY = (this.innerTop + this.innerBottom) / 2;
		float nameScale = Math.min(2.2F, Math.max(1.0F,
				(this.optsInnerRight - this.optsInnerLeft - 24.0F) / Math.max(1, this.font.width(this.modName))));
		int nameWidth = this.font.width(this.modName);
		g.pose().pushMatrix();
		g.pose().translate(center, centerY - 16);
		g.pose().scale(nameScale, nameScale);
		g.text(this.font, this.modName, -nameWidth / 2, 0, COLOR_PALE_PINK, true);
		g.pose().popMatrix();
		int maxWidth = Math.max(20, this.optsInnerRight - this.optsInnerLeft - 20);
		drawCenteredScaledMaxWidth(g, "Version " + this.modVersion, center, centerY + 6,
				COLOR_PALE_PINK, maxWidth, false);
		Rect on = aboutButtonRect(0);
		drawButton(g, on.x, on.y, on.w, on.h, "Turn All Features On", on.contains(mouseX, mouseY), false);
		Rect off = aboutButtonRect(1);
		drawButton(g, off.x, off.y, off.w, off.h, "Turn All Features Off", off.contains(mouseX, mouseY), false);
	}

	private void drawPlaceholder(GuiGraphicsExtractor g, String title, String subtitle) {
		int center = (this.optsInnerLeft + this.optsInnerRight) / 2;
		int centerY = (this.innerTop + this.innerBottom) / 2;
		float scale = Math.min(2.0F, Math.max(1.0F,
				(this.optsInnerRight - this.optsInnerLeft - 40.0F) / Math.max(1, this.font.width(title))));
		int titleWidth = this.font.width(title);
		g.pose().pushMatrix();
		g.pose().translate(center, centerY - 12);
		g.pose().scale(scale, scale);
		g.text(this.font, title, -titleWidth / 2, 0, COLOR_MUTED, true);
		g.pose().popMatrix();
		drawCenteredScaledMaxWidth(g, subtitle, center, centerY + 6, COLOR_GRAY,
				Math.max(20, this.optsInnerRight - this.optsInnerLeft - 20), true);
	}

	private void drawSearchIcon(GuiGraphicsExtractor g, int ox, int oy) {
		for (int row = 0; row < SEARCH_ICON.length; row++) {
			String line = SEARCH_ICON[row];
			for (int col = 0; col < line.length(); col++) {
				char c = line.charAt(col);
				int color = switch (c) {
					case '#' -> 0xFF585858;
					case 'a' -> 0xFFA8D0D9;
					case 'b' -> 0xFFD0EAE9;
					case 'c' -> 0xFFFFFFFF;
					case 'd' -> 0xFF8BC1CD;
					case 'e' -> 0xFF353535;
					case 'f' -> 0xFF7BAEB7;
					case 'g' -> 0xFF684E1E;
					case 'h' -> 0xFF896727;
					case 'i' -> 0xFF281E0B;
					case 'j' -> 0xFF493615;
					default -> 0;
				};
				if (color != 0) {
					g.fill(ox + col, oy + row, ox + col + 1, oy + row + 1, color);
				}
			}
		}
	}

	private void drawRarityPopup(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Rect popup = rarityPopupRect();
		if (popup == null) {
			return;
		}
		g.fill(popup.x, popup.y, popup.x + popup.w, popup.y + popup.h, 0xFFFFFFFF);
		g.fill(popup.x + 1, popup.y + 1, popup.x + popup.w - 1, popup.y + popup.h - 1, 0xFF202026);
		List<DropTier> tiers = DropTier.itemTiers();
		Set<DropTier> selected = this.mod.config().itemRarities();
		int checkWidth = this.font.width("\u2714");
		for (int i = 0; i < tiers.size(); i++) {
			DropTier tier = tiers.get(i);
			int rowY = popup.y + 1 + i * POPUP_ROW_HEIGHT;
			if (mouseX >= popup.x + 1 && mouseX < popup.x + popup.w - 1
					&& mouseY >= rowY && mouseY < rowY + POPUP_ROW_HEIGHT) {
				g.fill(popup.x + 1, rowY, popup.x + popup.w - 1, rowY + POPUP_ROW_HEIGHT, 0x28FFFFFF);
			}
			if (selected.contains(tier)) {
				g.text(this.font, "\u2714", popup.x + 4, rowY + 2, COLOR_GREEN, true);
			}
			int nameX = popup.x + 4 + checkWidth + 3;
			g.text(this.font, tier.displayName(), nameX, rowY + 2,
					0xFF000000 | (tier.accentColor() & 0xFFFFFF), true);
		}
	}

	private void drawSoundPopup(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Rect popup = soundPopupRect();
		if (popup == null) {
			return;
		}
		updateSoundScroll(popup);
		g.fill(popup.x, popup.y, popup.x + popup.w, popup.y + popup.h, 0xFFFFFFFF);
		g.fill(popup.x + 1, popup.y + 1, popup.x + popup.w - 1, popup.y + popup.h - 1, 0xFF202026);
		Rect box = soundSearchBoxRect(popup);
		drawTextBox(g, box.x, box.y, box.w, box.h, this.soundSearch, this.focus == Focus.SOUND_SEARCH, true);
		if (this.soundSearch.isEmpty() && this.focus != Focus.SOUND_SEARCH) {
			g.text(this.font, "Search sounds...", box.x + 4, box.y + 3, COLOR_GRAY, false);
		}
		int listTop = soundListTop(popup);
		int listBottom = soundListBottom(popup);
		int listLeft = popup.x + 1;
		int listRight = popup.x + popup.w - 1;
		boolean clipped = scissorOn(g, listLeft, listTop, listRight, listBottom);
		if (this.soundResults.isEmpty()) {
			g.text(this.font, "No sounds found.", listLeft + 4, listTop + 3, COLOR_GRAY, false);
		} else {
			String current = this.mod.config().levelUpSound;
			int first = Math.max(0, this.soundScroll / SOUND_POPUP_ROW_HEIGHT);
			int visible = soundVisibleRows(popup) + 2;
			for (int i = first; i < Math.min(this.soundResults.size(), first + visible); i++) {
				String id = this.soundResults.get(i);
				int rowY = listTop + i * SOUND_POPUP_ROW_HEIGHT - this.soundScroll;
				if (rowY + SOUND_POPUP_ROW_HEIGHT <= listTop || rowY >= listBottom) {
					continue;
				}
				if (mouseX >= listLeft && mouseX < listRight && mouseY >= rowY
						&& mouseY < rowY + SOUND_POPUP_ROW_HEIGHT) {
					g.fill(listLeft, rowY, listRight, rowY + SOUND_POPUP_ROW_HEIGHT, 0x28FFFFFF);
				}
				boolean selected = id.equals(current);
				if (selected) {
					g.fill(listLeft, rowY, listRight, rowY + SOUND_POPUP_ROW_HEIGHT, 0x2255FFFF);
				}
				drawLeftScaledMaxWidth(g, id, listLeft + 4, rowY + 1, selected ? COLOR_AQUA : COLOR_OPTION_NAME,
						Math.max(10, listRight - listLeft - 10), false);
			}
		}
		if (clipped) {
			g.disableScissor();
		}
		if (this.soundMaxScroll > 0) {
			int trackX = popup.x + popup.w - 6;
			int trackHeight = Math.max(1, listBottom - listTop);
			g.fill(trackX, listTop, trackX + 3, listBottom, 0xFF101010);
			int content = this.soundResults.size() * SOUND_POPUP_ROW_HEIGHT;
			int thumbH = Math.max(8, trackHeight * trackHeight / Math.max(1, content));
			int thumbY = listTop + (trackHeight - thumbH) * this.soundScroll / Math.max(1, this.soundMaxScroll);
			g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFF505060);
		}
	}

	private void drawTestPopup(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Rect popup = testPopupRect();
		if (popup == null) {
			return;
		}
		g.fill(popup.x, popup.y, popup.x + popup.w, popup.y + popup.h, 0xFFFFFFFF);
		g.fill(popup.x + 1, popup.y + 1, popup.x + popup.w - 1, popup.y + popup.h - 1, 0xFF202026);
		DropTier[] tiers = DropTier.values();
		for (int i = 0; i < tiers.length; i++) {
			DropTier tier = tiers[i];
			int rowY = popup.y + 1 + i * POPUP_ROW_HEIGHT;
			if (mouseX >= popup.x + 1 && mouseX < popup.x + popup.w - 1
					&& mouseY >= rowY && mouseY < rowY + POPUP_ROW_HEIGHT) {
				g.fill(popup.x + 1, rowY, popup.x + popup.w - 1, rowY + POPUP_ROW_HEIGHT, 0x28FFFFFF);
			}
			g.text(this.font, tier.displayName(), popup.x + 5, rowY + 2,
					0xFF000000 | (tier.accentColor() & 0xFFFFFF), true);
		}
	}

	// ------------------------------------------------------------------ text helpers

	private void drawTriangle(GuiGraphicsExtractor g, int x, int y, int size, boolean down, int color) {
		int half = size / 2;
		if (down) {
			for (int row = 0; row < size; row++) {
				int inset = row / 2;
				int run = size - inset * 2;
				if (run <= 0) {
					break;
				}
				g.fill(x + inset, y + row, x + inset + run, y + row + 1, color);
			}
		} else {
			for (int col = 0; col < size; col++) {
				int inset = col / 2;
				int run = size - inset * 2;
				if (run <= 0) {
					break;
				}
				g.fill(x + col, y + inset, x + col + 1, y + inset + run, color);
			}
		}
	}

	private void drawCenteredScaledMaxWidth(GuiGraphicsExtractor g, String text, float centerX, float topY,
			int color, int maxWidth, boolean shadow) {
		if (text == null || text.isEmpty() || maxWidth <= 0) {
			return;
		}
		int textWidth = this.font.width(text);
		float scale = textWidth > maxWidth && textWidth > 0 ? maxWidth / (float) textWidth : 1.0F;
		g.pose().pushMatrix();
		g.pose().translate(centerX, topY);
		g.pose().scale(scale, scale);
		g.text(this.font, text, -textWidth / 2, 0, color, shadow);
		g.pose().popMatrix();
	}

	private void drawLeftScaledMaxWidth(GuiGraphicsExtractor g, String text, float x, float topY, int color,
			int maxWidth, boolean shadow) {
		if (text == null || text.isEmpty() || maxWidth <= 0) {
			return;
		}
		int textWidth = this.font.width(text);
		float scale = textWidth > maxWidth && textWidth > 0 ? maxWidth / (float) textWidth : 1.0F;
		g.pose().pushMatrix();
		g.pose().translate(x, topY);
		g.pose().scale(scale, scale);
		g.text(this.font, text, 0, 0, color, shadow);
		g.pose().popMatrix();
	}

	private void drawRightScaledMaxWidth(GuiGraphicsExtractor g, String text, float rightX, float topY,
			int color, int maxWidth, boolean shadow) {
		if (text == null || text.isEmpty() || maxWidth < 12) {
			return;
		}
		int textWidth = this.font.width(text);
		float scale = textWidth > maxWidth && textWidth > 0 ? maxWidth / (float) textWidth : 1.0F;
		g.pose().pushMatrix();
		g.pose().translate(rightX - textWidth * scale, topY);
		g.pose().scale(scale, scale);
		g.text(this.font, text, 0, 0, color, shadow);
		g.pose().popMatrix();
	}
}

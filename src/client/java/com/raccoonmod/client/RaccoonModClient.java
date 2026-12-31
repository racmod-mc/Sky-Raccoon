package com.raccoonmod.client;

import com.raccoonmod.chat.EmojiUsage;
import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropParser;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.drop.TestDrops;
import com.raccoonmod.gemstone.GemstoneAreas;
import com.raccoonmod.gemstone.PristineParser;
import com.raccoonmod.levelup.LevelUpChatDetector;
import com.raccoonmod.levelup.LevelUpEvent;
import com.raccoonmod.prices.ItemPrice;
import com.raccoonmod.powder.AccessoryBagParser;
import com.raccoonmod.powder.DimensionalArmorParser;
import com.raccoonmod.powder.HeldDrill;
import com.raccoonmod.powder.HeldDrillParser;
import com.raccoonmod.powder.HeldGemstoneDrill;
import com.raccoonmod.powder.HotmMenuParser;
import com.raccoonmod.powder.MithrilBlock;
import com.raccoonmod.powder.PowderBoostTracker;
import com.raccoonmod.powder.PowderTabParser;
import com.raccoonmod.powder.TreasureChestParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Random;

/**
 * Client entrypoint of Sky Raccoon: loads the config, watches the chat for Hypixel SkyBlock
 * rare drop messages, drives the animation manager and hooks the HUD renderer.
 */
public final class RaccoonModClient implements ClientModInitializer {
	public static final String MOD_ID = "raccoonmod";
	public static final String CONFIG_FILE_NAME = "raccoonmod.json";
	private static final Logger LOGGER = LoggerFactory.getLogger("raccoonmod");

	/** Last initialized client, used by static lookups (config, HUD renderer). */
	private static RaccoonModClient instance;
	/** How long a gemstone block aimed at with attack held is watched for disappearing (nanoseconds). */
	private static final long GEMSTONE_WATCH_NANOS = 5_000_000_000L;
	/** Most gemstone blocks watched at the same time. */
	private static final int MAX_GEMSTONE_WATCHES = 24;
	/** How long a Mithril block seen near the mined block is watched for disappearing (nanoseconds). */
	private static final long MITHRIL_WATCH_NANOS = 5_000_000_000L;
	/** Most Mithril blocks watched at the same time (covers the Mining Spread area). */
	private static final int MAX_MITHRIL_WATCHES = 512;
	/** Radius around the mined block scanned for Mithril blocks, to catch Mining Spread breaks. */
	private static final int MITHRIL_SCAN_RADIUS = 5;
	/** Minimum delay between two scans of the same Mithril cube (refreshes the watched blocks). */
	private static final long MITHRIL_RESCAN_NANOS = 1_000_000_000L;
	/** How long the block aimed at with attack held is remembered after the key is released (nanoseconds). */
	private static final long AIM_MEMORY_NANOS = 300_000_000L;
	/** Max time gap between our own break and a nearby disappearing block for Mining Spread (nanoseconds). */
	private static final long SPREAD_WINDOW_NANOS = 300_000_000L;
	/** Most blocks remembered as recently aimed at. */
	private static final int MAX_RECENT_AIMED = 16;
	/** Most own breaks remembered for the Mining Spread attribution. */
	private static final int MAX_RECENT_OWN_BREAKS = 16;
	/** Most watched blocks kept while waiting for a matching own break. */
	private static final int MAX_PENDING_SPREAD = 64;

	private Path configPath;
	private RaccoonConfig config;
	private Path emojiUsagePath;
	private EmojiUsage emojiUsage;
	private DropAnimationManager manager;
	private LevelUpAnimationManager levelUpManager;
	private GemstoneComboManager gemstoneManager;
	private PowderMiningManager powderManager;
	private GemstonePowderManager gemstonePowderManager;
	/** Reads the Gemstone Powder reward lines of Crystal Hollows treasure chests from chat. */
	private final TreasureChestParser treasureChestParser = new TreasureChestParser();
	/** Detects the SkyBlock level up message, sent as one multi-line message or as separate lines. */
	private final LevelUpChatDetector levelUpDetector = new LevelUpChatDetector();
	/** Powder bonuses detected automatically from chat, tab list and opened menus. */
	private final PowderBoostTracker powderBoostTracker = new PowderBoostTracker();
	/** Ticks until the next scan of an open HOTM or Accessory Bag menu. */
	private int powderMenuScanTicks;
	private SkyblockItemRepository items;
	private PriceRepository prices;
	/** Ticks until the next scan of the tab list entries for the SkyBlock "Area:" line. */
	private int gemstoneAreaScanTicks;
	/** Set by the GUI's Test Animation button: reopen the config screen once the test is over. */
	private boolean reopenGuiAfterTest;
	/**
	 * Page and category state of the last config screen, restored when the screen opens again
	 * (after a test or with /rm) during the same game session. Reset when the game restarts.
	 */
	private RaccoonConfigScreen.Page lastPage = RaccoonConfigScreen.Page.ABOUT;
	private boolean lastMiscExpanded;
	/** True once the queued test animation has actually started playing. */
	private boolean testAnimationSeen;
	/** Set by a command: the chat screen closes right after a command, so open the GUI on the next tick. */
	private boolean openConfigRequested;
	/** Set by "/rm edit": open the dedicated Gemstone Combo HUD editor on the next tick. */
	private boolean openHudEditRequested;
	/** Random source for the Test Animation item picker. */
	private final Random testRandom = new Random();
	/** Random offset of the Gemstone Powder splash around the opened chest. */
	private final Random chestAnchorRandom = new Random();
	/** Last block the player right-clicked (the opened treasure chest) and when. */
	private BlockPos lastUsedBlockPos;
	private long lastUsedBlockNanos;
	/** How long a right-clicked block is remembered as the opened treasure chest. */
	private static final long CHEST_ANCHOR_NANOS = 60_000_000_000L;
	/** Search radius (blocks) for the opened chest when no right-click was captured. */
	private static final int CHEST_SEARCH_RADIUS = 8;
	/** Reused position for the nearby chest search. */
	private final BlockPos.MutableBlockPos chestSearchPos = new BlockPos.MutableBlockPos();
	/** Gemstone blocks the player aimed at while holding attack, watched for disappearing. */
	private final Map<BlockPos, GemstoneWatch> gemstoneWatches = new LinkedHashMap<>();
	/** Mithril blocks near the mined block, watched for disappearing (including Mining Spread). */
	private final Map<BlockPos, MithrilWatch> mithrilWatches = new LinkedHashMap<>();
	/** Reused position for the Mithril cube scan, to avoid thousands of short-lived BlockPos. */
	private final BlockPos.MutableBlockPos mithrilScanPos = new BlockPos.MutableBlockPos();
	/** Center of the last scanned Mithril cube and when it was scanned. */
	private BlockPos lastMithrilCenter;
	private long lastMithrilScanNanos;
	/** Powder blocks the client itself broke this tick, waiting for the end-of-tick splash. */
	private final List<SelfBreak> selfBreaks = new ArrayList<>();
	/** Blocks aimed at with attack held recently, checked for our own server-side break. */
	private final Map<BlockPos, AimedBlock> recentAimed = new LinkedHashMap<>();
	/** Our own breaks seen server-side recently, used to attribute Mining Spread blocks. */
	private final List<OwnBreak> recentOwnBreaks = new ArrayList<>();
	/** Watched blocks that turned mined, waiting for a matching own break (also from an earlier tick). */
	private final Map<BlockPos, PendingSpread> pendingSpread = new LinkedHashMap<>();
	/** Last held item whose drill bonuses were read, to skip re-parsing the same item every tick. */
	private ItemStack lastHeldStack;
	/** Armor slots checked for the Dimensional reforge (boots, leggings, chestplate, helmet). */
	private static final EquipmentSlot[] ARMOR_SLOTS = {
			EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
	};
	/** Last armor stacks whose Dimensional reforge was read, to skip re-parsing unchanged armor. */
	private final ItemStack[] lastArmorStacks = new ItemStack[ARMOR_SLOTS.length];
	private boolean armorScanned;

	/** A gemstone block being mined: its block type and when the player last aimed at it. */
	private static final class GemstoneWatch {
		private final Block block;
		private long seenNanos;

		private GemstoneWatch(Block block, long seenNanos) {
			this.block = block;
			this.seenNanos = seenNanos;
		}
	}

	/** A block aimed at with attack held: its powder type (or null) and when it was last aimed at. */
	private static final class AimedBlock {
		private MithrilBlock type;
		private long aimedNanos;

		private AimedBlock(MithrilBlock type, long aimedNanos) {
			this.type = type;
			this.aimedNanos = aimedNanos;
		}
	}

	/** One own break seen server-side: its position and when. */
	private static final class OwnBreak {
		private final BlockPos pos;
		private final long breakNanos;

		private OwnBreak(BlockPos pos, long breakNanos) {
			this.pos = pos;
			this.breakNanos = breakNanos;
		}
	}

	/** A watched powder block that turned mined: its type and when it changed. */
	private static final class PendingSpread {
		private final MithrilBlock type;
		private final long changedNanos;

		private PendingSpread(MithrilBlock type, long changedNanos) {
			this.type = type;
			this.changedNanos = changedNanos;
		}
	}

	/** A block the local player broke: position, block and Mithril type (or null). */
	private static final class SelfBreak {
		private final BlockPos pos;
		private final Block block;
		private final MithrilBlock type;

		private SelfBreak(BlockPos pos, Block block, MithrilBlock type) {
			this.pos = pos;
			this.block = block;
			this.type = type;
		}
	}

	/** A Mithril block near the mined block: its block, its Mithril type and when it was last seen. */
	private static final class MithrilWatch {
		private final Block block;
		private final MithrilBlock type;
		private long seenNanos;

		private MithrilWatch(Block block, MithrilBlock type, long seenNanos) {
			this.block = block;
			this.type = type;
			this.seenNanos = seenNanos;
		}
	}

	@Override
	public void onInitializeClient() {
		instance = this;
		this.configPath = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
		this.config = RaccoonConfig.load(this.configPath);
		this.emojiUsagePath = FabricLoader.getInstance().getConfigDir().resolve(EmojiUsage.FILE_NAME);
		this.emojiUsage = EmojiUsage.load(this.emojiUsagePath);
		this.items = new SkyblockItemRepository(FabricLoader.getInstance().getConfigDir().resolve(SkyblockItemRepository.CACHE_FILE_NAME));
		this.items.loadInitial();
		this.items.refreshIfStaleAsync();
		this.prices = new PriceRepository(FabricLoader.getInstance().getConfigDir().resolve(PriceRepository.CACHE_FILE_NAME));
		this.prices.loadInitial();
		this.prices.refreshIfStaleAsync();
		this.manager = new DropAnimationManager(() -> this.config);
		this.levelUpManager = new LevelUpAnimationManager(() -> this.config);
		this.gemstoneManager = new GemstoneComboManager(() -> this.config);
		this.powderManager = new PowderMiningManager(() -> this.config, this.powderBoostTracker::snapshot);
		this.gemstonePowderManager = new GemstonePowderManager(() -> this.config, this.powderBoostTracker::snapshot);

		ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (player == null || world == null || hitResult == null || !world.isClientSide()) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hitResult.getBlockPos();
			if (pos != null) {
				// Treasure chests are opened with a right-click: remember the block for the reward splash.
				this.lastUsedBlockPos = pos.immutable();
				this.lastUsedBlockNanos = System.nanoTime();
			}
			return InteractionResult.PASS;
		});
		ClientSendMessageEvents.CHAT.register(this::onChatSent);
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.TITLE_AND_SUBTITLE,
				Identifier.fromNamespaceAndPath(MOD_ID, "drop_animation"),
				new RaccoonHudRenderer(this.manager));
		HudElementRegistry.attachElementAfter(
				Identifier.fromNamespaceAndPath(MOD_ID, "drop_animation"),
				Identifier.fromNamespaceAndPath(MOD_ID, "level_up_animation"),
				new LevelUpHudRenderer(this.levelUpManager));
		HudElementRegistry.attachElementAfter(
				Identifier.fromNamespaceAndPath(MOD_ID, "level_up_animation"),
				Identifier.fromNamespaceAndPath(MOD_ID, "gemstone_combo"),
				new GemstoneComboHudRenderer(this.gemstoneManager));
		HudElementRegistry.attachElementAfter(
				Identifier.fromNamespaceAndPath(MOD_ID, "gemstone_combo"),
				Identifier.fromNamespaceAndPath(MOD_ID, "powder_mining"),
				new PowderMiningHudRenderer(this.powderManager));
		HudElementRegistry.attachElementAfter(
				Identifier.fromNamespaceAndPath(MOD_ID, "powder_mining"),
				Identifier.fromNamespaceAndPath(MOD_ID, "gemstone_powder"),
				new GemstonePowderHudRenderer(this.gemstonePowderManager));

		RaccoonCommands.register(this);
	}

	private void onEndTick(Minecraft client) {
		this.manager.tick();
		this.levelUpManager.tick();
		if (client.player == null || client.level == null) {
			this.gemstoneWatches.clear();
			this.gemstoneManager.clear();
			this.mithrilWatches.clear();
			this.lastMithrilCenter = null;
			this.selfBreaks.clear();
			this.recentAimed.clear();
			this.recentOwnBreaks.clear();
			this.pendingSpread.clear();
			this.lastHeldStack = null;
			this.armorScanned = false;
			for (int i = 0; i < this.lastArmorStacks.length; i++) {
				this.lastArmorStacks[i] = null;
			}
			this.powderManager.clear();
			this.treasureChestParser.reset();
			this.levelUpDetector.reset();
			this.gemstonePowderManager.clear();
			this.lastUsedBlockPos = null;
			this.lastUsedBlockNanos = 0L;
			this.powderBoostTracker.reset();
		} else {
			if (this.gemstoneAreaScanTicks <= 0) {
				this.gemstoneAreaScanTicks = 5;
				this.refreshGemstoneArea(client);
			}
			this.gemstoneAreaScanTicks--;
			this.trackGemstoneMining(client);
			this.gemstoneManager.tick();
			this.updateHeldDrill(client);
			this.updateDimensionalArmor(client);
			this.trackMithrilMining(client);
			this.powderManager.tick();
			this.gemstonePowderManager.tick();
			if (this.powderMenuScanTicks <= 0) {
				this.powderMenuScanTicks = 10;
				this.scanPowderMenu(client);
			}
			this.powderMenuScanTicks--;
		}
		if (this.openHudEditRequested) {
			this.openHudEditRequested = false;
			if (client.player != null && client.gui.screen() == null) {
				client.gui.setScreen(new GemstoneHudEditScreen(this));
			}
		}
		if (this.openConfigRequested) {
			this.openConfigRequested = false;
			if (client.player != null && client.gui.screen() == null) {
				client.gui.setScreen(new RaccoonConfigScreen(this, this.lastPage, this.lastMiscExpanded));
			}
		}
		if (!this.reopenGuiAfterTest) {
			return;
		}
		// setScreen(null) can hand the chat screen back in 26.3; close it so the test is visible.
		if (!this.testAnimationSeen && client.gui.screen() instanceof ChatScreen) {
			client.gui.setScreen(null);
		}
		// While the test plays, the GUI must stay closed. If the player opens another screen
		// (chat, inventory, pause...) in the meantime, give up on reopening so we never fight them.
		if (client.gui.screen() != null) {
			this.reopenGuiAfterTest = false;
			this.testAnimationSeen = false;
			return;
		}
		if (client.player == null || client.level == null) {
			this.reopenGuiAfterTest = false;
			this.testAnimationSeen = false;
			return;
		}
		if (this.manager.current() != null || this.levelUpManager.current() != null || this.gemstoneManager.isTesting()) {
			this.testAnimationSeen = true;
			return;
		}
		if (this.testAnimationSeen) {
			this.reopenGuiAfterTest = false;
			this.testAnimationSeen = false;
			client.gui.setScreen(new RaccoonConfigScreen(this, this.lastPage, this.lastMiscExpanded));
		}
	}

	/** Called by a command; the GUI is actually opened on the next client tick. */
	void requestConfigScreen() {
		this.openConfigRequested = true;
		this.openHudEditRequested = false;
	}

	/** Called by "/rm edit": open the dedicated Gemstone Combo HUD editor on the next tick. */
	void requestGemstoneHudEdit() {
		this.openHudEditRequested = true;
		this.openConfigRequested = false;
		this.lastPage = RaccoonConfigScreen.Page.GEMSTONE_COMBO;
	}

	/** Remembers the page and category state of the GUI for the next opening in this session. */
	void rememberScreenState(RaccoonConfigScreen.Page page, boolean miscExpanded) {
		this.lastPage = page == null ? RaccoonConfigScreen.Page.ABOUT : page;
		this.lastMiscExpanded = miscExpanded;
	}

	/** Called by the config GUI's Test Animation picker right before the screen closes itself. */
	void playTestAndReopen(DropTier tier, RaccoonConfigScreen.Page page, boolean miscExpanded) {
		DropTier testedTier = tier == null ? DropTier.CRAZY_RARE : tier;
		String itemName = TestDrops.pick(testedTier, ItemIcons.petNames(), ItemIcons.dyeNames(), this.testRandom);
		DropEvent event = new DropEvent(itemName, testedTier);
		ItemStack icon;
		try {
			icon = ItemIcons.resolve(event, this.items);
		} catch (RuntimeException e) {
			// Never let an icon problem swallow the Test Animation click: launch with a simple star.
			icon = new ItemStack(Items.NETHER_STAR);
		}
		ItemPrice price = this.prices.find(this.items.index(), event.itemName()).orElse(null);
		// Start the test immediately, even if a drop animation was already running.
		this.manager.clear();
		if (this.manager.enqueue(event, icon, price)) {
			this.reopenGuiAfterTest = true;
			this.testAnimationSeen = false;
			rememberScreenState(page, miscExpanded);
		}
	}

	/** Called by the config GUI's Test page: play a level up test and reopen the screen after it. */
	void playLevelUpTestAndReopen(RaccoonConfigScreen.Page page, boolean miscExpanded) {
		int level = 1 + this.testRandom.nextInt(500);
		this.levelUpManager.clear();
		if (this.levelUpManager.triggerTest(level)) {
			this.reopenGuiAfterTest = true;
			this.testAnimationSeen = false;
			rememberScreenState(page, miscExpanded);
		}
	}

	/** Called by the Gemstone Combo page: play a fake combo and splash, then reopen the screen. */
	void playGemstoneTestAndReopen(RaccoonConfigScreen.Page page, boolean miscExpanded) {
		this.gemstoneManager.triggerTest();
		this.reopenGuiAfterTest = true;
		this.testAnimationSeen = false;
		rememberScreenState(page, miscExpanded);
	}

	/** Counts the emojis of a chat message sent by the player for the Frequently Used tab. */
	private void onChatSent(String message) {
		if (this.emojiUsage == null || message == null || !this.emojiUsage.recordMessage(message)) {
			return;
		}
		try {
			this.emojiUsage.save(this.emojiUsagePath);
		} catch (IOException e) {
			System.err.println("[raccoonmod] Could not write " + this.emojiUsagePath + ": " + e.getMessage());
		}
	}

	/**
	 * World position of the opened treasure chest. Uses the block the player just right-clicked;
	 * when no click was captured, falls back to the chest block the player is looking at or the
	 * closest chest block around the player so the splash always stays on the chest.
	 */
	private Vec3 recentChestAnchor() {
		BlockPos pos = this.lastUsedBlockPos;
		if (pos == null || System.nanoTime() - this.lastUsedBlockNanos > CHEST_ANCHOR_NANOS) {
			pos = this.findNearbyChest();
		}
		if (pos == null) {
			LOGGER.info("[raccoonmod] Gemstone Powder splash: no chest block found, using the screen position.");
			return null;
		}
		return Vec3.atCenterOf(pos).add(
				(this.chestAnchorRandom.nextDouble() - 0.5) * 0.4,
				0.2,
				(this.chestAnchorRandom.nextDouble() - 0.5) * 0.4);
	}

	/** Chest block the player is looking at, or the closest chest block around the player, or {@code null}. */
	private BlockPos findNearbyChest() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null) {
			return null;
		}
		if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			BlockPos hitPos = hit.getBlockPos();
			if (minecraft.level.getBlockState(hitPos).getBlock() instanceof ChestBlock) {
				return hitPos.immutable();
			}
		}
		BlockPos origin = minecraft.player.blockPosition();
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		int ox = origin.getX();
		int oy = origin.getY();
		int oz = origin.getZ();
		for (int dx = -CHEST_SEARCH_RADIUS; dx <= CHEST_SEARCH_RADIUS; dx++) {
			for (int dy = -CHEST_SEARCH_RADIUS; dy <= CHEST_SEARCH_RADIUS; dy++) {
				for (int dz = -CHEST_SEARCH_RADIUS; dz <= CHEST_SEARCH_RADIUS; dz++) {
					BlockPos pos = this.chestSearchPos.set(ox + dx, oy + dy, oz + dz);
					if (!(minecraft.level.getBlockState(pos).getBlock() instanceof ChestBlock)) {
						continue;
					}
					double distance = pos.distSqr(origin);
					if (distance < bestDistance) {
						bestDistance = distance;
						best = pos.immutable();
					}
				}
			}
		}
		return best;
	}

	private void onGameMessage(Component message, boolean overlay) {
		if (overlay || message == null) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		String plain = message.getString();
		if (plain.isEmpty()) {
			return;
		}
		this.powderBoostTracker.onChatMessage(plain);
		OptionalLong chestPowder = this.treasureChestParser.onMessage(plain);
		if (chestPowder.isPresent()) {
			this.gemstonePowderManager.onChestPowder(chestPowder.getAsLong(), this.recentChestAnchor());
			return;
		}
		OptionalInt pristine = PristineParser.parse(plain);
		if (pristine.isPresent()) {
			this.gemstoneManager.onPristine(pristine.getAsInt());
			return;
		}
		LevelUpEvent levelUp = this.levelUpDetector.onMessage(plain);
		if (levelUp != null) {
			this.levelUpManager.trigger(levelUp.level());
			return;
		}
		DropEvent event = DropParser.parse(plain, minecraft.getUser().getName());
		if (event == null || !this.config.accepts(event)) {
			return;
		}
		// Value filter: Bazaar sell offer > AH lowest bin > NPC sell price; unknown prices are ignored.
		ItemPrice price = this.prices.find(this.items.index(), event.itemName()).orElse(null);
		if (!this.config.acceptsValue(price)) {
			return;
		}
		this.manager.enqueue(event, ItemIcons.resolve(event, this.items), price);
	}

	/**
	 * Reads the SkyBlock "Area:" line from the tab list entries. Hypixel puts it in the display
	 * name of one of the listed players (not in the tab list header/footer).
	 */
	private void refreshGemstoneArea(Minecraft client) {
		ClientPacketListener connection = client.getConnection();
		if (connection == null) {
			return;
		}
		if (!scanArea(connection.getListedOnlinePlayers())) {
			scanArea(connection.getOnlinePlayers());
		}
		this.scanPowderTab(connection);
	}

	/** Reads the SkyBlock tab list widgets: active pet, mining event and active effects. */
	private void scanPowderTab(ClientPacketListener connection) {
		List<String> lines = new ArrayList<>();
		PowderTabParser.ActivePet pet = scanPowderTabEntries(connection.getListedOnlinePlayers(), lines);
		if (pet == null) {
			pet = scanPowderTabEntries(connection.getOnlinePlayers(), lines);
		}
		Boolean doublePowder = PowderTabParser.parseMiningEvent(lines);
		Boolean powderPie = PowderTabParser.parsePowderPie(lines);
		this.powderBoostTracker.onTabScan(new PowderTabParser.TabScan(doublePowder, powderPie, pet));
	}

	/** Adds the display names of the entries to {@code lines} and returns the first pet widget found. */
	private static PowderTabParser.ActivePet scanPowderTabEntries(Collection<PlayerInfo> entries,
			List<String> lines) {
		PowderTabParser.ActivePet pet = null;
		for (PlayerInfo info : entries) {
			Component displayName = info.getTabListDisplayName();
			if (displayName == null) {
				continue;
			}
			String text = displayName.getString();
			if (text.isEmpty()) {
				continue;
			}
			lines.add(text);
			if (pet != null) {
				continue;
			}
			PowderTabParser.PetLine petLine = PowderTabParser.parsePetLine(text);
			if (petLine != null) {
				Integer styleColor = styleColorAt(displayName, petLine.nameStartIndex());
				int rgb = PowderTabParser.resolvePetColor(text, petLine, styleColor);
				pet = new PowderTabParser.ActivePet(petLine.petName(), petLine.level(), rgb);
			}
		}
		return pet;
	}

	/** Color of the component style at the given plain text index, or {@code null}. */
	private static Integer styleColorAt(Component text, int index) {
		int pos = 0;
		for (Component part : text.toFlatList(Style.EMPTY)) {
			String string = part.getString();
			int end = pos + string.length();
			if (index >= pos && index < end) {
				if (part.getStyle().getColor() == null) {
					return null;
				}
				return part.getStyle().getColor().getValue();
			}
			pos = end;
		}
		return null;
	}

	/** Reads an open Heart of the Mountain menu or Accessory Bag to update the Powder bonuses. */
	private void scanPowderMenu(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> containerScreen)) {
			return;
		}
		String title = GemstoneAreas.stripFormatting(containerScreen.getTitle().getString()).trim().toLowerCase(Locale.ROOT);
		boolean hotm = title.contains("heart of the mountain");
		boolean accessoryBag = title.contains("accessory bag");
		if (!hotm && !accessoryBag) {
			return;
		}
		// Only the menu's own slots, not the player's inventory shown below them.
		List<ItemStack> stacks = new ArrayList<>();
		List<Slot> slots = containerScreen.getMenu().slots;
		int containerSlots = Math.max(0, slots.size() - 36);
		for (int i = 0; i < containerSlots; i++) {
			ItemStack stack = slots.get(i).getItem();
			if (stack != null && !stack.isEmpty()) {
				stacks.add(stack);
			}
		}
		if (hotm) {
			List<HotmMenuParser.Item> items = new ArrayList<>();
			for (ItemStack stack : stacks) {
				items.add(new HotmMenuParser.Item(stack.getHoverName().getString(), loreLines(stack)));
			}
			this.powderBoostTracker.onHotmScan(HotmMenuParser.parse(items));
		} else {
			List<String> names = new ArrayList<>();
			for (ItemStack stack : stacks) {
				// Missing accessories are shown as gray dye placeholders in the bag; skip them.
				if (stack.getItem() == Items.DYE.gray()) {
					continue;
				}
				names.add(stack.getHoverName().getString());
			}
			this.powderBoostTracker.onAccessoryBagScan(AccessoryBagParser.parse(names));
		}
	}

	/** Lore lines of an item stack. */
	private static List<String> loreLines(ItemStack stack) {
		List<String> lines = new ArrayList<>();
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				lines.add(line.getString());
			}
		}
		return lines;
	}

	/** Looks for a tab list entry whose display name has the SkyBlock "Area:" line. */
	private boolean scanArea(Collection<PlayerInfo> players) {
		for (PlayerInfo info : players) {
			Component displayName = info.getTabListDisplayName();
			if (displayName == null) {
				continue;
			}
			String text = displayName.getString();
			if (!GemstoneAreas.containsIgnoreCase(text, "area:")) {
				continue;
			}
			String area = GemstoneAreas.parseArea(text);
			if (!area.isEmpty()) {
				if (!area.equals(this.gemstoneManager.area())) {
					LOGGER.info("[raccoonmod] Gemstone area detected: {}", area);
				}
				this.gemstoneManager.setArea(area);
				return true;
			}
		}
		return false;
	}

	/**
	 * Detects broken gemstone blocks without the vanilla block break. Hypixel handles mining
	 * itself, so the client never calls {@code destroyBlock}: the block simply disappears when the
	 * server sends its block update. Each tick, the gemstone block the player aims at while
	 * holding attack is watched; when the block at that position is replaced (air or anything
	 * else), it counts as broken. Blocks watched recently but no longer aimed at are kept for a
	 * few seconds, so a break acknowledged just after the crosshair moved still counts.
	 */
	private void trackGemstoneMining(Minecraft client) {
		long now = System.nanoTime();
		Iterator<Map.Entry<BlockPos, GemstoneWatch>> it = this.gemstoneWatches.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, GemstoneWatch> entry = it.next();
			BlockPos pos = entry.getKey();
			GemstoneWatch watch = entry.getValue();
			if (client.level.getBlockState(pos).getBlock() != watch.block) {
				it.remove();
				this.gemstoneManager.onBlockBroken(watch.block.defaultBlockState(), pos);
			} else if (now - watch.seenNanos > GEMSTONE_WATCH_NANOS) {
				it.remove();
			}
		}
		if (client.options.keyAttack.isDown() && client.hitResult instanceof BlockHitResult hit
				&& hit.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = hit.getBlockPos();
			BlockState state = client.level.getBlockState(pos);
			if (GemstoneComboManager.isGemstoneBlock(state)) {
				GemstoneWatch existing = this.gemstoneWatches.get(pos);
				if (existing != null) {
					existing.seenNanos = now;
				} else {
					if (this.gemstoneWatches.size() >= MAX_GEMSTONE_WATCHES) {
						Iterator<BlockPos> oldest = this.gemstoneWatches.keySet().iterator();
						oldest.next();
						oldest.remove();
					}
					this.gemstoneWatches.put(pos.immutable(), new GemstoneWatch(state.getBlock(), now));
				}
			}
		}
	}

	/**
	 * Reads the Mithril Powder bonuses of the held item (Mithril Drill and its Goblin Omelette)
	 * from its display name and lore.
	 */
	private void updateHeldDrill(Minecraft client) {
		ItemStack stack = client.player.getMainHandItem();
		if (stack == this.lastHeldStack) {
			return;
		}
		this.lastHeldStack = stack;
		if (stack == null || stack.isEmpty()) {
			this.powderManager.setHeldDrill(HeldDrill.NONE);
			this.gemstonePowderManager.setHeldDrill(HeldGemstoneDrill.NONE);
			return;
		}
		List<String> loreLines = loreLines(stack);
		String name = stack.getHoverName().getString();
		HeldDrill drill = HeldDrillParser.parse(name, loreLines);
		if (!drill.equals(this.powderManager.heldDrill())) {
			LOGGER.info("[raccoonmod] Held drill powder bonus: {}", drill.summary());
			this.powderManager.setHeldDrill(drill);
		}
		HeldGemstoneDrill gemstoneDrill = HeldDrillParser.parseGemstone(name, loreLines);
		if (!gemstoneDrill.equals(this.gemstonePowderManager.heldDrill())) {
			LOGGER.info("[raccoonmod] Held gemstone drill powder bonus: {}", gemstoneDrill.summary());
			this.gemstonePowderManager.setHeldDrill(gemstoneDrill);
		}
	}

	/**
	 * Counts the worn armor pieces with the Dimensional reforge (Titanium Tesseract reforge stone).
	 * Each piece gives +10 Mithril Powder per Titanium mined. The armor is only read again when one
	 * of the four armor stacks changes.
	 */
	private void updateDimensionalArmor(Minecraft client) {
		boolean changed = !this.armorScanned;
		if (!changed) {
			for (int i = 0; i < ARMOR_SLOTS.length; i++) {
				if (client.player.getItemBySlot(ARMOR_SLOTS[i]) != this.lastArmorStacks[i]) {
					changed = true;
					break;
				}
			}
		}
		if (!changed) {
			return;
		}
		this.armorScanned = true;
		int pieces = 0;
		for (int i = 0; i < ARMOR_SLOTS.length; i++) {
			ItemStack stack = client.player.getItemBySlot(ARMOR_SLOTS[i]);
			this.lastArmorStacks[i] = stack;
			if (stack == null || stack.isEmpty()) {
				continue;
			}
			if (DimensionalArmorParser.isDimensional(stack.getHoverName().getString(), loreLines(stack))) {
				pieces++;
			}
		}
		if (pieces != this.powderManager.dimensionalArmorPieces()) {
			LOGGER.info("[raccoonmod] Dimensional armor pieces: {}", pieces);
			this.powderManager.setDimensionalArmorPieces(pieces);
		}
	}

	/** Called by the game mode mixin when the client itself breaks a block (vanilla mining). */
	public static void onLocalBlockBreak(BlockPos pos, BlockState state) {
		RaccoonModClient client = instance;
		if (client == null || pos == null || state == null) {
			return;
		}
		client.recordLocalBreak(pos, state);
	}

	/** Records a block the client itself broke; the splash starts at the end of the tick. */
	private void recordLocalBreak(BlockPos pos, BlockState state) {
		if (this.config == null || !this.config.powderMiningSplash) {
			return;
		}
		MithrilBlock type = PowderMiningManager.powderBlock(state);
		if (type == null) {
			return;
		}
		for (SelfBreak entry : this.selfBreaks) {
			if (entry.pos.equals(pos)) {
				return;
			}
		}
		this.selfBreaks.add(new SelfBreak(pos.immutable(), state.getBlock(), type));
	}

	/**
	 * True when the block state means the block was mined. Hypixel replaces mined blocks with
	 * bedrock (a ghost block) instead of air; air is kept for other servers.
	 */
	private static boolean isMinedState(BlockState state) {
		return state != null && (state.isAir() || state.getBlock() == Blocks.BEDROCK);
	}

	/** Records one of our own server-side breaks for the Mining Spread attribution. */
	private void addOwnBreak(BlockPos pos, long now) {
		if (this.recentOwnBreaks.size() >= MAX_RECENT_OWN_BREAKS) {
			this.recentOwnBreaks.remove(0);
		}
		this.recentOwnBreaks.add(new OwnBreak(pos.immutable(), now));
	}

	/**
	 * True when this block state is a break result for the given powder type: mined (air or
	 * bedrock ghost block), or a Mithril block that turned into Titanium Ore (polished diorite)
	 * with the HOTM perk. A block that was already Titanium Ore only counts once mined.
	 */
	private static boolean isBreakResult(BlockState state, MithrilBlock type) {
		if (isMinedState(state)) {
			return true;
		}
		return type != null && type != MithrilBlock.TITANIUM && state != null
				&& state.getBlock() == Blocks.POLISHED_DIORITE;
	}

	/** True when both blocks are within the Mining Spread scan cube. */
	private static boolean withinScanRadius(BlockPos a, BlockPos b) {
		return Math.abs(a.getX() - b.getX()) <= MITHRIL_SCAN_RADIUS
				&& Math.abs(a.getY() - b.getY()) <= MITHRIL_SCAN_RADIUS
				&& Math.abs(a.getZ() - b.getZ()) <= MITHRIL_SCAN_RADIUS;
	}

	/**
	 * Detects mined Mithril blocks and Titanium Ore, including the extra blocks broken by our own
	 * Mining Spread. Only blocks the local player mines pop a splash: other players' breaks are
	 * ignored. Hypixel's custom mining removes the mined block server-side without the client
	 * breaking it, and replaces it with bedrock (a ghost block). Every block aimed at while attack
	 * was held is remembered for a short time, so its break counts as our own even when the aim
	 * moved to another block in the meantime. A Mithril block that turns into Titanium Ore
	 * (polished diorite) with the HOTM perk also counts as broken. Watched blocks around it that
	 * become mined shortly before or after our own break count as Mining Spread. While the player holds attack on a
	 * Mithril or Titanium block, every Mithril and Titanium block around it (a cube of radius
	 * {@link #MITHRIL_SCAN_RADIUS}) is watched for those spread breaks.
	 */
	private void trackMithrilMining(Minecraft client) {
		long now = System.nanoTime();
		Iterator<Map.Entry<BlockPos, AimedBlock>> aimedPrune = this.recentAimed.entrySet().iterator();
		while (aimedPrune.hasNext()) {
			if (now - aimedPrune.next().getValue().aimedNanos > AIM_MEMORY_NANOS) {
				aimedPrune.remove();
			}
		}
		this.recentOwnBreaks.removeIf(own -> now - own.breakNanos > SPREAD_WINDOW_NANOS);
		Iterator<Map.Entry<BlockPos, PendingSpread>> pendingPrune = this.pendingSpread.entrySet().iterator();
		while (pendingPrune.hasNext()) {
			if (now - pendingPrune.next().getValue().changedNanos > SPREAD_WINDOW_NANOS) {
				pendingPrune.remove();
			}
		}
		if (this.config == null || !this.config.powderMiningSplash
				|| !GemstoneAreas.isDwarvenMines(this.gemstoneManager.area())) {
			this.mithrilWatches.clear();
			this.lastMithrilCenter = null;
			this.selfBreaks.clear();
			this.recentAimed.clear();
			this.recentOwnBreaks.clear();
			this.pendingSpread.clear();
			return;
		}
		if (!this.selfBreaks.isEmpty()) {
			for (SelfBreak own : this.selfBreaks) {
				this.mithrilWatches.remove(own.pos);
				this.pendingSpread.remove(own.pos);
				this.recentAimed.remove(own.pos);
				if (client.level.getBlockState(own.pos).getBlock() != own.block) {
					this.powderManager.onBlockBroken(own.type, own.pos);
					this.addOwnBreak(own.pos, now);
				}
			}
			this.selfBreaks.clear();
		}
		// Hypixel replaces the mined block with bedrock (a ghost block): a block aimed at with
		// attack held recently that no longer holds its block is the local player's own break.
		// Several blocks can be checked at once because the aim may move before the break arrives.
		Iterator<Map.Entry<BlockPos, AimedBlock>> aimedIt = this.recentAimed.entrySet().iterator();
		while (aimedIt.hasNext()) {
			Map.Entry<BlockPos, AimedBlock> entry = aimedIt.next();
			BlockPos pos = entry.getKey();
			AimedBlock aimed = entry.getValue();
			if (!isBreakResult(client.level.getBlockState(pos), aimed.type)) {
				continue;
			}
			aimedIt.remove();
			this.mithrilWatches.remove(pos);
			this.pendingSpread.remove(pos);
			if (aimed.type != null) {
				this.powderManager.onBlockBroken(aimed.type, pos);
			}
			this.addOwnBreak(pos, now);
		}
		Iterator<Map.Entry<BlockPos, MithrilWatch>> it = this.mithrilWatches.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, MithrilWatch> entry = it.next();
			BlockPos pos = entry.getKey();
			MithrilWatch watch = entry.getValue();
			BlockState current = client.level.getBlockState(pos);
			if (current.getBlock() != watch.block) {
				it.remove();
				// Mined blocks, and Mithril blocks turned into Titanium Ore, wait for a matching
				// own break, possibly seen on an earlier tick.
				if (isBreakResult(current, watch.type) && !this.pendingSpread.containsKey(pos)
						&& !this.recentAimed.containsKey(pos)) {
					if (this.pendingSpread.size() >= MAX_PENDING_SPREAD) {
						Iterator<BlockPos> oldest = this.pendingSpread.keySet().iterator();
						oldest.next();
						oldest.remove();
					}
					this.pendingSpread.put(pos.immutable(), new PendingSpread(watch.type, now));
				}
			} else if (now - watch.seenNanos > MITHRIL_WATCH_NANOS) {
				it.remove();
			}
		}
		// Remember every block aimed at with attack held, checked on this and the next ticks.
		if (client.options.keyAttack.isDown() && client.hitResult instanceof BlockHitResult aimHit
				&& aimHit.getType() == HitResult.Type.BLOCK
				&& !isMinedState(client.level.getBlockState(aimHit.getBlockPos()))) {
			BlockPos aimPos = aimHit.getBlockPos();
			MithrilBlock aimType = PowderMiningManager.powderBlock(client.level.getBlockState(aimPos));
			AimedBlock existing = this.recentAimed.remove(aimPos);
			if (existing == null && this.recentAimed.size() >= MAX_RECENT_AIMED) {
				Iterator<BlockPos> oldest = this.recentAimed.keySet().iterator();
				oldest.next();
				oldest.remove();
			}
			if (existing == null) {
				existing = new AimedBlock(aimType, now);
			} else {
				existing.type = aimType;
				existing.aimedNanos = now;
			}
			this.recentAimed.put(aimPos.immutable(), existing);
		}
		// Resolve waited mined blocks: a nearby own break shortly before or after makes them our
		// own Mining Spread breaks.
		if (!this.pendingSpread.isEmpty() && !this.recentOwnBreaks.isEmpty()) {
			Iterator<Map.Entry<BlockPos, PendingSpread>> pendingIt = this.pendingSpread.entrySet().iterator();
			while (pendingIt.hasNext()) {
				Map.Entry<BlockPos, PendingSpread> entry = pendingIt.next();
				BlockPos pos = entry.getKey();
				PendingSpread pending = entry.getValue();
				for (OwnBreak own : this.recentOwnBreaks) {
					if (Math.abs(pending.changedNanos - own.breakNanos) <= SPREAD_WINDOW_NANOS
							&& withinScanRadius(pos, own.pos)) {
						pendingIt.remove();
						this.powderManager.onBlockBroken(pending.type, pos);
						break;
					}
				}
			}
		}
		if (!client.options.keyAttack.isDown() || !(client.hitResult instanceof BlockHitResult hit)
				|| hit.getType() != HitResult.Type.BLOCK) {
			this.lastMithrilCenter = null;
			return;
		}
		BlockPos center = hit.getBlockPos();
		if (PowderMiningManager.powderBlock(client.level.getBlockState(center)) == null) {
			this.lastMithrilCenter = null;
			return;
		}
		// The cube around the mined block only changes when that block changes: scan it on a new
		// center, at most once per second to refresh the watched blocks, and again right away
		// when the aimed block (for example a Mithril block turned into Titanium) is not watched.
		// This avoids 1331 block lookups and thousands of temporary BlockPos every tick while mining.
		if (center.equals(this.lastMithrilCenter) && now - this.lastMithrilScanNanos < MITHRIL_RESCAN_NANOS
				&& this.mithrilWatches.containsKey(center)) {
			return;
		}
		this.lastMithrilCenter = center.immutable();
		this.lastMithrilScanNanos = now;
		int cx = center.getX();
		int cy = center.getY();
		int cz = center.getZ();
		for (int dx = -MITHRIL_SCAN_RADIUS; dx <= MITHRIL_SCAN_RADIUS; dx++) {
			for (int dy = -MITHRIL_SCAN_RADIUS; dy <= MITHRIL_SCAN_RADIUS; dy++) {
				for (int dz = -MITHRIL_SCAN_RADIUS; dz <= MITHRIL_SCAN_RADIUS; dz++) {
					BlockPos pos = this.mithrilScanPos.set(cx + dx, cy + dy, cz + dz);
					BlockState state = client.level.getBlockState(pos);
					MithrilBlock type = PowderMiningManager.powderBlock(state);
					if (type == null) {
						continue;
					}
					MithrilWatch existing = this.mithrilWatches.get(pos);
					if (existing != null) {
						existing.seenNanos = now;
					} else {
						if (this.mithrilWatches.size() >= MAX_MITHRIL_WATCHES) {
							Iterator<BlockPos> oldest = this.mithrilWatches.keySet().iterator();
							oldest.next();
							oldest.remove();
						}
						this.mithrilWatches.put(pos.immutable(), new MithrilWatch(state.getBlock(), type, now));
					}
				}
			}
		}
	}

	/** Config used by the HUD renderer, or {@code null} before the mod is initialized. */
	public static RaccoonConfig currentConfig() {
		RaccoonModClient client = instance;
		return client == null ? null : client.config;
	}

	/** Emoji use counts for the picker's Frequently Used tab, or {@code null} before initialization. */
	public static EmojiUsage currentEmojiUsage() {
		RaccoonModClient client = instance;
		return client == null ? null : client.emojiUsage;
	}

	GemstoneComboManager gemstoneManager() {
		return this.gemstoneManager;
	}

	PowderMiningManager powderManager() {
		return this.powderManager;
	}

	GemstonePowderManager gemstonePowderManager() {
		return this.gemstonePowderManager;
	}

	PowderBoostTracker powderBoosts() {
		return this.powderBoostTracker;
	}

	RaccoonConfig config() {
		return this.config;
	}

	DropAnimationManager manager() {
		return this.manager;
	}

	LevelUpAnimationManager levelUpManager() {
		return this.levelUpManager;
	}

	SkyblockItemRepository items() {
		return this.items;
	}

	PriceRepository prices() {
		return this.prices;
	}

	Path configPath() {
		return this.configPath;
	}

	/** Re-reads (and rewrites) the JSON config file. */
	void reloadConfig() {
		this.config = RaccoonConfig.load(this.configPath);
	}

	/** Persists the current config; returns false when writing failed. */
	boolean saveConfig() {
		try {
			this.config.save(this.configPath);
			return true;
		} catch (IOException e) {
			System.err.println("[raccoonmod] Could not write " + this.configPath + ": " + e.getMessage());
			return false;
		}
	}
}

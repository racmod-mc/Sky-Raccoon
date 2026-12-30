package com.raccoonmod.client;

import com.raccoonmod.chat.EmojiUsage;
import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropParser;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.drop.TestDrops;
import com.raccoonmod.gemstone.GemstoneAreas;
import com.raccoonmod.gemstone.PristineParser;
import com.raccoonmod.levelup.LevelUpEvent;
import com.raccoonmod.levelup.LevelUpParser;
import com.raccoonmod.prices.ItemPrice;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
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

	private Path configPath;
	private RaccoonConfig config;
	private Path emojiUsagePath;
	private EmojiUsage emojiUsage;
	private DropAnimationManager manager;
	private LevelUpAnimationManager levelUpManager;
	private GemstoneComboManager gemstoneManager;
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
	/** Gemstone blocks the player aimed at while holding attack, watched for disappearing. */
	private final Map<BlockPos, GemstoneWatch> gemstoneWatches = new LinkedHashMap<>();

	/** A gemstone block being mined: its block type and when the player last aimed at it. */
	private record GemstoneWatch(Block block, long seenNanos) {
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

		ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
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

		RaccoonCommands.register(this);
	}

	private void onEndTick(Minecraft client) {
		this.manager.tick();
		this.levelUpManager.tick();
		if (client.player == null || client.level == null) {
			this.gemstoneWatches.clear();
			this.gemstoneManager.clear();
		} else {
			if (this.gemstoneAreaScanTicks <= 0) {
				this.gemstoneAreaScanTicks = 5;
				this.refreshGemstoneArea(client);
			}
			this.gemstoneAreaScanTicks--;
			this.trackGemstoneMining(client);
			this.gemstoneManager.tick();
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
		OptionalInt pristine = PristineParser.parse(plain);
		if (pristine.isPresent()) {
			this.gemstoneManager.onPristine(pristine.getAsInt());
			return;
		}
		LevelUpEvent levelUp = LevelUpParser.parse(plain);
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
		if (scanArea(connection.getListedOnlinePlayers()) || scanArea(connection.getOnlinePlayers())) {
			return;
		}
	}

	/** Looks for a tab list entry whose display name has the SkyBlock "Area:" line. */
	private boolean scanArea(Collection<PlayerInfo> players) {
		for (PlayerInfo info : players) {
			Component displayName = info.getTabListDisplayName();
			if (displayName == null) {
				continue;
			}
			String text = displayName.getString();
			if (!text.toLowerCase(Locale.ROOT).contains("area:")) {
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
			if (client.level.getBlockState(pos).getBlock() != watch.block()) {
				it.remove();
				this.gemstoneManager.onBlockBroken(watch.block().defaultBlockState(), pos);
			} else if (now - watch.seenNanos() > GEMSTONE_WATCH_NANOS) {
				it.remove();
			}
		}
		if (client.options.keyAttack.isDown() && client.hitResult instanceof BlockHitResult hit
				&& hit.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = hit.getBlockPos().immutable();
			BlockState state = client.level.getBlockState(pos);
			if (GemstoneComboManager.isGemstoneBlock(state)) {
				if (this.gemstoneWatches.size() >= MAX_GEMSTONE_WATCHES && !this.gemstoneWatches.containsKey(pos)) {
					Iterator<BlockPos> oldest = this.gemstoneWatches.keySet().iterator();
					oldest.next();
					oldest.remove();
				}
				this.gemstoneWatches.put(pos, new GemstoneWatch(state.getBlock(), now));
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

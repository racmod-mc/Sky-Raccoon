package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import com.raccoonmod.drop.DropEvent;
import com.raccoonmod.drop.DropParser;
import com.raccoonmod.drop.DropTier;
import com.raccoonmod.drop.TestDrops;
import com.raccoonmod.levelup.LevelUpEvent;
import com.raccoonmod.levelup.LevelUpParser;
import com.raccoonmod.prices.ItemPrice;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Random;

/**
 * Client entrypoint of RaccoonMod: loads the config, watches the chat for Hypixel SkyBlock
 * rare drop messages, drives the animation manager and hooks the HUD renderer.
 */
public final class RaccoonModClient implements ClientModInitializer {
	public static final String MOD_ID = "raccoonmod";
	public static final String CONFIG_FILE_NAME = "raccoonmod.json";

	private Path configPath;
	private RaccoonConfig config;
	private DropAnimationManager manager;
	private LevelUpAnimationManager levelUpManager;
	private SkyblockItemRepository items;
	private PriceRepository prices;
	private SkyblockPackRepository skyblockPack;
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
	/** Random source for the Test Animation item picker. */
	private final Random testRandom = new Random();

	@Override
	public void onInitializeClient() {
		this.configPath = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
		this.config = RaccoonConfig.load(this.configPath);
		this.items = new SkyblockItemRepository(FabricLoader.getInstance().getConfigDir().resolve(SkyblockItemRepository.CACHE_FILE_NAME));
		this.items.loadInitial();
		this.items.refreshIfStaleAsync();
		this.prices = new PriceRepository(FabricLoader.getInstance().getConfigDir().resolve(PriceRepository.CACHE_FILE_NAME));
		this.prices.loadInitial();
		this.prices.refreshIfStaleAsync();
		// Official SkyBlock item models for players without the forced Hypixel resource pack.
		this.skyblockPack = new SkyblockPackRepository(FabricLoader.getInstance().getConfigDir(),
				Minecraft.getInstance().getResourcePackDirectory());
		this.skyblockPack.loadInitial();
		this.skyblockPack.refreshIfStaleAsync();
		this.manager = new DropAnimationManager(() -> this.config);
		this.levelUpManager = new LevelUpAnimationManager(() -> this.config);

		ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.TITLE_AND_SUBTITLE,
				Identifier.fromNamespaceAndPath(MOD_ID, "drop_animation"),
				new RaccoonHudRenderer(this.manager));
		HudElementRegistry.attachElementAfter(
				Identifier.fromNamespaceAndPath(MOD_ID, "drop_animation"),
				Identifier.fromNamespaceAndPath(MOD_ID, "level_up_animation"),
				new LevelUpHudRenderer(this.levelUpManager));

		RaccoonCommands.register(this);
	}

	private void onEndTick(Minecraft client) {
		this.skyblockPack.tick(client);
		this.manager.tick();
		this.levelUpManager.tick();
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
		if (this.manager.current() != null || this.levelUpManager.current() != null) {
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

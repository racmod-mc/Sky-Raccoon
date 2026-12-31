package com.raccoonmod.powder;

import com.raccoonmod.config.RaccoonConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowderMiningTest {
	private static PowderBoosts base() {
		return new PowderBoosts(false, 0.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0, false, 0.0,
				false, false);
	}

	@Test
	void mithrilBlocksHaveExpectedBaseAndColor() {
		assertEquals(1, MithrilBlock.ONE.basePowder());
		assertEquals(0x294F73, MithrilBlock.ONE.rgb());
		assertEquals(2, MithrilBlock.TWO.basePowder());
		assertEquals(0x29736E, MithrilBlock.TWO.rgb());
		assertEquals(5, MithrilBlock.FIVE.basePowder());
		assertEquals(0x297349, MithrilBlock.FIVE.rgb());
	}

	@Test
	void unboostedBlocksGiveTheirBasePowder() {
		assertEquals(1, MithrilPowderCalculator.gain(MithrilBlock.ONE, base()));
		assertEquals(2, MithrilPowderCalculator.gain(MithrilBlock.TWO, base()));
		assertEquals(5, MithrilPowderCalculator.gain(MithrilBlock.FIVE, base()));
		assertEquals(0, MithrilPowderCalculator.gain(null, base()));
	}

	@Test
	void flatBonusesAddPerBlock() {
		PowderBoosts core = new PowderBoosts(true, 0.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0,
				false, 0.0, false, false);
		assertEquals(2, MithrilPowderCalculator.gain(MithrilBlock.ONE, core));
		assertEquals(3, MithrilPowderCalculator.gain(MithrilBlock.TWO, core));

		PowderBoosts fallen = new PowderBoosts(false, 0.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0,
				false, 0.0, false, true);
		assertEquals(3, MithrilPowderCalculator.gain(MithrilBlock.ONE, fallen));

		PowderBoosts both = new PowderBoosts(true, 0.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0,
				false, 0.0, false, true);
		assertEquals(4, MithrilPowderCalculator.gain(MithrilBlock.ONE, both));
	}

	@Test
	void percentageBonusesAreAdditiveAndRoundedDown() {
		PowderBoosts boosts = new PowderBoosts(false, 50.0, 10.0, 40, true, false, false, false, 0.0, false, 0.0,
				false, 0.0, false, false);
		assertEquals(120.0, boosts.totalPercent(), 1.0E-6);
		// 2 * (1 + 120%) = 4.4, rounded down.
		assertEquals(4, MithrilPowderCalculator.gain(MithrilBlock.TWO, boosts));
		// 1 * (1 + 120%) = 2.2.
		assertEquals(2, MithrilPowderCalculator.gain(MithrilBlock.ONE, boosts));
		// 5 * (1 + 120%) = 11.0.
		assertEquals(11, MithrilPowderCalculator.gain(MithrilBlock.FIVE, boosts));
	}

	@Test
	void blueCheeseAddsOnePowderBuffOnlyWhenUnlocked() {
		PowderBoosts locked = new PowderBoosts(false, 0.0, 0.0, 0, false, true, false, false, 0.0, false, 0.0,
				false, 0.0, false, false);
		assertEquals(0.0, locked.totalPercent(), 1.0E-6);
		assertEquals(2, MithrilPowderCalculator.gain(MithrilBlock.TWO, locked));

		PowderBoosts unlocked = new PowderBoosts(false, 50.0, 0.0, 0, false, true, false, false, 0.0, false, 0.0,
				false, 0.0, false, false);
		assertEquals(51.0, unlocked.totalPercent(), 1.0E-6);
		// 2 * 1.51 = 3.02, rounded down.
		assertEquals(3, MithrilPowderCalculator.gain(MithrilBlock.TWO, unlocked));
	}

	@Test
	void doublePowderDoublesAfterAdditive() {
		PowderBoosts event = new PowderBoosts(false, 50.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0,
				false, 0.0, true, false);
		// 2 * 1.5 = 3, doubled = 6.
		assertEquals(6, MithrilPowderCalculator.gain(MithrilBlock.TWO, event));
		PowderBoosts small = new PowderBoosts(false, 10.0, 0.0, 0, false, false, false, false, 0.0, false, 0.0,
				false, 0.0, true, false);
		// floor(1 * 1.1) = 1, doubled = 2.
		assertEquals(2, MithrilPowderCalculator.gain(MithrilBlock.ONE, small));
	}

	@Test
	void consumablesReforgesWeatherAndAttributes() {
		PowderBoosts toggles = new PowderBoosts(false, 0.0, 0.0, 0, false, false, true, true, 0.0, true, 0.0,
				true, 0.0, false, false);
		assertEquals(55.0, toggles.totalPercent(), 1.0E-6);
		// 2 * 1.55 = 3.1.
		assertEquals(3, MithrilPowderCalculator.gain(MithrilBlock.TWO, toggles));

		PowderBoosts scaling = new PowderBoosts(false, 0.0, 0.0, 0, false, false, true, true, 20.0, true, 10.0,
				true, 6.0, false, false);
		assertEquals(91.0, scaling.totalPercent(), 1.0E-6);
		// 5 * 1.91 = 9.55.
		assertEquals(9, MithrilPowderCalculator.gain(MithrilBlock.FIVE, scaling));
	}

	@Test
	void titaniumGivesPowderWithDimensionalArmorPieces() {
		assertEquals(0, MithrilBlock.TITANIUM.basePowder());
		assertEquals(0x7F9BB0, MithrilBlock.TITANIUM.rgb());
		assertEquals(0, MithrilPowderCalculator.gain(MithrilBlock.TITANIUM, base()));

		// No Dimensional piece: Titanium gives no Mithril Powder.
		assertEquals(0, MithrilPowderCalculator.dimensionalGain(0, base()));
		assertEquals(0, MithrilPowderCalculator.dimensionalGain(0, new PowderBoosts(false, 50.0, 10.0, 40, false,
				false, true, true, 0.0, false, 0.0, false, 0.0, true, false)));
		// +10 powder per worn Dimensional piece, up to 4 pieces (+40).
		assertEquals(10, MithrilPowderCalculator.dimensionalGain(1, base()));
		assertEquals(20, MithrilPowderCalculator.dimensionalGain(2, base()));
		assertEquals(40, MithrilPowderCalculator.dimensionalGain(4, base()));
		assertEquals(40, MithrilPowderCalculator.dimensionalGain(5, base()));

		// Wiki table: Powder Buff, accessory, drill, Powder Pie and 2x Powder apply.
		PowderBoosts wiki = new PowderBoosts(false, 50.0, 10.0, 40, false, false, true, false, 0.0, false, 0.0,
				false, 0.0, false, false);
		// 50 + 10 + 40 + 15 = 115%; 40 * 2.15 = 86.
		assertEquals(115.0, wiki.dimensionalPercent(), 1.0E-6);
		assertEquals(86, MithrilPowderCalculator.dimensionalGain(4, wiki));
		PowderBoosts event = new PowderBoosts(false, 50.0, 10.0, 40, false, false, true, false, 0.0, false, 0.0,
				false, 0.0, true, false);
		assertEquals(172, MithrilPowderCalculator.dimensionalGain(4, event));
		// Blue Cheese adds +1% Powder Buff when Powder Buff is unlocked.
		assertEquals(15, MithrilPowderCalculator.dimensionalGain(1,
				new PowderBoosts(false, 50.0, 0.0, 0, false, true, false, false, 0.0, false, 0.0, false, 0.0,
						false, false)));
		// Bonuses that do not apply to the Dimensional bonus are ignored.
		PowderBoosts others = new PowderBoosts(true, 0.0, 0.0, 0, true, false, false, true, 20.0, true, 10.0,
				true, 6.0, false, true);
		assertEquals(0.0, others.dimensionalPercent(), 1.0E-6);
		assertEquals(40, MithrilPowderCalculator.dimensionalGain(4, others));
	}

	@Test
	void dimensionalArmorParserReadsReforge() {
		assertTrue(DimensionalArmorParser.isDimensional("\u00A7fDimensional Sorrow Helmet", List.of()));
		assertTrue(DimensionalArmorParser.isDimensional("Dimensional Storm's Chestplate", List.of()));
		assertTrue(DimensionalArmorParser.isDimensional("Sorrow Leggings", List.of(
				"\u00A79Dimensional Bonus", "\u00A77Titanium drops +10 \u1805 Mithril Powder when mined.")));
		assertFalse(DimensionalArmorParser.isDimensional("Sorrow Boots", List.of()));
		assertFalse(DimensionalArmorParser.isDimensional("Titanium Tesseract",
				List.of("Applies the Dimensional reforge when combined with Armor.")));
		assertFalse(DimensionalArmorParser.isDimensional("", List.of()));
		assertFalse(DimensionalArmorParser.isDimensional(null, null));
	}

	@Test
	void parsesHeldDrillAndOmelettes() {
		HeldDrill drill = HeldDrillParser.parse("\u00A79Mithril Drill SX-R326", List.of(
				"\u00A77Grants \u00A72+40% Mithril Powder\u00A77.",
				"\u00A77Upgrade Module: \u00A7aSpicy Goblin Omelette"));
		assertTrue(drill.isMithrilDrill());
		assertEquals(40, drill.drillPercent());
		assertTrue(drill.spicyOmelette());
		assertFalse(drill.blueCheeseOmelette());
		assertEquals(60, drill.totalPercent());
		assertTrue(drill.summary().contains("+40%"));
		assertTrue(drill.summary().contains("Spicy Omelette (+20%)"));

		HeldDrill byName = HeldDrillParser.parse("\u00A79Mithril Drill SX-R226", List.of());
		assertEquals(20, byName.drillPercent());
		assertEquals(20, byName.totalPercent());

		HeldDrill blueCheese = HeldDrillParser.parse("Mithril Drill SX-R326",
				List.of("Grants +40% Mithril Powder.", "Upgrade Module: Blue Cheese Goblin Omelette"));
		assertTrue(blueCheese.blueCheeseOmelette());
		assertEquals(40, blueCheese.totalPercent());

		HeldDrill none = HeldDrillParser.parse("Diamond Pickaxe", List.of("Breaking Power 5"));
		assertEquals(HeldDrill.NONE, none);
		assertEquals("none", none.summary());
		assertEquals(HeldDrill.NONE, HeldDrillParser.parse(null, null));
	}

	@Test
	void configRoundTripKeepsSplashSwitches(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("raccoonmod.json");
		RaccoonConfig config = RaccoonConfig.load(file);
		assertTrue(config.powderMiningSplash, "Mithril Powder splash is on by default");
		assertTrue(config.gemstonePowderSplash, "Gemstone Powder splash is on by default");

		config.powderMiningSplash = false;
		config.gemstonePowderSplash = false;
		config.save(file);

		RaccoonConfig loaded = RaccoonConfig.load(file);
		assertFalse(loaded.powderMiningSplash);
		assertFalse(loaded.gemstonePowderSplash);
	}

	private static GemstonePowderBoosts gemBase() {
		return new GemstonePowderBoosts(0.0, 0.0, 0, 0, false, 0.0, false);
	}

	@Test
	void gemstonePowderAddsBonusesThenDoubles() {
		assertEquals(537, GemstonePowderCalculator.gain(537L, gemBase()));
		assertEquals(0, GemstonePowderCalculator.gain(0L, gemBase()));
		assertEquals(0, GemstonePowderCalculator.gain(-5L, gemBase()));

		// Powder Buff 50 + accessory 10 + drill 20 + omelette 20 + Scatha 20 = 120%.
		GemstonePowderBoosts all = new GemstonePowderBoosts(50.0, 10.0, 20, 20, false, 20.0, false);
		assertEquals(120.0, all.totalPercent(), 1.0E-6);
		// floor(100 * 2.2) = 220.
		assertEquals(220, GemstonePowderCalculator.gain(100L, all));
		// floor(537 * 2.2) = floor(1181.4) = 1181.
		assertEquals(1181, GemstonePowderCalculator.gain(537L, all));

		GemstonePowderBoosts event = new GemstonePowderBoosts(50.0, 10.0, 20, 20, false, 20.0, true);
		assertEquals(440, GemstonePowderCalculator.gain(100L, event));

		GemstonePowderBoosts small = new GemstonePowderBoosts(10.0, 0.0, 0, 0, false, 0.0, true);
		// floor(10 * 1.1) = 11, doubled = 22.
		assertEquals(22, GemstonePowderCalculator.gain(10L, small));

		GemstonePowderBoosts blue = new GemstonePowderBoosts(50.0, 0.0, 0, 0, true, 0.0, false);
		assertEquals(51.0, blue.totalPercent(), 1.0E-6);
		GemstonePowderBoosts blueLocked = new GemstonePowderBoosts(0.0, 0.0, 0, 0, true, 0.0, false);
		assertEquals(0.0, blueLocked.totalPercent(), 1.0E-6);
	}

	@Test
	void parsesHeldGemstoneDrillAndOmelette() {
		HeldGemstoneDrill jasper = HeldDrillParser.parseGemstone("\u00A79Jasper Drill X", List.of(
				"\u00A77Grants \u00A72+20% Gemstone Powder\u00A77.",
				"\u00A77Upgrade Module: \u00A7aSpicy Goblin Omelette"));
		assertTrue(jasper.isGemstoneDrill());
		assertEquals(20, jasper.drillPercent());
		assertEquals(20, jasper.omelettePercent());
		assertEquals(40, jasper.totalPercent());
		assertTrue(jasper.summary().contains("+20%"));

		HeldGemstoneDrill ruby = HeldDrillParser.parseGemstone("\u00A79Ruby Drill TX-15", List.of(
				"Grants +5% Gemstone Powder.",
				"Earn +20% Powder from all sources"));
		assertEquals(5, ruby.drillPercent());
		assertEquals(20, ruby.omelettePercent());

		HeldGemstoneDrill topaz = HeldDrillParser.parseGemstone("Topaz Drill KGR-12", List.of());
		assertEquals(15, topaz.drillPercent());
		HeldGemstoneDrill lt522 = HeldDrillParser.parseGemstone("Gemstone Drill LT-522", List.of());
		assertEquals(10, lt522.drillPercent());

		HeldGemstoneDrill blue = HeldDrillParser.parseGemstone("Gemstone Drill LT-522",
				List.of("Grants +10% Gemstone Powder.", "Upgrade Module: Blue Cheese Goblin Omelette"));
		assertTrue(blue.blueCheeseOmelette());
		assertEquals(10, blue.totalPercent());

		assertEquals(HeldGemstoneDrill.NONE, HeldDrillParser.parseGemstone("Diamond Pickaxe", List.of("Breaking Power 5")));
		assertEquals(HeldGemstoneDrill.NONE, HeldDrillParser.parseGemstone(null, null));
		// A Mithril drill is not a gemstone drill.
		assertEquals(HeldGemstoneDrill.NONE, HeldDrillParser.parseGemstone("Mithril Drill SX-R326",
				List.of("Grants +40% Mithril Powder.")));
	}

	@Test
	void treasureChestParserReadsGemstonePowderOnlyInsideRewardBlocks() {
		String wrapper = "\u25AC".repeat(64);
		TreasureChestParser parser = new TreasureChestParser();

		// A normal chat message outside a chest block is ignored.
		assertTrue(parser.onMessage("    Gemstone Powder x537").isEmpty());
		// Standing in a chest reward line outside a block is ignored too.
		assertTrue(parser.onMessage("\u00A7dGemstone Powder \u00A78x537").isEmpty());

		assertTrue(parser.onMessage("\u00A76\u00A7lChest Lockpicked!").isEmpty());
		assertTrue(parser.onMessage("\u00A78" + wrapper).isEmpty());
		assertTrue(parser.inRewards());
		assertTrue(parser.onMessage("  \u00A76\u00A7lCHEST LOCKPICKED").isEmpty());
		assertEquals(537L, parser.onMessage("    \u00A7r\u00A7dGemstone Powder \u00A7r\u00A78x537").orElseThrow());
		assertTrue(parser.onMessage("    \u00A7r\u00A79Mithril Powder \u00A7r\u00A78x120").isEmpty());
		assertEquals(1234L, parser.onMessage("    \u00A7r\u00A7dGemstone Powder \u00A7r\u00A78x1,234").orElseThrow());
		// A line without a count gives 1.
		assertEquals(1L, parser.onMessage("    Gemstone Powder").orElseThrow());
		assertTrue(parser.onMessage("  Some other line").isEmpty());
		assertTrue(parser.onMessage("\u00A78" + wrapper).isEmpty());
		assertFalse(parser.inRewards());
		assertTrue(parser.onMessage("    Gemstone Powder x537").isEmpty());

		// Loot chest block.
		parser.onMessage(wrapper);
		assertTrue(parser.onMessage("  \u00A75\u00A7lLOOT CHEST COLLECTED").isEmpty());
		assertEquals(42L, parser.onMessage("    Gemstone Powder x42").orElseThrow());
		parser.onMessage(wrapper);
		assertFalse(parser.inRewards());

		// Reset drops an open block.
		parser.onMessage(wrapper);
		assertTrue(parser.inRewards());
		parser.reset();
		assertFalse(parser.inRewards());
		assertTrue(parser.onMessage("    Gemstone Powder x10").isEmpty());
	}

	@Test
	void hotmMenuParserReadsPowderBuffCoreAndSkyMall() {
		List<HotmMenuParser.Item> items = List.of(
				new HotmMenuParser.Item("\u00A75\u00A7lPowder Buff", List.of(
						"\u00A7b\u00A7oLevel 5\u00A78/50", "\u00A77Grants \u00A7a+5% \u00A77Powder", "ENABLED")),
				new HotmMenuParser.Item("Core of the Mountain",
						List.of("\u00A77Level 4\u00A78/10", "\u00A77Unlocks \u00A7a+1 Mithril Powder")),
				new HotmMenuParser.Item("Sky Mall",
						List.of("\u00A77Your Current Effect", "\u00A7aGain +15% more Powder while mining.")));
		HotmMenuParser.Scan scan = HotmMenuParser.parse(items);
		assertEquals(5, scan.powderBuffLevel());
		assertEquals(4, scan.coreOfMountainLevel());
		assertEquals(Boolean.TRUE, scan.skyMall());

		// A locked Powder Buff is level 0; another Sky Mall effect is off; missing items are null.
		HotmMenuParser.Scan locked = HotmMenuParser.parse(List.of(
				new HotmMenuParser.Item("Powder Buff",
						List.of("\u00A7cRequires Heart of the Mountain Tier 3", "\u00A7cClick to unlock!")),
				new HotmMenuParser.Item("Sky Mall",
						List.of("\u00A77Your Current Effect", "\u00A7a-20% Pickaxe Ability cooldowns."))));
		assertEquals(0, locked.powderBuffLevel());
		assertNull(locked.coreOfMountainLevel());
		assertEquals(Boolean.FALSE, locked.skyMall());
		assertEquals(new HotmMenuParser.Scan(null, null, null), HotmMenuParser.parse(List.of()));
	}

	@Test
	void accessoryBagParserTakesHighestPowderAccessory() {
		assertEquals(new AccessoryBagParser.Scan(10.0F, 10.0F),
				AccessoryBagParser.parse(List.of("\u00A79Accessory Bag", "\u00A7dPowder of the People", "\u00A7aPowder of the Few")));
		assertEquals(new AccessoryBagParser.Scan(7.5F, 7.5F),
				AccessoryBagParser.parse(List.of("Powder of the Many")));
		assertEquals(new AccessoryBagParser.Scan(5.0F, 5.0F),
				AccessoryBagParser.parse(List.of("Powder of the Few")));
		assertEquals(new AccessoryBagParser.Scan(2.5F, 0.0F),
				AccessoryBagParser.parse(List.of("Powder of One", "Not a Powder accessory")));
		assertEquals(new AccessoryBagParser.Scan(0.0F, 0.0F),
				AccessoryBagParser.parse(List.of("Powder of Something")));
	}

	@Test
	void tabParserReadsPetEventAndPowderPie() {
		// Pet widget line with legacy colors: a gold pet name means legendary.
		String raw = " \u00A77[Lvl 100] \u00A76Scatha";
		PowderTabParser.PetLine line = PowderTabParser.parsePetLine(raw);
		assertNotNull(line);
		assertEquals("Scatha", line.petName());
		assertEquals(100, line.level());
		assertEquals(PowderTabParser.COLOR_LEGENDARY, PowderTabParser.resolvePetColor(raw, line, null));

		String golem = " \u00A77[Lvl 87] \u00A7dMithril Golem";
		PowderTabParser.PetLine golemLine = PowderTabParser.parsePetLine(golem);
		assertNotNull(golemLine);
		assertEquals(87, golemLine.level());
		assertEquals(PowderTabParser.COLOR_MYTHIC, PowderTabParser.resolvePetColor(golem, golemLine, null));
		// Styled component color when the line has no section sign codes.
		String styled = " [Lvl 64] Scatha";
		PowderTabParser.PetLine styledLine = PowderTabParser.parsePetLine(styled);
		assertNotNull(styledLine);
		assertEquals(PowderTabParser.COLOR_LEGENDARY,
				PowderTabParser.resolvePetColor(styled, styledLine, PowderTabParser.COLOR_LEGENDARY));
		assertNull(PowderTabParser.parsePetLine(" [Lvl 100] Golden Dragon"));
		assertNull(PowderTabParser.parsePetLine("Area: Crystal Hollows"));

		assertEquals(Boolean.TRUE,
				PowderTabParser.parseMiningEvent(List.of("Event:", "Mining Event: 2x Powder", "Ends in: 5m 30s")));
		assertEquals(Boolean.FALSE, PowderTabParser.parseMiningEvent(List.of("Mining Event: Raffle")));
		assertNull(PowderTabParser.parseMiningEvent(List.of("Area: Crystal Hollows")));
		assertEquals(Boolean.TRUE,
				PowderTabParser.parsePowderPie(List.of("Active Effects: (2)", "Powder Pumpkin I", "Cold Resistance IV")));
		assertEquals(Boolean.FALSE, PowderTabParser.parsePowderPie(List.of("Active Effects: (1)", "Cold Resistance IV")));
		assertNull(PowderTabParser.parsePowderPie(List.of("Area: Crystal Hollows")));
	}

	@Test
	void boostTrackerCombinesAutomaticSources() {
		PowderBoostTracker tracker = new PowderBoostTracker();
		assertEquals(PowderBoostState.EMPTY, tracker.snapshot());

		tracker.onHotmScan(new HotmMenuParser.Scan(50, 4, true));
		tracker.onAccessoryBagScan(new AccessoryBagParser.Scan(10.0F, 10.0F));
		tracker.onTabScan(new PowderTabParser.TabScan(true, true,
				new PowderTabParser.ActivePet("Scatha", 100, PowderTabParser.COLOR_LEGENDARY)));
		PowderBoostState state = tracker.snapshot();
		assertEquals(50, state.powderBuffLevel());
		assertTrue(state.coreOfTheMountain4());
		assertTrue(state.skyMall());
		assertTrue(state.doublePowder());
		assertTrue(state.powderPie());
		assertEquals(10.0F, state.mithrilAccessoryPercent(), 1.0E-4F);
		assertEquals(10.0F, state.gemstoneAccessoryPercent(), 1.0E-4F);
		assertEquals(20.0F, state.scathaPercent(), 1.0E-4F);
		assertEquals(0.0F, state.mithrilGolemPercent(), 1.0E-4F);

		// An epic Scatha gives no Gemstone Powder; a legendary Mithril Golem counts for Mithril.
		tracker.onTabScan(new PowderTabParser.TabScan(false, null,
				new PowderTabParser.ActivePet("Scatha", 100, 0xAA00AA)));
		assertEquals(0.0F, tracker.snapshot().scathaPercent(), 1.0E-4F);
		assertFalse(tracker.snapshot().doublePowder());
		assertTrue(tracker.snapshot().powderPie(), "a null check keeps the previous effect state");
		tracker.onTabScan(new PowderTabParser.TabScan(null, null,
				new PowderTabParser.ActivePet("Mithril Golem", 80, PowderTabParser.COLOR_LEGENDARY)));
		assertEquals(16.0F, tracker.snapshot().mithrilGolemPercent(), 1.0E-4F);
		assertEquals(0.0F, tracker.snapshot().scathaPercent(), 1.0E-4F);

		// Chat: 2x Powder start and end, Sky Mall daily buff.
		tracker.onChatMessage("\u00A7r\u00A7b\u00A7l2X POWDER STARTED!");
		assertTrue(tracker.snapshot().doublePowder());
		tracker.onChatMessage("New buff: Gain +15% more Powder while mining.");
		assertTrue(tracker.snapshot().skyMall());
		tracker.onChatMessage("New buff: Gain +100\u23F5 Mining Speed.");
		assertFalse(tracker.snapshot().skyMall());
		tracker.onChatMessage("\u00A7r\u00A7b\u00A7l2X POWDER ENDED!");
		assertFalse(tracker.snapshot().doublePowder());

		tracker.reset();
		assertEquals(PowderBoostState.EMPTY, tracker.snapshot());
	}
}

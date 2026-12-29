package com.raccoonmod.prices;

import com.raccoonmod.items.SkyblockItem;
import com.raccoonmod.items.SkyblockItemIndex;
import com.raccoonmod.items.SkyblockItemsCodec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricesTest {
	private static SkyblockItemIndex sampleItems() {
		return SkyblockItemIndex.of(List.of(
				new SkyblockItem("Judgement Core", "JUDGEMENT_CORE", "SKULL_ITEM", 3, "hash", null, 0L),
				new SkyblockItem("Summoning Eye", "SUMMONING_EYE", "PAPER", SkyblockItem.NO_DATA, null, null, 0L),
				new SkyblockItem("Enchanted Book", "ENCHANTED_BOOK", "BOOK", SkyblockItem.NO_DATA, null, null, 0L),
				new SkyblockItem("Overflux Capacitor", "OVERFLUX_CAPACITOR", "QUARTZ", SkyblockItem.NO_DATA, null, null, 0L),
				new SkyblockItem("Perfect Chestplate - Tier XI", "PERFECT_CHESTPLATE_11", "DIAMOND_CHESTPLATE",
						SkyblockItem.NO_DATA, null, null, 4_915_200L)
		), 42L);
	}

	private static PriceBook sampleBook() {
		Map<String, Long> bazaar = new LinkedHashMap<>();
		bazaar.put("SUMMONING_EYE", 1_185_488L);
		bazaar.put("  summoning_eye ", 1_999_999L); // same product, higher price: min wins after normalisation
		bazaar.put("ENCHANTMENT_ULTIMATE_WISE_5", 360_000L);
		bazaar.put("ENCHANTMENT_SHARPNESS_7", 58_000_003L);
		bazaar.put("ENCHANTED_BOOK", 9_000_000L); // generic book, never used when a specific enchant id resolves
		bazaar.put("ZERO_PRICE", 0L);
		Map<String, Long> auction = new LinkedHashMap<>();
		auction.put("Summoning Eye", 9_999_999L);       // bazaar wins for this one
		auction.put("\u00a7cJudgement Core", 88_999_999L);
		auction.put("  carmine   dye ", 246_900_000L);
		auction.put("Enchanted Book", 5_000_000L);       // fallback for unknown enchantments
		auction.put("Broken Entry", -5L);
		auction.put("[Lvl 1] Ender Dragon", 82_000_000L);
		auction.put("[Lvl 100] Ender Dragon", 118_000_000L);
		auction.put("[Lvl 200] Golden Dragon", 500_000_000L); // no level 1 listing in this sample
		return PriceBook.of(bazaar, auction, 1_800_000_000_000L);
	}

	@Test
	void bazaarSellOfferWinsOverAuctionAndNpc() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice eye = book.find(items, "Summoning Eye").orElseThrow();
		assertEquals(1_185_488L, eye.amount(), "Bazaar sell offer must win over the AH listing");
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, eye.source());
		assertFalse(eye.isAbove(5_000_000L));
		assertThatFormatsTo(eye, "1 185 488 coins");
	}

	@Test
	void auctionLowestBinIsUsedWhenNotOnBazaar() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice core = book.find(items, "judgement core").orElseThrow();
		assertEquals(88_999_999L, core.amount());
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, core.source());
		assertTrue(core.isAbove(5_000_000L));
		assertEquals("88 999 999 coins", core.formattedCoins());
	}

	@Test
	void npcSellPriceIsTheLastResort() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice chestplate = book.find(items, "Perfect Chestplate - Tier XI").orElseThrow();
		assertEquals(4_915_200L, chestplate.amount());
		assertEquals(PriceSource.NPC_SELL, chestplate.source());
		assertFalse(chestplate.isAbove(5_000_000L));
	}

	@Test
	void enchantedBooksResolveTheirBazaarEnchantmentId() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice wise = book.find(items, "Enchanted Book (Ultimate Wise V)").orElseThrow();
		assertEquals(360_000L, wise.amount());
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, wise.source());

		ItemPrice sharpness = book.find(items, "Enchanted Book (Sharpness VII)").orElseThrow();
		assertEquals(58_000_003L, sharpness.amount());
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, sharpness.source());

		// Unknown enchant / not levelled: falls back to the generic book listing.
		ItemPrice unknown = book.find(items, "Enchanted Book (Sweep VI)").orElseThrow();
		assertEquals(9_000_000L, unknown.amount());
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, unknown.source());

		assertEquals(List.of("ENCHANTMENT_ULTIMATE_WISE_5"), PriceBook.enchantedBookBazaarIds("Enchanted Book (Ultimate Wise V)"));
		assertEquals(List.of("ENCHANTMENT_SHARPNESS_7", "ENCHANTMENT_ULTIMATE_SHARPNESS_7"),
				PriceBook.enchantedBookBazaarIds("Enchanted Book (Sharpness VII)"));
		assertTrue(PriceBook.enchantedBookBazaarIds("Enchanted Book").isEmpty());
	}

	@Test
	void itemsMissingFromTheItemListAreValuedByAuctionName() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice dye = book.find(items, "Carmine Dye").orElseThrow(); // dyes are not in the SkyBlock item list
		assertEquals(246_900_000L, dye.amount());
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, dye.source());

		assertTrue(book.find(items, "Mystery Item").isEmpty());
		assertTrue(book.find(items, "").isEmpty());
		assertTrue(book.find(items, null).isEmpty());
		assertTrue(PriceBook.EMPTY.find(null, "Judgement Core").isEmpty());
	}

	@Test
	void petsAreValuedWithTheLevelOneAuctionLowestBin() {
		PriceBook book = sampleBook();
		SkyblockItemIndex items = sampleItems();

		ItemPrice withSuffix = book.find(items, "Ender Dragon Pet").orElseThrow();
		assertEquals(82_000_000L, withSuffix.amount(), "level 1 listing wins over level 100");
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, withSuffix.source());

		ItemPrice withoutSuffix = book.find(items, "Ender Dragon").orElseThrow();
		assertEquals(82_000_000L, withoutSuffix.amount());
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, withoutSuffix.source());

		// A pet with no level 1 listing still gets valued from its cheapest level listing.
		ItemPrice anyLevel = book.find(items, "Golden Dragon Pet").orElseThrow();
		assertEquals(500_000_000L, anyLevel.amount());
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, anyLevel.source());
	}

	@Test
	void unknownItemsWithoutAnyMarketAreRejectedByTheFilter() {
		PriceBook book = sampleBook();
		Optional<ItemPrice> price = book.find(sampleItems(), "Wisp's Ice-Flavored Water I Splash Potion");
		assertTrue(price.isEmpty());
	}

	@Test
	void thresholdIsStrictAndCoinFormattingUsesSpaces() {
		assertFalse(new ItemPrice(5_000_000L, PriceSource.AUCTION_LOWEST_BIN).isAbove(5_000_000L));
		assertTrue(new ItemPrice(5_000_001L, PriceSource.AUCTION_LOWEST_BIN).isAbove(5_000_000L));
		assertTrue(new ItemPrice(1L, PriceSource.AUCTION_LOWEST_BIN).isAbove(0L));
		assertFalse(new ItemPrice(0L, PriceSource.NPC_SELL).isAbove(0L));

		assertEquals("0 coins", ItemPrice.formatCoins(0L));
		assertEquals("0 coins", ItemPrice.formatCoins(-12L));
		assertEquals("999 coins", ItemPrice.formatCoins(999L));
		assertEquals("1 000 coins", ItemPrice.formatCoins(1_000L));
		assertEquals("5 000 000 coins", ItemPrice.formatCoins(5_000_000L));
		assertEquals("12 345 678 coins", ItemPrice.formatCoins(12_345_678L));
		assertEquals("1 234 567 890 123 coins", ItemPrice.formatCoins(1_234_567_890_123L));
	}

	@Test
	void parsesBazaarApiResponse() throws IOException {
		String json = """
				{
				  "success": true,
				  "lastUpdated": 1798428686445,
				  "products": {
				    "SUMMONING_EYE": {
				      "sell_summary": [{"amount": 10, "pricePerUnit": 1185488.3, "orders": 4},
				                       {"amount": 5, "pricePerUnit": 1200000.0, "orders": 1}],
				      "buy_summary": [{"amount": 1, "pricePerUnit": 1257427.4, "orders": 2}]
				    },
				    "NO_OFFERS": {"sell_summary": [], "buy_summary": []},
				    "ZERO_ONLY": {"sell_summary": [{"amount": 1, "pricePerUnit": 0}]},
				    "BROKEN": 12
				  }
				}
				""";
		Map<String, Long> bazaar = SkyblockPricesCodec.parseBazaar(new StringReader(json));
		assertEquals(1, bazaar.size());
		assertEquals(1_185_488L, bazaar.get("SUMMONING_EYE"));
		assertFalse(bazaar.containsKey("NO_OFFERS"));
		assertFalse(bazaar.containsKey("ZERO_ONLY"));
	}

	@Test
	void parsesAuctionHousePages() throws IOException {
		String json = """
				{
				  "success": true,
				  "page": 0,
				  "totalPages": 47,
				  "auctions": [
				    {"item_name": "Judgement Core", "bin": true, "starting_bid": 89999999},
				    {"item_name": "Judgement Core", "bin": true, "starting_bid": 88999999},
				    {"item_name": "\\u00a7cJudgement Core", "bin": true, "starting_bid": 99999999},
				    {"item_name": "Judgement Core", "bin": false, "starting_bid": 1000},
				    {"item_name": "Summoning Eye", "bin": true, "starting_bid": 99999999},
				    {"item_name": "No BIN flag", "starting_bid": 5},
				    {"item_name": "", "bin": true, "starting_bid": 5}
				  ]
				}
				""";
		SkyblockPricesCodec.AuctionPage page = SkyblockPricesCodec.parseAuctionPage(new StringReader(json));
		assertEquals(47, page.totalPages());
		assertEquals(2, page.lowestBin().size());
		assertEquals(88_999_999L, page.lowestBin().get("judgement core"));
		assertEquals(99_999_999L, page.lowestBin().get("summoning eye"));
	}

	@Test
	void rejectsUnusableMarketPayloads() {
		assertThrows(IOException.class, () -> SkyblockPricesCodec.parseBazaar(new StringReader("{\"success\":false}")));
		assertThrows(IOException.class, () -> SkyblockPricesCodec.parseBazaar(new StringReader("{\"success\":true}")));
		assertThrows(IOException.class, () -> SkyblockPricesCodec.parseBazaar(new StringReader("not json")));
		assertThrows(IOException.class, () -> SkyblockPricesCodec.parseAuctionPage(new StringReader("{\"success\":false}")));
		assertThrows(IOException.class, () -> SkyblockPricesCodec.parseAuctionPage(new StringReader("{\"success\":true}")));
	}

	@Test
	void tsvGzipRoundTripKeepsPricesAndTimestamp() throws IOException {
		PriceBook original = sampleBook();
		Path file = Files.createTempFile("raccoonmod-prices", ".tsv.gz");
		try {
			SkyblockPricesCodec.writeGzip(original, file);
			PriceBook read;
			try (InputStream in = Files.newInputStream(file)) {
				read = SkyblockPricesCodec.readGzip(in);
			}
			assertEquals(original.fetchedAt(), read.fetchedAt());
			assertEquals(original.bazaarSize(), read.bazaarSize());
			assertEquals(original.auctionSize(), read.auctionSize());
			for (Map.Entry<String, Long> entry : original.bazaarSellOffers().entrySet()) {
				assertEquals(entry.getValue(), read.bazaarSellOffers().get(entry.getKey()));
			}
			for (Map.Entry<String, Long> entry : original.auctionLowestBin().entrySet()) {
				assertEquals(entry.getValue(), read.auctionLowestBin().get(entry.getKey()));
			}
			SkyblockItemIndex items = sampleItems();
			assertEquals(original.find(items, "Judgement Core"), read.find(items, "Judgement Core"));
			assertEquals(original.find(items, "Summoning Eye"), read.find(items, "Summoning Eye"));
			assertEquals(original.find(items, "Perfect Chestplate - Tier XI"), read.find(items, "Perfect Chestplate - Tier XI"));
		} finally {
			Files.deleteIfExists(file);
		}
	}

	@Test
	void bundledSnapshotValuatesRealSkyblockDrops() throws IOException {
		PriceBook book;
		try (InputStream in = PricesTest.class.getResourceAsStream(SkyblockPricesCodec.BUNDLED_RESOURCE)) {
			assertNotNull(in, "bundled price snapshot is missing from resources");
			book = SkyblockPricesCodec.readGzip(in);
		}
		SkyblockItemIndex items;
		try (InputStream in = PricesTest.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_RESOURCE)) {
			assertNotNull(in, "bundled item snapshot is missing from resources");
			items = SkyblockItemsCodec.readGzip(in);
		}
		assertTrue(book.bazaarSize() > 1000, "expected the full Bazaar, got " + book.bazaarSize());
		assertTrue(book.auctionSize() > 3000, "expected the full Auction House, got " + book.auctionSize());
		assertTrue(book.fetchedAt() > 0L, "bundled snapshot must record when it was generated");

		// Bazaar item: the sell offer is used even though it is also listed on the Auction House.
		ItemPrice eye = book.find(items, "Summoning Eye").orElseThrow();
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, eye.source());
		assertTrue(eye.amount() > 0L);

		// Bazaar-only material.
		ItemPrice diamond = book.find(items, "Enchanted Diamond").orElseThrow();
		assertEquals(PriceSource.BAZAAR_SELL_OFFER, diamond.source());
		assertTrue(diamond.amount() > 0L);

		// Not on the Bazaar, no NPC price: Auction House lowest bin.
		ItemPrice core = book.find(items, "Judgement Core").orElseThrow();
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, core.source());
		assertTrue(core.amount() > 5_000_000L, "Judgement Core should pass the 5M filter, got " + core.amount());

		// Dye broadcast: not in the item list, valued by Auction House name.
		ItemPrice dye = book.find(items, "Carmine Dye").orElseThrow();
		assertEquals(PriceSource.AUCTION_LOWEST_BIN, dye.source());
		assertTrue(dye.amount() > 5_000_000L);

		// NPC-only item: neither Bazaar nor Auction House.
		ItemPrice cash = book.find(items, "Giant pile of Cash").orElseThrow();
		assertEquals(PriceSource.NPC_SELL, cash.source());
		assertEquals(1_000_000_000L, cash.amount());
	}

	private static void assertThatFormatsTo(ItemPrice price, String expected) {
		assertEquals(expected, price.formattedCoins());
	}
}

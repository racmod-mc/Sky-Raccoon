# Sky Raccoon

A **Fabric** client mod for **Minecraft 26.3** (Java 25) made for **Hypixel SkyBlock**.
Every rare drop detected in chat makes a little 3D raccoon pop out of a trash can, launch the item
into the sky like a trophy and celebrate it under a halo of rays, sparkles and confetti, with a short
fanfare and a banner showing the rarity, the item name and its value in coins.

Only drops **worth more than 5,000,000 coins** trigger the animation (the threshold is configurable).
The value shown in gold under the item name is the Bazaar sell offer (`/bz sell offer`) when the item
is on the Bazaar, otherwise the Auction House lowest Buy-It-Now price (`/ah lowest bin`), otherwise the
NPC sell price. See "Item prices and value filter" below.

The animation is drawn over the HUD with no opaque background: you can still see the game behind it.
The trophy is the real SkyBlock item icon (custom head with its real skin, Hypixel resource pack model
or matching vanilla item); see "SkyBlock item icons" below.

## Overview

- **RUMMAGE**: the lid lifts off and hovers, the raccoon peeks out and rummages through the trash can.
- **EMERGE**: it bursts out of the can, the lid is thrown to the ground and the item is launched skyward.
- **HOLD**: the item floats above the raccoon (rays, halo, star, orbiting sparkles, confetti), the
  raccoon raises its little arms and the "RARE DROP!" banner appears above the hotbar.
- **EXIT**: it dives back in, the lid returns onto the can and the item fades away.

The raccoon is a small cubic 3D model (head, ears, mask, cream muzzle, short arms with pink paws,
striped tail) rendered as 2x sprites with smoothing (`blur`), then animated in the HUD.

## Installation

1. Build the mod: `.\gradlew.bat build` (with a JDK 25 in `JAVA_HOME`).
2. Copy `build/libs/sky-raccoon-0.0.4.jar` into the `mods` folder of your Fabric 26.3 instance with
   **Fabric API** installed.
3. Launch the game: the config is created on first launch in `config/raccoonmod.json`.

## Command and GUI

The only command is the client-side `/raccoonsmod` (also accepted as `/raccoonmod` and the short alias
`/rm`). It opens a classic Skyblocker / MoulConfig style configuration screen: a solid dark background,
a **Categories** list on the left with an expand arrow, and a bordered settings panel on the right that
starts with a *Choose a subcategory* placeholder until a submenu is opened. Only one main category
stays open at a time: opening a category (**About**, **Chat**, **Fun**, **Mining**,
**Miscellaneous**, **Test**) closes the other ones. Clicking **Chat**, **Fun**, **Mining** or
**Miscellaneous** opens its page and also unfolds its subcategories (**Prefix**, **Gemstone Combo**,
**Powder Mining**, **Drop Animations**). The **Mining** subcategory **Powder Mining** holds the
Mithril Powder and Gemstone Powder splash switches. Powder boosts are detected automatically.
An **Edit GUI** entry under **About** opens the HUD position editor (same as
`/rm edit`). All drop animation settings live inside **Miscellaneous > Drop Animations**. The
**Chat** category opens directly on its **Emojis** switch (`ON` / `OFF`); the **Prefix** subcategory
holds the chat badge settings. The `X` button in the title bar or `Esc` closes the whole screen.

- **Animation** (`ON` / `OFF`): master switch for automatic detection.
- **Item rarities**: checklist of item tiers (`Rare`, `Very Rare`, `Crazy Rare`, `Insane`, `RNGesus`).
  Pets and dyes have their own toggles below. (Hypixel has no `LEGENDARY DROP!` chat message.)
- **Pets**, **Dyes**, **Crops**: enable / disable those message types.
- **Value filter** (`ON` / `OFF`) and **Minimum value (coins)**: only drops worth strictly more than
  this amount trigger the animation; unknown prices are ignored while the filter is active.
- **Volume**: vanilla slider from 0% to 100%.
- **Test Animation**: opens a list of rarities (`Rare` up to `RNGesus`, plus `Pet` and `Dye`). A
  click on a rarity saves the config, temporarily closes the GUI, plays the test animation with a
  random real item of that rarity (random pet or dye for those tiers, real icon and resolved price)
  and automatically reopens the GUI on the same page once the animation has finished. Opening
  another screen (chat, inventory, pause…) during the test cancels the automatic reopening. Item
  pools cover the real slayer, bestiary, fishing and farming drops (including enchanted books,
  runes and potions whose chat name differs from the item name), so every tier tests many drops
  with the same chat banner instead of a short list.
- **Refresh Prices** / **Refresh Items**: force a background refresh from the Hypixel API.
- A status line at the bottom shows the loaded price / item counts and the result of the last action.

Every change is written to `config/raccoonmod.json`.

## Powder Mining (Mithril Powder splash)

The **Mining > Powder Mining** subcategory has the **Mithril Powder Splash** switch (`ON` / `OFF`).
When on, each mined Mithril block pops a "+X ᠅" splash (the powder icon is the SkyBlock `᠅`
symbol), including every extra block
broken by **Mining Spread** (all Mithril blocks around the mined block are watched). The splash
color shows the base amount of the block: `#294F73` for 1 powder (Cyan Hardened Clay, Gray Wool),
`#29736E` for 2 (Prismarine, Prismarine Bricks, Dark Prismarine) and `#297349` for 5 (Light Blue
Wool). The amount is computed from the [Mithril Powder wiki](https://hypixelskyblock.minecraft.wiki/w/Mithril_Powder):
flat bonuses are added to the base amount (Core of the Mountain IV +1, Fallen Star +2), all
percentage bonuses are added together, the 2x Powder event doubles the result and the final amount
is rounded down. There are no boost values to type: everything is detected automatically. The held
Mithril Drill (SX-R226 +20%, SX-R326 +40%) and its Goblin Omelette (Spicy +20%, Blue Cheese +1%
Powder Buff) are read from the item name and lore. Powder Buff, Core of the Mountain (level 4+ gives
+1 per block) and Sky Mall are read when the Heart of the Mountain menu (`/hotm`) is opened. The
Powder accessory (One, Few, Many, People) is read when the Accessory Bag is opened. The active pet
(tab list `Pet` widget), Powder Pie (tab list `Active Effects`), the 2x Powder event (tab list or
chat) and the Sky Mall daily buff (chat or `/hotm`) are tracked live. Boosts that the client cannot
read (Stellar and Royal reforges, Atomized attributes, Mist weather, Powder Hoarder, Fallen Star)
are not applied.

Titanium Ore (which appears as a Polished Diorite block in the Dwarven Mines) also pops a "+X ᠅"
splash (color `#7F9BB0`) when the player wears armor reforged to **Dimensional** (Titanium
Tesseract reforge stone). Per the [wiki](https://hypixelskyblock.minecraft.wiki/w/Mithril_Powder),
each worn Dimensional armor piece gives +10 Mithril Powder per Titanium mined, up to +40 with
4 pieces. Without a Dimensional piece Titanium gives no Mithril Powder, so no splash shows. The
helmet, chestplate, leggings and boots are read from their item name (`Dimensional ...`) or their
`Dimensional Bonus` lore line, and are only re-read when an armor piece changes. The Dimensional
bonus is affected by Powder Buff (and its Blue Cheese +1%), the held drill bonus, the Powder
accessory, Powder Pie and the 2x Powder event; the other Mithril Powder bonuses do not apply to it.

The Mithril Powder splash only shows in the **Dwarven Mines** (the area is read from the `Area:`
line of the tab list); mining Mithril blocks in the Crystal Hollows shows no splash.

## Gemstone Powder (Crystal Hollows treasure chests)

The **Gemstone Powder Splash** switch (`ON` / `OFF`) is in the same **Mining > Powder Mining** page
as the Mithril Powder one. When on, each Crystal Hollows treasure chest (dug chest with `CHEST LOCKPICKED` or structure chest
with `LOOT CHEST COLLECTED`) that gives Gemstone Powder shows a pink `+X ᠅` (powder icon) splash
anchored at the opened chest block, like the Mithril Powder splash. The amount comes from the chest reward line `Gemstone Powder xN` in chat
(the base amount shown by Hypixel) with the player's bonuses applied. Per the [Gemstone Powder
wiki](https://hypixelskyblock.minecraft.wiki/w/Gemstone_Powder), only the Powder accessory (Few +5%,
Many +7.5%, People +10%; Powder of One does not give Gemstone Powder), gemstone drills (Ruby Drill
TX-15 +5%, Gemstone Drill LT-522 +10%, Topaz Drill KGR-12 +15%, Jasper Drill X +20%) and their
Spicy (+20%) or Blue Cheese (+1% Powder Buff) Goblin Omelette, Powder Buff (+0% to +50%), the
legendary Scatha Pet (+0% to +20%) and the 2x Powder event apply to treasure chests. Like the
Mithril Powder ones, these boosts are detected automatically: held gemstone drill and omelette from
the item lore, Powder Buff from `/hotm`, the Powder accessory from the Accessory Bag, the legendary
Scatha Pet from the tab list `Pet` widget, and the 2x Powder event from the tab list or chat. All
percentage bonuses are added together, the 2x Powder event doubles the result and the final amount
is rounded down. Mining gemstone blocks gives no splash.

## Chat emojis

The **Chat** category opens directly on the **Emojis** switch (`ON` by default). The **Prefix**
subcategory keeps the chat badge settings. With emojis enabled:

- Type `:emoji_name:` in chat, for example `:smile:`, `:heart:` or `:raccoon:`. The mod draws the
  matching color emoji instead of the token in every chat message it displays (your messages and
  the messages you receive). Unknown names stay as plain text. This is client-side only: the server
  and other players still receive the literal `:emoji_name:` text.
- Type `:` in the chat bar to open an emoji suggestion list above the input, like command
  suggestions. Keep typing to filter (`:sm`), use Up/Down or the mouse to choose, and press Tab to
  complete the current suggestion; Tab again cycles through the matching names. Pressing Tab in the
  chat bar also lists the emoji names, like vanilla player-name completion.
- Hover a chat badge (Prefix settings) or an emoji in the open chat screen: a small tooltip with the
  raccoon emoji and **Sky Raccoon** appears, so players see where the feature comes from.
- Click the smile emoji button right of the chat bar to open the emoji picker above the chat bar,
  aligned on the right. The icons below the search field are category tabs, like
  on a phone or Discord. The first tab, **Frequently Used** (star icon), shows the emojis sent most
  often in chat, sorted by use count; the other tabs are **Smileys & Emotion**, **People & Body**,
  **Animals & Nature**, **Food & Drink**, **Travel & Places**, **Activities**, **Objects**,
  **Symbols** and **Flags**. The picker opens on Frequently Used when it has emojis, otherwise on
  Smileys & Emotion. Click a tab to show only that tab (hover it to see its name); hover an emoji to
  see its `:name:` token. Type in the search
  field to filter the whole catalog by name, scroll with the mouse wheel (Shift for a full page),
  and click an emoji to insert its `:name:` token at the cursor of your message. `Enter` inserts the
  first match; `Esc`, the button or a click outside closes the picker.
- Every known `:name:` token of a chat message you send (picked from the picker or typed) counts as
  one use of that emoji. The counts are saved in `config/raccoonmod_emoji_usage.json`, so Frequently
  Used keeps its emojis between game sessions. The tab shows **No emojis used yet** until you send
  an emoji.

The catalog holds the complete 3D set of [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji)
(MIT license, see `THIRD_PARTY_NOTICES.md`): **1,595 emojis**. Each emoji uses its Fluent Emoji
English name in `snake_case`, for example `:zany_face:`, `:rocket:`, `:1st_place_medal:` or
`:a_button_blood_type:`. The 48 original short names (`:smile:`, `:heart:`, `:raccoon:`,
`:thumbsup:`, `:thumbsdown:`, `:wilted_rose:`…) still work: they are kept first in the list. Each
emoji appears once: when Fluent Emoji has color or skin-tone variants (hands, people…), the
`Default` one is used. The full list of names is in `assets/raccoonmod/emojis.txt`. Each emoji belongs
to one of the nine categories of the Unicode emoji keyboard; the category of every emoji is in
`assets/raccoonmod/emojis_categories.txt`, generated from Unicode's `emoji-test.txt`.

The emoji images are downscaled copies of the 3D style assets of Microsoft Fluent Emoji. They are
packed into a bitmap font bundled in the mod (`assets/raccoonmod/font/emoji.json`, texture
`assets/raccoonmod/textures/font/emoji.png`, 32 x 32 pixels per emoji), generated by
`tools/generate_emojis.py`. No resource pack is needed.

### Adding more emojis

`tools/generate_emojis.py` reads the file list of the Fluent Emoji repository and includes every
emoji that has a 3D image. To change a short name or force one first, add an entry
`("my_emoji", "Folder/3D/file_3d.png")` to the `EMOJIS` list at the top of the script (the path of
the image inside the `assets` folder of the Fluent Emoji repository):

1. Run `python tools\generate_emojis.py`. It downloads the images into `build/tmp/emoji_sources`
   (needs internet; set `RACCOON_REFRESH_LIST=1` to fetch the repository file list and the Unicode
   `emoji-test.txt` again and pick up new emojis), then rewrites the sprite sheet, the bitmap font,
   `assets/raccoonmod/emojis.txt` (the name list read by `Emojis.java`) and
   `assets/raccoonmod/emojis_categories.txt` (the category of each emoji, from the Unicode groups;
   a folder with a different name is listed in `CATEGORY_OVERRIDES`).
2. Rebuild the mod (`.\gradlew.bat build`). The new tokens are now suggested with Tab and rendered in
   chat.

No Java file needs to be edited: the codepoint of each emoji is `U+E000 + its position` in the list.

## Rarity tiers

| Tier | Banner | Color | Duration | Intensity |
| --- | --- | --- | --- | --- |
| `PET` | PET DROP! | green | 4.8 s | 1.15 |
| `RARE` | RARE DROP! | orange | 4.6 s | 1.00 |
| `VERY_RARE` | VERY RARE DROP! | blue | 5.0 s | 1.35 |
| `CRAZY_RARE` | CRAZY RARE DROP! | magenta | 5.2 s | 1.70 |
| `INSANE` | INSANE DROP! | red | 5.6 s | 2.00 |
| `RNGESUS` | PRAY TO RNGESUS DROP! | purple | 6.0 s | 2.30 |
| `DYE` | WOW! DYE! | rainbow pink | 6.2 s | 2.50 |

The rarer the tier, the longer the animation lasts and the more sparkles, confetti and sounds it has.

## Detected chat formats

- `RARE DROP! <item> (+X ✯ Magic Find)` and variants `PET DROP!`, `VERY RARE DROP!`,
  `CRAZY RARE DROP!`, `INSANE DROP!`, `PRAY TO RNGESUS DROP!` (Hypixel has no `LEGENDARY DROP!` message).
- Slayer lines with (nested) parentheses, for example `RARE DROP! (Enchanted Book (Duplex I))`.
- Multiple drops `(5x …)` or `5x …`: the displayed name becomes `5x …`.
- Crop Fever: `… DROP! You dropped 12x Enchanted Pumpkin!` (`You …` lines outside Crop Fever are ignored).
- Overbloom: `RARE CROP! …`.
- Dyes: `WOW! <name> found a … Dye!` only when the name is the local player's
  (or `WOW! You found a … Dye!`). Dye broadcasts from other players are ignored.

Color codes `§` and compact chat counters `(2)` / `(x2)` are stripped before parsing, and identical
lines received twice within 1.5 s only trigger one animation. When several drops arrive at once, or
while an animation is playing, only the drop with the highest coin value is shown: a higher-value
drop replaces the playing one, a lower-value drop is ignored.

## SkyBlock item icons (no mod update needed)

The mod no longer uses a manual name → icon table: it relies on the official SkyBlock item list
(`https://api.hypixel.net/v2/resources/skyblock/items`) plus a bundled NotEnoughUpdates (NEU) drop
item table, the same source Skyblocker uses to resolve rare drops.

- **Bundled**: a snapshot of the list (~5,960 items, 2,650 heads with skins, 1,491 resource pack models)
  ships in the jar (`assets/raccoonmod/skyblock_items.tsv.gz`), so everything works offline from the
  very first launch.
- **Refreshes automatically**: on startup, if the list was fetched more than 24 h ago (or is missing),
  the mod downloads it again in the background, swaps it in live and saves it to
  `config/raccoonmod_skyblock_items.tsv.gz`. On network failure it retries 15 minutes later and keeps
  using the previous version. New SkyBlock items are therefore recognized without a new mod version
  (`Refresh Items` in the GUI to force the update).
- **Adapts to the player's texture pack**: recent packs such as **FurfSky Reborn** provide one model
  per SkyBlock item in the `skyblock` namespace, named after the item id
  (`assets/skyblock/items/judgement_core.json`, `bat_wand.json`, …). If the loaded packs contain
  `assets/skyblock/items/<lower-case id>.json`, the mod uses that model first: the trophy therefore
  shows the pack's own texture directly (FurfSky or community packs using the same format), with no
  setup or mod update. Packs that
  override the API's `hypixel_skyblock:` models or vanilla items are also picked up automatically.
  Old OptiFine/CIT packs (which rely on the item name/NBT) are not read.
- **NEU drop table** (`assets/raccoonmod/skyblock_drops.tsv.gz`, ~8,800 names, generated from the
  public NEU repository with `tools/update_skyblock_drops.py`): resolves chat names missing from the
  official API, such as `Enchanted Book (Duplex I)`, `Pestilence Rune I`, `Wisp's Ice-Flavored Water I
  Splash Potion` or `Ray of Helios`, with their real NEU id, material, player-head skin and item
  model. Exact official names keep priority, then exact NEU drop names, then the official
  parenthetical fallback.
- **Icon resolution**, in order:
  0. the **texture pack model** `skyblock:<item id>` if it exists in the loaded packs (FurfSky Reborn…);
  1. the **resource pack model** (`item_model`) if the Hypixel pack (or another pack providing it)
     is loaded — for example Summoning Eye, Divan's Alloy, Shadow Fury, Spirit Sceptre. The mod does
     not download or bundle a resource pack;
  2. a **player head with the item's real skin** (`PLAYER_HEAD` + `textures` profile) — for example
     Judgement Core, Warden Heart, Recombobulator 3000, Beheaded Horror. The skin is prefetched as
     soon as the drop is detected so it is ready when the item flies up;
  3. the **vanilla item matching the SkyBlock item's material** — for example Overflux Capacitor →
     quartz, Scythe Blade → diamond, Digested Mosquito → rotten flesh, foul flesh → charcoal;
  4. **pets and dyes** are rendered as their real **player-head item** (custom `PLAYER_HEAD` with the
     skin texture), using the bundled head tables `assets/raccoonmod/skyblock_pets.tsv` (77 pets) and
     `assets/raccoonmod/skyblock_dyes.tsv` (69 dyes), generated from the NotEnoughUpdates item
     repository with `tools/update_skyblock_pets.py` and `tools/update_skyblock_dyes.py`;
  5. as a fallback, for anything else the API does not list (enchanted books, runes, unknown items),
     the old keyword table with the enchantment glint.

Icons from the SkyBlock list, pets and dyes keep their real look (no added glint); only fallback icons
receive the glint to make them read as trophies.

## Item prices and value filter

Every detected drop is valued in coins using the following rule, in order:

1. **Bazaar** (`/bz sell offer`) if the item is on the Bazaar: the cheapest sell offer
   (`sell_summary[].pricePerUnit`, API `https://api.hypixel.net/v2/skyblock/bazaar`). Enchanted books
   use their specific Bazaar id (`Enchanted Book (Ultimate Wise V)` → `ENCHANTMENT_ULTIMATE_WISE_5`).
2. Otherwise **Auction House** (`/ah lowest bin`): the lowest Buy-It-Now price (`bin=true`,
   `starting_bid`) across all pages of `https://api.hypixel.net/v2/skyblock/auctions`, by item name.
   Items missing from the official list (dyes, pets…) are also looked up by name. Pets use the
   `[Lvl 1] <pet>` Auction House lowest BIN; when no level 1 pet is listed, the cheapest listing of
   any level is used instead.
3. Otherwise the **NPC sell price** (`npc_sell_price` from the official SkyBlock item list), if any.
4. Otherwise the price is **unknown**.

The animation only triggers when the value is **strictly greater than 5,000,000 coins** (filter enabled
by default, threshold configurable). An item with an unknown price is ignored while the filter is
enabled (it cannot be proven to exceed the threshold). The value is per item (not multiplied by the
quantity of a `12x …` drop). The price is shown in **gold under the item name** in the banner
(format `88 999 999 coins`); the **Test Animation** button ignores the filter but still shows the
resolved price.

Just like the icons, prices work offline and update themselves:

- **Bundled**: a price snapshot (Bazaar prices + Auction House lowest BIN) ships in the jar
  (`assets/raccoonmod/skyblock_prices.tsv.gz`).
- **Refreshes automatically**: on startup, if the prices are more than 24 h old (or missing), the mod
  downloads them again in the background (Bazaar + every auction page, ~1 to 2 s), swaps them in live
  and saves them to `config/raccoonmod_prices.tsv.gz`. On network failure it retries 15 minutes later
  and keeps using the previous prices (`Refresh Prices` in the GUI to force the update).

## Configuration (`config/raccoonmod.json`)

```json
{
  "enabled": true,
  "minimumRarity": "RARE",
  "itemRarities": ["RARE", "VERY_RARE", "CRAZY_RARE", "INSANE", "RNGESUS"],
  "includePets": true,
  "includeDyes": true,
  "includeCrops": true,
  "volume": 0.8,
  "filterByValue": true,
  "minimumValue": 5000000,
  "chatEmojis": true
}
```

- `enabled`: master switch (the **Test Animation** button still works when disabled).
- `itemRarities`: item tiers that trigger the animation (`RARE`, `VERY_RARE`, `CRAZY_RARE`, `INSANE`, `RNGESUS`). Pets and dyes are not affected by this list. Old `LEGENDARY` entries are ignored and removed on load.
- `minimumRarity`: legacy single-tier threshold, used only to fill `itemRarities` when an older config file has no `itemRarities`.
- `includePets`, `includeDyes`, `includeCrops`: filters by message type.
- `volume`: sound volume between `0.0` and `1.0`.
- `filterByValue`: enables the value filter (default `true`).
- `minimumValue`: threshold in coins, strictly greater (default `5000000`). An older config file
  without these two fields automatically receives the default values.
- `chatEmojis`: show `:emoji_name:` tokens as emojis in chat and suggest emoji names with Tab
  (default `true`). An older config file without this field keeps emojis enabled.

A missing or unreadable file is replaced with a valid default configuration.

## Development

- `src/main/java`: pure logic without Minecraft (parser, tiers, Gson config, timeline, sound cues,
  chat prefix matcher, chat emoji catalog and tokenizer, SkyBlock item list and legacy material
  mapping, Bazaar/AH/NPC valuation and price codec), tested with JUnit 5.
- `src/client/java`: client code (events, `/raccoonsmod` command and configuration GUI, animation and
  sound manager, SkyBlock item list and price loading/refreshing, icon selection, HUD renderer).
- `tools/generate_assets.py`: generates all sprites (`src/main/resources/assets/raccoonmod/textures/gui/`),
  the mod icon and previews outside the project. The raccoon is modeled as painted 3D boxes, projected
  with an orthographic camera and rasterized with a z-buffer and supersampling; the raccoon sprites get
  a `.png.mcmeta` with `"blur": true` for clean bilinear sampling in the HUD.
- `tools/update_skyblock_items.py`: regenerates the bundled SkyBlock item list snapshot from the
  Hypixel API (`--input file.json` to start from a local dump).
- `tools/generate_emojis.py`: downloads the complete Microsoft Fluent Emoji 3D set (MIT), builds the
  chat emoji sprite sheet (32x32 cells, 32 columns), the `raccoonmod:emoji` bitmap font, the bundled
  emoji name list (`assets/raccoonmod/emojis.txt`, 1,595 emojis) and the bundled emoji category list
  (`assets/raccoonmod/emojis_categories.txt`, from the Unicode emoji groups).
- `tools/update_skyblock_prices.py`: regenerates the bundled price snapshot (Bazaar `sell_summary` +
  lowest BIN from every auction page; `--bazaar file.json --auctions-dir folder/` to start from local
  dumps `page-N.json`).

```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-25.0.4.1"
.\gradlew.bat test      # unit tests (including checking that every SkyBlock item of the snapshot exists in 26.3)
.\gradlew.bat build     # tests + final jar
.\gradlew.bat runClient # launches a test client
python tools\generate_assets.py
python tools\generate_emojis.py
python tools\update_skyblock_items.py
python tools\update_skyblock_prices.py
```

## Credits

- Author: RaccoonsLovers — MIT license.
- Item icons: public Hypixel SkyBlock item list (head skins and resource pack models rendered through
  Minecraft), with a fallback to vanilla Minecraft items chosen by keywords.
- Chat emoji images: [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji) 3D assets,
  MIT license (see `THIRD_PARTY_NOTICES.md`).

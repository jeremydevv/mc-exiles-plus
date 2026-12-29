<p align="center">
  <a href="https://modrinth.com/mod/exilesplus"><img src="branding/exiles-plus-banner.webp" width="1200" alt="Exiles+ — a white pixel lantern above a forest valley at dawn"></a>
</p>

# <img src="branding/modrinth-icon.webp" width="36" height="36" alt=""> Exiles+

Exiles+ is a client-side Minecraft mod for **MineBounds Exiles** that helps new players navigate the world. Find your way from spawn, see which mines are open and track your contracts while you play. [Download on GitHub](https://github.com/jeremydevv/mc-exiles-plus/releases/latest) · [Modrinth](https://modrinth.com/mod/exilesplus/versions) · [Gallery](https://modrinth.com/mod/exilesplus/gallery)

<p align="center">
  <a href="https://modrinth.com/mod/exilesplus"><img src="https://img.shields.io/badge/Modrinth-Exiles%2B-1bd96a?logo=modrinth&amp;logoColor=white" alt="Exiles+ on Modrinth"></a>
  <a href="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/fabric-26.4.yml"><img src="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/fabric-26.4.yml/badge.svg?branch=main" alt="Fabric 26.4 CI on main"></a>
  <a href="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/fabric-26.4.1.yml"><img src="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/fabric-26.4.1.yml/badge.svg?branch=main" alt="Fabric 26.4.1 CI on main"></a>
  <a href="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/forge.yml"><img src="https://github.com/jeremydevv/mc-exiles-plus/actions/workflows/forge.yml/badge.svg?branch=main" alt="Forge 26.4 and 26.4.1 CI on main"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/source-MIT-36583a" alt="MIT source license"></a>
</p>

| In game | What you can do |
| --- | --- |
| <img src="src/main/resources/assets/exiles_plus/textures/gui/sprites/menu/map.png" width="24" height="24" alt=""> **World map** | Hold **M** to open the map, search for a location and follow a route. |
| <img src="src/main/resources/assets/exiles_plus/textures/gui/sprites/menu/waypoints.png" width="24" height="24" alt=""> **Waypoints** | Mark a destination and keep it in sight on the minimap. |
| <img src="src/main/resources/assets/exiles_plus/textures/gui/sprites/menu/places.png" width="24" height="24" alt=""> **Mining HUD** | Tap **M → Edit GUI** to arrange mine timers, your pickaxe and contract progress. |

## Play on Minecraft Java 26.4 and 26.4.1

[Download the latest release](https://github.com/jeremydevv/mc-exiles-plus/releases/latest) and choose **one** file for your loader. Remove your previous Exiles+ JAR before placing the new one in the same profile’s `mods` folder.

### Fabric

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or later for **26.4** or **26.4.1**. Use the launcher’s Java 25 runtime.
2. Put **one** copy of the matching Exiles+ JAR and [Fabric API](https://modrinth.com/mod/fabric-api/versions?l=fabric) in the profile’s `mods` directory. Use the API for your Minecraft version. The startup checks use 0.169.4+26.4 and 0.170.1+26.4.1.
3. [Mod Menu](https://modrinth.com/mod/modmenu/versions?l=fabric) is optional. It adds **Mods → Exiles+ → Configure**. Both maps work with the normal Minecraft renderer.
4. Start the Fabric profile, join `play.minebounds.com` and accept the server resource pack. The [joining guide](https://minebounds.com/wiki/joining) recommends disabling shaders and Sodium.

### Minecraft Forge

Use Forge 67.0.8 on Minecraft 26.4 or Forge 68.0.2 on Minecraft 26.4.1, with Java 25. Put only the Forge edition of Exiles+ in the client profile’s `mods` folder. Fabric API is only needed for the Fabric edition. [CurseForge project](https://www.curseforge.com/minecraft/mc-mods/exiles-plus)

### Navigate

Tap **M** for the Exiles+ menu. Choose **Edit GUI** to drag the minimap, pickaxe panel, mine timers and objective counters. Hold **M** until the bar below the minimap fills to open the world map around you. Hiding the minimap disables the hold shortcut. Release the key and the map stays open. Press **Esc** or click **Close** to return. The prompt follows the shortcut you set under **Controls → Key Binds → Exiles+**.

- **Navigation → Minimap** controls size, visibility and nearby pins. The minimap starts in the top left. The cyan marker points where you’re facing. Gold marks your trail and destination.
- **Move widgets** opens the same editor from **Minimap**, **Misc → Mine timers** or **Misc → Map counters → Move**. Drag a minimap, timer or progress counter. **Tab** selects the next widget, the arrow keys nudge it and **R** resets its position. Choose **Done** or press **Esc** to save.
- **Navigation → World map** and **Points of interest** share [autocomplete](docs/poi-guide.md#search-the-map-and-poi-list) for places, mobs, items and blocks. Try `k mine` or `mob: crystal elk`. Use **↑/↓** and **Tab** or click a suggestion.
- **World map** makes small groups of results easier to hit. Left-click a pin to preview a route and return to play. Opening the map reads warp prices from the server in the background. Hover a mine to see its gem price, then right-click to warp. Exiles+ checks that same destination and price again before submitting one click to the server. A changed price needs a new click.
- **Warp shortcuts** can appear in the walking preview for a long trip. Check the gem price and remaining walking distance. Hold **R** for 0.9 seconds to take the shortcut or press **Esc** to walk. The trail keeps your original destination.
- **Navigation → Points of interest** lets you pick a place or hide individual pins and groups. In the world, aim at a visible waypoint and middle-click to follow it. Select the same destination again to stop.
- **Waypoints** controls marker range, size and fade. **Trail guide** controls the ground arrows.

Exiles+ plans the long route on the static map, then checks each nearby step against the blocks around you. The ground trail and minimap round open turns and mark jumps, climbs and swimming. See the [navigation guide](docs/poi-guide.md#how-the-trail-is-planned).

The [official Exiles wiki](https://www.minebounds.com/wiki) is the reference for game data. Follow the [server rules](https://minebounds.com/rules). Exiles+ has no staff endorsement. It does not track other players or move your character.

### Inventory item guide

Open your inventory on MineBounds and type in **Search items**. Hover over an item for a quick summary. Left-click for its recipe and right-click for the full entry. Hold **Alt** (Option on Mac) with the same clicks to look up a stack in your own inventory. Follow a highlighted name or illustrated card to open its entry. Treasure maps list their possible rewards, ingredients link to recipes, and mine entries lead to the map and warp options. **Back** returns to your place. **Wiki** opens the official page.

### Auction house

Type **/ah** on MineBounds to open the Exiles+ auction house. Browse shows each listing’s item, seller, age and total gem price. Type an item or seller to update the results. Suggestions show item images or a seller icon. Use **↑/↓** and **Tab** to choose one. Press **Enter** or click outside the field to dismiss suggestions and keep searching with the text you typed. **Filters** opens the server’s weapon type and level options. Browse opens with the cheapest listings and can show two adjacent server pages together. Hover over the sort icon to see the current order. Scroll to turn pages, or use the pager. The view button switches between rows and cards. **Deep search** scans pages for an item, seller or price. Select a cached result to open its listing review. A loading window shows the page progress while the server changes pages. You can cancel during navigation. If the item, seller, price or slot changed, select the listing again. Buying remains a separate action.

Select a listing to review the item, price and remaining balance before choosing **Buy**. Use the **Sell** slot grid to choose a sellable stack from your inventory and **My listings** to manage your offers. [Auction house guide](https://minebounds.com/wiki/auction-house)

### Collectibles

This build bundles zero collectible locations. A fresh profile starts with an empty collectible map. Recognized claims and older marked locations populate your local map. **Sync** imports counts from the server. Tap **M** and open the **Collectibles** tile. If your profile has unchecked pins, choose a **Biome** or **Type**, then **Start journey**. Follow the gem waypoint and right-click the highlighted item. Each confirmed find points you to the nearest remaining pin in your selection. **Skip this pin** leaves it unchecked for another trip. **Stop** ends the journey.

Use **Status** to review found or missing pins. **Sort** orders the list by distance, biome, name or number. The current target stays at the top of matching results. **Reset filters** keeps your progress.

For older finds, **Sync** opens `/collectibles`. Open a region there to sync its individual types. Completed sets fill in automatically. For partial sets, keep **Collected Collectable Visibility** on under **/toggle → Misc** and approach items marked **Claimed**. See [how progress works](docs/poi-guide.md#collectibles) for coverage and manual corrections.

### Mob attack warning

When an attack marks the ground under your feet, a red vignette appears around the screen edges. It follows the shape and lifetime of the server’s ground indicator, including circles, cones and lanes. It starts on. Use **M → Misc → Screen warnings → Attack warning** to toggle it.

### Chat

Press **M → Chat** to choose which new MineBounds messages appear. Each category starts visible. **Mute ads** uses a small offline neural network to hide likely promotions in public player chat, including shop warps, auction listings, recruitment posts and stream links. It starts off. Private messages skip ad detection.

**Ads blocked** counts filtered ads on this device. Turn on **Show blocked ads** to see a compact line in place of each ad. Use **Show** to read it and **Hide** to collapse it again. The controls work only for messages still in your current chat history.

**Phrases** lets you block individual words or phrases in public and private chat. Matching ignores capitalization and respects word boundaries. Exiles+ saves your choices in `config/exiles-plus/chat.json`. **Chat display** opens Minecraft’s settings for scale, width, focused and unfocused height, opacity and line spacing. Those display settings apply across servers.

### Equipped enchantments

In **/enchants**, hover over an equipped socket to see its price and right-mouse shortcut. Right-click for one level, or hold for 0.65 seconds until the gold bar fills to buy as many levels as the server allows. Move off the socket before the bar fills to cancel. Left-click opens the usual enchant options.

### Pickaxe HUD

The pickaxe panel shows your held pickaxe, its skin and the enchantment names and levels the item reports. It follows the pickaxe in your inventory when you switch tools. The enchant icons match the [official wiki](https://minebounds.com/wiki/enchants) and load from the active MineBounds resource pack.

Hold **Tab** to see upgrades for each equipped enchantment. Its first price is the next level. The line underneath shows how many consecutive levels your current shards could fund for that enchantment alone and their total cost. A rounded wallet balance can produce a range. Pressing **List Players** in gameplay checks the visible gem and shard balances, even with a different item in hand. When a balance is missing, old or rounded, the mod can send one background `/bal`. Repeated presses share the pending request. A recent exact reply can clarify a rounded HUD amount while the two readings agree. The equipped pickaxe also refreshes missing shard data in the background. **Checking…** means a request is in flight. **Last:** marks the last confirmed amount while the panel retries. Commands you enter yourself stay visible. Release the key to collapse the panel. The hint follows your **List Players** key binding.

Mutation rank changes the price. A label such as **Mut. 2** identifies a twice-mutated enchantment. Each new level on a mutated enchant also requires its mining quest. [Enchanting](https://minebounds.com/wiki/enchanting) · [Mutations](https://minebounds.com/wiki/mutations)

Drag the panel in **M → Edit GUI**, then press **Done** or **Esc** to save. During play, **Esc** opens the pause menu with the HUD still visible behind it. **M → Misc → Pickaxe HUD** toggles the panel. When you have no pickaxe, the panel only appears in the editor.

### Map and contract counters

Open **M → Misc → Map counters** to show, hide or move **Map progress** and **Contract progress** independently. Each widget lists the [treasure maps and signed mining contracts](https://minebounds.com/wiki/treasure) in your hotbar and inventory. When an item supplies both block counts, its row shows mined blocks, required blocks and the completion percentage. Both widgets update while you mine and disappear when their last tracked item leaves your inventory.

### Inventory pickups

**M → Misc → Tweaks → Ghost cursor fix** waits for MineBounds to confirm eligible inventory pickups. When the server rejects a pickup, the item stays in its slot and the cursor stays empty. The fix starts on and leaves creative mode and other servers alone.

### Loot openings

Open a completed treasure map, signed contract, Millennium Trove, card pack, currency bag, Assorted Fruits or Explosive Materials Bundle on MineBounds. A single reward gets one full-width reel. Multiple rewards get two stacked reels that stop a beat apart, followed by the complete bundle and its quantities. Exiles+ covers the map’s reward chest as soon as its screen opens. The chest, hotbar and chat return after the reveal.

Items without a known reward pool use the normal server screen, even if you just opened a treasure map.

Press **Esc** to jump to the result or dismiss it. **M → Misc → Tweaks → Loot openings** cycles through **Reel**, **Summary** and **Off**. Setting Minecraft’s distortion effects to zero also selects the still reveal. [Reward pools and opening design](docs/opening-pools.md)

### Turbo warning

**M → Misc → Screen warnings → Turbo → Turbo warning** is on by default. It shows a purple side glow and “Turbo imminent” when you mine at or above the charge you choose. Type a percentage from 1 to 100 in the **Warn at** field and press Enter, or drag the slider. With the slider focused, the left and right arrows adjust it by one point. Your choice saves automatically and defaults to 98%. Refreshing the server HUD or closing a menu while idle keeps a hidden warning hidden.

Under **M → Misc → Screen warnings → Turbo → Turbo dismiss**, **Temporary** (the default) lets you right-click to hide the warning until you start mining again. If you dismiss while mining, release attack and press it again on a block. In **Permanent** mode, hold Shift and right-click the visible warning to switch **Turbo warning** off. Ordinary right-clicks keep their normal gameplay action. Turn the warning back on in the Turbo menu.

### Mine countdowns

Press **M → Misc → Mine timers** to see the countdowns. Click a mine to show or hide its widget, and use **Full** or **Compact** to change its size. Choose **Move widgets** to arrange your timers and minimap together. Timer positions and visibility are saved in `config/exiles-plus/mines.properties`.

The six Elder Mines use the opening and closing times from the [official world map](https://minebounds.com/wiki/world-map). Deadlands counts down to the next half-hour rotation. For Millennium, approach the countdown sign in Wardenfall to pick up that weekend’s opening. The time is saved across sessions, and the portal can close early. [Millennium Mine](https://minebounds.com/wiki/millennium-mine)

Echo and Shimmer are optional widgets. An Echo shift announcement starts a four-minute upper bound, and a recognized Gemologist offer gives Shimmer its color and remaining time. Delve, Mutation and Enigma show their individual mechanics. [Mine events](https://minebounds.com/wiki/events) · [Shimmer offers](https://minebounds.com/wiki/shimmer-mines)

### Updates and network access

Exiles+ fetches public map and wiki content from MineBounds. The update checker queries Modrinth for releases matching your Minecraft version and mod loader. Automatic checks start on. Auto-install starts off. Use **M → Updates** to change these preferences. On supported installations, an explicitly requested or opted-in update is verified and applied when the game closes. Update downloads come from Modrinth.

## Build and compatibility

Use Java 25 and run:

```sh
./tools/stage-public-release
```

This tests and inspects the Fabric JAR in `build/public-release/`. Use `./tools/stage-public-release --forge` for the Forge JAR in `forge/build/public-release/`. On Windows use `gradlew.bat stagePublicRelease` or `gradlew.bat -p forge stagePublicRelease`.

Each [GitHub release](https://github.com/jeremydevv/mc-exiles-plus/releases/latest) from 0.3.0 includes both editions. Install **one** Exiles+ JAR per client profile. CI launches the same verified build of each edition on Minecraft Java 26.4 and 26.4.1.

## Contribute

Start with one issue. Build in a worktree based on dev, and keep the PR in draft until both Fabric checks pass, the current build is staged locally, and the owner has the summary and private video. Select **Ready for review**. The owner reviews the diff and clip and accepts changes by merging the PR. Production requires a separate dev → main PR. [Review queue](https://github.com/jeremydevv/mc-exiles-plus/pulls?q=is%3Apr+is%3Aopen+draft%3Afalse) [Contributor guide](CONTRIBUTING.md)

Original source code is available under the [MIT License](LICENSE). Exiles+ branding, third-party game assets and trademarks retain their respective rights. Exiles+ is an independent community project.

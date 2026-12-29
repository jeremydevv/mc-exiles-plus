# Opening previews

The static catalog uses the official Exiles wiki. Preview models use Nexo item paths checked against the server resource pack. The catalog stores identifiers only. Missing models use representative vanilla icons. Rarity denotes the map's reward tier for maps and the [item's own rarity](https://www.minebounds.com/wiki/items) elsewhere. Currency and XP have no assigned rarity. The catalog lists candidates without assigning probabilities. A range describes the quantity of one reward.

- [Treasure maps and mining contracts](https://www.minebounds.com/wiki/treasure) lists five independent map pools. Maps yield two or three rewards, with a possible extra at 550 milestone points. The tooltip strikes through exhausted rewards. Map resets depend on the map and Ultra Rare history. Bomb suffixes + and ++ mean one and two boosters. Each contract pays its displayed amount once. Turbo and quills affect the payout, so zero in the catalog means the quantity must come from the item.
- [Millennium Trove](https://www.minebounds.com/wiki/millennium-mine) yields one reward. The eleven boosted bombs are alternatives within a single bomb category. Marble Mould is available once per player.
- [Set One](https://www.minebounds.com/wiki/trading-cards) has 67 cards. All packs contain four cards. Rare and Ultra Rare packs add a guaranteed fifth card of the indicated rarity. The matching candidates are available through `guaranteedBonus`.
- [Shard bags](https://www.minebounds.com/wiki/items/giant_shard_bag) scale with Turbo. A [Bag of Gems](https://www.minebounds.com/wiki/items/gem_bag) pays 25,000–300,000 gems.
- [Assorted Fruits](https://www.minebounds.com/wiki/items/assorted_fruits) yields 8–12 random fruits from the [18 varieties](https://www.minebounds.com/wiki/fruits) and their golden versions.
- [Explosive Materials Bundle](https://www.minebounds.com/wiki/items/explosive_materials_bundle) yields 22–26 random ingredients. The preview uses the eight [bomb recipe](https://www.minebounds.com/wiki/mine-bombs) materials excluding Fuse Cord. The wiki gives no individual weights.

Merchant hand-ins such as Delve Treasure and relics require a separate interaction.

## Map redemption screen

The official example shows the reward sockets in a chest graphic above the inventory and hotbar. The installed server pack draws this interface with a font glyph for its treasure redemption screen. Exiles+ recognizes that glyph on the server’s open-menu packet and immediately draws a closed-chest cover while reward slots arrive. The original container stays open underneath, so the player can still collect rewards after the reveal. If the contents cannot be recognized promptly, control returns to the container. [Official map redemption example](https://minebounds.com/assets/wiki/menus/treasure.webp)

## Reel and sound

A fixed center marker lets the player follow the last few cards as the horizontal reel slows. Phoenix Crates documents this layout, and CrazyCrates implements separate cycle and stopping sounds. [Phoenix Crates opening animations](https://www.phoenixplugins.com/docs/phoenix-crates/main-features/animations/opening-animations/post-open-animations) · [CrazyCrates reel implementation](https://github.com/Crazy-Crew/CrazyCrates/blob/main/paper/src/main/java/com/badbones69/crazycrates/paper/tasks/crates/types/CsgoCrate.java)

Exiles+ draws a full-width ribbon with a rarity stripe on each card. The center icon grows on landing, the neighboring cards dim, and a single light sweep moves toward the edges. A mechanical vault shutter signals the final approach. Button clicks follow card crossings, so the tick spacing follows the slowing reel. The vault eject and XP sounds mark the landing. Rare rewards add amethyst, and Ultra Rare and Hyper Rare rewards add a firework twinkle. Summary mode shows the bundle with a single result cue.

Each confirmed reward gets its own reel. One or two rewards use full-width ribbons. Larger packs show up to ten reels together in a grid, with staggered stops. Identical cards get separate reels even when the server adds them to the same inventory stack. Bundles larger than ten play in groups of ten before the summary lists every reward. Preview cards illustrate the source pool without assigning odds. Messages received during the reveal remain in chat history according to the player’s existing chat settings.

An original instrumental loop plays during the animated opening. Minecraft’s Music and Master volume sliders control it. Skipping to the summary ends the music. Summary mode and zero screen-effect scale go directly to the results.

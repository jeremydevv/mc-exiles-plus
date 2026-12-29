# Navigation in Exiles+

## Minimap and mine timers

The minimap appears in the top left when you join the MineBounds Overworld. North stays up. The blue arrow turns with you, nearby places appear as colored dots, and a gold trail leads toward the selected destination. If the destination is outside the square, a gold marker on the rim shows its direction.

Tap **M** to open the menu. Hold the same key for 0.24 seconds to open the interactive world map centered on you. A small keycap and gold progress bar sit below the minimap, or above it when the widget is at the bottom. Change the shortcut under **Controls → Key Binds → Exiles+**. The label updates with the binding.

The map stays open when you release the key. **Esc**, **Close**, or a new press of the shortcut takes you back to the game. When the search field is focused you can type the shortcut letter there. Hiding the minimap disables the hold shortcut. You can still choose **Navigation → World map** from the menu.

Open **M → Navigation → Minimap**. Choose **Full** or **Compact** for the same area at different sizes. **Nearby pins** hides or shows ordinary places. Your destination stays visible. Use **Show minimap** to hide the entire map independently of the mine timers.

Choose **Move widgets** here or under **M → Misc → Mine timers**. You can also select **Edit GUI** on the main menu. These controls open the same layout editor.

| Control | Effect |
| --- | --- |
| Drag | Move the minimap or a timer |
| Tab or Shift+Tab | Select the next or previous widget, including one underneath another |
| Arrow keys | Nudge the selected widget one GUI pixel |
| R | Return just the selected widget to its default position |
| Done or Esc | Save and return |

Layout positions scale with the game window. The minimap uses `config/exiles-plus/minimap.json`. Timers use `config/exiles-plus/mines.properties`.

In a MineBounds instance, your enabled timers, counters, pickaxe panel and combat warnings remain visible. The minimap and walking trail use the overworld map and stay hidden while you are in an instance.

## Pick a destination

In **M → Navigation → World map**, drag to pan and scroll to zoom around the cursor. Choose **Me** to recenter or **Wide** for an overview. The terrain comes from the [MineBounds map](https://minebounds.com/worldmap). Both views share the same survey. A background worker upscales a local area by 4× for the minimap and close zoom levels, preserving paths and shorelines. The map keeps drawing from the survey while the detailed area updates.

Left-click a pin to see a short gold route preview. The menu closes and the ground arrows appear. You can also choose a row under **Points of interest** or aim at an in-world label and middle-click when **Path** appears. Select the same place again to stop. Ordinary waypoint labels fade between 15 and 10 metres. With the trail enabled, the guide stops when the remaining checked approach is within 10 metres. A pin above a tunnel can be close on the map while still requiring a walk to its entrance.

### Waypoints during combat

During a fight, in-world waypoints drop to 70% of their usual size and 40% of their usual opacity. Hover details and middle-click routing pause until the **Combat** countdown expires. Your active route keeps guiding you.

The countdown starts at 15 seconds and refreshes when Exiles+ detects another hit you deal or take from a mob or player. For scripted mob fights, it also recognizes a weapon attack while the server shows that mob’s inspection panel. Move the countdown under **M → Edit GUI**, where a preview appears even outside combat. The timing follows the wiki’s descriptions of [mob aggro](https://minebounds.com/wiki/mobs) and [Deadlands PvP](https://minebounds.com/wiki/deadlands).

## How the trail is planned

From Wardenfall, the guide uses the full map to find crossings and entrances even when the first leg heads away from the pin. It builds a shortest-path tree for the current survey on a background thread and shares it across destinations. Land routes favor gentle slopes and respect bridge decks. A destination marked as water can use a separate swimming route. Both use the existing [official terrain survey](https://minebounds.com/worldmap).

For longer trips the guide can search from both ends and favor connected roads. When a mine lies below the surveyed surface, the guide may route you toward a nearby flight stop first. You can walk to that stop. The original pin stays selected while the guide checks the blocks around the entrance for a way down.

The survey measures a surface every two blocks. A pin can be inside a shop, under a roof or deep in a cave. The map preview ends at the best surveyed approach it can find. As you walk, the client checks loaded blocks for support, headroom, jumps, climbs and water depth. A failed crossing can trigger a different approach. A nearby destination with a hidden entrance gets a wider local search. **Partial path** means the arrows currently reach only a checked stretch. More of the trail can appear as chunks load.

On level ground, the arrows and minimap share a continuous line that can cross blocks at any angle. Corners round off where the full width of the player fits on the same surface. When a gap interrupts the trail, the guide compares bridge routes with jumps. It checks the space above the jump and the landing area. A sprint prompt means the jump needs a running start. If the terrain changes, the trail can choose a different crossing. **Swim along trail** marks an in-water leg. You control all movement, and selecting a walking route spends no gems.

The reusable spawn index is based on single-source shortest paths. Separating the long route from nearby block checks follows the global and local planning approach used in hierarchical game navigation. The fractional line uses a bounded visibility pass over the next 16 steps. [Dijkstra’s shortest paths](https://www.boost.org/doc/libs/master/libs/graph/doc/html/graph/algorithms/shortest_paths/dijkstra_shortest_paths.html) · [Hierarchical pathfinding](https://webdocs.cs.ualberta.ca/~jonathan/PREVIOUS/Grad/Papers/jogd.pdf) · [Any-angle path planning](https://ocs.aaai.org/Library/JAIR/Vol39/jair39-012.php)

## Search the map and POI list

Click the search bar in **World map** or **Points of interest**. Choose **All**, **POI**, **Mob**, **Item** or **Block** to narrow the suggestions. Each suggestion shows its type, a short description and the number of distinct locations. The [world map](https://minebounds.com/wiki/world-map) supplies destinations, mobs, drops and mine blocks. The [shops guide](https://minebounds.com/wiki/shops) adds merchant offers and building supplies.

| Try | What to look for |
| --- | --- |
| `k mine`, `Mine K` or `k-mine` | Kindled Roots, with the K badge |
| `mob: crystal elk` | Camps where Crystal Elk spawn |
| `block: diamond ore` | Mines that contain that block |
| `item: iron axe` | A shop that offers the axe |
| `furnisher` or `Sawyer` | The merchant's place |
| `flight to kindled` | Flight stops with a connection to Kindled Roots |

Use **↑** and **↓**, the arrow buttons or the scroll wheel over the suggestions. **Tab** or a left-click fills in a suggestion. **Esc** dismisses suggestions and leaves the search in place. **×** clears the search. Reversed words, partial names and small spelling mistakes also work.

Choosing a suggestion narrows the pins. With up to eight results, pins grow and spread out to stay clickable. A fine line points back to the exact position of a displaced pin. A small arrow points toward a result beyond the edge of the map.

Choose a pin or POI row to start a trail. **Enter** completes an ambiguous selection or starts a path when one destination remains. Search uses the local index, so typing never sends search text to the server.

## Mine warps

Opening the world map requests the server’s warp list in the background. Hover a supported mine to see its listed gem cost. Right-click **Warp** to travel. Exiles+ checks the destination and amount against a fresh server listing, then activates that slot once. If the price changes, the map shows the updated cost for another click. A left-click selects a walking route. For long trips, the preview can suggest an unlocked mine that saves at least 64 blocks of walking. It shows the server’s gem price and the estimated walk from the mine. Hold **R** for 0.9 seconds to accept the displayed price. Release early to cancel the hold or press **Esc** to walk instead. After a warp the trail still leads to the destination you selected.

The server applies discounts, recent warp charges and permanent unlocks when it lists the price. [MineBounds travel guide](https://minebounds.com/wiki/travel)

## Pins, labels and details

- In **Points of interest**, use the switch beside each place or open **Groups** to filter a category. The selected destination takes priority.
- Hover over a place for available wiki details. Right-click a card marked **+ Drops** to expand or collapse it. Use **Shift + scroll** for longer lists. In-world labels keep item lists hidden.
- In **Waypoints**, choose **Marker range** from the dropdown and set distance scaling and fade independently. In **Trail guide**, toggle **Ground trail** or **Lead arrow**.
- Preferences are local to this profile in `config/exiles-plus/guide.json` and `config/exiles-plus/appearance.json`.

## Updates and troubleshooting

The first map load needs an internet connection. The mod checks the [official point data](https://minebounds.com/wiki/world-map) every 15 minutes while active. A new terrain revision replaces the previous survey after validation. Auxiliary wiki details refresh every six hours. Downloads run in the background. Saved data in `exiles-plus/cache/` keeps the last successful map available if a request fails.

**Loading** means the survey is still being prepared. **No map** means no usable survey is available. **Off map** means the current position is outside the survey. If the minimap disappears, close any open screen, check that the Minecraft HUD is visible and enable **Show minimap**.

## Collectibles

The guide tracks all 405 collectibles and starts with 276 mapped locations. Confirmed pickups can add more pins to your local map. A journey requires at least one unchecked pin in the current selection.

| Biome | Mapped | Total |
| --- | ---: | ---: |
| Spawn | 30 | 30 |
| Swamp | 75 | 75 |
| Amethyst Forest | 40 | 75 |
| Desert | 75 | 75 |
| Volcano | 38 | 75 |
| Sculk City | 18 | 75 |

Tap **M** and open the **Collectibles** tile in the top right. The number at the top tracks how many you have found in your selection. The footer counts checked locations on the map. These can differ when the server reports a total without identifying the individual locations.

| Control | What it does |
| --- | --- |
| **Biome** | Shows all six biomes with found totals and the number of mapped pins. Choose one to narrow the list. |
| **Type** | Choose a specific item such as Blue Frog. This also selects its biome. Choose a biome first to see its full list of types, including ones without pins. |
| **Status** | Shows **Missing**, **Found** or **All**. An unchecked pin can be an older find awaiting confirmation. |
| **Sort** | Orders pins by **Nearest**, **Farthest**, **Biome**, **Name** or **Number**. The current target stays first when it matches your filters. |

Select **Start journey** to visit the nearest unchecked pin in your chosen biome and type. The guide includes elevation in the distance calculation. List sorting and status filters only change what you see in the list. A gold row marks the current target. Its gem waypoint shows the name, distance and progress for the biome or selected type. A mint and gold outline frames the item nearby. The waypoint stays visible if the walkable trail runs out.

Right-click the highlighted collectible. After a confirmed pickup, the guide chooses the nearest remaining location from your current position. Walking past a pin or clicking without a confirmation keeps it unchecked. Reopen **Collectibles** to **Skip this pin** for the current trip, or choose **Stop** to end the journey and keep your progress.

Click a row to follow a single pin. Use its status button on the right to correct a check manually. Change pages with the arrows or scroll wheel. In a dropdown, use the mouse or the arrow keys and Enter. Escape closes the dropdown. **Reset filters** (**Reset** on small screens) restores the default list and keeps all progress.

**Sync** opens the server's `/collectibles` menu when you press it. The tracker reads recognized progress totals from the open menu. Select a region there to see its types. A complete region or type identifies every mapped pin in that set. A partial count tells you how many you found, so the number of unchecked pins can exceed the number left to collect. Keep **Collected Collectable Visibility** enabled under **/toggle → Misc** and revisit older finds. The guide checks nearby **Claimed** labels and server confirmations, leaving uncertain matches alone. See the [official collectibles guide](https://minebounds.com/wiki/collectibles).

Progress, imported totals and additional locations identified from recognized collectible models at claim time stay local to each Minecraft account in `config/exiles-plus/collectibles/`. Existing manual checks carry forward. A journey ends on disconnect. The mod neither moves your character nor claims items for you.

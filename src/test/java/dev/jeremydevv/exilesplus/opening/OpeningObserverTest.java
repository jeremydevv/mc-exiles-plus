package dev.jeremydevv.exilesplus.opening;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningObserverTest {
    private final List<OpeningObserver.Result> results = new ArrayList<>();
    private final OpeningObserver observer = new OpeningObserver(results::add);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack item(String name, int count) {
        var stack = new ItemStack(Holder.direct(Items.PAPER, DataComponentMap.EMPTY), count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private void use(String name) {
        var source = item(name, 1);
        if (name.equals("Weathered Treasure Map")) {
            source.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("nexo", "weathered_treasure_map"));
        }
        observer.begin(this, 0, source, index -> index == 0 ? source : ItemStack.EMPTY);
    }

    private void advance(int ticks) {
        for (int i = 0; i < ticks; i++) observer.advance();
    }

    @Test
    void exhaustedMapRowsRespectQuantityTierAndAmbiguity() {
        String source = "Weathered Treasure Map";
        var map = item(source, 1);
        map.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("8 Pet Kibble").withStyle(style -> style.withStrikethrough(true)),
                Component.literal("Card Pack").withStyle(style -> style.withStrikethrough(true)))));
        var excluded = OpeningObserver.excludedRewards(source, map);
        assertEquals(3, excluded.size());
        assertTrue(excluded.stream().noneMatch(reward -> reward.quantity() == 12));

        map.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Rare:"),
                Component.literal("Card Pack").withStyle(style -> style.withStrikethrough(true)))));
        assertEquals("Rare", OpeningObserver.excludedRewards(source, map).iterator().next().rarity());

        map.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("2x Card Packs").withStyle(style -> style.withStrikethrough(true)))));
        assertEquals(2, OpeningObserver.excludedRewards("Standard Treasure Map", map).iterator().next().quantity());
    }

    @Test
    void unsupportedUseKeepsTheNativeRewardScreenAndDisarmsAnyPreviousMap() {
        for (boolean pendingMap : List.of(false, true)) {
            if (pendingMap) use("Weathered Treasure Map");
            use("Uncatalogued Treasure Map");
            assertFalse(observer.pending());
            observer.opened(Component.literal("\uA77C"), 4, 27);
            assertNull(observer.openingMap());
            observer.slot(4, 54, ItemStack.EMPTY);
            observer.slot(4, 8, item("Pet Kibble", 8));
            observer.slot(4, 9, item("Lesser Pet Candy", 1));
            advance(61);
            assertTrue(results.isEmpty());
        }
    }

    @Test
    void distinguishesSecondaryOffhandCallbacksFromLaterUnknownUses() {
        var unknown = item("Uncatalogued Cache", 1);
        use("Weathered Treasure Map");
        advance(1);
        use("Weathered Treasure Map");
        observer.begin(this, 40, unknown, index -> ItemStack.EMPTY);
        assertTrue(observer.pending());
        advance(1);
        observer.begin(this, 40, unknown, index -> ItemStack.EMPTY);
        assertFalse(observer.pending());
        observer.opened(Component.literal("\uA77C"), 4, 27);
        assertNull(observer.openingMap());
    }

    @Test
    void bagRequiresConsumptionAndIgnoresUnknownOffhand() {
        use("Medium Bag of Shards");
        observer.begin(this, 40, ItemStack.EMPTY, index -> ItemStack.EMPTY);
        observer.message(Component.literal("ꑕ You opened a [item] Medium Bag of Shards and received ꑝ75,000."));
        advance(6);
        assertTrue(results.isEmpty());
        observer.slot(0, 36, ItemStack.EMPTY);
        advance(6);
        assertEquals(List.of("75,000 shards"), results.getFirst().payouts());
    }

    @Test
    void reelMusicRunsOnlyDuringAnAnimatedOpening() {
        var card = new OpeningReel.Card(item("Alex Card", 1), "Rare");
        var draws = java.util.Collections.nCopies(10, card);
        var reel = new OpeningReel();
        assertFalse(reel.spinning());
        reel.start("Card Pack", draws, draws, false);
        assertTrue(reel.spinning());
        reel.skip();
        assertTrue(reel.active());
        assertFalse(reel.spinning());
        reel.skip();
        assertFalse(reel.active());
        reel.start("Card Pack", draws, draws, true);
        assertFalse(reel.spinning());
        reel.start("Card Pack", draws, List.of(), false);
        assertFalse(reel.spinning());
        reel.start("Card Pack", draws, draws, false);
        reel.dismiss();
        assertFalse(reel.spinning());
    }

    @Test
    void tracksCardStacksAcrossPackets() {
        for (int count : List.of(4, 5)) {
            use("Card Pack");
            observer.message(Component.literal("ꑕ Opened Card Pack - Got " + count + " Cards."));
            observer.slot(0, 36, ItemStack.EMPTY);
            var cards = OpeningCatalog.find("Card Pack");
            for (int i = 0; i < count; i++) {
                observer.slot(0, 9 + i, item(cards.get(i).name(), 1));
                observer.advance();
            }
            advance(6);
            assertEquals(count, results.getLast().rewards().size());
        }
    }

    @Test
    void expandsConfirmedStackDeltasOncePerDrawEvenWithRepeatedNotices() {
        for (int count : List.of(4, 5, 10)) {
            var pack = item("Rare Card Pack", 2);
            var existing = item("Alex Card", 2);
            existing.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("nexo", "setone_rare_alex"));
            observer.begin(this, 0, pack, index -> index == 0 ? pack : index == 1 ? existing : ItemStack.EMPTY);
            observer.inventorySlot(1, existing.copyWithCount(count + 1));
            observer.inventorySlot(0, pack.copyWithCount(1));
            observer.inventorySlot(2, item("Blaze Card", 1));
            observer.message(Component.literal("Rare Card Pack: You received Alex Card."));
            var notice = Component.literal("Opened Card Pack - Got " + count + " Cards.");
            observer.message(notice);
            observer.message(notice);
            advance(6);
            var result = results.getLast();
            assertEquals(2, result.rewards().size());
            assertTrue(result.payouts().isEmpty());
            var draws = OpeningCards.rewardStacks(result);
            assertEquals(count, draws.size());
            assertEquals("Blaze Card", draws.getLast().getHoverName().getString());
            for (var draw : draws.subList(0, count - 1)) {
                assertEquals(1, draw.getCount());
                assertTrue(ItemStack.isSameItemSameComponents(existing, draw));
            }
        }
        assertEquals(3, results.size());
    }

    @Test
    void countsCardsReplacingTheLastPackInEitherHand() {
        for (int hand : List.of(0, 40)) {
            var pack = item("Card Pack", 1);
            observer.begin(this, hand, pack, index -> index == hand ? pack : ItemStack.EMPTY);
            observer.message(Component.literal("Opened Card Pack - Got 4 Cards."));
            observer.slot(0, hand == 40 ? 45 : 36, item("Alex Card", 2));
            observer.inventorySlot(1, item("Blaze Card", 1));
            advance(6);
            assertTrue(observer.pending());
            observer.inventorySlot(1, item("Blaze Card", 2));
            advance(6);
            assertEquals(4, OpeningCards.rewardStacks(results.getLast()).size());
        }
        assertEquals(2, results.size());
    }

    @Test
    void rejectsOverflowingCardTotals() {
        use("Card Pack");
        observer.message(Component.literal("Opened Card Pack - Got 4 Cards."));
        observer.inventorySlot(0, ItemStack.EMPTY);
        observer.inventorySlot(1, item("Alex Card", Integer.MAX_VALUE));
        observer.inventorySlot(2, item("Blaze Card", Integer.MAX_VALUE));
        observer.inventorySlot(3, item("Alex Card", 6));
        advance(61);
        assertTrue(results.isEmpty());
    }

    @Test
    void acceptsCompleteTaggedNoticesAndPrefersMatchingInventory() {
        for (String pack : List.of("Card Pack", "Rare Card Pack", "Ultra Rare Card Pack")) {
            int count = pack.equals("Card Pack") ? 4 : 5;
            use(pack);
            observer.inventorySlot(0, ItemStack.EMPTY);
            observer.message(Component.literal(pack + ": You received " + (count - 1) + "x Alex Card."));
            advance(6);
            assertTrue(observer.pending());
            observer.message(Component.literal("You got Blaze Card from " + pack + "."));
            advance(6);
            var payouts = results.getLast().payouts();
            assertEquals(count, payouts.size());
            assertEquals("alex card", payouts.getFirst());
            assertEquals("blaze card", payouts.getLast());
        }
        use("Card Pack");
        observer.message(Component.literal("Opened Card Pack - Got 10 Cards."));
        observer.message(Component.literal("Card Pack: Rewards: 10 × Alex Card"));
        observer.inventorySlot(0, ItemStack.EMPTY);
        advance(6);
        assertEquals(10, results.getLast().payouts().size());

        use("Card Pack");
        observer.message(Component.literal("Card Pack: Rewards: 4 Alex Card"));
        observer.inventorySlot(0, ItemStack.EMPTY);
        observer.inventorySlot(1, item("Alex Card", 4));
        advance(6);
        assertTrue(results.getLast().payouts().isEmpty());
        assertEquals(4, OpeningCards.rewardStacks(results.getLast()).size());
        assertEquals(5, results.size());
    }

    @Test
    void incompleteOrConflictingPackEvidenceDoesNotCreateAPartialReel() {
        for (int count : List.of(4, 5, 11)) {
            use("Card Pack");
            observer.message(Component.literal("Opened Card Pack - Got " + count + " Cards."));
            observer.message(Component.literal("Card Pack: You received Alex Card."));
            observer.inventorySlot(0, ItemStack.EMPTY);
            observer.inventorySlot(1, item("Alex Card", 3));
            if (count == 5) observer.message(Component.literal("Opened Card Pack - Got 4 Cards."));
            advance(61);
            assertTrue(results.isEmpty());
        }
    }

    @Test
    void bundleAndFruitRangesUseQuantities() {
        for (String name : List.of("Assorted Fruits", "Explosive Materials Bundle")) {
            for (int count : name.startsWith("Assorted") ? List.of(8, 12) : List.of(22, 26)) {
                use(name);
                observer.inventorySlot(0, ItemStack.EMPTY);
                var catalog = OpeningCatalog.find(name);
                observer.inventorySlot(1, item(catalog.getFirst().name(), count - 1));
                observer.inventorySlot(2, item(catalog.getLast().name(), 1));
                advance(6);
                assertEquals(2, OpeningCards.rewardStacks(results.getLast()).size());
                assertEquals(count, results.getLast().rewards().stream().mapToInt(ItemStack::getCount).sum());
            }
        }
    }

    @Test
    void recognizesTreasureRedeemGlyphBeforeRewardsAndSkipsNexoFillers() {
        String source = "Weathered Treasure Map";
        use(source);
        assertNull(observer.openingMap());
        observer.opened(Component.literal("\uE100\uA77C"), 4, 27);
        assertEquals(source, observer.openingMap());
        var filler = item(" ", 1);
        filler.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("nexo", "invisible"));
        observer.slot(4, 0, filler);
        observer.slot(4, 54, ItemStack.EMPTY);
        var rewards = OpeningCatalog.find(source);
        observer.slot(4, 10, item(rewards.getFirst().name(), 1));
        observer.slot(4, 12, item(rewards.getLast().name(), 1));
        advance(6);
        assertEquals(2, results.getFirst().rewards().size());
        assertNull(observer.openingMap());
    }

    @Test
    void onlyCoversRecognizedMapScreens() {
        use("Weathered Treasure Map");
        observer.opened(Component.empty(), 4, 27);
        assertNull(observer.openingMap());
        observer.reset();
        use("Weathered Treasure Map");
        observer.opened(Component.literal("\uE100\uA77D"), 4, 27);
        assertNull(observer.openingMap());
        use("Millennium Trove");
        observer.opened(Component.literal("\uE100\uA77C"), 4, 27);
        assertNull(observer.openingMap());
    }

    @Test
    void collectsChestBeforePlayerClaimsAndIgnoresPlayerSlots() {
        String source = "Weathered Treasure Map";
        use(source);
        observer.opened(Component.empty(), 4, 27);
        observer.slot(4, 54, ItemStack.EMPTY);
        var rewards = OpeningCatalog.find(source);
        observer.slot(4, 10, item(rewards.getFirst().name(), 2));
        observer.slot(4, 12, item(rewards.getLast().name(), 1));
        observer.slot(4, 30, item(rewards.getLast().name(), 1));
        observer.slot(4, 10, ItemStack.EMPTY);
        advance(10);
        assertEquals(1, results.size());
        assertEquals(2, results.getFirst().rewards().size());
        assertEquals(2, results.getFirst().rewards().getFirst().getCount());
    }

    @Test
    void unchangedRewardSlotsDoNotRestartTheQuietPeriodOrFinishAPartialMap() {
        use("Weathered Treasure Map");
        observer.opened(Component.literal("\uA77C"), 4, 27);
        observer.slot(4, 54, ItemStack.EMPTY);
        var packet = new ArrayList<>(java.util.Collections.nCopies(63, ItemStack.EMPTY));
        packet.set(10, item("Pet Kibble", 8));
        packet.set(12, item("Lesser Pet Candy", 1));
        observer.contents(4, packet);
        observer.slot(4, 3, ItemStack.EMPTY);
        advance(2);
        assertTrue(results.isEmpty());

        packet.set(13, item("Pet Kibble", 12));
        for (int tick = 0; tick < 6; tick++) {
            observer.contents(4, packet);
            observer.slot(4, 12, packet.get(12).copy());
            observer.advance();
        }
        assertEquals(1, results.size());
        assertEquals(3, results.getFirst().rewards().size());
    }

    @Test
    void newMenuOrWorldDiscardsRewardsFromThePreviousInteraction() {
        use("Weathered Treasure Map");
        observer.opened(Component.literal("\uA77C"), 4, 27);
        observer.slot(4, 54, ItemStack.EMPTY);
        observer.slot(4, 10, item("Pet Kibble", 8));
        observer.slot(4, 12, item("Lesser Pet Candy", 1));
        observer.opened(Component.literal("Chest"), 4, 27);
        observer.slot(4, 10, ItemStack.EMPTY);
        advance(10);
        assertFalse(observer.pending());
        assertTrue(results.isEmpty());

        use("Card Pack");
        observer.inventorySlot(0, ItemStack.EMPTY);
        observer.message(Component.literal("Card Pack: Rewards: 4 Alex Card"));
        var newPack = item("Card Pack", 1);
        observer.begin(new Object(), 0, newPack, slot -> slot == 0 ? newPack : ItemStack.EMPTY);
        advance(61);
        assertTrue(results.isEmpty());
    }

    @Test
    void ignoresIncompleteContractAndStaleBagRemoval() {
        var contract = item("Jeweller's Mining Contract", 1);
        contract.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                Component.literal("Right Click to Claim When Full"), Component.literal("Pays 12,500 gems"))));
        observer.begin(this, 0, contract, index -> index == 0 ? contract : ItemStack.EMPTY);
        observer.slot(0, 36, ItemStack.EMPTY);
        advance(61);
        assertTrue(results.isEmpty());
        var bag = item("Medium Bag of Shards", 1);
        bag.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                Component.literal("Contains 75,000 shards"))));
        observer.begin(this, 0, bag, index -> index == 0 ? bag : ItemStack.EMPTY);
        advance(20);
        observer.slot(0, 36, ItemStack.EMPTY);
        advance(61);
        assertTrue(results.isEmpty());
    }

    private void stackedTrove() {
        var stack = item("Millennium Trove", 3);
        observer.begin(this, 0, stack, index -> index == 0 ? stack : ItemStack.EMPTY);
    }

    @Test
    void stackedTroveCorrelatesNeighboringSlotUpdatesInEitherOrder() {
        for (boolean rewardFirst : List.of(true, false)) {
            stackedTrove();
            var reward = item("Greater Pet Candy", 5);
            if (rewardFirst) observer.slot(0, 10, reward);
            observer.advance();
            observer.slot(0, 36, item("Millennium Trove", 2));
            if (!rewardFirst) {
                observer.advance();
                observer.slot(0, 10, reward);
            }
            advance(6);
            assertEquals(5, results.getLast().rewards().getFirst().getCount());
        }
        assertEquals(2, results.size());
    }

    @Test
    void stackedTroveRejectsAmbiguousOrLateUpdates() {
        for (String reason : List.of("pickup", "late", "unrelated", "quantity", "stale")) {
            stackedTrove();
            if (reason.equals("stale")) advance(20);
            observer.slot(0, 36, item("Millennium Trove", 2));
            if (reason.equals("pickup")) observer.pickup();
            if (reason.equals("late")) advance(2);
            if (reason.equals("unrelated")) observer.slot(0, 11, item("Unrelated item", 1));
            observer.slot(0, 10, item("Greater Pet Candy", reason.equals("quantity") ? 7 : 5));
            advance(61);
            assertTrue(results.isEmpty(), reason);
        }
    }

    @Test
    void ignoresUnrelatedPickupAndStaleMenu() {
        String source = "Millennium Trove";
        use(source);
        observer.slot(0, 36, ItemStack.EMPTY);
        observer.pickup();
        observer.slot(0, 10, item(OpeningCatalog.find(source).getFirst().name(), 1));
        advance(61);
        assertTrue(results.isEmpty());
        use(source);
        observer.opened(Component.literal("Chest"), 7, 27);
        observer.slot(7, 10, item(OpeningCatalog.find(source).getFirst().name(), 1));
        advance(61);
        assertTrue(results.isEmpty());
    }

    @Test
    void normalizesPackLabels() {
        assertEquals("jeweller's mining contract", OpeningObserver.plain("§eJeweller’s  ᴍɪɴɪɴɢ ᴄᴏɴᴛʀᴀᴄᴛ"));
    }

    @Test
    void acceptsOnlyMatchingPayouts() {
        String source = "Jeweller's Mining Contract";
        assertTrue(OpeningObserver.matches(source, "12,500 gems"));
        assertFalse(OpeningObserver.matches(source, "12,500 shards"));
        assertFalse(OpeningObserver.matches(source, "12,500 gems chance"));
        assertFalse(OpeningObserver.matches(source, "0 gems"));
    }
}

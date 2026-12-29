package dev.jeremydevv.exilesplus.opening;

import dev.jeremydevv.exilesplus.opening.OpeningCatalog.Reward;
import dev.jeremydevv.exilesplus.opening.OpeningReel.Card;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Bind decorative cards separately from the authoritative server result. */
record OpeningCards(List<Card> rewards, List<Card> previews) {
    private static final Pattern AMOUNT = Pattern.compile("^([1-9][0-9,]*)\\s*[x×]?\\s+(.+)$");
    private static final List<String> TIERS = List.of("Hyper Rare", "Ultra Rare", "Rare", "Uncommon", "Common");

    static OpeningCards forResult(OpeningObserver.Result result) {
        List<Reward> pool = OpeningCatalog.find(result.source()).stream()
                .filter(entry -> !result.excluded().contains(entry)).toList();
        var winners = new ArrayList<Card>();
        for (ItemStack stack : rewardStacks(result)) {
            winners.add(new Card(displayStack(stack, pool), rarity(result.source(), pool, stack)));
        }
        for (String notice : result.payouts()) {
            Card award = fromNotice(result.source(), pool, notice);
            if (award != null) winners.add(award);
        }

        var previews = new ArrayList<Card>();
        if (result.source().endsWith("Mining Contract") || result.source().contains("Bag of ")) {
            // A signed contract already states its currency and amount, including quill changes.
            previews.addAll(winners);
        } else {
            for (var reward : pool) {
                previews.add(new Card(icon(reward, Math.max(1, reward.quantity())), reward.rarity()));
            }
            Collections.shuffle(previews);
        }
        return new OpeningCards(List.copyOf(winners), List.copyOf(previews));
    }

    // A single inventory delta can represent several identical draws. Resolve each tier
    // against a single card so a stacked model still identifies its rarity.
    static List<ItemStack> rewardStacks(OpeningObserver.Result result) {
        if (!result.source().endsWith("Card Pack")) return result.rewards();
        var draws = new ArrayList<ItemStack>();
        for (var stack : result.rewards()) {
            for (int i = 0; i < stack.getCount(); i++) draws.add(stack.copyWithCount(1));
        }
        return draws;
    }

    private static Card fromNotice(String source, List<Reward> pool, String notice) {
        String name = OpeningObserver.plain(notice);
        int quantity = 1;
        var amount = AMOUNT.matcher(name);
        if (amount.matches()) {
            try {
                quantity = Integer.parseInt(amount.group(1).replace(",", ""));
            } catch (NumberFormatException invalid) {
                return null;
            }
            name = amount.group(2);
        }
        for (var reward : pool) {
            if (OpeningObserver.plain(reward.name()).equals(name)) {
                String tier = uniqueTier(pool, name, quantity, null);
                // A card character comes in several rarities. A name-only award cannot select its artwork.
                var stack = icon(reward, quantity, tier.isEmpty() && source.endsWith("Card Pack") ? null : OpeningCatalog.model(reward));
                return new Card(stack, tier);
            }
        }
        if (source.endsWith("Mining Contract")) {
            Reward currency = switch (name) {
                case "gems" -> new Reward("Gems", quantity, "", "emerald");
                case "shards" -> new Reward("Shards", quantity, "", "amethyst_shard");
                case "mining xp" -> new Reward("Mining XP", quantity, "", "experience_bottle");
                default -> null;
            };
            if (currency != null) return new Card(icon(currency, quantity), "");
        }
        return null;
    }

    // Server stacks can retain a custom model even after a player declines or unloads the pack.
    private static ItemStack displayStack(ItemStack award, List<Reward> pool) {
        var model = award.get(DataComponents.ITEM_MODEL);
        if (model == null || !model.getNamespace().equals("nexo") || modelLoaded(model)) return award;
        for (var candidate : pool) {
            if (model.getPath().equals(OpeningCatalog.model(candidate))) {
                var display = icon(candidate, award.getCount(), null);
                display.set(DataComponents.CUSTOM_NAME, award.getHoverName());
                return display;
            }
        }
        var display = award.copy();
        var vanillaModel = new ItemStack(award.getItem()).get(DataComponents.ITEM_MODEL);
        if (vanillaModel != null) display.set(DataComponents.ITEM_MODEL, vanillaModel);
        else display.remove(DataComponents.ITEM_MODEL);
        return display;
    }

    private static boolean modelLoaded(Identifier model) {
        var definition = model.withPath("items/" + model.getPath() + ".json");
        return Minecraft.getInstance().getResourceManager().getResource(definition).isPresent();
    }

    private static ItemStack icon(Reward reward, int count) {
        return icon(reward, count, OpeningCatalog.model(reward));
    }

    private static ItemStack icon(Reward reward, int count, String model) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(reward.icon()));
        var stack = new ItemStack(item == null || item == Items.AIR ? Items.PAPER : item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(reward.name()));
        if (model != null) {
            var modelId = Identifier.fromNamespaceAndPath("nexo", model);
            if (modelLoaded(modelId)) {
                stack.set(DataComponents.ITEM_MODEL, modelId);
            }
        }
        return stack;
    }

    static String uniqueTier(List<Reward> pool, String plainName, int quantity, String model) {
        String found = "";
        for (var reward : pool) {
            boolean same = model == null ? OpeningObserver.plain(reward.name()).equals(plainName)
                    : model.equals(OpeningCatalog.model(reward));
            if (same && quantity >= reward.quantity() && quantity <= reward.maximum()) {
                if (!found.isEmpty() && !found.equals(reward.rarity())) return "";
                found = reward.rarity();
            }
        }
        return found;
    }

    private static String rarity(String source, List<Reward> pool, ItemStack stack) {
        String name = OpeningObserver.plain(stack.getHoverName().getString());
        var model = stack.get(DataComponents.ITEM_MODEL);
        if (model != null && model.getNamespace().equals("nexo")) {
            String tier = uniqueTier(pool, name, stack.getCount(), model.getPath());
            if (!tier.isEmpty()) return tier;
        }
        String tier = uniqueTier(pool, name, stack.getCount(), null);
        if (!tier.isEmpty() || source.endsWith("Treasure Map")) return tier;
        var lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (var line : lore.lines()) {
                String row = OpeningObserver.plain(line.getString());
                for (var tag : TIERS) {
                    if (row.equals(tag.toLowerCase(Locale.ROOT))) return tag;
                }
            }
        }
        return "";
    }
}

package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.opening.OpeningCatalog;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Resolve the server's item art from the loaded resource pack, with vanilla icons for offline use. */
final class ItemIcons {
    private static final Map<String, ItemStack> stacks = new HashMap<>();
    private static BlockStateModelSet modelSet;

    private ItemIcons() {}

    static int color(ItemCatalog.Entry entry) {
        return switch (entry.rarity()) {
            case "Uncommon" -> MINT;
            case "Rare" -> BLUE;
            case "Ultra Rare" -> 0xffd3a0eb;
            case "Hyper Rare" -> GOLD;
            default -> SILVER;
        };
    }

    private static String knownModel(ItemCatalog.Entry entry) {
        return OpeningCatalog.model(new OpeningCatalog.Reward(entry.name(), 1, entry.rarity(), "paper"));
    }

    static ItemCatalog.Entry fromStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var model = stack.get(DataComponents.ITEM_MODEL);
        if (model != null && model.getNamespace().equals("nexo")) {
            var entry = ItemCatalog.find(model.getPath());
            if (entry != null) return entry;
        }
        var name = stack.getHoverName().getString();
        var entry = ItemCatalog.find(name);
        // Several card rarities share one name. Match the actual pack model before opening a card.
        if (entry != null && entry.id().startsWith("setone-")) {
            if (model == null || !model.getNamespace().equals("nexo")) return null;
            for (var card : ItemCatalog.search(name)) {
                if (model.getPath().equals(knownModel(card))) return card;
            }
            return null;
        }
        return entry;
    }

    static void draw(GuiGraphicsExtractor graphics, ItemCatalog.Entry entry, int x, int y) {
        var client = Minecraft.getInstance();
        var models = client.getModelManager();
        if (models.getBlockStateModelSet() != modelSet) {
            stacks.clear();
            modelSet = models.getBlockStateModelSet();
        }
        var stack = stacks.get(entry.id());
        if (stack == null) {
            stack = create(entry, models);
            stacks.put(entry.id(), stack);
        }
        graphics.fakeItem(stack, x, y);
    }

    private static ItemStack create(ItemCatalog.Entry entry, ModelManager models) {
        var vanilla = Identifier.withDefaultNamespace(entry.minecraftId());
        var base = BuiltInRegistries.ITEM.getOptional(vanilla).orElse(Items.PAPER);
        var stack = new ItemStack(base);
        if (!entry.category().equals("Mine Block")) {
            String path = knownModel(entry);
            var model = Identifier.fromNamespaceAndPath("nexo", path == null ? entry.id() : path);
            // The baked model table is in memory and changes with the player's resource packs.
            if (models.getItemModel(model) != models.getItemModel(Identifier.withDefaultNamespace("missingno"))) {
                stack.set(DataComponents.ITEM_MODEL, model);
            }
        }
        return stack;
    }
}

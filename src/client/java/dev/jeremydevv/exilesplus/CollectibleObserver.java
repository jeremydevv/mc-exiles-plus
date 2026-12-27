package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Model;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import dev.jeremydevv.exilesplus.poi.CollectibleText;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

/** Reads only current MineBounds gameplay. No interaction is cancelled or sent by this observer. */
final class CollectibleObserver {
    private final GuideSession session;
    private final Collectibles book;
    private final CollectibleMatch match;
    private final Set<String> seen = new HashSet<>();
    private final Set<String> visible = new HashSet<>();
    private CollectibleText.Counts lastMenu;
    private int ticks;
    private int syncDeadline;
    private boolean readProgress;
    private String lastClaim;

    CollectibleObserver(GuideSession session) {
        this.session = session;
        book = session.collectibles();
        match = new CollectibleMatch(book);
    }

    void register() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world == session.level() && player == Minecraft.getInstance().player && book.ready())
                match.click(spot(entity.position()), ticks);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world == session.level() && player == Minecraft.getInstance().player && book.ready())
                match.click(spot(hit.getLocation()), ticks);
            return InteractionResult.PASS;
        });
        ClientReceiveMessageEvents.GAME.register(this::message);
        ClientReceiveMessageEvents.GAME_CANCELED.register(this::message);
    }

    void reset() {
        match.clear();
        seen.clear();
        visible.clear();
        lastMenu = null;
        lastClaim = null;
        syncDeadline = 0;
        readProgress = false;
        ticks = 0;
    }

    void requestSync() {
        lastMenu = null;
        syncDeadline = ticks + 200;
        readProgress = false;
    }

    Spot anchor(WikiPoi point) { return match.anchor(point); }

    private static Spot spot(Vec3 at) { return new Spot(at.x, at.y, at.z); }

    private void message(Component message, boolean overlay) {
        if (overlay || !session.active() || !book.ready()) return;
        var client = Minecraft.getInstance();
        if (client.level != session.level() || client.player == null || !book.matches(client.player.getUUID())) return;
        var signal = CollectibleText.message(message.getString());
        if (signal == CollectibleText.Claim.NONE) return;
        var target = match.message(spot(client.player.position()), ticks);
        if (target == null) return;
        var entry = target.resolve(book);
        if (entry != null && book.confirm(entry.id(), signal == CollectibleText.Claim.NEW))
            lastClaim = entry.name();
    }

    String tick(Minecraft client) {
        if (!book.ready()) return null;
        if (ticks++ % 5 == 0) scan(client);
        if (client.gui.screen() instanceof AbstractContainerScreen<?> menu
                && menu.getMenu() != client.player.inventoryMenu) {
            if (syncDeadline != 0) syncDeadline = ticks + 5;
            if (ticks % 5 == 1) readMenu(client, menu);
        } else {
            lastMenu = null;
            if (syncDeadline != 0 && ticks >= syncDeadline) {
                syncDeadline = 0;
                var title = readProgress ? syncSummary() : "No collectible totals read · Try opening a region in /collectibles";
                client.gui.hud.setOverlayMessage(Component.literal(title), false);
            }
        }
        String name = lastClaim;
        lastClaim = null;
        return name;
    }

    private static String model(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return model == null ? null : model.toString();
    }

    private static CollectibleKind kind(Entity entity) {
        if (entity instanceof Display.ItemDisplay item && item.itemRenderState() != null)
            return CollectibleKind.fromModel(model(item.itemRenderState().itemStack()));
        if (entity instanceof ArmorStand stand) {
            var head = CollectibleKind.fromModel(model(stand.getItemBySlot(EquipmentSlot.HEAD)));
            return head != null ? head : CollectibleKind.fromModel(model(stand.getItemBySlot(EquipmentSlot.MAINHAND)));
        }
        return null;
    }

    private void scan(Minecraft client) {
        var player = client.player;
        var area = player.getBoundingBox().inflate(10, 8, 10);
        var models = new ArrayList<Model>();
        var labels = new ArrayList<Spot>();
        for (var entity : client.level.getEntities(player, area, e -> e instanceof Display.TextDisplay
                || e instanceof Display.ItemDisplay || e instanceof ArmorStand)) {
            if (entity.isRemoved() || player.distanceToSqr(entity) > 100) continue;
            var at = spot(entity.position());
            if (entity instanceof Display.TextDisplay display) {
                var state = display.textRenderState();
                if (state != null && CollectibleText.claimed(state.text().getString())) labels.add(at);
                continue;
            }
            var kind = kind(entity);
            if (kind != null) models.add(new Model(kind, at));
            if (entity.hasCustomName() && CollectibleText.claimed(entity.getCustomName().getString())) labels.add(at);
        }
        match.models(models);
        visible.clear();
        for (var label : labels) {
            var target = match.label(label);
            if (target == null) continue;
            var entry = target.resolve(book);
            if (entry == null || !visible.add(entry.id()) || seen.contains(entry.id())) continue;
            if (book.confirm(entry.id(), false)) lastClaim = entry.name();
        }
        // Respect a manual undo while the same nameplate is still on screen.
        seen.clear();
        seen.addAll(visible);
    }

    private void readMenu(Minecraft client, AbstractContainerScreen<?> screen) {
        var title = screen.getTitle().getString();
        if (syncDeadline == 0 && !CollectibleText.possibleMenu(title)) return;
        var slots = new ArrayList<CollectibleText.SlotText>();
        for (var slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory() || slot.getItem().isEmpty()) continue;
            var stack = slot.getItem();
            var lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
            if (lore.isEmpty() && stack.getCustomName() == null && !stack.has(DataComponents.ITEM_NAME)) continue;
            slots.add(new CollectibleText.SlotText(stack.getHoverName().getString(), model(stack),
                    lore.stream().limit(24).map(Component::getString).toList()));
        }
        // A user-requested menu can have an entirely custom resource-pack title.
        var counts = CollectibleText.menu(syncDeadline != 0 && !CollectibleText.possibleMenu(title) ? "" : title, slots);
        if (counts.empty() || counts.equals(lastMenu)) return;
        lastMenu = counts;
        boolean changed = book.importCounts(counts.regions(), counts.kinds());
        if (syncDeadline != 0) readProgress = true;
        else if (changed) client.gui.hud.setOverlayMessage(Component.literal(syncSummary()), false);
    }

    private String syncSummary() {
        var all = CollectibleKind.Region.ALL;
        return "Collectibles synced · " + book.count(all) + "/" + all.total + " found";
    }
}

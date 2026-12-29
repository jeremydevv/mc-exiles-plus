package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.mixin.TextDisplayAccess;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

public final class MerchantUse {
    private MerchantUse() {}

    public static boolean block(Minecraft client) {
        if (!(client.hitResult instanceof EntityHitResult hit) || client.player == null
                || client.player.isSpectator() || client.player.isShiftKeyDown()
                || GuideRuntime.session == null || GuideRuntime.session.level() != client.level
                || !GuideRuntime.onMineBounds() || !merchant(hit.getEntity())) return false;
        client.gui.hud.setOverlayMessage(hint(client.options.keyShift, client.options.keyUse), false);
        return true;
    }

    static Component hint(KeyMapping sneak, KeyMapping use) {
        if (sneak.isUnbound() || use.isUnbound()) return Component.translatableWithFallback("exiles_plus.merchant.unbound",
                "Bind Sneak and Use Item in Controls to use the merchant");
        return Component.translatableWithFallback("exiles_plus.merchant.hint",
                "Hold %1$s and press %2$s to use the merchant",
                sneak.getTranslatedKeyMessage(), use.getTranslatedKeyMessage());
    }

    private static final int MAX_PARTS = 32;

    private static boolean merchant(Entity target) {
        if (!target.isAlive() || target instanceof Player) return false;
        if (!(target instanceof Interaction || target instanceof ArmorStand || target instanceof Mob
                || target instanceof Display.ItemDisplay)) return false;

        // ModelEngine attaches the visible parts to a common vehicle. Reject mixed groups.
        var root = target.getRootVehicle();
        var parts = root.getSelfAndPassengers().limit(MAX_PARTS + 1).toList();
        if (parts.size() > MAX_PARTS) return false;
        boolean found = false;
        for (var part : parts) {
            if (part instanceof Player || conflicting(part)) return false;
            found |= seller(part);
        }
        if (found) return true;
        if (target.hasCustomName() || !(target instanceof Interaction || target instanceof ArmorStand)) return false;

        // A detached floating label or display only counts beside an actual NPC hitbox.
        var bounds = target.getBoundingBox();
        var nearby = new ArrayList<Entity>();
        target.level().getEntities(EntityTypeTest.forClass(Entity.class),
                bounds.inflate(0.25, 0, 0.25).expandTowards(0, 1, 0),
                e -> e != target && (e instanceof Display || e instanceof ArmorStand || e instanceof Interaction)
                        && Math.abs(e.getX() - target.getX()) <= 0.4 && Math.abs(e.getZ() - target.getZ()) <= 0.4,
                nearby, MAX_PARTS + 1);
        if (nearby.size() > MAX_PARTS) return false;
        for (var part : nearby) {
            if (part.getRootVehicle() == root) continue;
            if (part instanceof Interaction || conflicting(part)) return false;
            if (model(part) != null && bankerModel(model(part))) found = true;
            if (part.getY() >= bounds.maxY - 0.5 && seller(part)) found = true;
        }
        return found;
    }

    private static boolean seller(Entity part) {
        return bankerModel(model(part)) || matches(label(part));
    }

    private static boolean conflicting(Entity part) {
        var model = model(part);
        if (model != null && model.getNamespace().equals("modelengine")
                && !model.getPath().startsWith("travelling_banker/")) return true;
        String name = normalized(label(part));
        return name.contains("rogue") || name.contains("black market") || name.contains("smiling")
                || (name.contains("banker") || name.contains("merchant")) && !matches(name);
    }

    private static Identifier model(Entity part) {
        if (part instanceof Display.ItemDisplay display && display.itemRenderState() != null)
            return display.itemRenderState().itemStack().get(DataComponents.ITEM_MODEL);
        if (part instanceof ArmorStand stand)
            return stand.getItemBySlot(EquipmentSlot.HEAD).get(DataComponents.ITEM_MODEL);
        return null;
    }

    static boolean bankerModel(Identifier model) {
        if (model == null || !model.getNamespace().equals("modelengine")) return false;
        return switch (model.getPath()) {
            case "travelling_banker/carriage", "travelling_banker/body2", "travelling_banker/group",
                    "travelling_banker/head", "travelling_banker/head2", "travelling_banker/leash",
                    "travelling_banker/left_wing", "travelling_banker/right_wing", "travelling_banker/leg",
                    "travelling_banker/tail" -> true;
            default -> false;
        };
    }

    private static String label(Entity part) {
        if (part instanceof Display.TextDisplay display && !display.isInvisible())
            return ((TextDisplayAccess) display).exilesPlus$text().getString();
        return part.hasCustomName() ? part.getCustomName().getString() : "";
    }

    private static String normalized(String name) {
        return ChatFormatting.stripFormatting(name).toLowerCase(Locale.ROOT);
    }

    static boolean matches(String name) {
        boolean found = false;
        for (String line : normalized(name).lines().toList()) {
            String text = line.strip();
            if (text.equals("merchant") || text.equals("travelling banker") || text.equals("traveling banker")) {
                if (found) return false;
                found = true;
            } else if (!text.isEmpty() && !text.equals("sell") && !text.equals("sell blocks")
                    && !text.equals("right-click to sell") && !text.equals("right click to sell")
                    && !text.equals("right-click") && !text.equals("right click")) return false;
        }
        return found;
    }
}

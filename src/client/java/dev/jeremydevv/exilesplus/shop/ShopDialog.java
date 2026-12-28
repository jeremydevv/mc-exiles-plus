package dev.jeremydevv.exilesplus.shop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import dev.jeremydevv.exilesplus.auction.AuctionText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.dialog.DialogControlSet;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.SimpleDialog;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;

/** Retains the server's dialog, amount bindings and original action throughout confirmation. */
public final class ShopDialog {
    private final List<String> context = new ArrayList<>();
    private final Map<ClickEvent, List<String>> surfaces = new HashMap<>();
    private final List<ActionButton> buttons;
    private final DialogControlSet controls;
    private ClickEvent pending;
    private String pendingWarning;
    private long deadline;

    public static ShopDialog create(Dialog dialog, DialogControlSet controls) {
        var data = dialog.common();
        if (shopTitle(data.title()) || data.externalTitle().stream().anyMatch(ShopDialog::shopTitle))
            return new ShopDialog(dialog, controls);
        for (var part : data.body()) {
            if (part instanceof PlainMessage text && layout(text.contents())
                    || part instanceof ItemBody item && item.description().stream().anyMatch(t -> layout(t.contents())))
                return new ShopDialog(dialog, controls);
        }
        return null;
    }

    private static boolean shopTitle(Component title) {
        return ChestShopContainer.shop(title.getString()) || ShopCheckout.plain(title.getString()).equals("chest shops")
                || layout(title);
    }

    private static boolean layout(Component source) {
        return source.visitUnbounded((style, text) -> style.getFont() instanceof FontDescription.Resource font
                && font.id().toString().equals("minebounds:chest_shop_dialog") ? Optional.of(true) : Optional.empty(),
                Style.EMPTY).isPresent();
    }

    private ShopDialog(Dialog dialog, DialogControlSet controls) {
        this.controls = controls;
        buttons = dialog instanceof MultiActionDialog multi ? multi.actions()
                : dialog instanceof SimpleDialog simple ? simple.mainActions() : List.of();
        read(dialog.common().title());
        dialog.common().externalTitle().ifPresent(this::read);
        for (var part : dialog.common().body()) {
            if (part instanceof PlainMessage text) read(text.contents());
            if (part instanceof ItemBody item) {
                context.add(item.item().create().getHoverName().getString());
                item.description().ifPresent(text -> read(text.contents()));
            }
        }
    }

    private void read(Component source) {
        StringBuilder line = new StringBuilder();
        source.visitWithoutResult((style, text) -> {
            String font = style.getFont() instanceof FontDescription.Resource f ? f.id().toString() : "";
            boolean layout = font.equals("minebounds:chest_shop_dialog");
            String value = layout || font.equals("nexo:shift") || font.equals("minebounds:bp_space") ? "" : AuctionText.display(text);
            if (!value.isBlank()) {
                context.add(value);
                line.append(text);
            }
            ClickEvent click = style.getClickEvent();
            if (click != null) {
                var entry = surfaces.computeIfAbsent(click, unused -> new ArrayList<>());
                if (!value.isBlank()) entry.add(value);
                if (style.getHoverEvent() instanceof HoverEvent.ShowText hover)
                    hover.value().getString().lines().map(AuctionText::display).forEach(entry::add);
                if (style.getHoverEvent() instanceof HoverEvent.ShowItem item)
                    entry.add(item.item().create().getHoverName().getString());
            }
            return Optional.empty();
        }, Style.EMPTY);
        line.toString().lines().map(AuctionText::display).forEach(context::add);
    }

    public boolean block(ClickEvent event) {
        var selected = new ArrayList<>(surfaces.getOrDefault(event, List.of()));
        for (var button : buttons) {
            if (controls.bindAction(button.action()).get().filter(event::equals).isPresent()) {
                selected.add(AuctionText.display(button.button().label()));
                button.button().tooltip().ifPresent(t -> t.getString().lines().map(AuctionText::display).forEach(selected::add));
            }
        }
        if (!ShopCheckout.buy(selected, context)) {
            pending = null;
            return false;
        }
        var offer = ShopOffer.read(selected, context);
        String warn = offer == null ? "Cannot verify this shop price" : offer.warning();
        long now = System.nanoTime();
        boolean override = ShopWarning.overrideHeld(Minecraft.getInstance());
        if (warn == null || (event.equals(pending) && warn.equals(pendingWarning)
                && deadline > now && override)) {
            pending = null;
            return false;
        }
        if (override) {
            pending = null;
            ShopWarning.show(warn, "Click normally first to review the offer");
            return true;
        }
        pending = event;
        pendingWarning = warn;
        deadline = now + 8_000_000_000L;
        ShopWarning.show(warn);
        return true;
    }
}

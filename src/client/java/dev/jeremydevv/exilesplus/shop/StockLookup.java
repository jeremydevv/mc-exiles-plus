package dev.jeremydevv.exilesplus.shop;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.phys.BlockHitResult;

/** Request the read-only market list at entry and when a player approaches a chest with an expired quote. */
public final class StockLookup {
    private static final Identifier EXIT = Identifier.fromNamespaceAndPath("stockmarket", "stocks_exit");
    private static ClientPacketListener session;
    private static long lastRequest;
    private static boolean background;
    private static boolean sending;

    private StockLookup() {}

    public static void tick(Minecraft client, boolean onServer) {
        var connection = onServer ? client.getConnection() : null;
        if (session != connection) {
            session = connection;
            lastRequest = 0;
            background = false;
        }
        if (connection == null || background || !StockPrices.hasAccess() || client.player == null || client.level == null
                || !client.player.isAlive() || client.gui.screen() != null || client.gui.overlay() != null
                || client.player.containerMenu != client.player.inventoryMenu) return;
        long now = System.nanoTime();
        if (lastRequest != 0 && (now - lastRequest < TimeUnit.SECONDS.toNanos(60)
                || !(client.hitResult instanceof BlockHitResult hit)
                || !(client.level.getBlockState(hit.getBlockPos()).getBlock() instanceof AbstractChestBlock))) return;
        lastRequest = now;
        background = true;
        sending = true;
        try {
            connection.sendCommand("stonks");
        } finally {
            sending = false;
        }
    }

    public static void outgoing(String command) {
        if (!sending && command.strip().equalsIgnoreCase("stonks")) background = false;
    }

    public static boolean receive(ClientPacketListener connection, Dialog dialog) {
        if (!(dialog instanceof NoticeDialog notice)
                || !(notice.action().action().orElse(null) instanceof CustomAll close) || !EXIT.equals(close.id())) return false;
        var lines = new ArrayList<String>();
        for (var part : dialog.common().body()) {
            if (part instanceof PlainMessage message) message.contents().getString().lines().forEach(lines::add);
        }
        StockPrices.observe("Stock Market", lines);
        // A delayed reply to our own request must never open over a later chest shop.
        boolean consume = session == connection && background;
        background = false;
        return consume;
    }
}

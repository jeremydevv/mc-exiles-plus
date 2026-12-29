package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.mixin.BossHealthOverlayAccess;
import dev.jeremydevv.exilesplus.mixin.TextDisplayAccess;
import dev.jeremydevv.exilesplus.mines.MineTimers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Reads the Architect menu and the signs a player encounters in the Exiles overworld. */
final class MineObservations {
    // Published location of the Wardenfall countdown board.
    private static final BlockPos MILLENNIUM_BOARD = new BlockPos(86, 122, 283);
    private static final BlockPos GEMOLOGIST = new BlockPos(71, 6, 700);
    private static final AABB BOARD_TEXT = new AABB(MILLENNIUM_BOARD).inflate(2, 3, 2);

    private AbstractContainerScreen<?> lastMenu;
    private final Map<Integer, List<String>> menuText = new HashMap<>();
    private List<List<String>> lastBoard = List.of();
    private List<String> lastSign = List.of();
    private List<String> lastOffer = List.of();
    private Set<String> hudRows = Set.of();
    private int cooldown;

    void reset() {
        lastMenu = null;
        menuText.clear();
        lastBoard = List.of();
        lastSign = List.of();
        lastOffer = List.of();
        hudRows = Set.of();
        cooldown = 0;
    }

    void tick(Minecraft client, MineTimers timers, boolean publicMap) {
        if (cooldown-- > 0) return;
        cooldown = 9;
        long now = System.currentTimeMillis();
        var rows = new LinkedHashSet<String>();
        var overlay = (BossHealthOverlayAccess) client.gui.hud.getBossOverlay();
        for (var bar : overlay.exilesPlus$events().values()) addRow(rows, bar.getName());
        var scoreboard = client.level.getScoreboard();
        var sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar != null) {
            for (var row : scoreboard.listPlayerScores(sidebar)) {
                if (!row.isHidden()) addRow(rows, PlayerTeam.formatNameForTeam(scoreboard.getPlayerTeam(row.owner()), row.ownerName()));
            }
        }
        observeRows(timers, rows, now);
        var menu = client.gui.screen() instanceof AbstractContainerScreen<?> container
                && container.getMenu() == client.player.containerMenu
                && container.getMenu() != client.player.inventoryMenu ? container : null;
        if (menu != lastMenu) {
            menuText.clear();
            lastMenu = menu;
        }
        if (menu != null) readSchedule(client, menu, timers, now);

        if (!publicMap) return;
        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && client.level.getBlockEntity(hit.getBlockPos()) instanceof SignBlockEntity sign) {
            var lines = signLines(client, sign);
            if (!lines.equals(lastSign)) timers.observeSign(lines, now);
            lastSign = lines;
        } else {
            lastSign = List.of();
        }
        readShimmerOffer(client, timers, now);
        if (!client.player.blockPosition().closerThan(MILLENNIUM_BOARD, 14)) {
            lastBoard = List.of();
            return;
        }
        // Boards may use either physical signs or stacked floating labels supplied by the server.
        var board = millenniumBoard(client);
        for (var lines : board) {
            if (!lastBoard.contains(lines) && timers.observeMillenniumBoard(lines, now)) break;
        }
        lastBoard = board;
    }

    private static void addRow(Set<String> rows, Component text) {
        String value = text.getString(257);
        if (!value.isBlank() && value.length() <= 256) rows.add(value);
    }

    void observeRows(MineTimers timers, Set<String> rows, long now) {
        for (String row : rows) {
            if (!hudRows.contains(row)) timers.observeSign(row.lines().toList(), now);
        }
        hudRows = rows;
    }

    // The official map locates the Gemologist at 71.4, 6, 700.6. Only read a sign
    // under the crosshair or a single visible text display in the cave.
    private void readShimmerOffer(Minecraft client, MineTimers timers, long now) {
        if (!client.player.blockPosition().closerThan(GEMOLOGIST, 16)) {
            lastOffer = List.of();
            return;
        }
        if (!lastSign.isEmpty() && !lastSign.equals(lastOffer) && timers.observeShimmerBoard(lastSign, now)) {
            lastOffer = lastSign;
            return;
        }
        var player = client.player;
        var displays = client.level.getEntities(player, player.getBoundingBox().inflate(10),
                entity -> entity instanceof Display.TextDisplay && !entity.isInvisible()
                        && player.distanceToSqr(entity) <= 100 && player.hasLineOfSight(entity)
                        && player.getLookAngle().dot(entity.position().subtract(player.getEyePosition()).normalize()) > 0.8);
        for (var entity : displays) {
            var lines = ((TextDisplayAccess) entity).exilesPlus$text().getString().lines().toList();
            if (lines.equals(lastOffer)) continue;
            if (timers.observeShimmerBoard(lines, now)) {
                lastOffer = lines;
                return;
            }
        }
    }

    private void readSchedule(Minecraft client, AbstractContainerScreen<?> menu, MineTimers timers, long now) {
        String title = menu.getTitle().getString().strip().toLowerCase(Locale.ROOT);
        boolean schedule = title.contains("elder mine schedule");
        for (var slot : menu.getMenu().slots) {
            if (slot.container == client.player.getInventory()) continue;
            var stack = slot.getItem();
            var lore = stack.get(DataComponents.LORE);
            if (stack.isEmpty() || lore == null) continue;
            String name = stack.getHoverName().getString().strip();
            if (!schedule && !name.equalsIgnoreCase("Elder Mine Schedule")) continue;
            var lines = new ArrayList<String>();
            lines.add(name);
            lore.lines().stream().limit(96).map(Component::getString).forEach(lines::add);
            if (!lines.equals(menuText.put(slot.index, lines))) {
                timers.observeItem(name, lines.subList(1, lines.size()), now);
            }
        }
    }

    private static List<String> signLines(Minecraft client, SignBlockEntity sign) {
        return sign.getText(sign.getSlotPlayerIsFacing(client.player)).getMessages(client.isTextFilteringEnabled())
                .stream().map(Component::getString).filter(s -> !s.isBlank()).toList();
    }

    private static List<List<String>> millenniumBoard(Minecraft client) {
        var boards = new ArrayList<List<String>>();
        var level = client.level;
        // Inspect only the small area around this documented board, and only while standing nearby.
        for (var pos : BlockPos.betweenClosed(MILLENNIUM_BOARD.offset(-1, -1, -1), MILLENNIUM_BOARD.offset(1, 2, 1))) {
            if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) boards.add(signLines(client, sign));
        }
        var labels = level.getEntities((Entity) null, BOARD_TEXT, entity -> entity instanceof Display.TextDisplay
                || entity instanceof ArmorStand && entity.isCustomNameVisible() && entity.hasCustomName());
        var columns = new java.util.LinkedHashMap<BlockPos, List<String>>();
        labels.stream().sorted(Comparator.<Entity>comparingDouble(Entity::getY).reversed()).limit(16).forEach(entity -> {
            Component text = entity instanceof Display.TextDisplay label ? ((TextDisplayAccess) label).exilesPlus$text() : entity.getCustomName();
            if (text == null) return;
            var column = BlockPos.containing(entity.getX(), 0, entity.getZ());
            var lines = columns.computeIfAbsent(column, ignored -> new ArrayList<>());
            text.getString().lines().filter(s -> !s.isBlank()).forEach(lines::add);
        });
        boards.addAll(columns.values());
        return boards;
    }
}

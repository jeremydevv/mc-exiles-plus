package dev.jeremydevv.exilesplus;

import java.util.Comparator;
import java.util.function.BiConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Read the objective, team decorations and fifteen rows the player's sidebar actually shows. */
public final class SidebarRows {
    private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparingInt(PlayerScoreEntry::value)
            .reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private SidebarRows() {}

    public static void visit(Scoreboard board, String player, BiConsumer<Component, Component> visitor) {
        var team = board.getPlayersTeam(player);
        var sidebar = team == null ? null : team.getColor().map(color -> board.getDisplayObjective(color.displaySlot())).orElse(null);
        if (sidebar == null) sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return;
        var format = sidebar.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        board.listPlayerScores(sidebar).stream().filter(row -> !row.isHidden()).sorted(ORDER).limit(15).forEach(row ->
                visitor.accept(PlayerTeam.formatNameForTeam(board.getPlayersTeam(row.owner()), row.ownerName()),
                        row.formatValue(format)));
    }
}

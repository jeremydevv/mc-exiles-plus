package dev.jeremydevv.exilesplus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SidebarRowsTest {
    @Test void followsTeamSidebarAndReadsOnlyVisibleDecoratedRows() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var board = new Scoreboard();
        var common = board.addObjective("common", ObjectiveCriteria.DUMMY, Component.empty(),
                ObjectiveCriteria.RenderType.INTEGER, false, null);
        var personal = board.addObjective("personal", ObjectiveCriteria.DUMMY, Component.empty(),
                ObjectiveCriteria.RenderType.INTEGER, false, null);
        board.setDisplayObjective(DisplaySlot.SIDEBAR, common);
        board.setDisplayObjective(DisplaySlot.TEAM_BLUE, personal);
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Default"), common).set(1);
        var players = board.addPlayerTeam("blue-group");
        players.setColor(Optional.of(TeamColor.BLUE));
        board.addPlayerToTeam("Viewer", players);
        var rowGroup = board.addPlayerTeam("currency-prefix");
        rowGroup.setPlayerPrefix(Component.literal("Your "));
        board.addPlayerToTeam("wallet-row", rowGroup);
        var wallet = board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("wallet-row"), personal);
        wallet.set(20);
        wallet.display(Component.literal("gems"));
        wallet.numberFormatOverride(new FixedFormat(Component.literal("1,250")));
        board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#hidden"), personal).set(99);
        for (int i = 0; i < 15; i++)
            board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("row" + i), personal).set(i);

        var rows = new ArrayList<String>();
        SidebarRows.visit(board, "Viewer", (label, value) -> rows.add(label.getString() + " " + value.getString()));
        assertEquals(15, rows.size());
        assertEquals("Your gems 1,250", rows.getFirst());
        assertFalse(rows.contains("row0 0"));
        rows.clear();
        SidebarRows.visit(board, "Other", (label, value) -> rows.add(label.getString()));
        assertEquals(List.of("Default"), rows);
    }
}

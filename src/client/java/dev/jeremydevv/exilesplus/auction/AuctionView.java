package dev.jeremydevv.exilesplus.auction;

import java.lang.ref.WeakReference;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import dev.jeremydevv.exilesplus.guide.MenuArt;

/** Client-only view preference. Paging uses only the current dialog's original server actions. */
final class AuctionView {
    private static boolean grid;
    private static WeakReference<AuctionScreen> lastPage = new WeakReference<>(null);
    private static long lastTurn;

    private AuctionView() {}

    static boolean eligible(AuctionCanvas canvas) {
        if (canvas.review().isPresent() || !canvas.actions().isEmpty()) return false;
        return canvas.tabs().stream().filter(AuctionCanvas.Entry::active)
                .map(AuctionBoard::controlLabel)
                .map(Component::getString)
                .anyMatch(name -> name.equals("Browse") || name.startsWith("My listings"));
    }

    static boolean grid(AuctionCanvas canvas) {
        return grid && eligible(canvas);
    }

    static Button toggle(AuctionScreen screen, AuctionCanvas canvas) {
        return new Toggle(screen, canvas);
    }

    private static final class Toggle extends Button {
        private final AuctionCanvas canvas;

        Toggle(AuctionScreen screen, AuctionCanvas canvas) {
            super(0, 0, 22, 20, Component.empty(), ignored -> {
                grid = !grid;
                screen.refreshView();
            }, DEFAULT_NARRATION);
            this.canvas = canvas;
            refreshLabel();
        }

        private void refreshLabel() {
            var label = Component.literal(grid(canvas) ? "Show rows" : "Show grid");
            if (!getMessage().equals(label)) {
                setMessage(label);
                setTooltip(Tooltip.create(label));
            }
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            refreshLabel();
            boolean cards = grid(canvas);
            int x = getX(), y = getY();
            g.fill(x, y, x + getWidth(), y + getHeight(), isHighlighted() ? MenuArt.HOT : MenuArt.PANEL);
            if (isHighlighted()) g.outline(x, y, getWidth(), getHeight(), MenuArt.GOLD);
            if (cards) {
                for (int i = 0; i < 3; i++) {
                    g.fill(x + 5, y + 5 + i * 4, x + 7, y + 7 + i * 4, MenuArt.GOLD);
                    g.fill(x + 9, y + 5 + i * 4, x + 17, y + 7 + i * 4, MenuArt.WHITE);
                }
            } else {
                for (int i = 0; i < 4; i++) {
                    int left = x + 6 + (i % 2) * 6, top = y + 5 + (i / 2) * 6;
                    g.fill(left, top, left + 4, top + 4, MenuArt.WHITE);
                }
            }
        }
    }

    static boolean wheel(AuctionScreen screen, AuctionCanvas canvas, double delta) {
        if (delta == 0 || !eligible(canvas) || canvas.pagination().isEmpty()) return false;
        if (canvas.tabs().stream().noneMatch(tab -> tab.active()
                && AuctionBoard.controlLabel(tab).getString().equals("Browse"))) return false;
        String target = delta < 0 ? "Next page" : "Previous page";
        for (var entry : canvas.pagination()) {
            if (entry.click() == null || !AuctionBoard.controlLabel(entry).getString().equalsIgnoreCase(target)) continue;
            long now = System.nanoTime();
            if (lastPage.get() == screen || now - lastTurn < 300_000_000L) return true;
            lastPage = new WeakReference<>(screen);
            lastTurn = now;
            screen.runAction(Optional.of(entry.click()));
            return true;
        }
        return false;
    }
}

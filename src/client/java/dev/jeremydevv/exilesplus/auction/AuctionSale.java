package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.guide.MenuArt;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/** Presents the inventory and price editor from the server's Sell tab. */
final class AuctionSale {
    private static final Pattern CHANGE = Pattern.compile("([+-])([0-9,]+)([km]?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT = Pattern.compile("[0-9][0-9,]*(?:\\.[0-9]+)?[kKmM]?");
    private static final Pattern LOWEST = Pattern.compile("(?i)^lowest listed:\\s*(.+)$");

    private AuctionSale() {}

    static boolean add(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width, AuctionBoard.Gems gems) {
        if (canvas.review().isPresent() || !canvas.actions().isEmpty() || canvas.tabs().stream().noneMatch(tab ->
                tab.active() && AuctionText.display(tab.title()).equalsIgnoreCase("Sell"))) return false;
        var controls = canvas.controls().stream().filter(entry -> !AuctionBoard.close(entry)).toList();
        var post = controls.stream().filter(entry -> label(entry).equalsIgnoreCase("Post")).findFirst();
        var amount = controls.stream().filter(entry -> AMOUNT.matcher(label(entry)).matches()).findFirst();
        var items = canvas.entries().stream().filter(e -> e.hover() instanceof HoverEvent.ShowItem).toList();
        if (post.isPresent() && amount.isPresent() && items.size() == 1) {
            tabs(screen, body, canvas, width);
            editor(screen, body, controls, items.getFirst(), post.get(), amount.get(), width, gems);
        } else if (controls.isEmpty()) {
            tabs(screen, body, canvas, width);
            inventory(screen, body, items.stream().filter(e -> e.click() != null).toList(), width);
        } else return false;
        String note = AuctionText.display(canvas.note());
        if (!note.isBlank()) body.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                Component.literal(note).withColor(MenuArt.MUTED), screen.getFont()).setMaxWidth(width));
        return true;
    }

    private static String label(AuctionCanvas.Entry entry) {
        return AuctionText.display(entry.title()).strip().replace('−', '-');
    }

    private static void tabs(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width) {
        var row = LinearLayout.horizontal().spacing(2);
        int available = width - (canvas.tabs().size() - 1) * 2;
        for (var tab : canvas.tabs()) {
            int w = Math.min(available / canvas.tabs().size(), screen.getFont().width(AuctionBoard.controlLabel(tab)) + 18);
            row.addChild(AuctionBoard.control(screen, tab, w, AuctionButton.Kind.TAB));
        }
        body.addChild(row);
    }

    private static void inventory(AuctionScreen screen, LinearLayout body, List<AuctionCanvas.Entry> items, int width) {
        var font = screen.getFont();
        body.addChild(new StringWidget(Component.literal(items.isEmpty() ? "No sellable items" : "Your inventory").withColor(MenuArt.WHITE), font));
        if (items.isEmpty()) return;
        int slotSize = Math.min(32, Math.max(22, (width - 8 * 2) / 9));
        int columns = Math.min(9, Math.max(1, (width + 2) / (slotSize + 2)));
        var grid = new GridLayout().spacing(2);
        for (int i = 0; i < items.size(); i++) {
            var entry = items.get(i);
            var stack = ((HoverEvent.ShowItem) entry.hover()).item().create();
            var slot = new Button(0, 0, slotSize, slotSize, stack.getHoverName(), b -> screen.runAction(Optional.of(entry.click())), java.util.function.Supplier::get) {
                @Override protected void extractContents(GuiGraphicsExtractor g) {
                    int x = getX(), y = getY(), s = getWidth();
                    g.fill(x, y, x + s, y + s, isHighlighted() ? MenuArt.HOT : MenuArt.PANEL);
                    g.outline(x, y, s, s, isHighlighted() ? MenuArt.GOLD : MenuArt.EDGE);
                    int inset = (s - 16) / 2;
                    g.item(stack, x + inset, y + inset);
                    g.itemDecorations(font, stack, x + inset, y + inset);
                    if (isHighlighted()) g.setTooltipForNextFrame(font, stack, g.mouseX(), g.mouseY());
                }
            };
            grid.addChild(slot, i / columns, i % columns);
        }
        body.addChild(grid);
    }

    private record Step(long value, String label, boolean increase, AuctionCanvas.Entry entry) {}

    private static Optional<Step> step(AuctionCanvas.Entry entry) {
        var match = CHANGE.matcher(label(entry));
        if (!match.matches()) return Optional.empty();
        String suffix = match.group(3).toLowerCase(Locale.ROOT);
        try {
            long value = Math.multiplyExact(Long.parseLong(match.group(2).replace(",", "")), switch (suffix) {
                case "k" -> 1_000L;
                case "m" -> 1_000_000L;
                default -> 1L;
            });
            return Optional.of(new Step(value, match.group(2) + suffix, match.group(1).equals("+"), entry));
        } catch (ArithmeticException | NumberFormatException invalid) {
            return Optional.empty();
        }
    }

    private static void editor(AuctionScreen screen, LinearLayout body, List<AuctionCanvas.Entry> controls,
                               AuctionCanvas.Entry item, AuctionCanvas.Entry post, AuctionCanvas.Entry amount,
                               int width, AuctionBoard.Gems gems) {
        var font = screen.getFont();
        var stack = ((HoverEvent.ShowItem) item.hover()).item().create();
        body.addChild(new StringWidget(width, 39, item.title(), font) {
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                int x = getX(), y = getY();
                g.fill(x, y, x + width, y + 39, MenuArt.ROW);
                g.fill(x + 3, y + 3, x + 36, y + 36, MenuArt.DARK);
                var pose = g.pose();
                pose.pushMatrix();
                pose.translate(x + 5, y + 5);
                pose.scale(1.8f, 1.8f);
                g.item(stack, 0, 0);
                g.itemDecorations(font, stack, 0, 0);
                pose.popMatrix();
                String name = AuctionText.display(item.title());
                g.text(font, font.plainSubstrByWidth(name, width - 50), x + 43, y + 8, MenuArt.WHITE, true);
                String details = AuctionText.display(item.detail());
                var lowest = LOWEST.matcher(details);
                if (lowest.matches()) {
                    String caption = "Lowest listed";
                    g.text(font, caption, x + 43, y + 22, MenuArt.MUTED, false);
                    int end = x + 43 + font.width(caption) + 19 + font.width(lowest.group(1));
                    gems.draw(g, font, lowest.group(1), end, y + 26, AuctionBoard.GEM_COLOR);
                } else g.text(font, font.plainSubstrByWidth(details, width - 50), x + 43, y + 22, MenuArt.MUTED, false);
                if (isHovered()) g.setTooltipForNextFrame(font, stack, g.mouseX(), g.mouseY());
            }
        });
        var price = new FrameLayout(width, 22);
        price.addChild(new StringWidget(Component.literal("Asking price").withColor(MenuArt.WHITE), font),
                s -> s.alignHorizontallyLeft().alignVerticallyMiddle());
        String value = label(amount);
        var priceValue = new Button(0, 0, Math.min(width / 2, font.width(value) + 24), 20, Component.literal(value),
                b -> screen.runAction(Optional.ofNullable(amount.click())), java.util.function.Supplier::get) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                gems.draw(g, font, value, getRight() - 3, getY() + 10, AuctionBoard.GEM_COLOR);
            }
        };
        priceValue.active = amount.click() != null;
        price.addChild(priceValue, s -> s.alignHorizontallyRight().alignVerticallyMiddle());
        body.addChild(price);
        var steps = new TreeMap<Long, List<Step>>();
        var other = new ArrayList<AuctionCanvas.Entry>();
        for (var entry : controls) {
            if (entry == post || entry == amount) continue;
            var step = step(entry);
            if (step.isPresent()) steps.computeIfAbsent(step.get().value(), ignored -> new ArrayList<>()).add(step.get());
            else other.add(entry);
        }
        var grid = new GridLayout().columnSpacing(4).rowSpacing(3);
        int columns = Math.max(1, width / 38), index = 0;
        for (var pair : steps.values()) {
            var column = LinearLayout.vertical().spacing(1);
            column.defaultCellSetting().alignHorizontallyCenter();
            column.addChild(new StringWidget(Component.literal(pair.getFirst().label()).withColor(MenuArt.MUTED), font));
            var adjust = LinearLayout.horizontal().spacing(1);
            pair.sort(java.util.Comparator.comparing(Step::increase));
            for (var step : pair) {
                var button = AuctionBoard.control(screen, step.entry(), 16, AuctionButton.Kind.CONTROL);
                button.setHeight(14);
                button.setMessage(Component.literal(step.increase() ? "+" : "−"));
                button.setTooltip(Tooltip.create(Component.literal((step.increase() ? "Increase by " : "Decrease by ") + step.label() + " gems")));
                adjust.addChild(button);
            }
            column.addChild(adjust);
            grid.addChild(column, index / columns, index % columns);
            index++;
        }
        if (!steps.isEmpty()) body.addChild(grid);
        var actions = new FrameLayout(width, 22);
        var links = LinearLayout.horizontal().spacing(4);
        for (var entry : other) {
            var button = AuctionBoard.control(screen, entry, Math.max(30, font.width(label(entry)) + 14), AuctionButton.Kind.CONTROL);
            button.setHeight(18);
            links.addChild(button);
        }
        actions.addChild(links, s -> s.alignHorizontallyLeft().alignVerticallyMiddle());
        actions.addChild(AuctionBoard.control(screen, post, 58, AuctionButton.Kind.PRIMARY),
                s -> s.alignHorizontallyRight().alignVerticallyMiddle());
        body.addChild(actions);
    }
}

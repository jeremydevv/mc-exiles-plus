package dev.jeremydevv.exilesplus.opening;

import dev.jeremydevv.exilesplus.GuideClient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.Arrays;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Correlates one use with a matching server reward menu or explicit award notice. */
public final class OpeningObserver {
    public record Result(String source, List<ItemStack> rewards, List<String> payouts, Set<OpeningCatalog.Reward> excluded) {}

    private static final Pattern AWARD = Pattern.compile(
            "(?:you (?:received|got|earned|were awarded)|reward[s]?:) +(.+?)[.!]?");
    private static final Pattern CARD_COUNT = Pattern.compile("([4-9]|10) cards[.]?");
    private static final Pattern CARD_AWARD = Pattern.compile("(?:([1-9]\\d*) ?[x×]? *)?(.+ card)");
    private static final Pattern MONEY = Pattern.compile(
            "(?:[1-9]\\d*|[1-9]\\d{0,2}(?:,\\d{3})+) (?:gems|shards|mining xp)");
    private final Consumer<Result> record;
    private final List<String> payouts = new ArrayList<>();
    private Object level;
    private LocalPlayer player;
    private String source;
    private int inventorySlot;
    private ItemStack original;
    private ItemStack offhandCard = ItemStack.EMPTY;
    private ItemStack[] before;
    private ItemStack[] after;
    private int expectedCards;
    private boolean excessCardNotices;
    private boolean dirty;
    private Set<OpeningCatalog.Reward> excluded;
    private List<ItemStack> direct = List.of();
    private boolean anonymous;
    private boolean redeemMenu;

    private boolean fixedAward;
    private int stableSince;
    private int openedAt;
    private int lastMainHandUse = -1;
    private int sourceChangeTick;
    private int gainTick;
    private boolean trove;
    private boolean consumed;
    private int deadline;
    private int ticks;
    private int menu = -1;
    private ItemStack[] slots;

    public OpeningObserver(Consumer<Result> record) {
        this.record = record;
    }

    public boolean pending() {
        return source != null;
    }

    public void reset() {
        source = null;
        original = null;
        offhandCard = ItemStack.EMPTY;
        before = null;
        after = null;
        expectedCards = 0;
        excessCardNotices = false;
        dirty = false;
        direct = List.of();
        level = null;
        player = null;
        menu = -1;
        redeemMenu = false;
        slots = null;
        consumed = false;
        lastMainHandUse = -1;
        fixedAward = false;
        payouts.clear();
    }

    public void use(Minecraft client, InteractionHand hand) {
        if (!GuideClient.onMineBounds() || client.player == null || client.level == null) return;
        if (pending() && !following(client)) reset();
        var stack = client.player.getItemInHand(hand);
        int index = hand == InteractionHand.OFF_HAND ? 40 : client.player.getInventory().getSelectedSlot();
        var inventory = client.player.getInventory();
        begin(client.level, index, stack, inventory::getItem);
        if (pending()) player = client.player;
    }

    void begin(Object world, int index, ItemStack stack, IntFunction<ItemStack> inventory) {
        String name = stack.isEmpty() ? null : sourceName(stack);
        if (OpeningCatalog.find(name).isEmpty()) {
            // Minecraft can try the offhand after the main hand on the same click.
            boolean secondaryHand = index == 40 && level == world && lastMainHandUse == ticks;
            if (pending() && !secondaryHand) reset();
            return;
        }
        if (name.equals(source) && level == world && index == inventorySlot && !consumed
                && ItemStack.matches(original, stack)) {
            if (index != 40) lastMainHandUse = ticks;
            return;
        }
        if (level == world) finish();
        else reset();
        lastMainHandUse = index == 40 ? -1 : ticks;
        level = world;
        source = name;
        trove = name.equals("Millennium Trove");
        sourceChangeTick = -1;
        gainTick = -1;
        inventorySlot = index;
        original = stack.copy();
        excluded = excludedRewards(name, original);
        before = new ItemStack[36];
        for (int i = 0; i < before.length; i++) before[i] = inventory.apply(i).copy();
        after = before.clone();
        openedAt = ticks;
        deadline = ticks + 60;
    }

    boolean following(Minecraft client) {
        return pending() && player != null && player == client.player && level == client.level
                && client.getConnection() == player.connection && GuideClient.onMineBounds();
    }

    public void tick(Minecraft client) {
        if (source == null) return;
        if (!following(client)) {
            reset();
            return;
        }
        if (menu >= 0 && client.player.containerMenu.containerId != menu) closed(menu);
        advance();
    }

    void advance() {
        ticks++;
        if (menu >= 0 && consumed && slots != null && ticks - stableSince >= 6 && ready()) {
            finish();
            return;
        }
        if (consumed && menu < 0 && dirty) {
            collectGains(false);
            dirty = false;
        }
        if (ticks >= deadline) {
            if (menu < 0) finish();
            else reset();
        }
    }

    /** A recognized redemption screen may be covered while its reward slots are still arriving. */
    public String openingMap() {
        if (menu < 0 || !source.endsWith("Treasure Map")) return null;
        return redeemMenu || !anonymous || consumed && ready() ? source : null;
    }

    public void opened(Component title, int containerId, int menuSlots) {
        if (source == null) return;
        if (slots != null) {
            // A second screen belongs to a new interaction, even if its container ID is reused.
            reset();
            return;
        }
        String text = plain(title.getString());
        String name = plain(source);
        // Nexo's glyphs font maps U+A77C to minebounds:gui/treasure/redeem_gui.png.
        redeemMenu = name.endsWith("treasure map") && title.getString().indexOf('\uA77C') >= 0;
        anonymous = !redeemMenu && text.isEmpty() && name.endsWith("treasure map")
                && model(original) != null && source.equals(OpeningCatalog.sourceByModel(model(original)));
        if (!redeemMenu && !anonymous && !text.equals(name) && !text.equals(name + " rewards")
                && !(name.endsWith("treasure map") && text.matches("treasure (?:map|chest|map rewards)"))) {
            reset();
            return;
        }
        if (menuSlots < 1 || menuSlots > 54 || menuSlots % 9 != 0) {
            reset();
            return;
        }
        slots = new ItemStack[menuSlots];
        Arrays.fill(slots, ItemStack.EMPTY);
        menu = containerId;
        deadline = ticks + 600;
    }

    public void contents(int containerId, List<ItemStack> items) {
        if (source == null) return;
        if (containerId == 0) {
            int index = playerMenuIndex();
            if (index >= items.size()) return;
            inventorySlot(inventorySlot, items.get(index));
            if (menu < 0 && items.size() >= 45) {
                for (int i = 0; i < before.length; i++) after[i] = items.get(i < 9 ? i + 36 : i);
                dirty = true;
                collectGains(true);
                dirty = false;
            }
        }
        if (menu < 0 || menu != containerId || items.size() != slots.length + 36) return;
        int offset = items.size() - 36;
        if (inventorySlot < 36) inventorySlot(inventorySlot, items.get(offset + (inventorySlot + 27) % 36));
        // The trailing 36 slots belong to the player, not the reward chest.
        for (int slot = 0; slot < offset; slot++) {
            var stack = items.get(slot);
            if (!ItemStack.matches(slots[slot], stack)) {
                slots[slot] = stack.copy();
                stableSince = ticks;
            }
        }
    }

    public void slot(int containerId, int index, ItemStack stack) {
        if (source == null) return;
        if (containerId == 0) {
            if (index >= 9 && index < 45) inventorySlot(index < 36 ? index : index - 36, stack);
            else if (index == 45) inventorySlot(40, stack);
            return;
        }
        if (menu < 0 || menu != containerId) return;
        if (inventorySlot < 36 && index == slots.length + (inventorySlot + 27) % 36) {
            inventorySlot(inventorySlot, stack);
        }
        if (index >= 0 && index < slots.length && !ItemStack.matches(slots[index], stack)) {
            if (consumed && stack.isEmpty() && matchesStack(source, slots[index]) && ready()) {
                finish();
                return;
            }
            slots[index] = stack.copy();
            stableSince = ticks;
        }
    }

    private int playerMenuIndex() {
        return inventorySlot == 40 ? 45 : inventorySlot + 36;
    }

    /** A world pickup can appear in the same inventory update as an opening. */
    public void pickup() {
        if (source != null && menu < 0) reset();
    }

    public void inventorySlot(int index, ItemStack stack) {
        if (source == null) return;
        if (trove && menu < 0 && index >= 0 && index < 36 && !ItemStack.matches(after[index], stack)) {
            if (index == inventorySlot) sourceChangeTick = ticks;
            else gainTick = ticks;
        }
        if (menu < 0 && index >= 0 && index < 36) {
            after[index] = stack;
            dirty = true;
        }
        if (index != inventorySlot) return;
        if (trove && index == 40) sourceChangeTick = ticks;
        if (index == 40 && menu < 0 && source.endsWith("Card Pack")) {
            offhandCard = ItemStack.EMPTY;
            dirty = true;
        }
        if (ItemStack.matches(original, stack)) {
            if (consumed) {
                consumed = false;
                fixedAward = false;
                direct = List.of();
            }
            return;
        }
        if (menu < 0 && source.endsWith("Card Pack") && original.getCount() == 1 && matchesStack(source, stack)) {
            // The first draw can replace the last pack without an intermediate empty slot.
            consumed = true;
            if (index == 40) offhandCard = stack.copy();
        } else if (menu < 0 && original.getCount() == 1 && !stack.isEmpty()
                && expectedCount(1) && matchesStack(source, stack) && (!trove || troveQuantity(stack))) {
            consumed = true;
            direct = List.of(stack.copy());
            deadline = ticks + 5;
        } else if (stack.isEmpty()) {
            consumed = original.getCount() == 1;
        } else if (stack.getItem() == original.getItem()
                && Objects.equals(original.get(DataComponents.ITEM_MODEL), stack.get(DataComponents.ITEM_MODEL))
                && source.equals(sourceName(stack))) {
            consumed = stack.getCount() == original.getCount() - 1;
        } else if (source.endsWith("Card Pack")) {
            consumed = false;
        }
        if (consumed && menu < 0 && ticks - openedAt <= 10 && fixedPayout(source, original) != null) {
            fixedAward = true;
        }
        if (consumed && menu < 0 && (completeNotices() || fixedAward)) {
            deadline = ticks + 5;
        }
    }

    private void collectGains(boolean fullSnapshot) {
        if (!consumed || menu >= 0 || !dirty) return;
        String name = plain(source);
        if (trove && !fullSnapshot) {
            if (original.getCount() > 1) direct = List.of();
            if (original.getCount() < 2 || sourceChangeTick < 0 || gainTick < 0
                    || Math.abs(sourceChangeTick - gainTick) > 1 || ticks - openedAt > 11) return;
            if (inventorySlot < 36 && !ItemStack.isSameItemSameComponents(original, after[inventorySlot])) return;
        }
        if (!trove && !fullSnapshot && !name.endsWith("card pack") && !name.endsWith("bundle")
                && !name.equals("assorted fruits")) return;
        direct = List.of();
        var gains = new ArrayList<ItemStack>();
        for (int i = 0; i < before.length; i++) {
            var stack = after[i];
            if (i == inventorySlot && (stack.isEmpty() || source.equals(sourceName(stack)))) continue;
            if (ItemStack.matches(before[i], stack)) continue;
            if (stack.isEmpty() || !matchesStack(source, stack)) return;
            int amount = stack.getCount();
            if (ItemStack.isSameItemSameComponents(before[i], stack)) amount -= before[i].getCount();
            else if (!before[i].isEmpty() && i != inventorySlot) return;
            if (amount <= 0) return;
            gains.add(stack.copyWithCount(amount));
        }
        if (!offhandCard.isEmpty()) gains.add(offhandCard);
        if (trove && gains.size() == 1 && !troveQuantity(gains.getFirst())) return;
        if (expectedCount(gains)) {
            direct = gains;
            deadline = ticks + 5;
        }
    }

    private static boolean troveQuantity(ItemStack gain) {
        String label = plain(gain.getHoverName().getString());
        String model = model(gain);
        for (var reward : OpeningCatalog.find("Millennium Trove")) {
            if (gain.getCount() < reward.quantity() || gain.getCount() > reward.maximum()) continue;
            if (label.equals(plain(reward.name())) || model != null && model.equals(OpeningCatalog.model(reward))) {
                return true;
            }
        }
        return false;
    }

    public void closed(int containerId) {
        if (menu < 0 || menu != containerId) return;
        menu = -1;
        deadline = ticks + 4;
    }

    public void message(Component message) {
        if (source == null) return;
        String text = plain(message.getString()).replaceFirst("^ꑕ +", "");
        String name = plain(source);
        if (name.endsWith("card pack")) {
            String prefix = "opened " + name + " - got ";
            if (!text.startsWith(prefix)) prefix = "opened card pack - got ";
            if (text.startsWith(prefix)) {
                var count = CARD_COUNT.matcher(text.substring(prefix.length()));
                if (!count.matches()) {
                    reset();
                    return;
                }
                int reported = Integer.parseInt(count.group(1));
                if (expectedCards != 0 && expectedCards != reported) {
                    reset();
                    return;
                }
                expectedCards = reported;
                dirty = true;
                if (consumed && menu < 0) deadline = ticks + (completeCardNotices() ? 5 : 60);
                return;
            }
        }
        String received = " and received ";
        if (name.contains("bag of ") && text.startsWith("you opened a ") && text.contains(name + received)) {
            String amount = text.substring(text.lastIndexOf(received) + received.length()).replaceFirst("[.]$", "");
            String currency = name.endsWith("shards") ? "shards" : "gems";
            String symbol = currency.equals("shards") ? "ꑝ" : "ꑛ";
            String value = amount.replaceFirst("^" + symbol, "") + " " + currency;
            if (amount.startsWith(symbol) && MONEY.matcher(value).matches()) {
                payouts.add(value);
                if (consumed) deadline = ticks + 5;
            }
            return;
        }
        String prefix = name + ": ";
        boolean tagged = text.startsWith(prefix);
        if (tagged) text = text.substring(prefix.length());
        var award = AWARD.matcher(text);
        if (!award.matches()) return;
        String value = award.group(1);
        String suffix = " from " + name;
        if (value.endsWith(suffix)) {
            tagged = true;
            value = value.substring(0, value.length() - suffix.length());
        }
        if (!tagged && !(MONEY.matcher(value).matches() && value.equals(fixedPayout(source, original)))) return;
        if (name.endsWith("card pack")) {
            var card = CARD_AWARD.matcher(value);
            if (!card.matches() || !matches(source, card.group(2))) return;
            String amount = card.group(1);
            int quantity = amount == null ? 1 : amount.length() > 2 ? 11 : Integer.parseInt(amount);
            if (payouts.size() + quantity > 10) {
                excessCardNotices = true;
            } else {
                for (int i = 0; i < quantity; i++) payouts.add(card.group(2));
            }
            dirty = true;
            if (menu < 0 && consumed && completeCardNotices()) deadline = ticks + 5;
            return;
        }
        if (!matches(source, value) && !(name.endsWith("mining contract") && MONEY.matcher(value).matches())) return;
        payouts.add(value);
        if (menu < 0 && consumed) deadline = ticks + 5;
    }

    private boolean completeNotices() {
        return source.endsWith("Card Pack") ? completeCardNotices() : !payouts.isEmpty();
    }

    private boolean completeCardNotices() {
        int count = expectedCards > 0 ? expectedCards : source.equals("Card Pack") ? 4 : 5;
        return !excessCardNotices && payouts.size() == count;
    }

    private boolean expectedCount(List<ItemStack> gains) {
        String name = plain(source);
        long count = gains.stream().mapToLong(ItemStack::getCount).sum();
        if (name.endsWith("card pack")) {
            return expectedCards > 0 ? count == expectedCards : completeCardNotices() && count == payouts.size();
        }
        if (name.endsWith("bundle")) return count >= 22 && count <= 26;
        if (name.equals("assorted fruits")) return count >= 8 && count <= 12;
        return expectedCount(gains.size());
    }

    private boolean expectedCount(int count) {
        String name = plain(source);
        if (name.endsWith("treasure map")) return count >= 2 && count <= 4;
        if (name.endsWith("bundle") || name.equals("assorted fruits") || name.endsWith("card pack")) return false;
        return count == 1;
    }

    private static boolean decoration(ItemStack stack) {
        String model = model(stack);
        return "empty".equals(model) || "invisible".equals(model);
    }

    private boolean ready() {
        if (slots == null) return false;

        var gains = new ArrayList<ItemStack>();
        for (var stack : slots) {
            if (stack.isEmpty() || decoration(stack)) continue;
            if (matchesStack(source, stack)) gains.add(stack);
            else if (anonymous || redeemMenu) return false;
        }
        return expectedCount(gains);
    }

    private void finish() {
        if (source == null) return;
        if (dirty) collectGains(false);
        var rewards = new ArrayList<ItemStack>();
        if (consumed && ready()) {
            for (var stack : slots) {
                if (!stack.isEmpty() && matchesStack(source, stack)) {
                    rewards.add(stack.copy());
                }
            }
        }
        if (source.endsWith("Card Pack")) {
            // Inventory preserves the model and lore. Chat is a fallback, never an extra draw.
            if (rewards.isEmpty()) rewards.addAll(direct);
            if (!completeCardNotices()) payouts.clear();
        } else if (rewards.isEmpty() && payouts.isEmpty()) {
            rewards.addAll(direct);
        }
        if (consumed && fixedAward && rewards.isEmpty() && payouts.isEmpty()) {
            String fixed = fixedPayout(source, original);
            if (fixed != null) payouts.add(fixed);
        }
        var result = new Result(source, List.copyOf(rewards),
                rewards.isEmpty() ? List.copyOf(payouts) : List.of(), excluded);
        boolean confirmed = consumed && (!rewards.isEmpty() || !payouts.isEmpty());
        reset();
        if (confirmed) record.accept(result);
    }

    private static String fixedPayout(String source, ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return null;
        String name = plain(source);
        boolean contract = name.endsWith("mining contract");
        if (!contract && !name.contains("bag of ")) return null;
        String payout = null;
        boolean complete = !contract;
        for (var line : lore.lines()) {
            String row = plain(line.getString());
            if (row.contains("unsigned") || row.contains("to sign")) return null;
            if (row.matches("[^a-z]*(?:ready to claim|completed|right[- ]click to claim(?: your rewards?)?)[!. ]*")
                    || row.matches("(?:progress|blocks mined)[: ]+100(?:\\.0+)?%")) complete = true;
            String value = row.replaceFirst("^[^a-z0-9]*(?:contains |pays (?:you )?|reward: )?", "")
                    .replaceFirst("[.!]$", "");
            if (!contract && value.matches("[1-9][0-9,]*")) {
                value += name.endsWith("gems") ? " gems" : " shards";
            }
            if (MONEY.matcher(value).matches() && (contract || matches(source, value))) {
                if (payout != null && !payout.equals(value)) return null;
                payout = value;
            }
        }
        return complete ? payout : null;
    }

    static Set<OpeningCatalog.Reward> excludedRewards(String source, ItemStack stack) {
        var lore = stack.get(DataComponents.LORE);
        if (lore == null || !plain(source).endsWith("treasure map")) return Set.of();
        var excluded = new HashSet<OpeningCatalog.Reward>();
        var candidates = OpeningCatalog.find(source);
        String tier = "";
        for (var line : lore.lines()) {
            String label = plain(line.getString()).replaceAll("^[^a-z]+|[^a-z]+$", "");
            if (List.of("common", "uncommon", "rare", "ultra rare").contains(label)) tier = label;
            var crossed = new StringBuilder();
            line.visitWithoutResult((style, part) -> {
                if (style.isStrikethrough()) crossed.append(part);
                return Optional.empty();
            }, Style.EMPTY);
            String row = plain(crossed.toString());
            if (row.isEmpty()) continue;
            for (var candidate : candidates) {
                String name = plain(candidate.name());
                String plural = name.replaceFirst("(bomb|pack|pouch|scryer)(?= |$)", "$1s");
                String pattern = "(?<![a-z])(?:([0-9]+) ?[x×]? ?)?(?:"
                        + Pattern.quote(name) + "|" + Pattern.quote(plural) + ")(?![a-z+])";
                var match = Pattern.compile(pattern).matcher(row);
                if (!match.find()) continue;
                String quantity = match.group(1);
                if (quantity != null && !quantity.equals(Integer.toString(candidate.quantity()))) continue;
                if (!tier.isEmpty() && !tier.equals(plain(candidate.rarity()))) continue;
                excluded.add(candidate);
            }
        }
        return Set.copyOf(excluded);
    }

    private static String sourceName(ItemStack stack) {
        String model = model(stack);
        String name = model == null ? null : OpeningCatalog.sourceByModel(model);
        return name != null ? name : OpeningCatalog.canonicalName(plain(stack.getHoverName().getString()));
    }

    private static String model(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return model != null && model.getNamespace().equals("nexo") ? model.getPath() : null;
    }

    private static boolean matchesStack(String source, ItemStack stack) {
        if (stack.isEmpty()) return false;
        String label = plain(stack.getHoverName().getString());
        String model = model(stack);
        if (model == null) return matches(source, label);
        for (var reward : OpeningCatalog.find(source)) {
            if (model.equals(OpeningCatalog.model(reward))) return true;
        }
        return matches(source, label);
    }

    static boolean matches(String source, String value) {
        String item = value.replaceFirst("^(?:[1-9]\\d* ?x ?|[1-9]\\d* )", "");
        return OpeningCatalog.find(source).stream().anyMatch(reward -> {
            String name = plain(reward.name());
            return name.equals(item) || MONEY.matcher(value).matches() && value.endsWith(" " + name);
        });
    }

    static String plain(String text) {
        String small = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
        var result = new StringBuilder();
        for (char c : text.toLowerCase(Locale.ROOT).replaceAll("§.|[\\p{Cf}\\p{Co}]", "").toCharArray()) {
            int index = small.indexOf(c);
            result.append(index < 0 ? c : (char) ('a' + index));
        }
        return result.toString().replace('’', '\'').replaceAll("\\s+", " ").strip();
    }
}

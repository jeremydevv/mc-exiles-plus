package dev.jeremydevv.exilesplus.shop;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** A buyer's quote, in whole gems per block. Only labeled amounts can establish the price. */
public record ShopOffer(String block, long each) {
    private static final String NUM = "([0-9]+(?:,[0-9]{3})*(?:\\.[0-9]+)?[kmb]?)";
    private static final String GEMS = "(?:gems?\\s*|[\\uA45B\\u445B]\\s*)?";
    private static final String END = "\\s*(?:gems?)?";
    private static final Pattern UNIT = Pattern.compile("^(?:buy price|unit price|price per (?:block|item)|price each|cost each|each)\\s*[:=]?\\s*"
            + GEMS + NUM + END + "(?:\\s*(?:each|per (?:block|item)))?$");
    private static final Pattern EACH = Pattern.compile("^(?:(?:buy|price|cost)\\s*[:=]?\\s*)?" + GEMS + NUM + END
            + "\\s*(?:each|/\\s*(?:block|item)|per (?:block|item))$");
    private static final Pattern TOTAL = Pattern.compile("^(?:total(?: (?:price|cost))?|cost|you pay)\\s*[:=]\\s*" + GEMS + NUM + END + "$");
    private static final Pattern COUNT = Pattern.compile("^(?:amount|qty|quantity|buying)\\s*[:=]\\s*" + NUM + "(?: blocks?)?$");
    private static final Pattern BUY_COUNT = Pattern.compile("^(?:buy|purchase) +x?" + NUM + "(?:x| blocks?| items?)?$");
    private static final Pattern PRICE = Pattern.compile("^price\\s*[:=]\\s*" + GEMS + NUM + END + "$");
    private static final Pattern FOR = Pattern.compile("^(?:buy|purchase)\\s+" + NUM + "(?:x| blocks?| items?)?\\s+for\\s+" + GEMS + NUM + END + "$");

    public static ShopOffer read(List<String> action, List<String> context) {
        var blocks = new HashSet<String>();
        var units = new HashSet<Long>();
        var totals = new HashSet<Long>();
        var counts = new HashSet<Long>();
        var prices = new HashSet<Long>();
        var lines = Stream.concat(action.stream(), context.stream()).flatMap(String::lines).toList();
        for (String raw : lines) {
            String line = raw.strip().replaceAll("(?i)§[0-9a-fk-orx]", "")
                    .replace('\u00a0', ' ').toLowerCase(Locale.ROOT).strip();
            String name = StockPrices.canonical(line.replaceFirst("^(?:block|item|product)\\s*:\\s*", ""));
            if (name != null) blocks.add(name);
            var bundle = FOR.matcher(line);
            if (bundle.matches()) {
                counts.add(number(bundle.group(1)));
                totals.add(number(bundle.group(2)));
            }
            collect(line, UNIT, units);
            collect(line, EACH, units);
            collect(line, TOTAL, totals);
            collect(line, COUNT, counts);
            collect(line, PRICE, prices);
        }
        for (String label : action) collect(label.strip().toLowerCase(Locale.ROOT), BUY_COUNT, counts);
        if (counts.equals(Set.of(1L))) totals.addAll(prices);
        if (blocks.size() != 1 || units.size() > 1 || totals.size() > 1 || counts.size() > 1) return null;
        if (units.contains(0L) || totals.contains(0L) || counts.contains(0L)) return null;
        if (!totals.isEmpty() && !counts.isEmpty()) {
            long total = totals.iterator().next(), count = counts.iterator().next();
            if (total % count != 0) return null;
            units.add(total / count);
        }
        if (units.size() != 1) return null;
        long each = units.iterator().next();
        return each > 0 && each <= 1_000_000_000L ? new ShopOffer(blocks.iterator().next(), each) : null;
    }

    private static void collect(String line, Pattern pattern, Set<Long> values) {
        var match = pattern.matcher(line);
        if (match.matches()) values.add(number(match.group(1)));
    }

    private static long number(String value) {
        char last = value.charAt(value.length() - 1);
        int power = switch (last) { case 'k' -> 3; case 'm' -> 6; case 'b' -> 9; default -> 0; };
        String digits = power == 0 ? value : value.substring(0, value.length() - 1);
        try {
            return new BigDecimal(digits.replace(",", "")).movePointRight(power).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return 0;
        }
    }

    public String warning() {
        var ref = StockPrices.lookup(block);
        if (ref == null) return "Cannot verify " + block + " price";
        if (each < 3L * ref.gems()) return null;
        return String.format(Locale.ROOT, "%s · %,d gems each\n%s · %d gems each", block, each, ref.label(), ref.gems());
    }
}

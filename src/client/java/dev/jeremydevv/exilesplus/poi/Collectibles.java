package dev.jeremydevv.exilesplus.poi;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import org.slf4j.LoggerFactory;

/** One local profile at a time. The client thread publishes snapshots to the serial settings worker. */
public final class Collectibles {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_FILE = 256_000;
    private static final int MAX_SAVED_PINS = 1024;
    // player() runs once per client tick. Retry only failed I/O, never a rejected snapshot.
    private static final int READ_RETRY_TICKS = 100;
    private static final List<Entry> BUNDLED = loadCatalog();

    private record Coordinate(String id, String name, String region, int x, int y, int z) {
        Entry entry() { return new Entry(id, name, region, x, y, z); }
    }

    /** The menu, HUD and route all share the same immutable point until the destination changes. */
    public record Entry(CollectibleKind kind, WikiPoi point) {
        public Entry(String id, String name, String region, int x, int y, int z) {
            this(CollectibleKind.fromKey(id.substring("collectible:".length(), id.lastIndexOf(':'))),
                    new WikiPoi(id, name, "collectible", "collectible", x, y, z, region + " collectible", ""));
            if (kind == null || !id.equals(kind.id(x, y, z)) || !region.equals(kind.region.title))
                throw new IllegalArgumentException("Invalid collectible");
        }
        public String id() { return point.id(); }
        public String name() { return point.name(); }
        public String region() { return kind.region.title; }
        public int x() { return (int) point.x(); }
        public int y() { return (int) point.y(); }
        public int z() { return (int) point.z(); }
        public double distanceSquared(double x, double y, double z) { return point.distanceSquared(x, y, z); }
    }

    public record Discovery(CollectibleKind kind, int x, int y, int z) {
        Entry entry() {
            String name = kind.title + " · " + x + ", " + z;
            return new Entry(kind.id(x, y, z), name, kind.region.title, x, y, z);
        }
    }
    private record Save(int version, List<String> found, List<Discovery> discoveries,
                        Map<Region, Integer> regions, Map<CollectibleKind, Integer> kinds, List<String> unverified) {
        static Save legacy(List<String> ids) { return new Save(1, ids, List.of(), Map.of(), Map.of(), List.of()); }
    }

    private final List<Entry> catalog;
    private final Path directory;
    private final Executor worker;
    private final Map<String, Entry> byId = new HashMap<>();
    private final Set<String> found = new TreeSet<>();
    // Old snapshots mixed direct confirmations with marks inferred from complete totals.
    private final Set<String> unverified = new TreeSet<>();
    private final List<Discovery> discoveries = new ArrayList<>();
    private final Map<Region, Integer> regionCounts = new EnumMap<>(Region.class);
    private final Map<CollectibleKind, Integer> kindCounts = new EnumMap<>(CollectibleKind.class);
    private List<Entry> entries;
    private volatile UUID player;
    private volatile boolean problem;
    private boolean ready;
    private long revision;
    private long countedRevision = -1;
    private final Map<Region, Integer> totals = new EnumMap<>(Region.class);
    private final Map<CollectibleKind, Integer> typeTotals = new EnumMap<>(CollectibleKind.class);
    private CompletableFuture<Save> loading;
    private int retryRead;

    public Collectibles(Path directory) { this(directory, Runnable::run); }

    public Collectibles(Path directory, Executor serialWorker) {
        this(directory, serialWorker, BUNDLED);
    }

    Collectibles(Path directory, Executor serialWorker, List<Entry> catalog) {
        this.catalog = List.copyOf(catalog);
        this.directory = directory;
        this.worker = serialWorker;
        clear();
    }

    private static List<Entry> loadCatalog() {
        try (var stream = Collectibles.class.getResourceAsStream("/assets/exiles_plus/data/collectibles.json")) {
            if (stream == null) throw new IOException("Missing collectibles");
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            var entries = new ArrayList<Entry>();
            var ids = new TreeSet<String>();
            for (var item : JSON.fromJson(reader, Coordinate[].class)) {
                if (!ids.add(item.id)) throw new IOException("Duplicate collectible");
                entries.add(item.entry());
            }
            return List.copyOf(entries);
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Cannot load collectibles", error);
        }
    }

    public List<Entry> entries() { return entries; }
    public Entry entry(String id) { return byId.get(id); }
    public boolean ready() { return ready && !problem; }
    public boolean problem() { return problem; }
    public boolean found(String id) {
        var entry = id == null ? null : byId.get(id);
        return id != null && (found.contains(id) || entry != null && complete(entry.kind()));
    }
    public long revision() { return revision; }
    public WikiPoi point(String id) {
        var entry = id == null ? null : byId.get(id);
        return entry == null ? null : entry.point;
    }
    public boolean matches(UUID id) { return id != null && id.equals(player); }

    private void clear() {
        found.clear();
        unverified.clear();
        discoveries.clear();
        regionCounts.clear();
        kindCounts.clear();
        byId.clear();
        entries = catalog;
        for (Entry entry : entries) {
            byId.put(entry.id(), entry);
        }
        ready = problem = false;
        revision++;
    }

    /** Also called with null on disconnect, so a menu can never edit the previous account. */
    public void player(UUID id) {
        if (!Objects.equals(player, id)) {
            player = id;
            clear();
            retryRead = 0;
            loading = id == null ? null : load(id, false);
        } else if (retryRead > 0 && --retryRead == 0) {
            loading = load(id, true);
        }
        if (loading == null || !loading.isDone()) return;
        try {
            Save saved = loading.join();
            if (saved.version != 1 || saved.found.size() > MAX_SAVED_PINS || saved.discoveries.size() > MAX_SAVED_PINS)
                throw new IllegalArgumentException("Unsupported progress data");
            Map<String, String> aliases = restoreLocations(saved);
            for (var key : saved.found) found.add(aliases.getOrDefault(key, key));
            saved.regions.forEach((r, count) -> regionCounts.put(r, checked(count, r.total)));
            saved.kinds.forEach((k, count) -> kindCounts.put(k, checked(count, k.total)));
            if (saved.unverified == null) unverified.addAll(found);
            else {
                if (!saved.found.containsAll(saved.unverified)) throw new IllegalArgumentException("Invalid legacy marks");
                for (var key : saved.unverified) unverified.add(aliases.getOrDefault(key, key));
            }
            reconcile(Set.copyOf(regionCounts.keySet()), Set.copyOf(kindCounts.keySet()));
            ready = true;
            problem = false;
            revision++;
        } catch (RuntimeException invalid) {
            clear();
            problem = true;
            if (invalid instanceof CompletionException failure && failure.getCause() instanceof UncheckedIOException) {
                retryRead = READ_RETRY_TICKS;
            }
            LoggerFactory.getLogger("exiles_plus").warn("Cannot read collectible progress. Preserving original file.");
        } finally {
            loading = null;
        }
    }

    // Match against the catalog alone. A nearby match must be unique in both directions,
    // including exact matches, so two local pins can never silently become one.
    private Map<String, String> restoreLocations(Save saved) {
        var local = new LinkedHashMap<String, Discovery>();
        for (var d : saved.discoveries) {
            if (!valid(d)) throw new IllegalArgumentException("Invalid location");
            local.put(d.kind.id(d.x, d.y, d.z), d);
        }
        for (var key : saved.found) {
            if (!key.startsWith("collectible:") || key.length() > 128)
                throw new IllegalArgumentException("Invalid collectible ID");
            if (!local.containsKey(key)) {
                var location = markedLocation(key);
                if (location != null) local.put(key, location);
            }
        }
        var candidates = new HashMap<String, String>();
        var claims = new HashMap<String, Integer>();
        for (var item : local.entrySet()) {
            var d = item.getValue();
            if (byId.containsKey(item.getKey())) continue;
            var matches = new ArrayList<String>();
            for (var pin : catalog) {
                if (pin.kind != d.kind || pin.distanceSquared(d.x, d.y, d.z) > 4) continue;
                claims.merge(pin.id(), 1, Integer::sum);
                matches.add(pin.id());
            }
            if (matches.size() == 1) candidates.put(item.getKey(), matches.getFirst());
        }
        var aliases = new HashMap<String, String>();
        for (var item : local.entrySet()) {
            String key = item.getKey();
            if (byId.containsKey(key)) {
                // Keep evidence for two distinct saved pins even if the exact one is later unchecked.
                if (claims.containsKey(key)) discoveries.add(item.getValue());
                continue;
            }
            String match = candidates.get(key);
            if (match != null && claims.get(match) == 1 && !local.containsKey(match)) {
                aliases.put(key, match);
            } else {
                add(item.getValue());
            }
        }
        if (discoveries.size() > MAX_SAVED_PINS) throw new IllegalArgumentException("Too many local locations");
        return aliases;
    }

    // Preserve marked locations outside the catalog. Unrecognized IDs remain opaque.
    private static Discovery markedLocation(String key) {
        int separator = key.lastIndexOf(':');
        if (separator <= "collectible:".length()) return null;
        var kind = CollectibleKind.fromKey(key.substring("collectible:".length(), separator));
        if (kind == null) return null;
        var coords = key.substring(separator + 1).split(",", -1);
        if (coords.length != 3) return null;
        try {
            var location = new Discovery(kind, Integer.parseInt(coords[0]), Integer.parseInt(coords[1]),
                    Integer.parseInt(coords[2]));
            return valid(location) && key.equals(kind.id(location.x, location.y, location.z)) ? location : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static int checked(int count, int total) {
        if (count < 0 || count > total) throw new IllegalArgumentException("Invalid total");
        return count;
    }

    private CompletableFuture<Save> load(UUID id, boolean retry) {
        return CompletableFuture.supplyAsync(() -> read(directory.resolve(id + ".json"), retry), worker);
    }

    private static Save read(Path file, boolean retry) {
        try {
            var data = JsonParser.parseString(LocalFiles.read(file, MAX_FILE));
            if (data.isJsonArray()) {
                var ids = new ArrayList<String>();
                for (var value : data.getAsJsonArray()) {
                    if (!value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Bad ID");
                    ids.add(value.getAsString());
                }
                return Save.legacy(ids);
            }
            return JSON.fromJson(data, Save.class);
        } catch (NoSuchFileException missing) {
            // An absent new profile is valid. A failed read followed by a missing file
            // is ambiguous, so keep waiting instead of creating a replacement.
            if (retry) throw new UncheckedIOException(missing);
            return Save.legacy(List.of());
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void save() {
        revision++;
        UUID owner = player;
        var state = new Save(1, List.copyOf(found), List.copyOf(discoveries),
                Map.copyOf(regionCounts), Map.copyOf(kindCounts), List.copyOf(unverified));
        worker.execute(() -> {
            try {
                LocalFiles.replace(directory.resolve(owner + ".json"), JSON.toJson(state) + "\n");
            } catch (IOException | RuntimeException error) {
                if (matches(owner)) problem = true;
                LoggerFactory.getLogger("exiles_plus").warn("Cannot save collectible progress");
            }
        });
    }

    private Entry add(Discovery d) {
        var entry = d.entry();
        if (byId.containsKey(entry.id())) throw new IllegalArgumentException("Duplicate discovery");
        byId.put(entry.id(), entry);
        discoveries.add(d);
        var expanded = new ArrayList<>(entries);
        expanded.add(entry);
        entries = List.copyOf(expanded);
        return entry;
    }

    private static boolean valid(Discovery d) {
        return d != null && d.kind != null && Math.abs((long) d.x) <= 30_000_000
                && Math.abs((long) d.z) <= 30_000_000 && Math.abs((long) d.y) <= 2048;
    }

    /** Learn a previously unmapped location only from a positively identified in-world collectible. */
    public Entry discover(Discovery d) {
        if (!ready() || !valid(d)) return null;
        var exact = byId.get(d.kind.id(d.x, d.y, d.z));
        if (exact != null) return exact;
        Entry nearby = null;
        int known = 0;
        for (var item : entries) {
            if (item.kind() != d.kind) continue;
            if (item.distanceSquared(d.x, d.y, d.z) <= 4) {
                if (nearby != null) return null;
                nearby = item;
            }
            known++;
        }
        if (nearby != null) return nearby;
        if (known >= d.kind.total || discoveries.size() >= MAX_SAVED_PINS) return null;
        var entry = add(d);
        save();
        return entry;
    }

    public void toggle(String id) {
        if (!ready() || !byId.containsKey(id)) return;
        unverified.remove(id);
        if (!found(id)) found.add(id);
        else {
            found.remove(id);
            var kind = byId.get(id).kind();
            // Preserve the other inferred pins until a lower server count contradicts them.
            if (complete(kind)) {
                boolean wholeRegion = regionCounts.getOrDefault(kind.region, 0) == kind.region.total;
                for (var sibling : entries) {
                    if (sibling.id().equals(id)) continue;
                    if (sibling.kind != kind && !(wholeRegion && sibling.kind.region == kind.region)) continue;
                    if (found.add(sibling.id())) unverified.add(sibling.id());
                }
                kindCounts.put(kind, kind.total - 1);
                if (wholeRegion) regionCounts.put(kind.region, kind.region.total - 1);
            }
        }
        save();
    }

    public boolean confirm(String id, boolean newlyCollected) {
        if (!ready() || !byId.containsKey(id)) return false;
        boolean already = found(id);
        if (found.contains(id) && !unverified.remove(id)) return false;
        found.add(id);
        if (already) {
            save();
            return false;
        }
        if (newlyCollected) {
            var kind = byId.get(id).kind();
            kindCounts.computeIfPresent(kind, (key, count) -> Math.min(key.total, count + 1));
            regionCounts.computeIfPresent(kind.region, (key, count) -> Math.min(key.total, count + 1));
        }
        save();
        return true;
    }

    private boolean complete(CollectibleKind kind) {
        return regionCounts.getOrDefault(kind.region, 0) == kind.region.total
                || kindCounts.getOrDefault(kind, 0) == kind.total;
    }

    // A smaller server count disproves a previous full-set inference. Never choose
    // arbitrary survivors from a legacy group whose individual provenance is unknown.
    private boolean reconcile(Set<Region> regions, Set<CollectibleKind> kinds) {
        boolean changed = false;
        for (var region : regions) {
            int count = regionCounts.get(region);
            int subtotal = 0;
            for (var kind : CollectibleKind.values()) {
                if (kind.region == region) subtotal += kindCounts.getOrDefault(kind, 0);
            }
            if (count == region.total || subtotal > count) {
                changed |= kindCounts.keySet().removeIf(kind -> kind.region == region && !kinds.contains(kind));
            }
            changed |= discardContradictedMarks(region, null, count);
        }
        for (var kind : kinds) {
            var count = kindCounts.get(kind);
            if (count == null) continue;
            // The region and type pages report separate totals. Only lower a region
            // when its complete-set inference or preserved inferred pins were disproved.
            boolean revoked = discardContradictedMarks(kind.region, kind, count);
            changed |= revoked;
            int parent = regionCounts.getOrDefault(kind.region, 0);
            int maximum = kind.region.total - kind.total + count;
            if (parent > maximum && (parent == kind.region.total || revoked)) {
                regionCounts.remove(kind.region);
                changed = true;
            }
        }
        return changed;
    }

    private boolean discardContradictedMarks(Region region, CollectibleKind kind, int count) {
        var candidates = new ArrayList<String>();
        int marked = 0;
        for (var entry : entries) {
            if (entry.kind.region != region || kind != null && entry.kind != kind || !found.contains(entry.id())) continue;
            marked++;
            if (unverified.contains(entry.id())) candidates.add(entry.id());
        }
        if (marked <= count || candidates.isEmpty()) return false;
        unverified.removeAll(candidates);
        return found.removeAll(candidates);
    }

    /** Only a complete set identifies its members. A partial menu count never picks individual pins. */
    public boolean importCounts(Map<Region, Integer> regions, Map<CollectibleKind, Integer> kinds) {
        if (!ready()) return false;
        boolean changed = false;
        var updatedRegions = EnumSet.noneOf(Region.class);
        var updatedKinds = EnumSet.noneOf(CollectibleKind.class);
        for (var item : regions.entrySet()) {
            var region = item.getKey();
            int count = item.getValue();
            if (region == Region.ALL || count < 0 || count > region.total) continue;
            updatedRegions.add(region);
            if (!Objects.equals(regionCounts.put(region, count), count)) changed = true;
        }
        for (var item : kinds.entrySet()) {
            var kind = item.getKey();
            int count = item.getValue();
            if (count < 0 || count > kind.total) continue;
            updatedKinds.add(kind);
            if (!Objects.equals(kindCounts.put(kind, count), count)) changed = true;
        }
        changed |= reconcile(updatedRegions, updatedKinds);
        if (changed) save();
        return changed;
    }

    public int count(CollectibleKind kind) {
        count(kind.region);
        return typeTotals.get(kind);
    }

    public int count(Region region) {
        if (countedRevision != revision) {
            var pins = new EnumMap<CollectibleKind, Integer>(CollectibleKind.class);
            for (var entry : entries) if (found(entry.id())) pins.merge(entry.kind, 1, Integer::sum);
            totals.clear();
            for (var kind : CollectibleKind.values()) {
                int n = Math.max(pins.getOrDefault(kind, 0), kindCounts.getOrDefault(kind, 0));
                int value = complete(kind) ? kind.total : Math.min(kind.total, n);
                typeTotals.put(kind, value);
                totals.merge(kind.region, value, Integer::sum);
            }
            int all = 0;
            for (var r : Region.values()) {
                if (r == Region.ALL) continue;
                int n = Math.max(totals.getOrDefault(r, 0), regionCounts.getOrDefault(r, 0));
                totals.put(r, n);
                all += n;
            }
            totals.put(Region.ALL, all);
            countedRevision = revision;
        }
        return totals.get(region);
    }
}

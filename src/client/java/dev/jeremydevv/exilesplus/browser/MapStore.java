package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.WikiMapData;
import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/** Keep a last-good terrain file across launches. A versioned filename change triggers one transfer. */
final class MapStore {
    private static final int FORMAT = 0x45584d31;
    private static final int LIMIT = 4_000_000;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile MapGround current;
    private volatile boolean cacheChecked;
    private volatile long retry;
    private volatile boolean failed;

    MapGround current() { return current; }
    boolean failed() { return failed; }

    void update(Path game, boolean fetchingIndex) {
        if (busy.get()) return;
        var known = WikiMapData.currentGround();
        if (current != null && current.grid.equals(known)) {
            failed = false;
            return;
        }
        if (cacheChecked && fetchingIndex && known == null) return;
        if (retry != 0 && System.nanoTime() - retry < 0) return;
        if (!busy.compareAndSet(false, true)) return;
        Thread.ofVirtual().name("Exiles+ terrain").start(() -> {
            try {
                Path cache = game.resolve("exiles-plus/cache/terrain.bin");
                if (!cacheChecked) {
                    cacheChecked = true;
                    if (Files.isRegularFile(cache)) {
                        try { current = read(cache); }
                        catch (IOException invalid) { /* Refresh from the official map. */ }
                    }
                }
                if (fetchingIndex && WikiMapData.currentGround() == null) return;
                Ground revision = WikiMapData.discoverGround();
                if (current != null && current.grid.equals(revision)) { failed = false; return; }
                byte[] compressed = WikiMapData.terrain(revision);
                MapGround replacement = MapGround.decode(revision, compressed);
                // An index refresh can supersede this transfer while the old revision is decoding.
                if (!revision.equals(WikiMapData.currentGround())) return;
                current = replacement;
                failed = false;
                try { save(cache, revision, compressed); }
                catch (IOException unavailable) { /* A read-only game directory can still draw the map. */ }
            } catch (IOException | InterruptedException | RuntimeException error) {
                if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                failed = true;
                retry = System.nanoTime() + Duration.ofMinutes(1).toNanos();
            } finally { busy.set(false); }
        });
    }

    static void save(Path file, Ground grid, byte[] compressed) throws IOException {
        if (compressed.length > LIMIT) throw new IOException("Terrain file too large");
        Files.createDirectories(file.getParent());
        var temp = Files.createTempFile(file.getParent(), "terrain-", ".part");
        try {
            try (var out = new DataOutputStream(Files.newOutputStream(temp))) {
                out.writeInt(FORMAT);
                out.writeUTF(grid.file());
                out.writeInt(grid.columns());
                out.writeInt(grid.rows());
                out.writeInt(grid.x());
                out.writeInt(grid.z());
                out.write(compressed);
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temp); }
    }

    static MapGround read(Path file) throws IOException {
        try (var in = new DataInputStream(Files.newInputStream(file))) {
            if (in.readInt() != FORMAT) throw new IOException("Invalid map cache");
            Ground grid;
            try {
                grid = new Ground(in.readUTF(), in.readInt(), in.readInt(), in.readInt(), in.readInt());
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Invalid terrain cache metadata", invalid);
            }
            byte[] bytes = in.readNBytes(LIMIT + 1);
            if (bytes.length > LIMIT) throw new IOException("Terrain file too large");
            return MapGround.decode(grid, bytes);
        }
    }
}

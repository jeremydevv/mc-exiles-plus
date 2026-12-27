package dev.jeremydevv.exilesplus.poi;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import org.slf4j.LoggerFactory;

/** The client drives the clock. One worker owns downloads and disk I/O, with no idle refresh timer. */
public final class PoiRepository implements AutoCloseable {
    public static final long INTERVAL = Duration.ofMinutes(15).toNanos();
    private static final long RETRY = Duration.ofMinutes(1).toNanos();
    private static final Gson JSON = new Gson();
    private final Path cache;
    private final Executor worker;
    private volatile Source source;
    private final LongSupplier clock;
    private volatile View view = new View(PoiCatalog.EMPTY, Status.IDLE, 0);
    private volatile boolean closed;
    private volatile long next;
    private boolean started;

    public enum Status { IDLE, LOADING, READY, OFFLINE }
    public record View(PoiCatalog catalog, Status status, long updatedAt) { }
    @FunctionalInterface
    public interface Source { PoiCatalog load() throws IOException, InterruptedException; }

    public PoiRepository(Path cache, Executor worker) {
        this(cache, worker, WikiMapData::fetch, System::nanoTime);
    }

    PoiRepository(Path cache, Executor worker, Source source, LongSupplier clock) {
        this.cache = cache;
        this.worker = worker;
        this.source = source;
        this.clock = clock;
    }

    public View view() { return view; }

    /** Adopt the new parser for the next refresh without discarding the current snapshot. */
    public void useSource(Source source) { this.source = java.util.Objects.requireNonNull(source); }

    /** Called on client ticks when on MineBounds or in the guide. */
    public void updateIfDue() {
        if (!started || clock.getAsLong() - next >= 0) refresh();
    }

    public void refresh() {
        if (closed || view.status == Status.LOADING) return;
        boolean first = !started;
        started = true;
        view = new View(view.catalog, Status.LOADING, view.updatedAt);
        worker.execute(() -> {
            if (first) readCache();
            try {
                PoiCatalog latest = source.load();
                if (closed) return;
                if (latest.empty()) throw new IOException("Map returned no places");
                boolean changed = !latest.points().equals(view.catalog.points());
                if (!changed) latest = view.catalog;
                long now = System.currentTimeMillis();
                if (changed || !Files.exists(cache)) {
                    try {
                        LocalFiles.replace(cache, JSON.toJson(latest.points()));
                    } catch (IOException error) {
                        LoggerFactory.getLogger("exiles_plus").warn("Could not cache world map", error);
                    }
                }
                next = clock.getAsLong() + INTERVAL;
                view = new View(latest, Status.READY, now);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                failed();
            } catch (IOException | RuntimeException error) {
                if (!closed) LoggerFactory.getLogger("exiles_plus").warn("Map refresh failed ({})",
                        error.getClass().getSimpleName());
                failed();
            }
        });
    }

    private void failed() {
        next = clock.getAsLong() + RETRY;
        view = new View(view.catalog, Status.OFFLINE, view.updatedAt);
    }

    private void readCache() {
        if (!Files.isRegularFile(cache)) return;
        try {
            var points = JSON.fromJson(LocalFiles.read(cache, 2_000_000), WikiPoi[].class);
            PoiCatalog saved = new PoiCatalog(List.of(points));
            if (!saved.empty()) view = new View(saved, Status.LOADING, Files.getLastModifiedTime(cache).toMillis());
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger("exiles_plus").warn("Ignoring unreadable map cache");
        }
    }

    @Override public void close() { closed = true; }
}

package dev.jeremydevv.exilesplus.update;

import dev.jeremydevv.exilesplus.poi.LocalFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/** One worker for the lifetime of the client. Menus only read immutable snapshots. */
public final class ModUpdates implements AutoCloseable {
    public enum Mode { MANUAL, NOTIFY, AUTOMATIC }
    public enum Phase { STARTING, IDLE, CHECKING, UNPUBLISHED, CURRENT, AVAILABLE, DOWNLOADING, READY, OFFLINE, FAILED }
    public record View(Phase phase, Mode mode, String installed, String next, boolean writable, boolean saveError) {
        public boolean offer() { return phase == Phase.AVAILABLE && writable; }
        public boolean busy() { return phase == Phase.STARTING || phase == Phase.CHECKING || phase == Phase.DOWNLOADING; }
    }

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("Exiles+ updates").factory());
    private volatile View view = new View(Phase.STARTING, Mode.NOTIFY, "", "", false, false);
    private Consumer<View> notify;
    private UpdateTarget target;
    private String oldHash, announced;
    private Modrinth modrinth;
    private Modrinth.Release release;
    private ScheduledFuture<?> nextCheck;
    private Path preference;
    private UpdateSwap pending;
    private boolean closed;
    private long lastManual;

    public View view() { return view; }

    public void start(FabricLoader loader, Consumer<View> notify) {
        var current = UpdateTarget.capture(loader);
        start(current, Modrinth.client(current.installed(), current.minecraft()), notify);
    }

    synchronized void start(UpdateTarget current, Modrinth client, Consumer<View> listener) {
        if (closed || target != null) return;
        target = current;
        modrinth = client;
        notify = listener;
        preference = current.game().resolve("config/exiles-plus/updates.txt");
        worker.execute(() -> {
            Mode mode = Mode.NOTIFY;
            boolean problem = false;
            try {
                if (Files.exists(preference)) mode = Mode.valueOf(LocalFiles.read(preference, 32).strip());
            } catch (RuntimeException | IOException badPreference) {
                mode = Mode.MANUAL;
                problem = true;
            }
            String hash = target.installedHash();
            if (hash == null && mode == Mode.AUTOMATIC) mode = Mode.NOTIFY;
            synchronized (this) {
                if (closed) return;
                oldHash = hash;
                view = new View(Phase.IDLE, mode, current.installed(), "", hash != null, problem);
                if (mode != Mode.MANUAL) beginCheck();
            }
        });
    }

    public synchronized void check() {
        if (closed || view.busy() || pending != null) return;
        long now = System.nanoTime();
        if (lastManual != 0 && now - lastManual < TimeUnit.SECONDS.toNanos(5)) return;
        lastManual = now;
        beginCheck();
    }

    private void beginCheck() {
        if (nextCheck != null) nextCheck.cancel(false);
        release = null;
        phase(Phase.CHECKING);
        worker.execute(() -> {
            try {
                checked(modrinth.check());
            } catch (IOException | RuntimeException unavailable) {
                checked(null);
            } catch (InterruptedException stopping) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private synchronized void checked(Modrinth.Listing result) {
        if (closed) return;
        release = result == null ? null : result.newer();
        if (result == null) phase(Phase.OFFLINE);
        else if (!result.published()) phase(Phase.UNPUBLISHED);
        else if (release == null) phase(Phase.CURRENT);
        else {
            phase(Phase.AVAILABLE);
            if (view.mode == Mode.AUTOMATIC && view.writable) {
                install();
                return;
            }
            if (view.writable && !release.version().equals(announced)) {
                announced = release.version();
                notify.accept(view);
            }
        }
        schedule();
    }

    private void schedule() {
        if (nextCheck != null) nextCheck.cancel(false);
        if (closed || view.mode == Mode.MANUAL || pending != null || view.busy()) return;
        int minutes = switch (view.phase) {
            case UNPUBLISHED, OFFLINE -> 30;
            default -> 360;
        };
        nextCheck = worker.schedule(() -> {
            synchronized (this) {
                if (!closed && !view.busy() && view.mode != Mode.MANUAL && pending == null) beginCheck();
            }
        }, minutes, TimeUnit.MINUTES);
    }

    public synchronized void mode(Mode mode) {
        if (closed || view.phase == Phase.STARTING || mode == view.mode || (mode == Mode.AUTOMATIC && !view.writable)) return;
        var old = view;
        view = new View(old.phase, mode, old.installed, old.next, old.writable, false);
        worker.execute(() -> {
            try {
                LocalFiles.replace(preference, mode.name());
            } catch (RuntimeException | IOException failure) {
                synchronized (this) {
                    if (view.mode == mode) view = new View(view.phase, mode, view.installed, view.next, view.writable, true);
                }
            }
        });
        if (mode == Mode.AUTOMATIC && view.offer()) install();
        else if (mode != Mode.MANUAL && view.phase == Phase.IDLE) beginCheck();
        else schedule();
    }

    public synchronized void install() {
        if (closed || !view.offer() || release == null || pending != null) return;
        if (nextCheck != null) nextCheck.cancel(false);
        var chosen = release;
        phase(Phase.DOWNLOADING);
        worker.execute(() -> {
            try {
                var staged = target.prepare(oldHash, chosen, modrinth.download(chosen));
                synchronized (this) {
                    if (!closed) {
                        pending = staged;
                        phase(Phase.READY);
                        notify.accept(view);
                        return;
                    }
                }
                Files.deleteIfExists(staged.pending());
            } catch (IOException | RuntimeException invalid) {
                synchronized (this) {
                    if (closed || pending != null) return;
                    phase(Phase.FAILED);
                    schedule();
                    notify.accept(view);
                }
            } catch (InterruptedException stopping) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void phase(Phase next) {
        view = new View(next, view.mode, view.installed, release == null ? "" : release.version(), view.writable, view.saveError);
    }

    @Override public void close() {
        UpdateSwap swap;
        synchronized (this) {
            if (closed) return;
            closed = true;
            if (nextCheck != null) nextCheck.cancel(false);
            swap = pending;
            worker.shutdown();
        }
        try {
            if (!worker.awaitTermination(300, TimeUnit.MILLISECONDS)) worker.shutdownNow();
        } catch (InterruptedException stopping) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (swap != null) {
            try {
                swap.onExit();
            } catch (IOException | RuntimeException failure) {
                LoggerFactory.getLogger("exiles_plus").warn("Could not apply the Exiles+ update. Kept the installed version.");
            }
        }
    }
}

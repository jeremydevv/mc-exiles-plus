package dev.jeremydevv.exilesplus.poi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Executor;
import org.slf4j.LoggerFactory;

/** The weekend sign gives one opening. Keep just that timestamp for the next visit. */
public final class MillenniumCache {
    private final Path file;
    private final Executor worker;
    private Long opening;

    public MillenniumCache(Path file, Executor serialFileWorker) {
        this.file = file;
        worker = serialFileWorker;
        if (Files.isRegularFile(file)) {
            try {
                opening = Long.parseLong(LocalFiles.read(file, 32).strip());
            } catch (IOException | NumberFormatException invalid) {
                LoggerFactory.getLogger("exiles_plus").warn("Ignoring unreadable Millennium timer cache");
            }
        }
    }

    public Long opening() { return opening; }

    public void update(Long next) {
        if (Objects.equals(opening, next)) return;
        // Re-reading a sign rounded to whole minutes can jitter the estimate within that minute.
        if (opening != null && next != null && Math.abs(next - opening) < 60_000L) return;
        opening = next;
        worker.execute(() -> {
            try {
                if (next == null) Files.deleteIfExists(file);
                else LocalFiles.replace(file, next + "\n");
            } catch (IOException unavailable) {
                LoggerFactory.getLogger("exiles_plus").warn("Could not save Millennium timer cache");
            }
        });
    }
}

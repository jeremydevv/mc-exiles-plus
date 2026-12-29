package dev.jeremydevv.exilesplus.poi;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.Executor;
import static dev.jeremydevv.exilesplus.poi.CollectibleKind.*;

/** Generated test locations only. No production map or server coordinates. */
public final class CollectibleFixtures {
    private CollectibleFixtures() { }

    public static Collectibles emptyBook(Path folder) {
        return new Collectibles(folder, Runnable::run, java.util.List.of());
    }

    public static Collectibles book(Path folder) {
        return book(folder, Runnable::run);
    }

    public static Collectibles book(Path folder, Executor worker) {
        var entries = new ArrayList<Collectibles.Entry>();
        for (var kind : CollectibleKind.values()) {
            if (kind.region != Region.SPAWN && kind.region != Region.SWAMP) continue;
            int count = kind.total - (kind == RED_FROG || kind == BLUE_FROG ? 1 : 0);
            for (int i = 0; i < count; i++) {
                int x = 1000 + kind.ordinal() * 100 + i * 10;
                int y = 64, z = 1000;
                if (kind == RED_FROG && i < 2) {
                    x = 2000 + i;
                    z = 2000 + i;
                }
                entries.add(new Collectibles.Entry(kind.id(x, y, z), kind.title + " " + (i + 1),
                        kind.region.title, x, y, z));
            }
        }
        return new Collectibles(folder, worker, entries);
    }
}

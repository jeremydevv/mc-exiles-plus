package dev.jeremydevv.exilesplus.update;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.Version;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static dev.jeremydevv.exilesplus.update.ModUpdates.Phase.*;
import static dev.jeremydevv.exilesplus.update.ModrinthTest.*;
import static org.junit.jupiter.api.Assertions.*;

class ModUpdatesTest {
    @TempDir Path game;
    private Path jar, settings, backups;
    private UpdateTarget target;
    private byte[] old, newer;
    private String version, metadata, oldHash;
    private final AtomicInteger checks = new AtomicInteger(), downloads = new AtomicInteger();
    private final CopyOnWriteArrayList<ModUpdates.Phase> notices = new CopyOnWriteArrayList<>();

    @BeforeEach void profile() throws Exception {
        jar = Files.createDirectories(game.resolve("mods")).resolve("Exiles+ custom name.jar");
        settings = game.resolve("config/exiles-plus/updates.txt");
        backups = game.resolve("exiles-plus/updates");
        Files.copy(Path.of(System.getProperty("exiles.playerJar")), jar);
        old = Files.readAllBytes(jar);
        try (var zip = new ZipFile(jar.toFile())) {
            metadata = new String(zip.getInputStream(zip.getEntry("fabric.mod.json")).readAllBytes(), StandardCharsets.UTF_8);
        }
        version = JsonParser.parseString(metadata).getAsJsonObject().get("version").getAsString();
        target = new UpdateTarget(game, jar, version, "26.4.1", Map.of(
                "minecraft", Version.parse("26.4.1"), "fabricloader", Version.parse("0.20.1"),
                "java", Version.parse("25"), "fabric-api", Version.parse("0.170.1+26.4.1")));
        oldHash = target.installedHash();
        assertNotNull(oldHash);
        newer = build(metadata.replace("\"version\": \"" + version + "\"", "\"version\": \"9.8.7\""));
    }

    // Repackage our own compiled player JAR in a temporary profile. The fixture never leaves this test.
    private byte[] build(String modified) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var input = new ZipFile(jar.toFile()); var output = new ZipOutputStream(bytes)) {
            var entries = input.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                output.putNextEntry(new ZipEntry(entry.getName()));
                if (entry.getName().equals("fabric.mod.json")) output.write(modified.getBytes(StandardCharsets.UTF_8));
                else try (var in = input.getInputStream(entry)) { in.transferTo(output); }
                output.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private String hash(byte[] bytes) throws IOException {
        var file = Files.write(game.resolve("test.bin"), bytes);
        return UpdateSwap.digest(file);
    }

    private Modrinth.Release release(byte[] bytes) throws IOException {
        return new Modrinth.Release("9.8.7", null, hash(bytes), bytes.length);
    }

    private Modrinth service(byte[] bytes) throws IOException {
        var offer = reply(row("9.8.7", hash(newer), bytes.length));
        return new Modrinth(version, target.minecraft(), (url, limit) -> {
            if ("api.modrinth.com".equals(url.getHost())) {
                checks.incrementAndGet();
                return offer;
            }
            assertEquals("cdn.modrinth.com", url.getHost());
            downloads.incrementAndGet();
            assertEquals(bytes.length, limit);
            return new Modrinth.Response(200, bytes);
        });
    }

    private Consumer<ModUpdates.View> observer() { return v -> notices.add(v.phase()); }

    private static void waitFor(ModUpdates updates, ModUpdates.Phase wanted) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (updates.view().phase() != wanted && System.nanoTime() < until) Thread.sleep(5);
        assertEquals(wanted, updates.view().phase(), updates.view().toString());
    }

    private void singleMod(byte[] contents) throws IOException {
        try (var files = Files.list(jar.getParent())) { assertEquals(java.util.List.of(jar), files.toList()); }
        assertArrayEquals(contents, Files.readAllBytes(jar));
    }

    @Test void oneClickPreparesVerifiedUpdateAndOnlySwapsAtExit() throws Exception {
        try (var updates = new ModUpdates()) {
            updates.start(target, service(newer), observer());
            waitFor(updates, AVAILABLE);
            assertTrue(updates.view().offer());
            assertEquals(0, downloads.get());
            for (int click = 0; click < 6; click++) updates.install();
            waitFor(updates, READY);
            singleMod(old);
            assertArrayEquals(old, Files.readAllBytes(backups.resolve("previous.jar")));
            updates.check();
            assertEquals(1, downloads.get());
            assertEquals(1, checks.get());
        }
        singleMod(newer);
        assertEquals(java.util.List.of(AVAILABLE, READY), notices);
        try (var files = Files.list(backups)) { assertEquals(1, files.count()); }
    }

    @Test void optInSurvivesRestartAndManualModePerformsNoBackgroundRequests() throws Exception {
        Files.createDirectories(settings.getParent());
        Files.writeString(settings, "MANUAL");
        try (var updates = new ModUpdates()) {
            updates.start(target, service(newer), observer());
            waitFor(updates, IDLE);
            assertEquals(0, checks.get());
            updates.mode(ModUpdates.Mode.AUTOMATIC);
            waitFor(updates, READY);
        }
        assertEquals("AUTOMATIC", Files.readString(settings));
        singleMod(newer);
        Files.write(jar, old);
        try (var updates = new ModUpdates()) {
            updates.start(target, service(newer), observer());
            waitFor(updates, READY);
            singleMod(old);
        }
        assertEquals(java.util.List.of(READY, READY), notices);
        singleMod(newer);
    }

    @Test void quietFirstPublicationAndManualRetryWhileStillRunning() throws Exception {
        var api = new Modrinth(version, target.minecraft(), (uri, limit) -> checks.incrementAndGet() == 1
                ? new Modrinth.Response(404, new byte[0]) : reply(row("9.8.7", "ac".repeat(64), 500)));
        try (var updates = new ModUpdates()) {
            updates.start(target, api, observer());
            waitFor(updates, UNPUBLISHED);
            assertTrue(notices.isEmpty());
            updates.check();
            waitFor(updates, AVAILABLE);
        }
        singleMod(old);
        assertEquals(java.util.List.of(AVAILABLE), notices);
    }

    @Test void interruptedOrForgedFilesNeverReplaceThePlayerJar() throws Exception {
        var corrupt = newer.clone();
        corrupt[corrupt.length / 2] ^= 1;
        try (var updates = new ModUpdates()) {
            updates.start(target, service(corrupt), observer());
            waitFor(updates, AVAILABLE);
            updates.install();
            waitFor(updates, FAILED);
        }
        singleMod(old);
        try (var files = Files.list(backups)) { assertEquals(0, files.count()); }
        var notJar = new byte[]{1,2,3};
        assertThrows(IOException.class, () -> target.prepare(oldHash, release(notJar), notJar));
        assertThrows(IOException.class, () -> target.prepare(oldHash, release(old), old));
        String future = metadata.replace("\"version\": \"" + version + "\"", "\"version\": \"9.8.7\"");
        for (String bad : java.util.List.of(future.replace("\"exiles_plus\"", "\"other\""),
                future.replace("26.4.1", "26.5.0"), future.replace(">=25", ">=99"),
                future.replace(">=0.20.1", ">=9.0.0"), future.replace("fabric-api", "missing-dependency"),
                future.replace("GuideClient\"", "GuideClient\", \"other.Entry\""))) {
            var forged = build(bad);
            assertThrows(IOException.class, () -> target.prepare(oldHash, release(forged), forged));
        }
        singleMod(old);
    }

    @Test void editedTargetOrStagedFileAbortsTheSwap() throws Exception {
        var swap = target.prepare(oldHash, release(newer), newer);
        Files.write(swap.pending(), new byte[]{1});
        assertThrows(IOException.class, swap::apply);
        singleMod(old);
        Files.write(swap.pending(), newer);
        Files.write(jar, new byte[]{2});
        assertThrows(IOException.class, swap::apply);
        singleMod(new byte[]{2});
        assertArrayEquals(old, Files.readAllBytes(backups.resolve("previous.jar")));
    }

    @Test void localAndNonStandardInstallsNeverInstallEvenWithExistingOptIn() throws Exception {
        Files.createDirectories(settings.getParent());
        Files.writeString(settings, "AUTOMATIC");
        var local = build(metadata.replace("GuideClient\"", "GuideClient\", \"development.Entry\""));
        Files.write(jar, local);
        try (var updates = new ModUpdates()) {
            updates.start(target, service(newer), observer());
            waitFor(updates, AVAILABLE);
            assertFalse(updates.view().writable());
            assertFalse(updates.view().offer());
            updates.mode(ModUpdates.Mode.AUTOMATIC);
            updates.install();
        }
        assertEquals(0, downloads.get());
        singleMod(local);
        assertNull(new UpdateTarget(game, null, version, "26.4.1", target.mods()).installedHash());
        var outside = Files.write(game.resolve("elsewhere.jar"), old);
        assertNull(new UpdateTarget(game, outside, version, "26.4.1", target.mods()).installedHash());
    }

    @Test void offlineAndShutdownDoNotBlockPlayOrLeaveASecondMod() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var updates = new ModUpdates()) {
            updates.start(target, new Modrinth(version, target.minecraft(), (uri, limit) -> {
                started.countDown();
                release.await();
                throw new IOException("no service");
            }), observer());
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertEquals(CHECKING, updates.view().phase());
            updates.check();
            release.countDown();
            waitFor(updates, OFFLINE);
            assertTrue(notices.isEmpty());
        }
        singleMod(old);
    }
}

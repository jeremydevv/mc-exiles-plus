package dev.jeremydevv.exilesplus.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/** Fabric origin and dependency versions are captured once on the client thread. */
record UpdateTarget(Path game, Path jar, String installed, String minecraft, Map<String, Version> mods) {
    private static final String ID = "exiles_plus";
    private static final String ENTRY = "dev.jeremydevv.exilesplus.GuideClient";
    private static final int METADATA_LIMIT = 64 * 1024;

    static UpdateTarget capture(FabricLoader loader) {
        var self = loader.getModContainer(ID).orElseThrow();
        var versions = new HashMap<String, Version>();
        for (var mod : loader.getAllMods()) {
            var meta = mod.getMetadata();
            versions.put(meta.getId(), meta.getVersion());
            for (String alias : meta.getProvides()) versions.putIfAbsent(alias, meta.getVersion());
        }
        var origin = self.getOrigin();
        Path path = null;
        if (!loader.isDevelopmentEnvironment() && origin.getKind() == ModOrigin.Kind.PATH && origin.getPaths().size() == 1) {
            path = origin.getPaths().getFirst().toAbsolutePath().normalize();
        }
        return new UpdateTarget(loader.getGameDir().toAbsolutePath().normalize(), path,
                self.getMetadata().getVersion().getFriendlyString(), versions.get("minecraft").getFriendlyString(),
                Map.copyOf(versions));
    }

    // Renamed development builds, symlinks, nested mods and unpacked IDE runs are check-only.
    String installedHash() {
        try {
            if (jar == null || !game.resolve("mods").equals(jar.getParent())
                    || !jar.getFileName().toString().endsWith(".jar") || Files.isSymbolicLink(jar.getParent())
                    || !Files.isRegularFile(jar, LinkOption.NOFOLLOW_LINKS)) return null;
            String hash = UpdateSwap.digest(jar);
            verifyMetadata(jar, installed);
            return hash;
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    UpdateSwap prepare(String oldHash, Modrinth.Release release, byte[] bytes) throws IOException {
        if (oldHash == null || bytes.length != release.size() || bytes.length > Modrinth.JAR_LIMIT
                || !oldHash.equals(installedHash())) throw new IOException("Not the original player installation");
        try {
            SemanticVersion newer = SemanticVersion.parse(release.version());
            if (newer.getPrereleaseKey().isPresent() || newer.compareTo(SemanticVersion.parse(installed)) <= 0)
                throw new IOException("Not a newer stable release");
        } catch (VersionParsingException invalid) {
            throw new IOException("Unsupported version", invalid);
        }
        Path dir = game.resolve("exiles-plus/updates");
        if (Files.isSymbolicLink(dir) || Files.isSymbolicLink(dir.getParent())) throw new IOException("Unsafe update folder");
        Files.createDirectories(dir);
        Path pending = Files.createTempFile(dir, "exiles-plus-", ".pending");
        boolean prepared = false;
        try {
            try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                var data = ByteBuffer.wrap(bytes);
                while (data.hasRemaining()) channel.write(data);
                channel.force(true);
            }
            if (!release.hash().equals(UpdateSwap.digest(pending))) throw new IOException("Checksum mismatch");
            verifyMetadata(pending, release.version());
            var swap = new UpdateSwap(jar, pending, oldHash, release.hash());
            swap.backup();
            prepared = true;
            return swap;
        } finally {
            if (!prepared) Files.deleteIfExists(pending);
        }
    }

    private void verifyMetadata(Path file, String expected) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            var seen = new HashSet<String>();
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (seen.size() >= 8192 || !seen.add(entries.nextElement().getName()))
                    throw new IOException("Invalid archive contents");
            }
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null || entry.getSize() > METADATA_LIMIT || !seen.contains(ENTRY.replace('.', '/') + ".class"))
                throw new IOException("Missing Fabric metadata or client");
            JsonObject metadata;
            try (var input = zip.getInputStream(entry)) {
                byte[] bytes = input.readNBytes(METADATA_LIMIT + 1);
                if (bytes.length > METADATA_LIMIT) throw new IOException("Invalid Fabric metadata");
                metadata = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var clients = metadata.getAsJsonObject("entrypoints").getAsJsonArray("client");
            if (!ID.equals(metadata.get("id").getAsString()) || !expected.equals(metadata.get("version").getAsString())
                    || !"client".equals(metadata.get("environment").getAsString())
                    || clients.size() != 1 || !ENTRY.equals(clients.get(0).getAsString()))
                throw new IOException("Unexpected mod identity");
            var dependencies = metadata.getAsJsonObject("depends");
            if (!dependencies.has("minecraft") || !dependencies.has("fabricloader")) throw new IOException("Missing version limits");
            for (var dependency : dependencies.entrySet()) {
                if (!matches(dependency.getKey(), dependency.getValue())) throw new IOException("Dependency unavailable");
            }
            if (metadata.has("breaks")) for (var conflict : metadata.getAsJsonObject("breaks").entrySet()) {
                if (matches(conflict.getKey(), conflict.getValue())) throw new IOException("Incompatible mod installed");
            }
        } catch (VersionParsingException | RuntimeException invalid) {
            throw new IOException("Invalid Fabric metadata", invalid);
        }
    }

    private boolean matches(String id, JsonElement predicate) throws VersionParsingException {
        Version version = mods.get(id);
        if (version == null) return false;
        if (predicate instanceof JsonArray choices) {
            for (var choice : choices)
                if (VersionPredicate.parse(choice.getAsString()).test(version)) return true;
            return false;
        }
        return VersionPredicate.parse(predicate.getAsString()).test(version);
    }
}

package dev.jeremydevv.exilesplus.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
record UpdateTarget(Path game, Path jar, String installed, String minecraft, Map<String, Version> mods) implements PlayerUpdateArchive {
    private static final String ID = "exiles_plus";
    private static final String ENTRY = "dev.jeremydevv.exilesplus.GuideClient";
    private static final int METADATA_LIMIT = 64 * 1024;

    static final String LOADER = "fabric";

    static int compareVersions(String candidate, String installed) throws IOException {
        try {
            var next = SemanticVersion.parse(candidate);
            if (next.getPrereleaseKey().isPresent()) throw new IOException("Expected stable release");
            return next.compareTo(SemanticVersion.parse(installed));
        } catch (VersionParsingException invalid) {
            throw new IOException("Unsupported version", invalid);
        }
    }

    static UpdateTarget capture() {
        var loader = FabricLoader.getInstance();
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

    public void verifyMetadata(Path file, String expected) throws IOException {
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

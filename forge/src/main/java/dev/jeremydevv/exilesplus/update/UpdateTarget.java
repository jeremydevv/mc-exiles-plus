package dev.jeremydevv.exilesplus.update;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.zip.ZipFile;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

record UpdateTarget(Path game, Path jar, String installed, String minecraft) implements PlayerUpdateArchive {
    static final String LOADER = "forge";
    static int compareVersions(String candidate, String installed) throws IOException {
        if (!candidate.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:\\+[a-zA-Z0-9.-]+)?"))
            throw new IOException("Expected stable release");
        return new DefaultArtifactVersion(candidate.split("\\+", 2)[0])
                .compareTo(new DefaultArtifactVersion(installed.split("\\+", 2)[0]));
    }

    static UpdateTarget capture() {
        var self = ModList.getModContainerById("exiles_plus").orElseThrow().getModInfo();
        return new UpdateTarget(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(),
                self.getOwningFile().getFile().getFilePath().toAbsolutePath().normalize(),
                self.getVersion().toString(), ModList.getModContainerById("minecraft").orElseThrow().getModInfo().getVersion().toString());
    }

    public void verifyMetadata(Path file, String expected) throws IOException {
        try (var archive = new ZipFile(file.toFile())) {
            var names = new HashSet<String>();
            if (archive.size() > 8192 || !archive.stream().allMatch(entry -> names.add(entry.getName())))
                throw new IOException("Invalid archive contents");
            var metadata = archive.getEntry("META-INF/mods.toml");
            if (metadata == null || !names.contains("dev/jeremydevv/exilesplus/GuideClient.class"))
                throw new IOException("Missing Forge client");
            var bytes = archive.getInputStream(metadata).readNBytes(65537);
            if (bytes.length > 65536) throw new IOException("Oversized Forge metadata");
            var config = new TomlParser().parse(new String(bytes, StandardCharsets.UTF_8));
            List<UnmodifiableConfig> mods = config.get("mods");
            if (!"javafml".equals(config.get("modLoader")) || !Boolean.TRUE.equals(config.get("clientSideOnly"))
                    || mods.size() != 1 || !"exiles_plus".equals(mods.getFirst().get("modId"))
                    || !expected.equals(mods.getFirst().get("version"))) throw new IOException("Unexpected Forge mod");
            var loader = ModList.getModContainerById("forge").orElseThrow().getModInfo().getVersion();
            if (!VersionRange.createFromVersionSpec(config.get("loaderVersion")).containsVersion(loader))
                throw new IOException("Unsupported Forge loader");
            boolean supportsGame = false;
            List<UnmodifiableConfig> dependencies = config.get("dependencies.exiles_plus");
            for (var dependency : dependencies) {
                String id = dependency.get("modId");
                if (!Boolean.TRUE.equals(dependency.get("mandatory"))) continue;
                var installedMod = ModList.getModContainerById(id).orElseThrow().getModInfo();
                if (!VersionRange.createFromVersionSpec(dependency.get("versionRange")).containsVersion(installedMod.getVersion()))
                    throw new IOException("Unsupported dependency");
                if ("minecraft".equals(id)) supportsGame = true;
            }
            if (!supportsGame) throw new IOException("Missing Minecraft dependency");
        } catch (RuntimeException | org.apache.maven.artifact.versioning.InvalidVersionSpecificationException invalid) {
            throw new IOException("Invalid Forge metadata", invalid);
        }
    }
}

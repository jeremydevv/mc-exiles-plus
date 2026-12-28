package dev.jeremydevv.exilesplus.update;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

interface PlayerUpdateArchive {
    Path game();
    Path jar();
    String installed();
    void verifyMetadata(Path file, String expected) throws IOException;

    // Renamed development builds, symlinks, nested mods and unpacked IDE runs are check-only.
    default String installedHash() {
        try {
            if (jar() == null || !game().resolve("mods").equals(jar().getParent())
                    || !jar().getFileName().toString().endsWith(".jar") || Files.isSymbolicLink(jar().getParent())
                    || !Files.isRegularFile(jar(), LinkOption.NOFOLLOW_LINKS)) return null;
            String hash = UpdateSwap.digest(jar());
            verifyMetadata(jar(), installed());
            return hash;
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    default UpdateSwap prepare(String oldHash, Modrinth.Release release, byte[] bytes) throws IOException {
        if (oldHash == null || bytes.length != release.size() || bytes.length > Modrinth.JAR_LIMIT
                || !oldHash.equals(installedHash())) throw new IOException("Not the original player installation");
        if (UpdateTarget.compareVersions(release.version(), installed()) <= 0)
            throw new IOException("Not a newer stable release");
        Path dir = game().resolve("exiles-plus/updates");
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
            var swap = new UpdateSwap(jar(), pending, oldHash, release.hash());
            swap.backup();
            prepared = true;
            return swap;
        } finally {
            if (!prepared) Files.deleteIfExists(pending);
        }
    }

}

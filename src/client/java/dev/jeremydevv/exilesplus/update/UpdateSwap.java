package dev.jeremydevv.exilesplus.update;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/** Replaces only the same file Fabric loaded. No second mod JAR is ever placed in mods. */
record UpdateSwap(Path target, Path pending, String installedHash, String downloadHash) {
    private static final String BACKUP = "previous.jar";

    static String digest(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > Modrinth.JAR_LIMIT) {
            throw new IOException("Not a regular mod file");
        }
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            var hash = MessageDigest.getInstance("SHA-512");
            byte[] buffer = new byte[32 * 1024];
            int total = 0;
            for (int count; (count = in.read(buffer)) != -1; ) {
                if ((total += count) > Modrinth.JAR_LIMIT) throw new IOException("Oversized file");
                hash.update(buffer, 0, count);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void validate() throws IOException {
        var mods = target.getParent();
        var dir = pending.getParent();
        if (!mods.getFileName().toString().equals("mods") || !target.getFileName().toString().endsWith(".jar")
                || !dir.equals(mods.getParent().resolve("exiles-plus/updates"))
                || !pending.getFileName().toString().matches("exiles-plus-[0-9]+\\.pending")
                || Files.isSymbolicLink(mods) || Files.isSymbolicLink(dir) || Files.isSymbolicLink(dir.getParent())
                || !installedHash.equals(digest(target)) || !downloadHash.equals(digest(pending))) {
            throw new IOException("Update files changed");
        }
    }

    void backup() throws IOException {
        validate();
        Path temporary = Files.createTempFile(pending.getParent(), "previous-", ".tmp");
        try {
            Files.copy(target, temporary, StandardCopyOption.REPLACE_EXISTING, LinkOption.NOFOLLOW_LINKS);
            if (!installedHash.equals(digest(temporary))) throw new IOException("Installed mod changed");
            replace(temporary, pending.resolveSibling(BACKUP));
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void replace(Path source, Path target) throws IOException {
        // Fail closed if the filesystem cannot replace atomically. Never delete the old mod first.
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    void apply() throws IOException {
        validate();
        if (!installedHash.equals(digest(pending.resolveSibling(BACKUP)))) throw new IOException("Backup changed");
        replace(pending, target);
    }

    void onExit() throws IOException {
        try {
            apply();
        } catch (FileSystemException locked) {
            if (!System.getProperty("os.name", "").startsWith("Windows")) throw locked;
            // Windows can keep the JAR locked until the Minecraft process exits.
            // Use only this already-installed class from the verified backup, never the new JAR.
            validate();
            if (!installedHash.equals(digest(pending.resolveSibling(BACKUP)))) throw locked;
            Path java = Path.of(System.getProperty("java.home"), "bin", "javaw.exe");
            new ProcessBuilder(java.toString(), "-Xmx48m", "-cp", BACKUP, UpdateSwap.class.getName(),
                    Long.toString(ProcessHandle.current().pid()), target.getFileName().toString(),
                    pending.getFileName().toString(), installedHash, downloadHash)
                    .directory(pending.getParent().toFile())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        }
    }

    // Uses the JDK alone. All paths are relative to this profile's update directory.
    public static void main(String[] args) throws Exception {
        if (args.length != 5 || !Path.of(args[1]).getFileName().toString().equals(args[1])
                || !Path.of(args[2]).getFileName().toString().equals(args[2])) throw new IOException("Invalid file name");
        var parent = ProcessHandle.of(Long.parseLong(args[0]));
        if (parent.isPresent()) parent.get().onExit().get(90, TimeUnit.SECONDS);
        Path dir = Path.of("").toAbsolutePath().normalize();
        var swap = new UpdateSwap(dir.getParent().getParent().resolve("mods").resolve(args[1]),
                dir.resolve(args[2]), args[3], args[4]);
        for (int i = 0; ; i++) {
            try {
                swap.apply();
                return;
            } catch (FileSystemException locked) {
                if (i >= 19) throw locked;
                Thread.sleep(250);
            }
        }
    }
}

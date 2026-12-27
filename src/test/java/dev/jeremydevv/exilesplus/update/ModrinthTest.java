package dev.jeremydevv.exilesplus.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModrinthTest {
    static String row(String version, String hash, int bytes) {
        return """
                {"project_id":"nCnT51Bp","status":"listed","id":"aBcD1234","version_type":"release",
                "version_number":"%s","loaders":["fabric"],"game_versions":["26.4.1"],
                "files":[{"primary":true,"file_type":null,"filename":"exiles-plus.jar","size":%d,
                "url":"https://cdn.modrinth.com/data/nCnT51Bp/versions/aBcD1234/exiles-plus.jar",
                "hashes":{"sha512":"%s"}}]}
                """.formatted(version, bytes, hash);
    }

    static Modrinth.Response reply(String... rows) {
        return new Modrinth.Response(200, ("[" + String.join(",", rows) + "]").getBytes(StandardCharsets.UTF_8));
    }

    private static String version(String number) { return row(number, "A1".repeat(64), 73450); }
    private static Modrinth.Listing check(String... rows) throws Exception {
        return new Modrinth("0.2.0", "26.4.1", (uri, limit) -> reply(rows)).check();
    }

    @Test void firstPublicationGoesFromQuiet404ToCurrentToAvailableWithoutRestart() throws Exception {
        var attempts = new AtomicInteger();
        var api = new Modrinth("0.2.0", "26.4.1", (uri, limit) -> {
            assertEquals("https", uri.getScheme());
            assertEquals("api.modrinth.com", uri.getHost());
            assertEquals("/v2/project/nCnT51Bp/version", uri.getPath());
            assertEquals("loaders=[\"fabric\"]&game_versions=[\"26.4.1\"]&include_changelog=false", uri.getQuery());
            return switch (attempts.incrementAndGet()) {
                case 1 -> new Modrinth.Response(404, new byte[0]);
                case 2 -> reply();
                case 3 -> reply(version("0.2.0"));
                default -> reply(version("0.2.1"));
            };
        });
        assertFalse(api.check().published());
        assertFalse(api.check().published());
        assertEquals(new Modrinth.Listing(true, null), api.check());
        assertEquals("0.2.1", api.check().newer().version());
    }

    @Test void matchesPinnedProjectAndStableFabricVersionsAndUsesSemanticOrder() throws Exception {
        var latest = version("99.0.0");
        var listing = check(version("0.2.2"), version("v0.10.1"), version("0.9.6"),
                latest.replace("nCnT51Bp", "other123"), latest.replace("fabric", "forge"),
                latest.replace("26.4.1", "26.4"), latest.replace("release", "beta"),
                latest.replace("listed", "archived"), version("1.0.0-rc.3"));
        var match = listing.newer();
        assertEquals("0.10.1", match.version());
        assertEquals("a1".repeat(64), match.hash());
        assertEquals("https://cdn.modrinth.com/data/nCnT51Bp/versions/aBcD1234/exiles-plus.jar", match.uri().toString());
        assertNull(check(version("0.2.0+fabric"), version("0.1.0")).newer());
    }

    @Test void rejectsUntrustedFilesWrongPathsAndBadSizes() {
        var good = version("0.3.0");
        for (var bad : Arrays.asList(good.replace("https://", "http://"),
                good.replace("cdn.modrinth.com", "cdn.modrinth.com.example.com"),
                good.replace("/data/nCnT51Bp/", "/data/other123/"),
                good.replace("/versions/aBcD1234/", "/versions/abcd1234/"),
                good.replace("exiles-plus.jar", "../fake.jar"),
                good.replace("exiles-plus.jar", "fake%2Ffile.jar"),
                good.replace("exiles-plus.jar", "other.exe"),
                good.replace("\"file_type\":null", "\"file_type\":\"dev-jar\""),
                good.replace("73450", "0"), good.replace("73450", "99999999999999"),
                good.replace("73450", "1.6"), good.replace("73450", "20000000"),
                good.replace("sha512", "sha1"), good.replace("A1".repeat(64), "Z".repeat(128)))) {
            assertThrows(IOException.class, () -> check(bad), bad);
        }
    }

    @Test void redirectsRateLimitsAndTruncatedDownloadsAreNotSuccessful() throws Exception {
        for (int status : new int[]{302, 403, 429, 500}) {
            var api = new Modrinth("0.2.0","26.4.1", (uri, limit) -> new Modrinth.Response(status, new byte[0]));
            assertThrows(IOException.class, api::check);
        }
        var release = check(version("0.2.1")).newer();
        var api = new Modrinth("0.2.0","26.4.1", (uri, limit) -> new Modrinth.Response(200, new byte[limit-1]));
        assertThrows(IOException.class, () -> api.download(release));
    }
}

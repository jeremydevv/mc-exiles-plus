package dev.jeremydevv.exilesplus.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/** No account, server address, player ID, local file hash or configurable download host. */
final class Modrinth {
    // Stable ID returned by /v2/project/exilesplus/check. Slugs can be reassigned.
    static final String PROJECT = "nCnT51Bp";
    static final int JAR_LIMIT = 16 * 1024 * 1024;
    private static final int INDEX_LIMIT = 2 * 1024 * 1024;
    private static final Pattern VERSION = Pattern.compile("v?([0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}(?:\\+[A-Za-z0-9._-]{1,36})?)");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,154}\\.jar");
    private static final Pattern HASH = Pattern.compile("[0-9a-fA-F]{128}");
    private final Transport transport;
    private final String current, minecraft;

    record Response(int status, byte[] body) {}
    record Release(String version, URI uri, String hash, int size) {}
    record Listing(boolean published, Release newer) {}

    @FunctionalInterface interface Transport {
        Response get(URI uri, int limit) throws IOException, InterruptedException;
    }

    Modrinth(String current, String minecraft, Transport transport) {
        this.current = current;
        this.minecraft = minecraft;
        this.transport = transport;
    }

    static Modrinth client(String current, String minecraft) {
        return new Modrinth(current, minecraft, (uri, limit) -> {
            int timeout = "api.modrinth.com".equals(uri.getHost()) ? 12 : 60;
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(timeout))
                    .header("User-Agent", "ExilesPlus/" + current + " (https://modrinth.com/project/exilesplus)")
                    .GET().build();
            var transfer = Network.HTTP.sendAsync(request, HttpResponse.BodyHandlers.limiting(
                    HttpResponse.BodyHandlers.ofByteArray(), limit));
            try {
                var reply = transfer.get(timeout, TimeUnit.SECONDS);
                return new Response(reply.statusCode(), reply.body());
            } catch (TimeoutException | ExecutionException error) {
                throw new IOException("Modrinth request failed", error);
            } finally {
                if (!transfer.isDone()) transfer.cancel(true);
            }
        });
    }

    private static final class Network {
        static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    Listing check() throws IOException, InterruptedException {
        var uri = URI.create("https://api.modrinth.com/v2/project/" + PROJECT
                + "/version?loaders=%5B%22" + UpdateTarget.LOADER + "%22%5D&game_versions="
                + URLEncoder.encode("[\"" + minecraft + "\"]", StandardCharsets.UTF_8)
                + "&include_changelog=false");
        var response = transport.get(uri, INDEX_LIMIT);
        if (response.status == 404) return new Listing(false, null);
        if (response.status != 200 || response.body.length > INDEX_LIMIT) throw new IOException("Version list unavailable");
        try {
            var rows = JsonParser.parseString(new String(response.body, StandardCharsets.UTF_8)).getAsJsonArray();
            String highest = current;
            boolean published = false;
            Release result = null;
            for (var element : rows) {
                if (!element.isJsonObject()) continue;
                var row = element.getAsJsonObject();
                if (!PROJECT.equals(string(row, "project_id")) || !"listed".equals(string(row, "status"))
                        || !"release".equals(string(row, "version_type")) || !includes(row, "loaders", UpdateTarget.LOADER)
                        || !includes(row, "game_versions", minecraft)) continue;
                var match = VERSION.matcher(string(row, "version_number"));
                if (!match.matches()) continue;
                String version = match.group(1);

                published = true;
                if (compareStable(version, highest) <= 0) continue;
                highest = version;
                result = artifact(row, version);
            }
            return new Listing(published, result);
        } catch (RuntimeException malformed) {
            throw new IOException("Invalid Modrinth version list", malformed);
        }
    }

    static int compareStable(String a, String b) {
        var left = VERSION.matcher(a);
        var right = VERSION.matcher(b);
        if (!left.matches() || !right.matches()) throw new IllegalArgumentException("Expected stable version");
        var l = left.group(1).split("[.+]");
        var r = right.group(1).split("[.+]");
        for (int i = 0; i < 3; i++) {
            int result = Integer.compare(Integer.parseInt(l[i]), Integer.parseInt(r[i]));
            if (result != 0) return result;
        }
        return 0;
    }

    private static Release artifact(JsonObject row, String version) throws IOException {
        String id = string(row, "id");
        JsonArray files = row.getAsJsonArray("files");
        if (!id.matches("[A-Za-z0-9]{1,32}") || files == null || files.isEmpty()) throw new IOException("Missing file");
        JsonObject file = null;
        for (var entry : files) {
            var item = entry.getAsJsonObject();
            if (!item.has("primary") || !item.get("primary").getAsBoolean()) continue;
            if (file != null) throw new IOException("Ambiguous primary file");
            file = item;
        }
        if (file == null && files.size() == 1) file = files.get(0).getAsJsonObject();
        if (file == null || !string(file, "file_type").isEmpty()) throw new IOException("No player file");
        String name = string(file, "filename");
        String hash = string(file.getAsJsonObject("hashes"), "sha512");
        int size = file.get("size").getAsBigDecimal().intValueExact();
        // Build a fresh URI from validated components. No redirection, alternate origins or path escapes.
        String url = "https://cdn.modrinth.com/data/" + PROJECT + "/versions/" + id + "/" + name;
        if (!NAME.matcher(name).matches() || !HASH.matcher(hash).matches() || size < 1 || size > JAR_LIMIT
                || !url.equals(string(file, "url").replace("%2B", "+").replace("%2b", "+"))) {
            throw new IOException("Unexpected release file");
        }
        return new Release(version, URI.create(url), hash.toLowerCase(Locale.ROOT), size);
    }

    byte[] download(Release release) throws IOException, InterruptedException {
        var response = transport.get(release.uri, release.size);
        if (response.status != 200 || response.body.length != release.size) throw new IOException("Download incomplete");
        return response.body;
    }

    private static boolean includes(JsonObject row, String key, String value) {
        if (!row.has(key) || !row.get(key).isJsonArray()) return false;
        for (JsonElement entry : row.getAsJsonArray(key))
            if (entry.isJsonPrimitive() && value.equals(entry.getAsString())) return true;
        return false;
    }

    private static String string(JsonObject row, String key) {
        var value = row == null ? null : row.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }
}

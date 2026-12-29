package dev.jeremydevv.exilesplus.poi;

import com.google.gson.JsonArray;
import dev.jeremydevv.exilesplus.guide.PoiFacts;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads public map data on demand. The website's bundle format is not a public API. */
public final class WikiMapData {
    private static final URI ORIGIN = URI.create("https://minebounds.com");
    private static final int MAX_BYTES = 4_000_000;
    private static final Pattern GROUND = Pattern.compile("[\"'](ground\\.[a-zA-Z0-9_-]{4,64}\\.bin)[\"']");
    private static final Pattern GRID = Pattern.compile("columns:(\\d{1,5}),rows:(\\d{1,5}),x:(-?\\d{1,7}),z:(-?\\d{1,7}),top:");
    private static volatile Ground ground;

    public record Ground(String file, int columns, int rows, int x, int z) {
        public Ground {
            if (!file.matches("ground\\.[a-zA-Z0-9_-]{4,64}\\.bin") || columns < 2 || rows < 2
                    || columns > 4096 || rows > 4096 || (columns | rows) % 2 != 0
                    || (long) columns * rows > 4_200_000 || Math.abs((long) x) > 1_000_000 || Math.abs((long) z) > 1_000_000)
                throw new IllegalArgumentException("Invalid wiki terrain metadata");
        }
    }
    private static final Pattern SCRIPT = Pattern.compile("<script[^>]*\\bsrc=[\"'](/_nuxt/[A-Za-z0-9_-]+\\.js)[\"']");
    private static final Pattern ROUTE = Pattern.compile("name:[\"']worldmap___en[\"'].{0,300}?import\\([\"']\\./([A-Za-z0-9_-]+\\.js)[\"']\\)");
    private static final Pattern JSON_ARRAY = Pattern.compile("JSON\\.parse\\(`(\\[\\{\\\"id\\\":.*?)`\\)", Pattern.DOTALL);
    private static final class Network {
        static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private WikiMapData() { }

    public static synchronized PoiCatalog fetch() throws IOException, InterruptedException {
        String data = bundle();
        var parsed = parse(data);
        var catalog = parsed.catalog;
        validateWorld(catalog);
        // Tooltips, pins and terrain use one version of the public data. Never execute site scripts.
        PoiFacts.accept(data, parsed.rows, catalog);
        // MapStore keeps the last drawable terrain while discovery retries a missing revision.
        try { ground = parseGround(data); }
        catch (IOException unavailable) { ground = null; }
        return catalog;
    }

    private static String bundle() throws IOException, InterruptedException {
        String html = download(ORIGIN.resolve("/worldmap"));
        String entry = match(SCRIPT, html, "site entry script");
        String route = match(ROUTE, download(ORIGIN.resolve(entry)), "world map script");
        return download(ORIGIN.resolve("/_nuxt/" + route));
    }

    public static Ground currentGround() { return ground; }

    public static synchronized Ground discoverGround() throws IOException, InterruptedException {
        if (ground == null) fetch();
        if (ground == null) throw new IOException("Wiki terrain not available");
        return ground;
    }

    public static String article(String slug) throws IOException, InterruptedException {
        if (!slug.equals("mines") && !slug.equals("shops")) throw new IOException("Unknown wiki table");
        return download(ORIGIN.resolve("/wiki/" + slug));
    }

    static Ground parseGround(String data) throws IOException {
        var grid = GRID.matcher(data);
        if (!grid.find()) throw new IOException("No wiki terrain grid");
        try {
            return new Ground(match(GROUND, data, "terrain data"), Integer.parseInt(grid.group(1)),
                    Integer.parseInt(grid.group(2)), Integer.parseInt(grid.group(3)), Integer.parseInt(grid.group(4)));
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Unsupported terrain grid", invalid);
        }
    }

    public static byte[] terrain(Ground info) throws IOException, InterruptedException {
        return bytes(ORIGIN.resolve("/_nuxt/" + info.file()));
    }

    static void validateWorld(PoiCatalog catalog) throws IOException {
        // A smaller related widget may also contain POIs. Don't let it replace the world map.
        boolean spawn = false, mines = false;
        for (var point : catalog.points()) {
            spawn |= point.layer().equals("spawn");
            mines |= point.layer().equals("mines");
        }
        if (!spawn || !mines) throw new IOException("Incomplete world map");
    }

    private static String download(URI url) throws IOException, InterruptedException {
        return new String(bytes(url), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(URI url) throws IOException, InterruptedException {
        if (!"https".equals(url.getScheme()) || !"minebounds.com".equals(url.getHost())) throw new IOException("Unexpected map host");
        HttpRequest request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(12))
                .header("User-Agent", "ExilesPlus/0.2 (Minecraft map guide)").GET().build();
        var transfer = Network.HTTP.sendAsync(request, HttpResponse.BodyHandlers.limiting(
                HttpResponse.BodyHandlers.ofByteArray(), MAX_BYTES));
        try {
            var response = transfer.get(12, TimeUnit.SECONDS);
            if (response.statusCode() != 200) throw new IOException("Map returned HTTP " + response.statusCode());
            return response.body();
        } catch (TimeoutException | ExecutionException error) {
            throw new IOException("Map request failed", error);
        } finally {
            if (!transfer.isDone()) transfer.cancel(true);
        }
    }

    private static String match(Pattern pattern, String input, String description) throws IOException {
        Matcher matcher = pattern.matcher(input);
        if (!matcher.find()) throw new IOException("Could not locate " + description + "; map format may have changed");
        return matcher.group(1);
    }

    private record Parsed(PoiCatalog catalog, JsonArray rows) { }

    static List<WikiPoi> parseMarkers(String bundle) throws IOException {
        return parse(bundle).catalog.points();
    }

    private static Parsed parse(String bundle) throws IOException {
        Matcher matcher = JSON_ARRAY.matcher(bundle);
        while (matcher.find()) {
            try {
                JsonArray array = JsonParser.parseString(matcher.group(1)).getAsJsonArray();
                if (array.isEmpty() || array.size() > 4096) continue;
                List<WikiPoi> result = new ArrayList<>(array.size());
                for (JsonElement element : array) {
                    JsonObject p = element.getAsJsonObject();
                    String id = text(p, "id"), name = text(p, "name"), layer = text(p, "layer"), icon = text(p, "icon");
                    double x = number(p, "x"), y = number(p, "y"), z = number(p, "z");
                    result.add(new WikiPoi(id, name, layer, icon, x, y, z,
                            p.has("type") ? text(p, "type") : layer, p.has("sub") ? text(p, "sub") : "",
                            schedule(p)));
                }
                return new Parsed(new PoiCatalog(result), array);
            } catch (RuntimeException ignored) {
                // Other JSON.parse calls may occur before the marker dataset.
            }
        }
        throw new IOException("Could not read map markers; map format may have changed");
    }

    private static WikiPoi.Schedule schedule(JsonObject point) {
        if (!point.has("schedule")) return null;
        try {
            var value = point.getAsJsonObject("schedule");
            return new WikiPoi.Schedule(value.get("start").getAsBigDecimal().longValueExact(),
                    value.get("open").getAsBigDecimal().intValueExact(),
                    value.get("closed").getAsBigDecimal().intValueExact());
        } catch (RuntimeException unsupported) {
            // A change to optional timer data must not discard the map.
            return null;
        }
    }

    private static String text(JsonObject object, String key) {
        var value = object.getAsJsonPrimitive(key);
        if (!value.isString()) throw new IllegalArgumentException("Invalid map label");
        return value.getAsString();
    }

    private static double number(JsonObject object, String key) {
        var value = object.getAsJsonPrimitive(key);
        if (!value.isNumber()) throw new IllegalArgumentException("Invalid map coordinate");
        return value.getAsDouble();
    }
}

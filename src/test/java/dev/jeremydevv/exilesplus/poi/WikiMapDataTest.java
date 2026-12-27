package dev.jeremydevv.exilesplus.poi;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WikiMapDataTest {
    private static final String MARKER = "{\"id\":\"mine:1\",\"name\":\"A Mine\",\"layer\":\"mines\",\"icon\":\"mine\",\"x\":12,\"y\":64,\"z\":-7}";

    @Test void extractsPointFromMapBundle() throws Exception {
        var points = WikiMapData.parseMarkers("var points=JSON.parse(`[" + MARKER + "]`);");
        assertEquals(1, points.size());
        assertEquals("A Mine", points.getFirst().name());
        assertEquals(-7, points.getFirst().z());
        assertThrows(UnsupportedOperationException.class, () -> points.clear());
    }

    @Test void rejectsMissingOrMalformedDatasets() {
        assertThrows(IOException.class, () -> WikiMapData.parseMarkers("var nothing = 1;"));
        assertThrows(IOException.class, () -> WikiMapData.parseMarkers("JSON.parse(`[{\"id\":\"broken\"}]`)"));
    }

    @Test void optionalMineSchedulesRefreshWithoutInvalidatingOldMarkersOrCaches() throws Exception {
        var gson = new com.google.gson.Gson();
        String marker = MARKER.substring(0, MARKER.length() - 1);
        assertNull(gson.fromJson(marker + ",\"type\":\"mines\",\"sub\":\"\"}", WikiPoi.class).schedule());
        String schedule = "{\"start\":1776211200000,\"open\":30,\"closed\":270}";
        String bundle = "JSON.parse(`[" + marker + ",\"schedule\":" + schedule + "}]`)";
        var point = WikiMapData.parseMarkers(bundle).getFirst();
        assertEquals(new WikiPoi.Schedule(1776211200000L, 30, 270), point.schedule());
        assertEquals(point, gson.fromJson(gson.toJson(point), WikiPoi.class));
        var changed = WikiMapData.parseMarkers(bundle.replace("270", "300")).getFirst();
        assertNotEquals(point, changed);
        assertNull(WikiMapData.parseMarkers(bundle.replace("270", "-10")).getFirst().schedule());
    }
}

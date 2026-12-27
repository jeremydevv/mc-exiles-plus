package dev.jeremydevv.exilesplus.guide;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PoiFactsTest {
    private static final String DATA = "const labels=[\"Common\",\"Rare\"],goods=[\"Ore\",\"Antler\"],"
            + "chart={rarities:labels,markers:p,regions:r,items:goods,routes:q}";
    private final WikiPoi camp = new WikiPoi("camp:1","Forest","safe","camp-safe",38.5,60,42.5,"Camp","");
    private final WikiPoi mine = new WikiPoi("waystone:a","Mine A","mines","a",39.5,52,20.5,"Mine","");
    private final PoiCatalog catalog = new PoiCatalog(List.of(camp,mine));

    @Test void matchesThePinByIdAndDistinguishesRarityFromNumberOfItems() {
        var data = JsonParser.parseString("""
                [{"id":"camp:1","mobs":[["Elk",3,17],["Fox",1,0]],"drops":[[1,1],[0,0]]},
                 {"id":"waystone:a","blocks":["Coal Ore","Raw Iron Block"]}]
                """).getAsJsonArray();
        var result = PoiFacts.parse(DATA,data,catalog);
        var point = result.get(camp.id());
        assertEquals(List.of(new PoiFacts.Row("3× Elk","Lv 17"),new PoiFacts.Row("1× Fox","")),point.mobs());
        assertEquals(new PoiFacts.Row("Antler","Rare",1),point.items().getFirst());
        assertEquals("Common",point.items().getLast().amount());
        assertTrue(point.contains("antler"));
        assertEquals("",result.get(mine.id()).items().getFirst().amount());
    }

    @Test void malformedOrUnrelatedRowsCannotAttachInventedAmounts() {
        var result = PoiFacts.parse(DATA, JsonParser.parseString("""
                [{"id":"unknown","mobs":[["A",1,2]]},{"id":"camp:1","mobs":[["A",0.5,10]]},
                 {"id":"camp:1","drops":[[9,2]]},{"id":"waystone:a","blocks":["Stone"]}]
                """).getAsJsonArray(),catalog);
        assertEquals(List.of(mine.id()),List.copyOf(result.keySet()));
        assertThrows(IllegalArgumentException.class,()->new PoiFacts.Row("Injected\nlabel",""));
        assertThrows(IllegalArgumentException.class,()->new PoiFacts.Row("§r",""));
    }

    @Test void pricesAreGemRangesAndShopsUseQuantitiesFromValidatedColumns(@TempDir Path directory) throws Exception {
        String table = "<table><tr><th>Block</th><th>Gems Each</th><th>Mines</th></tr>"
                + "<tr><td><span>Block of Raw Iron</span></td><td>14 to 20</td><td>A</td></tr></table>";
        var prices = WikiTables.prices(table);
        assertEquals(Map.of("Raw Iron Block","14–20"),prices);
        var shops = WikiTables.shops("""
                <table><tr><th>Merchant</th><th>What You Get</th><th>You Pay With</th></tr>
                <tr><td>Sawyer</td><td>Furniture</td><td>Gems</td></tr></table>
                <script id="__NUXT_DATA__">[{"wiki-table-furnisher":1},{"columns":2,"rows":3},
                [4,5,6,7,8],[9],"Block","Kind","Level","Gems","Stock",[10,11,12,13,14],"Chair","Seat",1,50,2]</script>
                """);
        assertEquals(new PoiFacts.Row("Chair","2 · 50",-1,"Seat"),shops.get("Sawyer").items().getFirst());
        var mapped = PoiFacts.parse(DATA,JsonParser.parseString("""
                [{"id":"waystone:a","blocks":["Raw Iron Block","No Value"]}]
                """).getAsJsonArray(),catalog);
        var saved = new WikiTables.Saved(1,mapped,prices,shops);
        var file = directory.resolve("details.json");
        WikiTables.save(file,saved);
        var read = new Gson().fromJson(Files.readString(file),WikiTables.Saved.class);
        assertEquals(saved,read);
        var mineFacts = WikiTables.combine(catalog,read).get(mine.id());
        assertEquals("Gems each",mineFacts.column());
        assertEquals("14–20",mineFacts.items().getFirst().amount());
        assertEquals("",mineFacts.items().getLast().amount());
    }

    @Test void cardsFitBesideTheCursorAndItemSearchOpensTheCorrectPage() {
        for (int w : new int[]{320,357,480,720,1440}) for (int h : new int[]{240,311,450}) {
            for (int x : new int[]{0,10,w/2,w-1}) for (int y : new int[]{0,h/2,h-1}) {
                var card = PoiTooltip.place(w,h,x,y,221);
                assertTrue(card.x() >= 2 && card.y() >= 2);
                int end = card.x() + (int)Math.ceil(card.width()*card.scale());
                assertTrue(end <= w-2 && card.y()+Math.ceil(221*card.scale()) <= h-2);
                assertTrue(end < x || card.x() > x);
            }
        }
        assertEquals(1,PoiTooltip.matchPage(List.of(new PoiFacts.Row("Stone",""),new PoiFacts.Row("Coal Ore","")), "COAL", 1));
    }
}

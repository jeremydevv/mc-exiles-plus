package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.PoiIcon;
import dev.jeremydevv.exilesplus.navigation.TrailLine;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** North-up map of the cached wiki survey. No world scans, entity list, extra camera, or offscreen render. */
public final class MapInset {
    private static final int INK = 0xff101719, GOLD = 0xffffd05c;
    private static final int MAX_PINS = 16;
    private final WikiPoi[] pins = new WikiPoi[MAX_PINS];
    private final double[] distances = new double[MAX_PINS];
    private final int[] colors = new int[MAX_PINS];
    private PoiCatalog catalog;
    private GuideSettings settings;
    private WikiPoi target;
    private int count, size;
    private double scanX, scanZ;
    private MapGround source;
    private MapViewport view;

    void nearby(PoiCatalog places, GuideSettings prefs, WikiPoi selected, double x, double z) {
        if (places == catalog && settings == prefs && selected == target
                && Math.abs(scanX - x) < 6 && Math.abs(scanZ - z) < 6) return;
        scanX = x;
        scanZ = z;
        catalog = places;
        settings = prefs;
        target = selected;
        count = 0;
        for (var p : places.points()) {
            double dx = p.x() - x, dz = p.z() - z;
            double d = dx * dx + dz * dz;
            if (d > 112 * 112 || p.equals(selected) || !prefs.includes(p)) continue;
            if (count == MAX_PINS && distances[MAX_PINS - 1] <= d) continue;
            int i = Math.min(count, MAX_PINS - 1);
            while (i > 0 && distances[i - 1] > d) {
                distances[i] = distances[i - 1];
                pins[i] = pins[i - 1];
                colors[i] = colors[i - 1];
                i--;
            }
            pins[i] = p;
            colors[i] = PoiIcon.forKey(p.icon()).tint();
            distances[i] = d;
            if (count < MAX_PINS) count++;
        }
    }

    int pinCount() { return count; }
    WikiPoi pin(int i) { return pins[i]; }

    // Rasterize each projected segment once. Long straight stretches still meet, and
    // several sub-pixel knots in one screen pixel only produce a single fill.
    private void drawRoute(GuiGraphicsExtractor g, TrailLine route, int x, int y) {
        int lastU = Integer.MIN_VALUE, lastV = Integer.MIN_VALUE;
        var knots = route.knots();
        for (int i = 0; i < knots.size(); i++) {
            var point = knots.get(i);
            int u = view.screenX(point.x()), v = view.screenY(point.z());
            int du = i == 0 ? 0 : u - lastU, dv = i == 0 ? 0 : v - lastV;
            int steps = Math.max(Math.abs(du), Math.abs(dv));
            if (i == 0) g.fill(x + u - 1, y + v - 1, x + u + 1, y + v + 1, GOLD);
            for (int step = 1; step <= steps; step++) {
                int a = x + lastU + (int) Math.round((double) du * step / steps);
                int b = y + lastV + (int) Math.round((double) dv * step / steps);
                g.fill(a - 1, b - 1, a + 1, b + 1, GOLD);
            }
            lastU = u;
            lastV = v;
        }
    }

    public void draw(GuiGraphicsExtractor g, GuideSession session, TrailLine route, int x, int y,
                     int side, boolean showPins, boolean editing) {
        var client = Minecraft.getInstance();
        var player = session.active() ? client.player : null;
        var ground = MapBrowser.STORE.current();
        if (side < 24 || player == null && !editing) return;
        g.fill(x+1, y+2, x+side+1, y+side+2, 0x58000000);
        g.fill(x, y, x+side, y+side, editing ? GOLD : INK);
        g.fill(x+1, y+1, x+side-1, y+side-1, editing ? INK : 0xff7d8c82);
        int s = side - 4;
        x += 2;
        y += 2;
        if (view == null || source != ground || size != s) {
            view = new MapViewport(s,s);
            if (ground != null) view.bounds(ground.regions());
            source = ground;
            size = s;
        }
        var at = player == null ? null : player.getPosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        double px = at == null ? 0 : at.x, pz = at == null ? 260 : at.z;
        if (ground == null || !ground.surveyed(px, pz)) {
            g.fill(x,y,x+s,y+s,0xff192024);
            String text = ground == null ? MapBrowser.STORE.failed() ? "Retrying" : "Loading" : "Off map";
            if (client.font.width(text) > s) text = ground == null ? "..." : "—";
            g.text(client.font,text,x+(s-client.font.width(text))/2,y+s/2-4,0xffc8d6da,false);
            return;
        }
        view.follow(px, pz, s / 132.0);
        MapTexture.inset(client, g, ground, view, x, y, s);
        MapBrowser.notify(MapBrowser.Event.INSET);
        WikiPoi goal = session.destination();
        g.enableScissor(x, y, x+s, y+s);
        try {
            if (showPins) {
                nearby(session.repository().view().catalog(), session.settings(), goal, px, pz);
                for (int i = count - 1; i >= 0; i--) {
                    int u = x + view.screenX(pins[i].x()), v = y + view.screenY(pins[i].z());
                    if (u < x || u >= x+s || v < y || v >= y+s) continue;
                    g.fill(u-2,v-2,u+2,v+2,INK);
                    g.fill(u-1,v-1,u+1,v+1,colors[i]);
                }
            }
            drawRoute(g, route, x, y);
            int cx = view.screenX(px), cy = view.screenY(pz);
            // Keep north away from the destination indicator when travelling due north.
            if (s >= 40) {
                g.fill(x+1, y+1, x+12, y+11, 0xd40c191d);
                g.text(client.font, "N", x+4, y+2, 0xfff8f5e9, false);
            }
            if (goal != null) {
                int u = view.screenX(goal.x()), v = view.screenY(goal.z());
                int ox = Math.clamp(cx, 4, s - 4), oy = Math.clamp(cy, 4, s - 4);
                double factor = MapViewport.edgeFraction(ox, oy, u, v, 4, 4, s - 4, s - 4);
                u = x + (int)Math.round(ox + (u - ox) * factor);
                v = y + (int)Math.round(oy + (v - oy) * factor);
                g.fill(u-3,v-3,u+4,v+4,INK);
                g.fill(u-2,v-2,u+3,v+3,GOLD);
                if (factor >= 1) g.fill(u-1,v-1,u+2,v+2,INK);
            }
            MapCompass.draw(g,x+cx,y+cy,player == null ? 0 : player.getYRot(),s < 60 ? 6 : 8);
        } finally {
            g.disableScissor();
        }
    }
}

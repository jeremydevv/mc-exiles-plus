package dev.jeremydevv.exilesplus.guide;

import java.util.ArrayList;
import dev.jeremydevv.exilesplus.guide.TrailGeometry.Lead;
import dev.jeremydevv.exilesplus.guide.TrailGeometry.Sink;

/** Original extruded, stepped gold arrow. Compile once, then rotate the same small mesh at every turn. */
final class TrailArrow {
    private record Vertex(float forward, float up, float side, int color) { }
    private static final int INK = 0xff50320f;
    private static final float PIXEL = .050f;
    private static final Vertex[] MESH = mesh();
    private TrailArrow() { }

    static void draw(Sink out, Lead lead, double eyeX, double eyeY, double eyeZ) {
        float x = (float) (lead.x() - eyeX), y = (float) (lead.y() - eyeY), z = (float) (lead.z() - eyeZ);
        float dx = (float) lead.dx(), dz = (float) lead.dz();
        for (Vertex p : MESH) {
            out.vertex(x + dx * p.forward - dz * p.side, y + p.up, z + dz * p.forward + dx * p.side, p.color);
        }
    }

    private static Vertex[] mesh() {
        var mesh = new ArrayList<Vertex>();
        String[] rows = {
                "....#####....", "....#ooo#....", "....#*yy#....", "....#*yy#....", "....#*yy#....",
                "....#*yy#....", "....#*yy#....", "#####*yy#####", "#oooo*yyoooo#", ".#*yyyyyyyy#.",
                "..#*yyyyyy#..", "...#*yyyy#...", "....#*yy#....", ".....#*#.....", "......#......"
        };
        for (int i = 0; i < rows.length; i++) {
            String row = rows[i];
            int left = row.indexOf('#'), right = row.lastIndexOf('#') + 1;
            for (int j = left; j < right;) {
                char ink = row.charAt(j);
                int k = j + 1;
                while (k < right && row.charAt(k) == ink) k++;
                int color = switch (ink) {
                    case '*' -> 0xfffff598;
                    case 'y' -> 0xffffdc29;
                    case 'o' -> 0xffffa51b;
                    default -> INK;
                };
                face(mesh, i, i + 1, j, k, 0, color);
                j = k;
            }
            face(mesh, i, i + 1, right, left, -2, INK);
            side(mesh, i, left, i + 1, left, 0xffea8920);
            side(mesh, i + 1, right, i, right, 0xffcf720e);
            for (int dir : new int[]{-1, 1}) {
                int edge = dir < 0 ? i : i + 1;
                int j = i + dir;
                if (j < 0 || j >= rows.length) {
                    side(mesh, edge, dir < 0 ? right : left, edge, dir < 0 ? left : right, 0xffd67b10);
                } else {
                    int inset = rows[j].indexOf('#') - left;
                    if (inset <= 0) continue;
                    side(mesh, edge, dir < 0 ? left + inset : left, edge, dir < 0 ? left : left + inset, 0xffd67b10);
                    side(mesh, edge, dir < 0 ? right : right - inset, edge, dir < 0 ? right - inset : right, 0xffd67b10);
                }
            }
        }
        return mesh.toArray(Vertex[]::new);
    }

    private static Vertex point(float f, float s, float h, int color) {
        float forward = f - 7.5f;
        return new Vertex(forward * PIXEL, (h + forward * .32f) * PIXEL, (s - 6.5f) * PIXEL, color);
    }

    private static void face(ArrayList<Vertex> v, int f, int to, int s, int end, int h, int color) {
        v.add(point(f, s, h, color));
        v.add(point(f, end, h, color));
        v.add(point(to, end, h, color));
        v.add(point(to, s, h, color));
    }

    private static void side(ArrayList<Vertex> v, int f, int s, int to, int end, int color) {
        v.add(point(f, s, 0, color));
        v.add(point(to, end, 0, color));
        v.add(point(to, end, -1.5f, color));
        v.add(point(f, s, -1.5f, color));
        v.add(point(f, s, -1.5f, INK));
        v.add(point(to, end, -1.5f, INK));
        v.add(point(to, end, -2, INK));
        v.add(point(f, s, -2, INK));
    }
}

/*
 * Copyright 2026 Bad Monkey, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ai.badmonkey.agentspaces.a2ui.geo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes the shared hex vectors, {@code src/test/resources/vectors/hexgrid.json} (srad/agentspaces-geo.md
 * GEO-M-13): 200 points, each with its id, centre and boundary at both sizes ({@link HexGrid#R9}, {@link HexGrid#R8}),
 * and the refusals. The Java and TypeScript grids both pass them. The points are fixed by a seed, so the file only
 * changes when the grid does; {@code HexGridTest} fails when the file and this generator disagree. Run from the module:
 * {@code java ... HexGridVectors src/test/resources/vectors/hexgrid.json}.
 */
final class HexGridVectors {

    static final Path FILE = Path.of("src/test/resources/vectors/hexgrid.json");
    static final int[] SIZES = {HexGrid.R9, HexGrid.R8};

    /** One refused input and the words its refusal starts with. */
    record Refused(double lat, double lon, int size, String error) {
    }

    private HexGridVectors() {
    }

    /** The 200 points, {@code {lat, lon}}, in the file's order. */
    static List<double[]> points() {
        List<double[]> out = new ArrayList<>();
        Random r = new Random(31);
        // 100 in and around Denver, where the city data sits
        for (int i = 0; i < 100; i++) {
            out.add(new double[]{round7(39.60 + r.nextDouble() * 0.25), round7(-105.15 + r.nextDouble() * 0.35)});
        }
        // 40 over the world
        for (int i = 0; i < 40; i++) {
            out.add(new double[]{round7(-80 + r.nextDouble() * 160), round7(-180 + r.nextDouble() * 360)});
        }
        // 12 on and beside the antimeridian: 180 and -180 are one line
        for (double lat : new double[]{0, 51.5, -36.8}) {
            for (double lon : new double[]{180, -180, 179.9999999, -179.99}) {
                out.add(new double[]{lat, lon});
            }
        }
        // 10 at the latitude limit and inside it
        for (double lat : new double[]{HexGrid.MAX_LAT, 85.0511287, 85.05, 84.9, 80}) {
            out.add(new double[]{lat, 12.5});
            out.add(new double[]{-lat, -12.5});
        }
        // 8 at the origin, where the grid is anchored
        double[][] origin = {{0, 0}, {0, 1e-9}, {1e-9, 0}, {-1e-9, -1e-9}, {0.0015, 0.002}, {-0.0015, -0.002}, {0.001, -0.0035}, {-0.003, 0.0011}};
        for (double[] p : origin) {
            out.add(p);
        }
        // 30 on the grid's own lines near Denver: 10 centres and 20 corners of r9 hexes, the near-ties
        String start = HexGrid.hex(39.7392, -104.9848, HexGrid.R9);
        HexGrid.Cell c = HexGrid.parse(start);
        for (int i = 0; i < 10; i++) {
            String id = new HexGrid.Cell(HexGrid.R9, c.q() + i * 3 - 13, c.r() + (i % 4) * 2 - 3).id();
            out.add(HexGrid.center(id));
            double[][] b = HexGrid.boundary(id);
            out.add(b[i % 6]);
            out.add(b[(i + 3) % 6]);
        }
        if (out.size() != 200) {
            throw new IllegalStateException("200 points, not " + out.size());
        }
        return out;
    }

    /** The refused inputs, each with the start of its refusal. */
    static List<Refused> refused() {
        return List.of(
                new Refused(90, 0, HexGrid.R9, "latitude 90.0 is beyond"),
                new Refused(-90, 0, HexGrid.R9, "latitude -90.0 is beyond"),
                new Refused(85.06, 10, HexGrid.R9, "latitude 85.06 is beyond"),
                new Refused(-85.0511288, 10, HexGrid.R8, "latitude -85.0511288 is beyond"),
                new Refused(39.74, 180.0000001, HexGrid.R9, "longitude 180.0000001 is outside"),
                new Refused(39.74, -181, HexGrid.R8, "longitude -181.0 is outside"),
                new Refused(39.74, -104.99, 0, "hex size 0 is outside"),
                new Refused(39.74, -104.99, 1_000_001, "hex size 1000001 is outside"));
    }

    /** The file's text: one point a line, so a diff names the point that moved. */
    static String text() {
        StringBuilder s = new StringBuilder();
        s.append("{\n");
        s.append("  \"about\": \"Shared vectors of the pointy-top axial hex grid on Web Mercator metres (srad/agentspaces-geo.md GEO-M-13). ")
                .append("Each point holds its id, centre and boundary at each size; the boundary is six [lat, lon] corners from the north one clockwise, ")
                .append("rounded to 6 decimals. Written by HexGridVectors; Java (HexGrid) and TypeScript (geo/hexgrid.ts) must pass every line.\",\n");
        s.append("  \"radius\": ").append(HexGrid.R).append(",\n");
        s.append("  \"maxLat\": ").append(HexGrid.MAX_LAT).append(",\n");
        s.append("  \"sizes\": [").append(SIZES[0]).append(", ").append(SIZES[1]).append("],\n");
        s.append("  \"points\": [\n");
        List<double[]> pts = points();
        for (int i = 0; i < pts.size(); i++) {
            double[] p = pts.get(i);
            s.append("    {\"lat\": ").append(num(p[0])).append(", \"lon\": ").append(num(p[1])).append(", \"hexes\": [");
            for (int k = 0; k < SIZES.length; k++) {
                String id = HexGrid.hex(p[0], p[1], SIZES[k]);
                s.append(k == 0 ? "" : ", ").append("{\"size\": ").append(SIZES[k]).append(", \"id\": \"").append(id).append("\", \"center\": ")
                        .append(pair(HexGrid.center(id))).append(", \"boundary\": [");
                double[][] b = HexGrid.boundary(id);
                for (int j = 0; j < b.length; j++) {
                    s.append(j == 0 ? "" : ", ").append(pair(b[j]));
                }
                s.append("]}");
            }
            s.append("]}").append(i + 1 < pts.size() ? "," : "").append('\n');
        }
        s.append("  ],\n");
        s.append("  \"refused\": [\n");
        List<Refused> no = refused();
        for (int i = 0; i < no.size(); i++) {
            Refused f = no.get(i);
            s.append("    {\"lat\": ").append(num(f.lat())).append(", \"lon\": ").append(num(f.lon())).append(", \"size\": ").append(f.size())
                    .append(", \"error\": \"").append(f.error()).append("\"}").append(i + 1 < no.size() ? "," : "").append('\n');
        }
        s.append("  ]\n");
        s.append("}\n");
        return s.toString();
    }

    private static String pair(double[] p) {
        return "[" + num(p[0]) + ", " + num(p[1]) + "]";
    }

    /** A double as JSON: Java's shortest round-trip form, which JSON.parse reads back to the same bits. */
    private static String num(double v) {
        return Double.toString(v);
    }

    private static double round7(double v) {
        return Math.round(v * 1e7) / 1e7;
    }

    public static void main(String[] args) throws IOException {
        Path out = args.length > 0 ? Path.of(args[0]) : FILE;
        Files.writeString(out, text(), StandardCharsets.UTF_8);
        System.out.println("wrote " + out);
    }
}

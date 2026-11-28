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

import java.util.ArrayList;
import java.util.List;

/**
 * A pure hex grid for map overlays: pointy-top axial hexes on Web Mercator (EPSG:3857) metres, anchored at the
 * projection's origin, so a hex has the same id wherever it is computed, with no native library and no network.
 *
 * <p>The id is {@code hx:<size>:<q>,<r>}: {@code size} is the hex edge in Web Mercator metres (the ground edge is
 * {@code size * cos(lat)}), and {@code q} and {@code r} are the axial coordinates, {@code r} growing northward. The
 * grid's name leads the id, so another grid (an H3 cell as {@code h3:<res>:<id>}) can sit beside it.
 *
 * <p>The TypeScript twin ({@code @agentspaces/a2ui-react}, {@code geo/hexgrid.ts}) computes the same ids and corners,
 * and both pass the shared vectors in {@code src/test/resources/vectors/hexgrid.json}. To give the same bits in both
 * languages the arithmetic below is spelled out step by step, and the transcendental functions are fdlibm's
 * ({@link StrictMath} here, V8's {@code Math} there):
 *
 * <ol>
 *   <li><b>Refuse</b> a latitude or longitude that is not finite, a latitude beyond {@link #MAX_LAT} either way (the
 *       poles have no Web Mercator y), a longitude outside -180 to 180, and a size outside 1 to 1,000,000.</li>
 *   <li><b>Project.</b> A longitude of exactly 180 is taken as -180 (the antimeridian is one line).
 *       {@code x = R * (lon * D2R)}, {@code y = R * log(tan(PI / 4 + (lat * D2R) / 2))}, with {@code R = 6378137},
 *       {@code D2R = PI / 180}.</li>
 *   <li><b>Fractional axial.</b> {@code qf = (sqrt(3) / 3 * x - y / 3) / size}, {@code rf = (2 / 3 * y) / size}, the
 *       constants {@code sqrt(3) / 3} and {@code 2 / 3} computed once as doubles.</li>
 *   <li><b>Round</b> to the nearest centre, which is what cube rounding computes: of the four candidates
 *       {@code (floor(qf), floor(rf))}, {@code (floor(qf), floor(rf) + 1)}, {@code (floor(qf) + 1, floor(rf))} and
 *       {@code (floor(qf) + 1, floor(rf) + 1)}, in that order, the one with the least {@code dq * dq + dq * dr + dr * dr}
 *       ({@code dq = qf - q}, {@code dr = rf - r}, summed left to right), the first on a tie: ties go toward the smaller
 *       {@code q}, then the smaller {@code r}.</li>
 *   <li><b>Corners.</b> The centre is {@code cx = size * sqrt(3) * (q + r / 2)}, {@code cy = size * 1.5 * r}; with
 *       {@code w = size * sqrt(3) / 2} and {@code h = size / 2} the six corners, from the north one clockwise, are
 *       {@code (cx, cy + size)}, {@code (cx + w, cy + h)}, {@code (cx + w, cy - h)}, {@code (cx, cy - size)},
 *       {@code (cx - w, cy - h)} and {@code (cx - w, cy + h)}. Each goes back by {@code lon = x / R * R2D},
 *       {@code lat = (2 * atan(exp(y / R)) - PI / 2) * R2D}, {@code R2D = 180 / PI}, and each is rounded to 6 decimals,
 *       {@code round(v * 1e6) / 1e6} with ties toward positive infinity. Corners are not wrapped: a hex on the
 *       antimeridian has corners just beyond -180, so its polygon stays one piece on the map.</li>
 * </ol>
 *
 * <p>Two sizes are named: {@link #R9} (225, a ground edge of about 173 m at Denver) and
 * {@link #R8} (600, about 461 m).
 */
public final class HexGrid {

    /** The fine size: a 225 m Web Mercator edge, about 173 m on the ground at Denver's 39.74 degrees. */
    public static final int R9 = 225;
    /** The overview size: a 600 m Web Mercator edge, about 461 m on the ground at Denver. */
    public static final int R8 = 600;
    /** The id's grid name. */
    public static final String PREFIX = "hx";
    /** The WGS 84 semi-major axis, Web Mercator's sphere. */
    public static final double R = 6378137.0;
    /** Web Mercator's latitude limit, {@code atan(sinh(PI))} in degrees: the map is square up to here. */
    public static final double MAX_LAT = 85.05112877980659;
    /** The largest size an id may carry. */
    public static final int MAX_SIZE = 1_000_000;

    static final double D2R = Math.PI / 180;
    static final double R2D = 180 / Math.PI;
    static final double QUARTER_PI = Math.PI / 4;
    static final double HALF_PI = Math.PI / 2;
    static final double SQRT3 = Math.sqrt(3.0);
    static final double THIRD_SQRT3 = SQRT3 / 3.0;
    static final double TWO_THIRDS = 2.0 / 3.0;

    /** One hex: its size and its axial coordinates. */
    public record Cell(int size, int q, int r) {

        public Cell {
            checkSize(size);
        }

        /** The id, {@code hx:<size>:<q>,<r>}. */
        public String id() {
            return PREFIX + ":" + size + ":" + q + "," + r;
        }

        @Override
        public String toString() {
            return id();
        }
    }

    private HexGrid() {
    }

    /** The id of the hex of {@code size} that holds a WGS 84 point. */
    public static String hex(double lat, double lon, int size) {
        return cell(lat, lon, size).id();
    }

    /** The hex of {@code size} that holds a WGS 84 point; refused, by name, as the class says. */
    public static Cell cell(double lat, double lon, int size) {
        checkSize(size);
        if (!Double.isFinite(lat)) {
            throw new IllegalArgumentException("latitude is not a finite number: " + lat);
        }
        if (!Double.isFinite(lon)) {
            throw new IllegalArgumentException("longitude is not a finite number: " + lon);
        }
        if (lat > MAX_LAT || lat < -MAX_LAT) {
            throw new IllegalArgumentException("latitude " + lat + " is beyond Web Mercator's " + MAX_LAT + " either way (the poles have no hex)");
        }
        if (lon > 180 || lon < -180) {
            throw new IllegalArgumentException("longitude " + lon + " is outside -180 to 180");
        }
        double l = lon == 180 ? -180 : lon;
        double x = R * (l * D2R);
        double y = R * StrictMath.log(StrictMath.tan(QUARTER_PI + (lat * D2R) / 2));
        double qf = (THIRD_SQRT3 * x - y / 3.0) / size;
        double rf = (TWO_THIRDS * y) / size;
        int[] qr = round(qf, rf);
        return new Cell(size, qr[0], qr[1]);
    }

    /** The nearest axial centre to a fractional one, ties toward the smaller q, then the smaller r (step 4). */
    static int[] round(double qf, double rf) {
        int q0 = (int) Math.floor(qf);
        int r0 = (int) Math.floor(rf);
        int[][] candidates = {{q0, r0}, {q0, r0 + 1}, {q0 + 1, r0}, {q0 + 1, r0 + 1}};
        int[] best = candidates[0];
        double least = Double.POSITIVE_INFINITY;
        for (int[] c : candidates) {
            double dq = qf - c[0];
            double dr = rf - c[1];
            double d = dq * dq + dq * dr + dr * dr;
            if (d < least) {
                least = d;
                best = c;
            }
        }
        return best;
    }

    /** Reads an id; a malformed one is refused, by name. */
    public static Cell parse(String id) {
        if (id == null || !id.startsWith(PREFIX + ":")) {
            throw new IllegalArgumentException("not a hex id (hx:<size>:<q>,<r>): " + id);
        }
        String[] parts = id.split(":", -1);
        if (parts.length != 3) {
            throw new IllegalArgumentException("not a hex id (hx:<size>:<q>,<r>): " + id);
        }
        String[] qr = parts[2].split(",", -1);
        if (qr.length != 2) {
            throw new IllegalArgumentException("not a hex id (hx:<size>:<q>,<r>): " + id);
        }
        try {
            int size = canonicalInt(parts[1], id);
            return new Cell(size, canonicalInt(qr[0], id), canonicalInt(qr[1], id));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a hex id (hx:<size>:<q>,<r>): " + id, e);
        }
    }

    /** An integer written as {@link Integer#toString} writes it, so one hex has one id. */
    private static int canonicalInt(String s, String id) {
        int v = Integer.parseInt(s);
        if (!Integer.toString(v).equals(s)) {
            throw new IllegalArgumentException("not a canonical hex id (hx:<size>:<q>,<r>): " + id);
        }
        return v;
    }

    /** The centre of a hex, {@code {lat, lon}}, rounded to 6 decimals. */
    public static double[] center(String id) {
        Cell c = parse(id);
        double[] m = centre(c);
        return latLon(m[0], m[1]);
    }

    /** The six corners of a hex, each {@code {lat, lon}} rounded to 6 decimals, from the north corner clockwise (step 5). */
    public static double[][] boundary(String id) {
        Cell c = parse(id);
        double[] m = centre(c);
        double cx = m[0];
        double cy = m[1];
        double size = c.size();
        double w = size * SQRT3 / 2.0;
        double h = size / 2.0;
        return new double[][]{
            latLon(cx, cy + size),
            latLon(cx + w, cy + h),
            latLon(cx + w, cy - h),
            latLon(cx, cy - size),
            latLon(cx - w, cy - h),
            latLon(cx - w, cy + h)};
    }

    /** The boundary as a closed GeoJSON ring, {@code [lon, lat]} pairs, the north corner first and last (RFC 7946 order is not imposed). */
    public static List<List<Double>> ring(String id) {
        double[][] b = boundary(id);
        List<List<Double>> out = new ArrayList<>(7);
        for (double[] p : b) {
            out.add(List.of(p[1], p[0]));
        }
        out.add(List.of(b[0][1], b[0][0]));
        return out;
    }

    /** The six neighbours' ids, east first, then counter-clockwise: (+1,0), (+1,-1), (0,-1), (-1,0), (-1,+1), (0,+1). */
    public static List<String> neighbours(String id) {
        Cell c = parse(id);
        int[][] d = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};
        List<String> out = new ArrayList<>(6);
        for (int[] s : d) {
            out.add(new Cell(c.size(), c.q() + s[0], c.r() + s[1]).id());
        }
        return out;
    }

    /** The number of hex steps between two hexes of one size; refused when the sizes differ. */
    public static int distance(String a, String b) {
        Cell x = parse(a);
        Cell y = parse(b);
        if (x.size() != y.size()) {
            throw new IllegalArgumentException("hexes of two sizes have no distance: " + a + ", " + b);
        }
        long dq = (long) x.q() - y.q();
        long dr = (long) x.r() - y.r();
        return (int) ((Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2);
    }

    /** The centre in Web Mercator metres, {@code {x, y}} (step 5). */
    static double[] centre(Cell c) {
        double size = c.size();
        double cx = size * SQRT3 * (c.q() + c.r() / 2.0);
        double cy = size * 1.5 * c.r();
        return new double[]{cx, cy};
    }

    private static double[] latLon(double x, double y) {
        double lon = x / R * R2D;
        double lat = (2 * StrictMath.atan(StrictMath.exp(y / R)) - HALF_PI) * R2D;
        return new double[]{round6(lat), round6(lon)};
    }

    static double round6(double v) {
        return Math.round(v * 1e6) / 1e6;
    }

    private static void checkSize(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("hex size " + size + " is outside 1 to " + MAX_SIZE);
        }
    }
}

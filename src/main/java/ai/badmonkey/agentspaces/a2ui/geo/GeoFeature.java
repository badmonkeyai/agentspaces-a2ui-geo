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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * An object an agent publishes for a map (srad/agentspaces-geo.md §3.1): a GeoJSON Feature (RFC 7946 §3.2) with five
 * foreign members (§6.1), so any GIS tool reads it and any page that subscribes to its kind draws, picks, searches and
 * lists it with no code of its own. Type IRI {@code https://badmonkey.ai/agentspaces/a2ui-geo/v1/GeoFeature}, in the
 * group's {@code features} space; a newer entry with the same id replaces the older one.
 *
 * <p>Every rule is checked here and a breach names its field (GEO-F-01): the geometry is a Point, MultiPoint,
 * LineString, MultiLineString, Polygon or MultiPolygon of WGS 84 positions, at most 10,000 of them, with closed rings;
 * the geometry holds no member but {@code type}, {@code coordinates} and an optional {@code bbox}; the properties are
 * at most 64 KiB and two levels deep, with no null value; the style is a closed grammar of hex colours, numbers in range
 * and icon names, so no CSS, URL or markup reaches a page from a feature (GEO-Q-11). A position may carry an altitude
 * in metres as its third number (GEO-F-20).
 *
 * @param schemaVersion 1
 * @param type          {@code Feature}, as GeoJSON
 * @param id            1 to 128 characters, unique within its space
 * @param geometry      a GeoJSON geometry object
 * @param properties    the free fields the details card shows
 * @param kind          a dotted lower-case name such as {@code track.ship}, which selects the layer, the style and the card
 * @param label         at most 120 characters, drawn as text and searched; empty for none
 * @param style         a closed set: color, fill, stroke, opacity, width, icon, size, heading
 * @param at            when the object was observed; the time the record is made when absent
 * @param severity      info, warning, serious or critical; null for none
 * @param links         edges to other features by id, at most 64
 */
public record GeoFeature(int schemaVersion, String type, String id, Map<String, Object> geometry, Map<String, Object> properties,
                         String kind, String label, Map<String, Object> style, Instant at,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String severity,
                         @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Link> links) {

    public static final int VERSION = 1;
    public static final String NAMESPACE = "https://badmonkey.ai/agentspaces/a2ui-geo/v1/";
    public static final String IRI = NAMESPACE + "GeoFeature";
    /** The space a group's features live in by default. */
    public static final String SPACE = "features";
    public static final int MAX_POSITIONS = 10_000;
    public static final int MAX_PROPERTIES_BYTES = 64 * 1024;
    public static final int MAX_LINKS = 64;
    public static final Set<String> GEOMETRIES = Set.of("Point", "MultiPoint", "LineString", "MultiLineString", "Polygon", "MultiPolygon");
    public static final Set<String> SEVERITIES = Set.of("info", "warning", "serious", "critical");
    /** The icon set the map draws (the renderer's {@code viz/geo.ts}). */
    public static final Set<String> ICONS = Set.of("dot", "pin", "truck", "van", "car", "plane", "ship", "person", "arrow");
    static final Pattern KIND = Pattern.compile("[a-z][a-z0-9_-]*(\\.[a-z0-9_-]+)*");
    static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    /** One edge to another feature: its relation and the other feature's id. */
    public record Link(String rel, String id) {
        public Link {
            if (rel == null || rel.isBlank() || rel.length() > 64) {
                throw new IllegalArgumentException("a link's rel is 1 to 64 characters");
            }
            if (id == null || id.isBlank() || id.length() > 128) {
                throw new IllegalArgumentException("a link's id is 1 to 128 characters");
            }
        }
    }

    public GeoFeature {
        if (schemaVersion != VERSION) {
            throw new IllegalArgumentException("a GeoFeature has schemaVersion 1: " + schemaVersion);
        }
        if (!"Feature".equals(type)) {
            throw new IllegalArgumentException("a GeoFeature's type is Feature, as GeoJSON's: " + type);
        }
        if (id == null || id.isBlank() || id.length() > 128 || id.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new IllegalArgumentException("a GeoFeature's id is 1 to 128 characters with no control character");
        }
        if (kind == null || kind.length() > 64 || !KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("a GeoFeature's kind is a dotted lower-case name such as track.ship: " + kind);
        }
        Objects.requireNonNull(geometry, "geometry");
        Geometry.check(geometry);
        noNulls(properties, "properties");
        properties = properties == null ? Map.of() : Map.copyOf(properties);
        checkProperties(properties);
        label = label == null ? "" : label;
        if (label.length() > 120 || label.chars().anyMatch(c -> c < 0x20 && c != '\t')) {
            throw new IllegalArgumentException("a GeoFeature's label is at most 120 characters with no control character");
        }
        noNulls(style, "style");
        style = style == null ? Map.of() : Map.copyOf(style);
        checkStyle(style, "style");
        at = at == null ? Instant.now() : at;
        if (severity != null && !SEVERITIES.contains(severity)) {
            throw new IllegalArgumentException("a GeoFeature's severity is one of " + SEVERITIES + ": " + severity);
        }
        links = links == null ? List.of() : List.copyOf(links);
        if (links.size() > MAX_LINKS) {
            throw new IllegalArgumentException("a GeoFeature has at most 64 links: " + links.size());
        }
        geometry = Map.copyOf(geometry);
    }

    /** The number of positions in the geometry. */
    public int positions() {
        return Geometry.positions(geometry);
    }

    /** The bounds as west, south, east, north. */
    public double[] bounds() {
        return Geometry.bounds(geometry);
    }

    /** Refuses a style outside the closed grammar of §3.1, naming the key ({@code prefix} names where it sits). */
    static void checkStyle(Map<String, Object> style, String prefix) {
        for (Map.Entry<String, Object> e : style.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            String where = prefix + "." + k;
            switch (k) {
                case "color", "fill", "stroke" -> {
                    if (!(v instanceof String s) || !HEX.matcher(s).matches()) {
                        throw new IllegalArgumentException(where + " is a hex colour #rrggbb: " + v);
                    }
                }
                case "opacity" -> range(where, v, 0, 1);
                case "width" -> range(where, v, 1, 8);
                case "size" -> range(where, v, 1, 64);
                case "heading" -> range(where, v, 0, 360);
                case "icon" -> {
                    if (!(v instanceof String s) || !ICONS.contains(s)) {
                        throw new IllegalArgumentException(where + " is one of " + ICONS + ": " + v);
                    }
                }
                default -> throw new IllegalArgumentException(where + " is not a style key; the keys are color, fill, stroke, opacity, width, icon, size and heading");
            }
        }
    }

    private static void range(String where, Object v, double lo, double hi) {
        if (!(v instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < lo || n.doubleValue() > hi) {
            throw new IllegalArgumentException(where + " is a number from " + lo + " to " + hi + ": " + v);
        }
    }

    /**
     * Refuses a null value, naming its key: the strict reader refuses a null in a map field, so a record that held one
     * could never be read back, and the copy that follows would fail without saying which key.
     */
    private static void noNulls(Map<String, Object> map, String prefix) {
        if (map != null) {
            for (Map.Entry<String, Object> e : map.entrySet()) {
                if (e.getValue() == null) {
                    throw new IllegalArgumentException(prefix + "." + e.getKey() + " is null; leave the key out instead");
                }
            }
        }
    }

    private static void checkProperties(Map<String, Object> properties) {
        for (Map.Entry<String, Object> e : properties.entrySet()) {
            depth("properties." + e.getKey(), e.getValue(), 1);
        }
        int bytes;
        try {
            bytes = JSON.writeValueAsString(properties).getBytes(StandardCharsets.UTF_8).length;
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalArgumentException("a GeoFeature's properties are JSON values: " + ex.getOriginalMessage());
        }
        if (bytes > MAX_PROPERTIES_BYTES) {
            throw new IllegalArgumentException("a GeoFeature's properties are at most 64 KiB: " + bytes + " bytes");
        }
    }

    private static void depth(String where, Object v, int level) {
        if (v instanceof Map<?, ?> m) {
            if (level >= 2 && !m.isEmpty()) {
                throw new IllegalArgumentException(where + " nests past a depth of 2; flatten it");
            }
            m.forEach((k, inner) -> depth(where + "." + k, inner, level + 1));
        } else if (v instanceof List<?> l) {
            if (level >= 2 && l.stream().anyMatch(x -> x instanceof Map || x instanceof List)) {
                throw new IllegalArgumentException(where + " nests past a depth of 2; flatten it");
            }
            l.forEach(inner -> depth(where, inner, level + 1));
        } else if (v != null && !(v instanceof String || v instanceof Number || v instanceof Boolean)) {
            throw new IllegalArgumentException(where + " is a string, a number, a boolean, a list or an object: " + v.getClass().getSimpleName());
        }
    }

    /** The GeoJSON geometry rules (RFC 7946 §3.1), with the position and size bounds of §3.1 of the SRAD. */
    static final class Geometry {

        private Geometry() {
        }

        static void check(Map<String, Object> g) {
            Object type = g.get("type");
            if ("GeometryCollection".equals(type)) {
                throw new IllegalArgumentException("a GeoFeature's geometry is not a GeometryCollection; publish one feature per geometry");
            }
            if (!(type instanceof String t) || !GEOMETRIES.contains(t)) {
                throw new IllegalArgumentException("a GeoFeature's geometry.type is one of " + GEOMETRIES + ": " + type);
            }
            // a geometry holds only the members RFC 7946 gives it, because any other member would ride past the
            // position count and the size bounds below to every page that draws the feature (GEO-Q-12)
            for (Map.Entry<String, Object> e : g.entrySet()) {
                String key = String.valueOf(e.getKey());
                switch (key) {
                    case "type", "coordinates" -> { }
                    case "bbox" -> bbox(e.getValue());
                    case "crs" -> throw new IllegalArgumentException(
                            "a GeoFeature's geometry.crs is reserved: version 1 has none, and its absence means WGS 84");
                    default -> throw new IllegalArgumentException("geometry." + key
                            + " is not a geometry member; a geometry has type, coordinates and an optional bbox");
                }
            }
            Object c = g.get("coordinates");
            switch (t) {
                case "Point" -> position(c);
                case "MultiPoint" -> list(c, 1, "a MultiPoint").forEach(Geometry::position);
                case "LineString" -> line(c);
                case "MultiLineString" -> list(c, 1, "a MultiLineString").forEach(Geometry::line);
                case "Polygon" -> polygon(c);
                default -> list(c, 1, "a MultiPolygon").forEach(Geometry::polygon);
            }
            int n = positions(g);
            if (n > MAX_POSITIONS) {
                throw new IllegalArgumentException("a GeoFeature's geometry has at most 10000 positions: " + n);
            }
        }

        /** RFC 7946 §5: a bounding box is 2n finite numbers, the lowest corner then the highest, for 2 or 3 axes. */
        private static void bbox(Object b) {
            if (!(b instanceof List<?> l) || (l.size() != 4 && l.size() != 6)
                    || !l.stream().allMatch(x -> x instanceof Number n && Double.isFinite(n.doubleValue()))) {
                throw new IllegalArgumentException("a GeoFeature's geometry.bbox is 4 or 6 finite numbers: " + b);
            }
        }

        private static List<?> list(Object c, int min, String what) {
            if (!(c instanceof List<?> l) || l.size() < min) {
                throw new IllegalArgumentException(what + "'s coordinates are a list of at least " + min);
            }
            return l;
        }

        private static void line(Object c) {
            List<?> l = list(c, 1, "a LineString");
            if (l.size() < 2) {
                throw new IllegalArgumentException("a LineString has at least two positions");
            }
            l.forEach(Geometry::position);
        }

        private static void polygon(Object c) {
            for (Object ring : list(c, 1, "a Polygon")) {
                List<?> r = list(ring, 1, "a Polygon's ring");
                if (r.size() < 4) {
                    throw new IllegalArgumentException("a Polygon's ring has at least four positions and is closed (its last is its first)");
                }
                r.forEach(Geometry::position);
                if (!r.get(0).equals(r.get(r.size() - 1)) && !samePosition(r.get(0), r.get(r.size() - 1))) {
                    throw new IllegalArgumentException("a Polygon's ring is closed: its last position is its first");
                }
            }
        }

        private static boolean samePosition(Object a, Object b) {
            List<?> x = (List<?>) a;
            List<?> y = (List<?>) b;
            if (x.size() != y.size()) {
                return false;
            }
            for (int i = 0; i < x.size(); i++) {
                if (((Number) x.get(i)).doubleValue() != ((Number) y.get(i)).doubleValue()) {
                    return false;
                }
            }
            return true;
        }

        private static void position(Object p) {
            if (!(p instanceof List<?> l) || l.size() < 2 || l.size() > 3 || !l.stream().allMatch(x -> x instanceof Number)) {
                throw new IllegalArgumentException("a position is [longitude, latitude] or [longitude, latitude, altitude]: " + p);
            }
            double lon = ((Number) l.get(0)).doubleValue();
            double lat = ((Number) l.get(1)).doubleValue();
            if (!Double.isFinite(lon) || !Double.isFinite(lat) || (l.size() == 3 && !Double.isFinite(((Number) l.get(2)).doubleValue()))) {
                throw new IllegalArgumentException("a position's numbers are finite: " + p);
            }
            if (lon < -180 || lon > 180) {
                throw new IllegalArgumentException("a position's longitude is from -180 to 180: " + lon);
            }
            if (lat < -90 || lat > 90) {
                throw new IllegalArgumentException("a position's latitude is from -90 to 90: " + lat);
            }
        }

        static int positions(Map<String, Object> g) {
            return count(g.get("coordinates"));
        }

        private static int count(Object c) {
            if (c instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof Number) {
                return 1;
            }
            int n = 0;
            if (c instanceof List<?> l) {
                for (Object x : l) {
                    n += count(x);
                }
            }
            return n;
        }

        static double[] bounds(Map<String, Object> g) {
            double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            walk(g.get("coordinates"), b);
            return b;
        }

        private static void walk(Object c, double[] b) {
            if (c instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof Number) {
                double lon = ((Number) l.get(0)).doubleValue();
                double lat = ((Number) l.get(1)).doubleValue();
                b[0] = Math.min(b[0], lon);
                b[1] = Math.min(b[1], lat);
                b[2] = Math.max(b[2], lon);
                b[3] = Math.max(b[3], lat);
            } else if (c instanceof List<?> l) {
                l.forEach(x -> walk(x, b));
            }
        }
    }
}

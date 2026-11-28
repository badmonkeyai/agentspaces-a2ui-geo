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

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a {@link GeoFeature}: a point, a line or a polygon, then its label, properties, style, time, severity and
 * links. {@link Builder#build} checks every rule of the record and names the field that breaks one.
 *
 * <pre>{@code
 * GeoFeature ship = GeoFeatures.point("ship-217", "track.ship.cargo", -3.0123, 53.4087)
 *         .label("MV Northgate").style(Map.of("icon", "ship", "heading", 74)).at(Instant.now()).build();
 * space.write(ship, Lease.of(Duration.ofMinutes(5)), Map.of("kind", ship.kind()));
 * }</pre>
 */
public final class GeoFeatures {

    private GeoFeatures() {
    }

    /** A point at a longitude and a latitude, WGS 84. */
    public static Builder point(String id, String kind, double lon, double lat) {
        return new Builder(id, kind, geometry("Point", List.of(lon, lat)));
    }

    /** A line through at least two positions, each {@code [lon, lat]}. */
    public static Builder line(String id, String kind, List<List<Double>> positions) {
        return new Builder(id, kind, geometry("LineString", positions));
    }

    /** A polygon: rings of positions, the first the outline, each closed (its last position is its first). */
    public static Builder polygon(String id, String kind, List<List<List<Double>>> rings) {
        return new Builder(id, kind, geometry("Polygon", rings));
    }

    /** Any GeoJSON geometry, as a map with its type and coordinates. */
    public static Builder of(String id, String kind, Map<String, Object> geometry) {
        return new Builder(id, kind, geometry);
    }

    private static Map<String, Object> geometry(String type, Object coordinates) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("type", type);
        g.put("coordinates", coordinates);
        return g;
    }

    /** The fields of a feature before it is checked. */
    public static final class Builder {
        private final String id;
        private final String kind;
        private final Map<String, Object> geometry;
        private Map<String, Object> properties = Map.of();
        private String label = "";
        private Map<String, Object> style = Map.of();
        private Instant at;
        private String severity;
        private final List<GeoFeature.Link> links = new ArrayList<>();

        Builder(String id, String kind, Map<String, Object> geometry) {
            this.id = id;
            this.kind = kind;
            this.geometry = geometry;
        }

        public Builder label(String label) {
            this.label = label;
            return this;
        }

        public Builder properties(Map<String, Object> properties) {
            this.properties = properties;
            return this;
        }

        public Builder style(Map<String, Object> style) {
            this.style = style;
            return this;
        }

        public Builder at(Instant at) {
            this.at = at;
            return this;
        }

        public Builder severity(String severity) {
            this.severity = severity;
            return this;
        }

        public Builder link(String rel, String otherId) {
            links.add(new GeoFeature.Link(rel, otherId));
            return this;
        }

        public GeoFeature build() {
            return new GeoFeature(GeoFeature.VERSION, "Feature", id, geometry, properties, kind, label, style, at, severity, links);
        }
    }
}

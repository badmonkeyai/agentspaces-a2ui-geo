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

import ai.badmonkey.agentspaces.common.codec.CborCodec;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The GeoFeature of srad/agentspaces-geo.md §3.1 (GEO-F-01, GEO-Q-10 to Q-12, GEO-Q-30): a GeoJSON Feature (RFC 7946)
 * with a kind, a label, a style, a time, a severity and links, refused by name when it breaks a rule, and pinned in
 * its canonical bytes.
 */
class GeoFeatureTest {

    static final CborCodec CODEC = CborCodec.defaultCodec();
    static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
    static final Instant AT = Instant.parse("2026-11-12T09:14:03Z");

    static GeoFeature ship() {
        return GeoFeatures.point("ship-217", "track.ship.cargo", -3.0123, 53.4087)
                .label("MV Northgate")
                .properties(Map.of("mmsi", "235012345", "speed_kn", 11.2, "destination", "Berth 4"))
                .style(Map.of("icon", "ship", "color", "#8888cc", "heading", 74))
                .at(AT)
                .severity("info")
                .link("bound-for", "berth-4")
                .build();
    }

    @Test
    void aPointALineAndAPolygonAreFeatures() {
        GeoFeature p = ship();
        assertThat(p.type()).isEqualTo("Feature");
        assertThat(p.geometry()).containsEntry("type", "Point");
        assertThat(p.positions()).isEqualTo(1);
        GeoFeature line = GeoFeatures.line("route-9", "route.ferry", List.of(List.of(-3.0, 53.4), List.of(-3.1, 53.45), List.of(-3.2, 53.5))).at(AT).build();
        assertThat(line.positions()).isEqualTo(3);
        GeoFeature berth = GeoFeatures.polygon("berth-4", "area.berth", List.of(List.of(List.of(-3.01, 53.40), List.of(-3.00, 53.40),
                List.of(-3.00, 53.41), List.of(-3.01, 53.41), List.of(-3.01, 53.40)))).label("Berth 4").style(Map.of("fill", "#29261e", "stroke", "#9a8139", "opacity", 0.6)).at(AT).build();
        assertThat(berth.geometry()).containsEntry("type", "Polygon");
        assertThat(berth.bounds()).containsExactly(-3.01, 53.40, -3.00, 53.41);
        assertThat(p.bounds()).containsExactly(-3.0123, 53.4087, -3.0123, 53.4087);
    }

    @Test
    void theRecordRefusesWhatSection31RefusesNamingTheField() {
        assertThatThrownBy(() -> GeoFeatures.point("", "track.ship", 0, 0).build()).hasMessageContaining("id");
        assertThatThrownBy(() -> GeoFeatures.point("x".repeat(129), "track.ship", 0, 0).build()).hasMessageContaining("id");
        assertThatThrownBy(() -> GeoFeatures.point("a", "Track Ship", 0, 0).build()).hasMessageContaining("kind");
        assertThatThrownBy(() -> GeoFeatures.point("a", "track.ship", 181, 0).build()).hasMessageContaining("longitude");
        assertThatThrownBy(() -> GeoFeatures.point("a", "track.ship", 0, -91).build()).hasMessageContaining("latitude");
        assertThatThrownBy(() -> GeoFeatures.point("a", "track.ship", Double.NaN, 0).build()).hasMessageContaining("finite");
        assertThatThrownBy(() -> GeoFeatures.line("a", "route", List.of(List.of(0.0, 0.0))).build()).hasMessageContaining("two positions");
        assertThatThrownBy(() -> GeoFeatures.polygon("a", "area", List.of(List.of(List.of(0.0, 0.0), List.of(1.0, 0.0), List.of(1.0, 1.0), List.of(0.0, 1.0)))).build())
                .hasMessageContaining("closed");
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", Map.of("type", "GeometryCollection", "geometries", List.of()), Map.of(), "k", "", Map.of(), AT, null, List.of()))
                .hasMessageContaining("GeometryCollection");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(Map.of("font", "Comic Sans")).build()).hasMessageContaining("style.font");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(Map.of("color", "red")).build()).hasMessageContaining("style.color");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(Map.of("color", "url(javascript:x)")).build()).hasMessageContaining("style.color");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(Map.of("opacity", 2)).build()).hasMessageContaining("style.opacity");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(Map.of("icon", "skull")).build()).hasMessageContaining("style.icon");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).label("x".repeat(121)).build()).hasMessageContaining("label");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).severity("panic").build()).hasMessageContaining("severity");
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).properties(Map.of("a", Map.of("b", Map.of("c", Map.of("d", 1))))).build())
                .hasMessageContaining("depth");
        assertThatThrownBy(() -> new GeoFeature(2, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(0, 0)), Map.of(), "k", "", Map.of(), AT, null, List.of()))
                .hasMessageContaining("schemaVersion");
        assertThatThrownBy(() -> new GeoFeature(1, "FeatureCollection", "a", Map.of("type", "Point", "coordinates", List.of(0, 0)), Map.of(), "k", "", Map.of(), AT, null, List.of()))
                .hasMessageContaining("type");
    }

    @Test
    void theSizeLimitsHoldTheFloodOff() {
        List<List<Double>> ring = new ArrayList<>();
        for (int i = 0; i < 10_001; i++) {
            ring.add(List.of(i * 0.00001, 0.0));
        }
        assertThatThrownBy(() -> GeoFeatures.line("a", "route", ring).build()).hasMessageContaining("10000 positions");
        Map<String, Object> big = Map.of("blob", "x".repeat(70_000));
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).properties(big).build()).hasMessageContaining("64 KiB");
        List<GeoFeature.Link> links = new ArrayList<>();
        for (int i = 0; i < 65; i++) {
            links.add(new GeoFeature.Link("near", "f-" + i));
        }
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(0, 0)), Map.of(), "k", "", Map.of(), AT, null, links))
                .hasMessageContaining("64 links");
    }

    @Test
    void aFeatureIsGeoJsonThatAnyGisToolReads() throws Exception {
        JsonNode n = JSON.readTree(JSON.writeValueAsString(ship()));
        // RFC 7946 §3.2: type, geometry, properties; the additions are foreign members (§6.1), and id is a string
        assertThat(n.path("type").asText()).isEqualTo("Feature");
        assertThat(n.path("geometry").path("type").asText()).isEqualTo("Point");
        assertThat(n.path("geometry").path("coordinates").get(0).asDouble()).isEqualTo(-3.0123);
        assertThat(n.path("properties").path("mmsi").asText()).isEqualTo("235012345");
        assertThat(n.path("id").asText()).isEqualTo("ship-217");
        assertThat(n.path("kind").asText()).isEqualTo("track.ship.cargo");
        GeoFeature back = JSON.readValue(JSON.writeValueAsString(ship()), GeoFeature.class);
        assertThat(back).isEqualTo(ship());
        // a plain GeoJSON Feature with the three fields an agent adds reads as a GeoFeature
        String plain = "{\"type\":\"Feature\",\"id\":\"b1\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[2.35,48.85]},\"properties\":{\"name\":\"Paris\"},"
                + "\"schemaVersion\":1,\"kind\":\"place.city\",\"at\":\"2026-11-12T09:00:00Z\"}";
        GeoFeature paris = JSON.readValue(plain, GeoFeature.class);
        assertThat(paris.label()).isEmpty();
        assertThat(paris.style()).isEmpty();
        assertThat(paris.links()).isEmpty();
    }

    @Test
    void theCanonicalBytesArePinned() throws Exception {
        byte[] bytes = CODEC.toBytes(ship());
        assertThat(CODEC.fromBytes(bytes, GeoFeature.class)).isEqualTo(ship());
        String hex = HexFormat.of().formatHex(bytes);
        Path vector = Path.of("src/test/resources/vectors/geo_feature_cbor.hex");
        if (!Files.exists(vector)) {
            Files.createDirectories(vector.getParent());
            Files.writeString(vector, hex + "\n", StandardCharsets.UTF_8);
        }
        assertThat(hex).as("the vector pins the canonical bytes; regenerate it only with a spec revision")
                .isEqualTo(Files.readString(vector, StandardCharsets.UTF_8).trim());
        // the fields of the vector as JSON, for the other clients' builders (each encodes them to the hex above)
        String fields = JSON.copy().disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).writeValueAsString(ship());
        Path json = Path.of("src/test/resources/vectors/geo_feature.json");
        if (!Files.exists(json)) {
            Files.writeString(json, fields + "\n", StandardCharsets.UTF_8);
        }
        assertThat(JSON.readTree(fields)).isEqualTo(JSON.readTree(Files.readString(json, StandardCharsets.UTF_8)));
        assertThat(GeoFeature.IRI).isEqualTo("https://badmonkey.ai/agentspaces/a2ui-geo/v1/GeoFeature");
        assertThat(GeoFeature.SPACE).isEqualTo("features");
    }

    @Test
    void theSchemaInTheJarSaysWhatTheRecordChecks() throws Exception {
        JsonNode schema;
        try (var in = GeoFeature.class.getResourceAsStream("/records/geo-feature.schema.json")) {
            assertThat(in).as("the schema ships in the jar").isNotNull();
            schema = JSON.readTree(in);
        }
        JsonNode style = schema.path("$defs").path("style").path("properties");
        List<String> icons = new ArrayList<>();
        style.path("icon").path("enum").forEach(n -> icons.add(n.asText()));
        assertThat(icons).containsExactlyInAnyOrderElementsOf(GeoFeature.ICONS);
        List<String> keys = new ArrayList<>();
        style.fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("color", "fill", "stroke", "opacity", "width", "icon", "size", "heading");
        List<String> severities = new ArrayList<>();
        schema.path("properties").path("severity").path("enum").forEach(n -> severities.add(n.asText()));
        assertThat(severities).containsExactlyInAnyOrderElementsOf(GeoFeature.SEVERITIES);
        assertThat(schema.path("properties").path("kind").path("pattern").asText()).isEqualTo("^" + GeoFeature.KIND.pattern() + "$");
        // every property of the record is a property of the schema, and the record's JSON names no other
        List<String> props = new ArrayList<>();
        schema.path("properties").fieldNames().forEachRemaining(props::add);
        List<String> written = new ArrayList<>();
        JSON.readTree(JSON.writeValueAsString(ship())).fieldNames().forEachRemaining(written::add);
        assertThat(props).containsAll(written);
        JsonNode geometry = schema.path("$defs").path("geometry");
        assertThat(geometry.path("additionalProperties").asBoolean(true)).as("a geometry holds no extra member").isFalse();
        List<String> members = new ArrayList<>();
        geometry.path("properties").fieldNames().forEachRemaining(members::add);
        assertThat(members).containsExactlyInAnyOrder("type", "coordinates", "bbox");
    }

    /** A geometry's extra members would get past the position and size bounds to every page (GEO-Q-12). */
    @Test
    void aGeometryHoldsOnlyItsTypeCoordinatesAndABbox() {
        Map<String, Object> blob = new java.util.HashMap<>(Map.of("type", "Point", "coordinates", List.of(0, 0)));
        blob.put("blob", "x".repeat(500_000));
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", blob, Map.of(), "k", "", Map.of(), AT, null, List.of()))
                .hasMessageContaining("geometry.blob");
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(0, 0), "crs", Map.of("type", "name")),
                Map.of(), "k", "", Map.of(), AT, null, List.of())).hasMessageContaining("geometry.crs");
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(0, 0), "bbox", List.of(0, 0, 1)),
                Map.of(), "k", "", Map.of(), AT, null, List.of())).hasMessageContaining("geometry.bbox");
        assertThatThrownBy(() -> new GeoFeature(1, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(0, 0), "bbox", List.of(0, 0, 1, Map.of())),
                Map.of(), "k", "", Map.of(), AT, null, List.of())).hasMessageContaining("geometry.bbox");
        GeoFeature boxed = new GeoFeature(1, "Feature", "a", Map.of("type", "Point", "coordinates", List.of(1, 2), "bbox", List.of(1, 2, 1, 2)),
                Map.of(), "k", "", Map.of(), AT, null, List.of());
        assertThat(boxed.geometry()).containsKey("bbox");
    }

    /** The strict reader refuses a null in a map field, so the record refuses one too and names it. */
    @Test
    void aNullPropertyOrStyleValueIsRefusedByName() {
        Map<String, Object> props = new java.util.HashMap<>();
        props.put("eta", null);
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).properties(props).build()).hasMessageContaining("properties.eta");
        Map<String, Object> style = new java.util.HashMap<>();
        style.put("color", null);
        assertThatThrownBy(() -> GeoFeatures.point("a", "k", 0, 0).style(style).build()).hasMessageContaining("style.color");
    }

    /** GEO-E-04: the FeatureKind's canonical bytes are pinned beside the GeoFeature's, for every client. */
    @Test
    void aFeatureKindsCanonicalBytesArePinned() throws Exception {
        FeatureKind k = new FeatureKind(1, "track.ship", "Ships", Map.of("icon", "ship", "color", "#8888cc"), List.of("mmsi", "speed_kn", "destination"));
        byte[] bytes = CODEC.toBytes(k);
        assertThat(CODEC.fromBytes(bytes, FeatureKind.class)).isEqualTo(k);
        String hex = HexFormat.of().formatHex(bytes);
        Path vector = Path.of("src/test/resources/vectors/feature_kind_cbor.hex");
        Path json = Path.of("src/test/resources/vectors/feature_kind.json");
        if (!Files.exists(vector)) {
            Files.writeString(vector, hex + "\n", StandardCharsets.UTF_8);
            Files.writeString(json, JSON.writeValueAsString(k) + "\n", StandardCharsets.UTF_8);
        }
        assertThat(hex).isEqualTo(Files.readString(vector, StandardCharsets.UTF_8).trim());
        assertThat(JSON.readValue(Files.readString(json, StandardCharsets.UTF_8), FeatureKind.class)).isEqualTo(k);
    }

    @Test
    void aFeatureKindNamesALookOnce() {
        FeatureKind k = new FeatureKind(1, "track.ship", "Ships", Map.of("icon", "ship", "color", "#8888cc"), List.of("mmsi", "speed_kn", "destination"));
        assertThat(k.kind()).isEqualTo("track.ship");
        assertThat(k.matches("track.ship.cargo")).isTrue();
        assertThat(k.matches("track.shipyard")).isFalse();
        assertThat(FeatureKind.matches("track.ship*", "track.ship.cargo")).isTrue();
        assertThat(FeatureKind.matches("incident*", "incident.fire")).isTrue();
        assertThat(FeatureKind.matches("area.berth", "area.berth")).isTrue();
        assertThat(FeatureKind.matches("area.berth", "area.berths")).isFalse();
        assertThatThrownBy(() -> new FeatureKind(1, "Ships", "Ships", Map.of(), List.of())).hasMessageContaining("kind");
        assertThatThrownBy(() -> new FeatureKind(1, "track.ship", "Ships", Map.of("color", "blue"), List.of())).hasMessageContaining("style.color");
    }
}

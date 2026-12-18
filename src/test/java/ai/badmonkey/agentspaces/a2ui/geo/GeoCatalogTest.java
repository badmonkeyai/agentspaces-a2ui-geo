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

import ai.badmonkey.agentspaces.a2ui.Surface;
import ai.badmonkey.agentspaces.a2ui.Surfaces;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The catalog {@code agentspaces-geo} of srad/agentspaces-geo.md phase 2 (GEO-M-01 to M-06, GEO-S-01 to S-05): an A2UI
 * 1.0 catalog document whose builders write what it declares, and the golden surfaces a renderer's conformance test draws.
 */
class GeoCatalogTest {

    static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    static final Instant AT = Instant.parse("2026-11-12T09:14:03Z");

    @Test
    void theCatalogIsAnA2uiOnePointZeroDocumentOfItsFourComponents() {
        JsonNode catalog = GeoCatalog.catalog();
        assertThat(catalog.path("catalogId").asText()).isEqualTo(GeoCatalog.ID);
        assertThat(catalog.path("protocolVersion").asText()).isEqualTo("1.0");
        assertThat(GeoCatalog.componentNames()).containsExactlyElementsOf(GeoCatalog.COMPONENTS);
        for (String name : GeoCatalog.COMPONENTS) {
            JsonNode c = catalog.path("components").path(name);
            assertThat(c.path("description").asText()).as(name + " says what it is").isNotBlank();
            assertThat(c.path("properties").path("component").path("const").asText()).as(name).isEqualTo(name);
            assertThat(c.path("required")).extracting(JsonNode::asText).as(name).contains("component");
        }
        JsonNode rules = catalog.path("metadata").path("extensions").path("agentspaces").path("rules");
        assertThat(rules.path("noCode").asText()).contains("no URL").contains("basemap is a name");
        assertThat(rules.path("state").asText()).contains("/_geo/<map id>/");
        assertThat(rules.path("text").asText()).contains("never as markup");
        // the layer's style is the GeoFeature's closed grammar: the same keys and icons
        JsonNode style = catalog.path("components").path("GeoMap").path("properties").path("layers").path("items").path("properties").path("style");
        List<String> keys = new ArrayList<>();
        style.path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("color", "fill", "stroke", "opacity", "width", "size", "heading", "icon");
        assertThat(style.path("additionalProperties").asBoolean(true)).isFalse();
        List<String> icons = new ArrayList<>();
        style.path("properties").path("icon").path("enum").forEach(n -> icons.add(n.asText()));
        assertThat(icons).containsExactlyInAnyOrderElementsOf(GeoFeature.ICONS);
        assertThat(GeoCatalog.statePath("harbour", "selected")).isEqualTo("/_geo/harbour/selected");
    }

    @Test
    void everyBuilderWritesAComponentOfTheCatalogWithWhatItRequires() {
        List<Map<String, Object>> built = List.of(
                GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9)), Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12))),
                GeoSurfaces.featureCard("details", "harbour", "chat"),
                GeoSurfaces.featureSearch("find", "harbour", List.of("mmsi")),
                GeoSurfaces.watchbox("alerts", "/incidents", "incident*", Map.of("fields", List.of("note"), "actions", List.of(GeoSurfaces.rowAction("acknowledge", "Acknowledge")),
                        "area", List.of(-3.1, 53.35, -2.9, 53.5), "expectSeconds", 30)),
                GeoSurfaces.layerMenu("layers", "harbour"));
        JsonNode catalog = GeoCatalog.catalog();
        for (Map<String, Object> c : built) {
            String name = String.valueOf(c.get("component"));
            assertThat(GeoCatalog.COMPONENTS).contains(name);
            for (JsonNode required : catalog.path("components").path(name).path("required")) {
                assertThat(c).as(name + " carries " + required.asText()).containsKey(required.asText());
            }
            JsonNode declared = catalog.path("components").path(name).path("properties");
            c.keySet().stream().filter(k -> !"id".equals(k)).forEach(k -> assertThat(declared.has(k)).as(name + " declares " + k).isTrue());
        }
        assertThat(built.get(0)).containsEntry("home", Map.of("center", List.of(-3.0, 53.4), "zoom", 12.0));
    }

    @Test
    void aBuilderRefusesWhatTheCatalogDoesNotSay() {
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(), Map.of())).hasMessageContaining("at least one layer");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "ships")), Map.of())).hasMessageContaining("/ships");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(GeoSurfaces.layer("/s", null, null, null, null)), Map.of("styleUrl", "https://tiles.example/x.json")))
                .as("a basemap is a name; a URL is not a property").hasMessageContaining("styleUrl");
        assertThatThrownBy(() -> GeoSurfaces.layer("/s", null, null, Map.of("color", "url(x)"), null)).hasMessageContaining("layer.style.color");
        assertThatThrownBy(() -> GeoSurfaces.layer("/s", null, null, null, 30)).hasMessageContaining("0 to 22");
        assertThatThrownBy(() -> GeoSurfaces.featureCard("details-card", "harbour", null)).hasMessageContaining("detailsCard");
        assertThatThrownBy(() -> GeoSurfaces.home(200, 0, 3)).hasMessageContaining("longitude");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "incidents", null, Map.of())).hasMessageContaining("/incidents");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("area", List.of(10, 0, -10, 5)))).hasMessageContaining("west to east");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("area", List.of(0, 0, 1, 1), "areaFeature", "berth4"))).hasMessageContaining("not both");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("sound", "bell"))).hasMessageContaining("no property sound");
        assertThatThrownBy(() -> GeoSurfaces.rowAction("ack", "")).hasMessageContaining("label");
    }

    /** GEO-M-14: a GeoMap's legend toggle, in the catalog and in its builder. */
    @Test
    void aGeoMapsLegendToggleIsDeclaredAndChecked() {
        JsonNode toggle = GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("legendToggle");
        assertThat(toggle.path("type").asText()).isEqualTo("object");
        assertThat(toggle.path("additionalProperties").asBoolean(true)).isFalse();
        List<String> keys = new ArrayList<>();
        toggle.path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("label", "hidden");
        assertThat(toggle.at("/properties/label/maxLength").asInt()).isEqualTo(GeoSurfaces.LEGEND_TOGGLE_MAX_LABEL);
        assertThat(toggle.at("/properties/label/default").asText()).isEqualTo("Layers");
        assertThat(toggle.at("/properties/hidden/default").asBoolean(true)).isFalse();

        assertThat(GeoSurfaces.legendToggle("Stats", true)).isEqualTo(Map.of("label", "Stats", "hidden", true));
        assertThat(GeoSurfaces.legendToggle(" Stats ", false)).isEqualTo(Map.of("label", "Stats"));
        assertThat(GeoSurfaces.legendToggle(null, false)).isEqualTo(Map.of());
        Map<String, Object> layer = GeoSurfaces.layer("/ships", null, "Ships", null, null);
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of("legendToggle", GeoSurfaces.legendToggle("Stats", true))))
                .containsEntry("legendToggle", Map.of("label", "Stats", "hidden", true));
        assertThatThrownBy(() -> GeoSurfaces.legendToggle("x".repeat(25), false)).hasMessageContaining("at most 24");
        assertThatThrownBy(() -> GeoSurfaces.legendToggle("two\nlines", false)).hasMessageContaining("one line");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("legendToggle", Map.of("label", "Stats", "open", true))))
                .hasMessageContaining("no property open");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("legendToggle", Map.of("hidden", "yes"))))
                .hasMessageContaining("legendToggle.hidden");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("legendToggle", Map.of("label", Map.of("path", "/l")))))
                .hasMessageContaining("legendToggle");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("legend", false, "legendToggle", Map.of())))
                .hasMessageContaining("draws no legend");
    }

    /** The owner, 2026-12-17: a GeoMap's related toggle on its details card, in the catalog and checked. */
    @Test
    void aGeoMapsRelatedToggleIsDeclaredAndChecked() {
        JsonNode related = GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("related");
        assertThat(related.path("additionalProperties").asBoolean(true)).isFalse();
        List<String> keys = new ArrayList<>();
        related.path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("kind", "label", "near");
        assertThat(related.at("/required/0").asText()).isEqualTo("kind");
        Map<String, Object> layer = GeoSurfaces.layer("/ships", null, "Ships", null, null);
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of("related", Map.of("kind", "alert*", "label", "alerts", "near", 150))))
                .containsEntry("related", Map.of("kind", "alert*", "label", "alerts", "near", 150));
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("related", Map.of("label", "alerts")))).hasMessageContaining("related");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("related", Map.of("kind", "a*b")))).hasMessageContaining("related");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("related", Map.of("kind", "alert*", "near", 9000)))).hasMessageContaining("related");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("related", Map.of("kind", "alert*", "open", true)))).hasMessageContaining("related");
    }

    /** GEO-F-21: a GeoMap's draw control, in the catalog and in its builder, as the draw contract says. */
    @Test
    void aGeoMapsDrawControlIsDeclaredAndChecked() {
        JsonNode draw = GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("draw");
        assertThat(draw.path("type").asText()).isEqualTo("object");
        assertThat(draw.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(draw.path("required")).extracting(JsonNode::asText).containsExactly("action");
        List<String> keys = new ArrayList<>();
        draw.path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("action", "shapes", "label", "maxVertices");
        JsonNode p = draw.path("properties");
        assertThat(p.at("/action/type").asText()).isEqualTo("string");
        assertThat(p.at("/shapes/items/enum")).extracting(JsonNode::asText).containsExactlyElementsOf(GeoSurfaces.DRAW_SHAPES);
        assertThat(p.at("/shapes/default")).extracting(JsonNode::asText).containsExactly("circle", "polygon");
        assertThat(p.at("/label/default").asText()).isEqualTo("Draw an area");
        assertThat(p.at("/maxVertices/type").asText()).isEqualTo("integer");
        assertThat(p.at("/maxVertices/minimum").asInt()).isEqualTo(GeoSurfaces.DRAW_MIN_VERTICES).isEqualTo(3);
        assertThat(p.at("/maxVertices/maximum").asInt()).isEqualTo(GeoSurfaces.DRAW_MAX_VERTICES).isEqualTo(200);
        assertThat(p.at("/maxVertices/default").asInt()).isEqualTo(GeoSurfaces.DRAW_DEFAULT_VERTICES).isEqualTo(100);
        assertThat(draw.path("description").asText()).contains("64-vertex").contains("6 decimals").contains("1 to 80 characters").contains("never as markup");

        Map<String, Object> layer = GeoSurfaces.layer("/areas", "area*", "Areas", null, null);
        assertThat(GeoSurfaces.draw("saveArea", null, null, null)).isEqualTo(Map.of("action", "saveArea"));
        Map<String, Object> map = GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", GeoSurfaces.draw("saveArea", List.of("polygon"), "Draw a fence", 50)));
        assertThat(map).containsEntry("draw", Map.of("action", "saveArea", "shapes", List.of("polygon"), "label", "Draw a fence", "maxVertices", 50));
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", "a", "maxVertices", 3)))).containsKey("draw");
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", "a", "maxVertices", 200)))).containsKey("draw");

        assertThatThrownBy(() -> GeoSurfaces.draw("", null, null, null)).hasMessageContaining("action");
        assertThatThrownBy(() -> GeoSurfaces.draw("a", List.of("square"), null, null)).hasMessageContaining("circle and polygon");
        assertThatThrownBy(() -> GeoSurfaces.draw("a", List.of("circle", "circle"), null, null)).hasMessageContaining("each once");
        assertThatThrownBy(() -> GeoSurfaces.draw("a", null, null, 2)).hasMessageContaining("3 to 200");
        assertThatThrownBy(() -> GeoSurfaces.draw("a", null, null, 201)).hasMessageContaining("3 to 200");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", "saveArea"))).hasMessageContaining("an object with an action");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("label", "x")))).hasMessageContaining("action");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", "a", "colour", "#ff0000")))).hasMessageContaining("no property colour");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", "a", "maxVertices", 12.5)))).hasMessageContaining("whole number");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", "a", "label", 7)))).hasMessageContaining("draw.label");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("draw", Map.of("action", Map.of("call", "f")))))
                .hasMessageContaining("GeoMap.draw.action").hasMessageContaining("@call");
    }

    /** GEO-V-04: the catalog is a closed 1.0 document: every component closed over its own and the envelope's properties, and $defs for the shared types. */
    @Test
    void theCatalogClosesEveryComponentAndCarriesItsDefs() {
        JsonNode catalog = GeoCatalog.catalog();
        List<String> refs = new ArrayList<>();
        catalog.path("$defs").path("anyComponent").path("oneOf").forEach(r -> refs.add(r.path("$ref").asText()));
        assertThat(refs).containsExactlyElementsOf(GeoCatalog.COMPONENTS.stream().map(n -> "#/components/" + n).toList());
        assertThat(catalog.path("$defs").has("anyFunction")).isTrue();
        for (String name : GeoCatalog.COMPONENTS) {
            JsonNode c = catalog.path("components").path(name);
            assertThat(c.path("additionalProperties").isBoolean() && !c.path("additionalProperties").asBoolean()).as(name + " is closed").isTrue();
            for (String envelope : List.of("id", "@catalogId", "@accessibility", "@metadata")) {
                assertThat(c.path("properties").has(envelope)).as(name + " declares " + envelope).isTrue();
            }
            for (String bare : List.of("catalogId", "accessibility", "metadata", "checks")) {
                assertThat(c.path("properties").has(bare)).as(name + ": 1.0 final writes the envelope key as @" + bare).isFalse();
            }
        }
        List<String> broken = new ArrayList<>();
        refs(catalog, catalog, broken);
        assertThat(broken).as("every local $ref reaches its definition").isEmpty();
        // the shared colour is the GeoFeature's #rrggbb, by reference from each of the style's colours
        assertThat(catalog.at("/$defs/HexColor/pattern").asText()).isEqualTo("^#[0-9a-fA-F]{6}$");
    }

    static void refs(JsonNode catalog, JsonNode node, List<String> broken) {
        if (node.has("$ref") && node.get("$ref").asText().startsWith("#/") && catalog.at(node.get("$ref").asText().substring(1)).isMissingNode()) {
            broken.add(node.get("$ref").asText());
        }
        node.elements().forEachRemaining(n -> refs(catalog, n, broken));
    }

    /** A watchbox's done rows (a field that marks a row dealt with, the row actions it keeps) and its empty words. */
    @Test
    void aWatchboxMarksItsDoneRowsAndSaysItsOwnEmptyWords() {
        JsonNode p = GeoCatalog.catalog().path("components").path("Watchbox").path("properties");
        assertThat(p.at("/done/required")).extracting(JsonNode::asText).containsExactly("field");
        List<String> keys = new ArrayList<>();
        p.path("done").path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("field", "keep");
        assertThat(p.at("/done/additionalProperties").asBoolean(true)).isFalse();
        assertThat(p.at("/emptyText/type").asText()).isEqualTo("string");

        Map<String, Object> done = GeoSurfaces.done("acknowledged", List.of("send"));
        assertThat(done).isEqualTo(Map.of("field", "acknowledged", "keep", List.of("send")));
        assertThat(GeoSurfaces.done("acknowledged", null)).isEqualTo(Map.of("field", "acknowledged"));
        Map<String, Object> w = GeoSurfaces.watchbox("w", "/areas", "area*", Map.of("done", done, "emptyText", "No area yet. Draw one."));
        assertThat(w).containsEntry("done", done).containsEntry("emptyText", "No area yet. Draw one.");

        assertThatThrownBy(() -> GeoSurfaces.done(" ", null)).hasMessageContaining("names the feature property");
        assertThatThrownBy(() -> GeoSurfaces.done("a", List.of("x", "x"))).hasMessageContaining("each once");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("done", "acknowledged"))).hasMessageContaining("an object with a field");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("done", Map.of("field", "a", "hide", true)))).hasMessageContaining("no property hide");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("emptyText", 3))).hasMessageContaining("emptyText");
    }

    /**
     * The pick set (srad/agentspaces-geo.md GEO-M-09, M-10, W-08): a layer reads it by a feature property and shows
     * the picked features alone or recoloured, a watchbox action sets it from a feature property, and the state rule says
     * it stays in the browser's memory.
     */
    @Test
    void aLayerReadsThePickSetAndAWatchboxActionSetsIt() {
        JsonNode catalog = GeoCatalog.catalog();
        JsonNode pick = catalog.at("/components/GeoMap/properties/layers/items/properties/pick");
        List<String> keys = new ArrayList<>();
        pick.path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("by", "show", "fit", "once");
        assertThat(pick.path("required")).extracting(JsonNode::asText).containsExactly("by", "show");
        assertThat(pick.at("/properties/show/enum")).extracting(JsonNode::asText).containsExactlyElementsOf(GeoSurfaces.PICK_SHOWS);
        assertThat(pick.path("additionalProperties").asBoolean(true)).isFalse();
        JsonNode action = catalog.at("/components/Watchbox/properties/actions/items/properties/pick");
        assertThat(action.path("required")).extracting(JsonNode::asText).containsExactly("from");
        assertThat(action.path("additionalProperties").asBoolean(true)).isFalse();
        String state = catalog.at("/metadata/extensions/agentspaces/rules/state").asText();
        assertThat(state).contains("picked").contains("at most 8").contains("never written to a space, to storage or to the URL");
        assertThat(catalog.path("instructions").asText()).contains(state);
        assertThat(GeoCatalog.MAX_PICKED).isEqualTo(8);
        assertThat(GeoCatalog.statePath("watch", "picked")).isEqualTo("/_geo/watch/picked");

        assertThat(GeoSurfaces.pick("device", "picked", true)).isEqualTo(Map.of("by", "device", "show", "picked", "fit", true));
        assertThat(GeoSurfaces.pick("device", "all", false)).isEqualTo(Map.of("by", "device", "show", "all"));
        Map<String, Object> layer = GeoSurfaces.layer("/routes", "track.route", "Routes", null, null, GeoSurfaces.pick("device", "picked", true));
        assertThat(layer).containsEntry("pick", Map.of("by", "device", "show", "picked", "fit", true));
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of())).containsKey("layers");
        Map<String, Object> show = GeoSurfaces.pickAction("show-devices", "Show its devices", "precursors");
        assertThat(show).isEqualTo(Map.of("name", "show-devices", "label", "Show its devices", "pick", Map.of("from", "precursors")));
        assertThat(GeoSurfaces.watchbox("w", "/alerts", "alert*", Map.of("actions", List.of(show)))).containsEntry("actions", List.of(show));

        assertThatThrownBy(() -> GeoSurfaces.pick(" ", "picked", false)).hasMessageContaining("pick.by");
        assertThatThrownBy(() -> GeoSurfaces.pick("device", "some", false)).hasMessageContaining("picked or all");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/r", "pick", Map.of("by", "d", "show", "all", "colour", "red"))), Map.of()))
                .hasMessageContaining("no property colour");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/r", "pick", Map.of("by", "d", "show", "all", "fit", "yes"))), Map.of()))
                .hasMessageContaining("pick.fit");
        assertThatThrownBy(() -> GeoSurfaces.pickAction("show", "Show", "")).hasMessageContaining("{from:");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("actions", List.of(Map.of("name", "s", "label", "S", "pick", Map.of("from", "p", "max", 3))))))
                .hasMessageContaining("{from:");
    }

    /** GEO-V-05: no geo builder writes v0.9.1's {"path": ...} or {"call": ...} in any property or option, however deep. */
    @Test
    void theBuildersRefuseAnOldBindingOrCallAnywhere() {
        Map<String, Object> layer = GeoSurfaces.layer("/ships", "track*", "Ships", null, null);
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("timeSlider", Map.of("call", "f"))))
                .hasMessageContaining("GeoMap.timeSlider").hasMessageContaining("@call");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("basemap", Map.of("path", "/basemap"))))
                .hasMessageContaining("GeoMap.basemap").hasMessageContaining("@path");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/ships", "label", Map.of("path", "/l"))), Map.of()))
                .hasMessageContaining("GeoMap.layers[0].label");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(layer), Map.of("home", Map.of("center", List.of(0, 0), "zoom", Map.of("call", "z")))))
                .hasMessageContaining("GeoMap.home.zoom");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("actions", List.of(Map.of("name", "ack", "label", Map.of("path", "/l"))))))
                .hasMessageContaining("Watchbox.actions[0].label");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("fields", List.of("note", Map.of("call", "f"))))).hasMessageContaining("Watchbox.fields[1]");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/i", null, Map.of("id", "other"))).hasMessageContaining("no property id");
        // a layer's path is the catalog's own property, not a binding
        assertThat(GeoSurfaces.geoMap("m", List.of(layer), Map.of("kinds", "/kinds"))).containsEntry("kinds", "/kinds");
    }

    /** The features of the golden surfaces, as a feature binding gives them: each GeoFeature's JSON with its _type and _at. */
    static List<Map<String, Object>> rows(GeoFeature... features) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (GeoFeature f : features) {
            @SuppressWarnings("unchecked") Map<String, Object> row = new TreeMap<>(JSON.convertValue(f, Map.class));
            row.put("_type", "GeoFeature");
            row.put("_at", f.at().toString());
            out.add(row);
        }
        return out;
    }

    /** Hex rows of a busy-ness score by hour around the Mersey, at both sizes, named; the 10:00 row is filtered out at 09. */
    static List<Map<String, Object>> busy() {
        List<Map<String, Object>> out = new ArrayList<>();
        Object[][] places = {{"Pier Head", 53.4046, -2.9958, "09", 0.9}, {"Seacombe", 53.4089, -3.0291, "09", 0.4}, {"Albert Dock", 53.4004, -2.9920, "10", 0.7}};
        for (Object[] p : places) {
            for (int size : new int[]{HexGrid.R9, HexGrid.R8}) {
                out.add(Map.of("cell", HexGrid.hex((double) p[1], (double) p[2], size), "name", p[0], "hour", p[3], "busy", p[4]));
            }
        }
        return out;
    }

    @Test
    void aHexLayerAFilterAndAWatchboxSortAreDeclaredAndChecked() {
        JsonNode layer = GeoCatalog.catalog().at("/components/GeoMap/properties/layers/items/properties");
        List<String> keys = new ArrayList<>();
        layer.path("hexes").path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("id", "value", "size", "label", "card");
        assertThat(layer.at("/hexes/required")).extracting(JsonNode::asText).containsExactly("id", "value");
        assertThat(layer.at("/hexes/properties/size/maximum").asInt()).isEqualTo(HexGrid.MAX_SIZE);
        assertThat(layer.at("/filter/required")).extracting(JsonNode::asText).containsExactly("path", "match");
        assertThat(GeoCatalog.catalog().at("/components/Watchbox/properties/sort/description").asText()).contains("-score");
        Map<String, Object> hexes = GeoSurfaces.hexes("hex", "score", HexGrid.R9, null);
        assertThat(hexes).isEqualTo(Map.of("id", "hex", "value", "score", "size", 225));
        Map<String, Object> l = GeoSurfaces.hexLayer("/hotspots", "hotspot", "Hotspots", Map.of("opacity", 0.6), hexes, Surfaces.rowFilter("/slot", List.of("d", "h")));
        assertThat(l).containsEntry("hexes", hexes).containsEntry("filter", Map.of("path", "/slot", "match", List.of("d", "h"))).containsEntry("kind", "hotspot");
        assertThat(GeoSurfaces.geoMap("m", List.of(l), Map.of())).containsKey("layers");
        assertThat(GeoSurfaces.filtered(GeoSurfaces.layer("/places", "place", "Places", Map.of(), null), Surfaces.rowFilter("/slot", "slot"))).containsKey("filter");
        assertThatThrownBy(() -> GeoSurfaces.hexes("hex", " ", null, null)).hasMessageContaining("hexes.value");
        assertThatThrownBy(() -> GeoSurfaces.hexes("hex", "v", 0, null)).hasMessageContaining("hexes.size");
        assertThatThrownBy(() -> GeoSurfaces.hexLayer("/h", null, "", null, Map.of("id", "h", "value", "v", "colour", "x"), null)).hasMessageContaining("{id, value");
        assertThatThrownBy(() -> GeoSurfaces.hexLayer("/h", null, "", null, hexes, Map.of("path", "slot", "match", "s"))).hasMessageContaining("data model path");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "hexes", hexes, "cluster", Map.of("below", 9))), Map.of())).hasMessageContaining("never cluster");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "filter", Map.of("path", "/s"))), Map.of())).hasMessageContaining("match");
        assertThat(GeoSurfaces.watchbox("w", "/f", null, Map.of("sort", "-score"))).containsEntry("sort", "-score");
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/f", null, Map.of("sort", "-"))).hasMessageContaining("sort");
    }

    /** kismet-life-patterns §10.13: a layer's labels kept to a filter and hidden while windows are open, and a layer that fits its new features. */
    @Test
    void aLayersLabelsAndFitNewAreDeclaredAndChecked() {
        JsonNode layer = GeoCatalog.catalog().at("/components/GeoMap/properties/layers/items/properties");
        List<String> keys = new ArrayList<>();
        layer.path("labels").path("properties").fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactly("filter", "hideWhileOpen");
        assertThat(layer.at("/labels/additionalProperties").asBoolean(true)).isFalse();
        assertThat(layer.at("/labels/properties/filter/required")).extracting(JsonNode::asText).containsExactly("path", "match");
        assertThat(layer.at("/fitNew/type").asText()).isEqualTo("boolean");
        Map<String, Object> alerts = GeoSurfaces.labelled(GeoSurfaces.layer("/features", "alert*", "Alerts", Map.of(), null),
                Surfaces.rowFilter("/analysis/0", "scope"), List.of("life", "matrix"));
        assertThat(alerts).containsEntry("labels", Map.of("filter", Map.of("path", "/analysis/0", "match", "scope"), "hideWhileOpen", List.of("life", "matrix")));
        Map<String, Object> extent = GeoSurfaces.fittingNew(GeoSurfaces.layer("/features", "place.dataset", "Data sets", Map.of(), null));
        assertThat(extent).containsEntry("fitNew", true);
        Map<String, Object> carded = Map.of("id", "hex", "value", "score", "card", List.of(Map.of("key", "observedWeeks", "title", "Weeks met")));
        assertThat(GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "hexes", carded)), Map.of())).containsKey("layers");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "hexes", Map.of("id", "hex", "value", "score", "card", List.of(Map.of("key", "d"))))), Map.of()))
                .hasMessageContaining("{key, title, help?}");
        // the owner, 2026-12-17: a column may say what its title means; blank help is refused
        Map<String, Object> helped = Map.of("id", "hex", "value", "score", "card", List.of(Map.of("key", "score", "title", "Score", "help", "How busy this hour is, 0 to 1.")));
        assertThat(GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "hexes", helped)), Map.of())).containsKey("layers");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "hexes", Map.of("id", "hex", "value", "score", "card",
                List.of(Map.of("key", "score", "title", "Score", "help", " "))))), Map.of())).hasMessageContaining("help?");
        // a pick layer that draws a different thing about a key whatever another layer draws for it (the owner, 2026-12-17)
        assertThat(GeoSurfaces.geoMap("m", List.of(Map.of("path", "/links", "pick", Map.of("by", "device", "show", "picked", "once", false))), Map.of())).containsKey("layers");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/links", "pick", Map.of("by", "device", "show", "picked", "once", "no"))), Map.of()))
                .hasMessageContaining("pick.once");
        // a Watchbox action's done words (Send to the partner: Message sent!), words or refused
        assertThat(GeoSurfaces.watchbox("w", "/alerts", "alert*", Map.of("actions", List.of(Map.of("name", "send", "label", "Send", "done", "Message sent!"))))).isNotNull();
        assertThatThrownBy(() -> GeoSurfaces.watchbox("w", "/alerts", "alert*", Map.of("actions", List.of(Map.of("name", "send", "label", "Send", "done", 3)))))
                .hasMessageContaining("Message sent!");
        assertThat(GeoSurfaces.geoMap("m", List.of(alerts, extent), Map.of())).containsKey("layers");
        assertThatThrownBy(() -> GeoSurfaces.labelled(Map.of("path", "/f"), null, List.of())).hasMessageContaining("filter, hideWhileOpen");
        assertThatThrownBy(() -> GeoSurfaces.labelled(Map.of("path", "/f"), Map.of("path", "x", "match", "s"), null)).hasMessageContaining("data model path");
        assertThatThrownBy(() -> GeoSurfaces.labelled(Map.of("path", "/f"), null, List.of("a", "a"))).hasMessageContaining("distinct");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "labels", Map.of("only", "x"))), Map.of())).hasMessageContaining("not only");
        assertThatThrownBy(() -> GeoSurfaces.geoMap("m", List.of(Map.of("path", "/h", "fitNew", "yes")), Map.of())).hasMessageContaining("fitNew");
    }

    static List<Map<String, Object>> ships() {
        return rows(GeoFeatures.point("ship217", "track.ship.cargo", -3.0123, 53.4087).label("MV Northgate")
                        .properties(Map.of("mmsi", "235012345", "speed_kn", 11.2, "destination", "Berth 4")).style(Map.of("heading", 74)).at(AT).severity("info").build(),
                GeoFeatures.point("ship340", "track.ship.tanker", -3.05, 53.45).label("Saint Brendan").properties(Map.of("mmsi", "235099876", "speed_kn", 0.4)).at(AT).severity("warning").build());
    }

    static List<Map<String, Object>> berths() {
        return rows(GeoFeatures.polygon("berth4", "area.berth", List.of(List.of(List.of(-3.01, 53.40), List.of(-3.00, 53.40), List.of(-3.00, 53.41), List.of(-3.01, 53.41), List.of(-3.01, 53.40))))
                .label("Berth 4").style(Map.of("fill", "#29261e", "stroke", "#9a8139", "opacity", 0.6)).at(AT).build());
    }

    static Map<String, Object> harbour() {
        return GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/berths", "area.berth", "Berths", Map.of(), null),
                GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9)), Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12)));
    }

    /**
     * One golden surface per component in four states (GEO-Q-31: full, empty, loading, error), as JSON (the envelopes that
     * create, lay out and feed each surface, and the text a person must find on the page), pinned in
     * {@code src/test/resources/golden/surfaces.json} for a renderer's conformance test to draw; the renderer reads it
     * beside agentspaces-a2ui's. Empty is a binding with no feature yet, loading is the data not arrived yet, and error is
     * a value at a feature binding's path that does not read as a list of features.
     */
    @Test
    void theGoldenSurfacesForTheRenderersArePinned() throws Exception {
        Map<String, Object> data = new TreeMap<>(Map.of("ships", ships(), "shipsTotal", 2, "berths", berths(), "berthsTotal", 1));
        Map<String, Object> none = new TreeMap<>(Map.of("ships", List.of(), "shipsTotal", 0, "berths", List.of(), "berthsTotal", 0));
        Map<String, Object> broken = new TreeMap<>(Map.of("ships", "not a list", "berths", berths(), "berthsTotal", 1));
        List<Map<String, Object>> surfaces = new ArrayList<>();
        List<Map<String, Object>> map = List.of(harbour());
        surfaces.add(golden("GeoMap", "full", map, data, List.of("Ships", "Berths", "MV Northgate", "Saint Brendan", "Berth 4")));
        surfaces.add(golden("GeoMap", "empty", map, none, List.of("Ships", "Berths", "No feature yet")));
        surfaces.add(golden("GeoMap", "loading", map, Map.of(), List.of("Ships", "Berths", "Loading the features")));
        surfaces.add(golden("GeoMap", "error", map, broken, List.of("Ships", "Berth 4", "Unavailable", "/ships")));
        // the pick set (GEO-M-09, M-10): a ship picked by its mmsi is recoloured, and the legend lists it with Clear
        Map<String, Object> picked = new TreeMap<>(data);
        picked.put("_geo", Map.of("harbour", Map.of("picked", List.of("235012345"))));
        List<Map<String, Object>> pickMap = List.of(GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/berths", "area.berth", "Berths", Map.of(), null),
                GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9, GeoSurfaces.pick("mmsi", "all", true))), Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12))));
        surfaces.add(golden("GeoMap", "picked", pickMap, picked, List.of("Ships", "Picked", "235012345", "Clear")));
        // GEO-M-14: a legend toggle whose entries start hidden; the toggle's words show, the features' table still lists them
        List<Map<String, Object>> toggleMap = List.of(GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/berths", "area.berth", "Berths", Map.of(), null),
                GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9)),
                Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12), "legendToggle", GeoSurfaces.legendToggle("Stats", true))));
        surfaces.add(golden("GeoMap", "legend-toggle", toggleMap, data, List.of("Stats", "MV Northgate", "Berth 4")));
        // GEO-M-11, GEO-M-12 (srad/agentspaces-geo.md): hex rows drawn by the hex layer, an overview of the bigger size
        // beneath, the busy layer filtered to the hour at /hour (a heatmap's selected cell writes such a value)
        List<Map<String, Object>> hexMap = List.of(GeoSurfaces.geoMap("busyMap", List.of(
                GeoSurfaces.hexLayer("/busy", null, "Busy areas", Map.of("opacity", 0.3), GeoSurfaces.hexes("cell", "busy", HexGrid.R8, "name"), null),
                GeoSurfaces.hexLayer("/busy", null, "Busy places", Map.of("opacity", 0.6), GeoSurfaces.hexes("cell", "busy", HexGrid.R9, "name"), Surfaces.rowFilter("/hour", "hour"))),
                Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12), "selectAction", "place.open")));
        surfaces.add(golden("GeoMap", "hexes", hexMap, new TreeMap<>(Map.of("busy", busy(), "hour", "09")), List.of("Busy areas", "Busy places", "Pier Head", "Seacombe")));
        surfaces.add(golden("GeoMap", "hexes-empty", hexMap, new TreeMap<>(Map.of("busy", List.of(), "hour", "09")), List.of("Busy areas", "Busy places", "No feature yet")));
        surfaces.add(golden("GeoMap", "hexes-loading", hexMap, Map.of(), List.of("Busy areas", "Busy places", "Loading the features")));
        surfaces.add(golden("GeoMap", "hexes-error", hexMap, new TreeMap<>(Map.of("busy", "not a list", "hour", "09")), List.of("Unavailable", "/busy")));
        List<Map<String, Object>> card = List.of(Surfaces.column("root", List.of("details", "harbour")), GeoSurfaces.featureCard("details", "harbour", null), harbour());
        Map<String, Object> selected = new TreeMap<>(data);
        selected.put("_geo", Map.of("harbour", Map.of("selected", "ship217")));
        surfaces.add(golden("FeatureCard", "full", card, selected, List.of("MV Northgate", "track.ship.cargo", "info", "235012345", "Berth 4")));
        surfaces.add(golden("FeatureCard", "empty", card, data, List.of("Nothing selected", "Select a feature on the map")));
        surfaces.add(golden("FeatureCard", "loading", card, Map.of("_geo", Map.of("harbour", Map.of("selected", "ship217"))), List.of("Loading the feature")));
        Map<String, Object> brokenSelected = new TreeMap<>(broken);
        brokenSelected.put("_geo", Map.of("harbour", Map.of("selected", "ship217")));
        surfaces.add(golden("FeatureCard", "error", card, brokenSelected, List.of("Unavailable", "/ships")));
        List<Map<String, Object>> search = List.of(Surfaces.column("root", List.of("find", "harbour")), GeoSurfaces.featureSearch("find", "harbour", List.of("mmsi")), harbour());
        surfaces.add(golden("FeatureSearch", "full", search, data, List.of("Search the map")));
        surfaces.add(golden("FeatureSearch", "empty", search, none, List.of("Search the map", "No feature yet")));
        surfaces.add(golden("FeatureSearch", "loading", search, Map.of(), List.of("Search the map", "Loading the features")));
        surfaces.add(golden("FeatureSearch", "error", search, broken, List.of("Search the map", "Unavailable", "/ships")));
        List<Map<String, Object>> watchbox = List.of(Surfaces.column("root", List.of("alerts", "harbour")), GeoSurfaces.watchbox("alerts", "/incidents", "incident*",
                Map.of("label", "incidents", "fields", List.of("note"), "map", "harbour", "actions", List.of(GeoSurfaces.rowAction("acknowledge", "Acknowledge")))), harbour());
        Map<String, Object> watch = new TreeMap<>(data);
        watch.put("incidents", rows(GeoFeatures.point("inc7", "incident.collision", -3.02, 53.41).label("Near miss off Seacombe").properties(Map.of("note", "two ferries, 40 m")).at(AT).severity("serious").build(),
                GeoFeatures.point("inc8", "incident.pollution", -3.04, 53.44).label("Oil sheen").properties(Map.of("note", "light, drifting north")).at(AT.minusSeconds(600)).severity("warning").build()));
        surfaces.add(golden("Watchbox", "full", watchbox, watch,
                List.of("Near miss off Seacombe", "serious", "two ferries, 40 m", "Oil sheen", "warning", "Acknowledge")));
        Map<String, Object> quiet = new TreeMap<>(data);
        quiet.put("incidents", List.of());
        surfaces.add(golden("Watchbox", "empty", watchbox, quiet, List.of("All quiet", "Waiting for incidents")));
        // loading: nothing has arrived yet; once the page's data has come, a path it does not hold is no longer loading
        // (an empty state that ends)
        surfaces.add(golden("Watchbox", "loading", watchbox, Map.of(), List.of("Loading incidents")));
        Map<String, Object> unreadable = new TreeMap<>(data);
        unreadable.put("incidents", "not a list");
        surfaces.add(golden("Watchbox", "error", watchbox, unreadable, List.of("Unavailable", "/incidents")));
        // a row action that sets the pick set from a feature property (GEO-W-08)
        List<Map<String, Object>> pickBox = List.of(Surfaces.column("root", List.of("alerts", "harbour")), GeoSurfaces.watchbox("alerts", "/incidents", "incident*",
                Map.of("label", "incidents", "map", "harbour", "actions", List.of(GeoSurfaces.pickAction("show-ships", "Show its ships", "ships")))),
                GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9, GeoSurfaces.pick("mmsi", "all", true))), Map.of()));
        Map<String, Object> involved = new TreeMap<>(data);
        involved.put("incidents", rows(GeoFeatures.point("inc7", "incident.collision", -3.02, 53.41).label("Near miss off Seacombe")
                .properties(Map.of("ships", List.of("235012345", "235099876"))).at(AT).severity("serious").build()));
        surfaces.add(golden("Watchbox", "pick", pickBox, involved, List.of("Near miss off Seacombe", "Show its ships")));
        // GEO-W-07: a watchbox in the order of a property, the highest score first
        List<Map<String, Object>> sorted = List.of(Surfaces.column("root", List.of("places", "harbour")), GeoSurfaces.watchbox("places", "/scores", "place*",
                Map.of("label", "places", "fields", List.of("score"), "map", "harbour", "sort", "-score")), harbour());
        Map<String, Object> scored = new TreeMap<>(data);
        scored.put("scores", rows(GeoFeatures.point("pl1", "place.quay", -3.0, 53.40).label("Princes Quay").properties(Map.of("score", 3)).at(AT).build(),
                GeoFeatures.point("pl2", "place.quay", -3.01, 53.41).label("Canning Dock").properties(Map.of("score", 9)).at(AT.minusSeconds(60)).build(),
                GeoFeatures.point("pl3", "place.quay", -3.02, 53.42).label("Salthouse Dock").properties(Map.of("score", 5)).at(AT.minusSeconds(120)).build()));
        surfaces.add(golden("Watchbox", "sorted", sorted, scored, List.of("Canning Dock", "Salthouse Dock", "Princes Quay", "score 9")));
        Map<String, Object> noScores = new TreeMap<>(data);
        noScores.put("scores", List.of());
        surfaces.add(golden("Watchbox", "sorted-empty", sorted, noScores, List.of("All quiet", "Waiting for places")));
        surfaces.add(golden("Watchbox", "sorted-loading", sorted, Map.of(), List.of("Loading places")));
        Map<String, Object> badScores = new TreeMap<>(data);
        badScores.put("scores", "not a list");
        surfaces.add(golden("Watchbox", "sorted-error", sorted, badScores, List.of("Unavailable", "/scores")));
        List<Map<String, Object>> layers = List.of(Surfaces.column("root", List.of("layers", "harbour")), GeoSurfaces.layerMenu("layers", "harbour"), harbour());
        surfaces.add(golden("LayerMenu", "full", layers, data, List.of("Layers", "Ships", "Berths")));
        surfaces.add(golden("LayerMenu", "empty", layers, none, List.of("Layers", "Ships", "Berths", "No feature yet")));
        surfaces.add(golden("LayerMenu", "loading", layers, Map.of(), List.of("Layers", "Loading")));
        surfaces.add(golden("LayerMenu", "error", layers, broken, List.of("Layers", "Unavailable", "/ships")));
        String json = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writerWithDefaultPrettyPrinter().writeValueAsString(Map.of("surfaces", surfaces)) + "\n";
        Path golden = Path.of("src/test/resources/golden/surfaces.json");
        if (!Files.exists(golden)) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, json, StandardCharsets.UTF_8);
        }
        assertThat(json).as("the golden surfaces are pinned; delete the file to regenerate").isEqualTo(Files.readString(golden, StandardCharsets.UTF_8));
        assertThat(surfaces.stream().map(m -> m.get("name")).distinct().toList()).containsExactlyElementsOf(GeoCatalog.COMPONENTS);
        for (String name : GeoCatalog.COMPONENTS) {
            assertThat(surfaces.stream().filter(g -> name.equals(g.get("name"))).map(g -> g.get("state")).limit(4).toList()).as(name + " in four states")
                    .containsExactly("full", "empty", "loading", "error");
        }
        // GEO-M-09, M-10, W-08: the pick set's goldens beside the four states
        assertThat(surfaces.stream().filter(g -> !List.of("full", "empty", "loading", "error").contains(g.get("state"))).map(g -> g.get("name") + "/" + g.get("state")).toList())
                .containsExactly("GeoMap/picked", "GeoMap/legend-toggle", "GeoMap/hexes", "GeoMap/hexes-empty", "GeoMap/hexes-loading", "GeoMap/hexes-error",
                        "Watchbox/pick", "Watchbox/sorted", "Watchbox/sorted-empty", "Watchbox/sorted-loading", "Watchbox/sorted-error");
        assertThat(surfaces.stream().map(g -> g.get("surfaceId")).distinct().count()).as("one surface id per golden").isEqualTo(surfaces.size());
    }

    /** A golden in its state: the full one keeps its surface id (geoGeoMap), another state adds its own (geoGeoMap-empty). */
    private static Map<String, Object> golden(String name, String state, List<Map<String, Object>> components, Map<String, Object> data, List<String> expectText) {
        String id = "geo" + name + ("full".equals(state) ? "" : "-" + state);
        List<Map<String, Object>> all = new ArrayList<>(components);
        if (components.stream().noneMatch(c -> "root".equals(c.get("id")))) {
            all.add(0, Surfaces.column("root", components.stream().map(c -> String.valueOf(c.get("id"))).toList()));
        }
        List<Map<String, Object>> envelopes = List.of(
                Map.of("version", Surface.A2UI_VERSION, "createSurface", Map.of("surfaceId", id, "catalogId", GeoCatalog.ID)),
                Map.of("version", Surface.A2UI_VERSION, "updateComponents", Map.of("surfaceId", id, "components", all)),
                Map.of("version", Surface.A2UI_VERSION, "updateDataModel", Map.of("surfaceId", id, "path", "/", "value", data)));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", name);
        out.put("state", state);
        out.put("surfaceId", id);
        out.put("catalogId", GeoCatalog.ID);
        out.put("envelopes", envelopes);
        out.put("expectText", expectText);
        return out;
    }
}

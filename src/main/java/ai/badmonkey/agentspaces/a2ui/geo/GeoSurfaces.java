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

import ai.badmonkey.agentspaces.a2ui.Surfaces;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the components of {@link GeoCatalog}: a map of feature layers, the details card of its selection, a search over
 * its features, and a menu of its layers. Each builder checks its options against the catalog, refusing one the catalog
 * does not declare and naming it, checks the id as A2UI 1.0 does, and walks every property and option value through
 * {@link Surfaces#binding(JsonNode, String, Object, JsonNode)}, so no v0.9.1 {@code {"path": ...}} or {@code {"call": ...}}
 * reaches the wire however deep it sits (GEO-V-05).
 *
 * <pre>{@code
 * List<Map<String, Object>> components = List.of(
 *         GeoSurfaces.geoMap("harbour", List.of(GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9),
 *                 GeoSurfaces.layer("/berths", "area.berth", "Berths", Map.of(), null)), Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12))),
 *         GeoSurfaces.featureSearch("find", "harbour", List.of("mmsi")),
 *         GeoSurfaces.featureCard("details", "harbour", "chat"));
 * }</pre>
 */
public final class GeoSurfaces {

    private GeoSurfaces() {
    }

    /** The shapes a GeoMap's draw control offers (GEO-F-21). */
    public static final List<String> DRAW_SHAPES = List.of("circle", "polygon");
    /** The fewest and the most corners a drawn polygon may take, and the default. */
    public static final int DRAW_MIN_VERTICES = 3, DRAW_MAX_VERTICES = 200, DRAW_DEFAULT_VERTICES = 100;

    /**
     * A map of feature layers (a layer's {@code pick} is checked as {@link #pick(String, String, boolean)} checks it); options are the catalog's other properties (kinds, home, basemap, selectAction, draw, legend,
     * legendToggle, related, table, transition). A {@code draw} option is checked as {@link #draw(String, List, String, Integer)} checks it,
     * and a {@code legendToggle} as {@link #legendToggle(String, boolean)} checks it; a map with {@code legend: false} takes none.
     */
    public static Map<String, Object> geoMap(String id, List<Map<String, Object>> layers, Map<String, Object> options) {
        if (layers == null || layers.isEmpty()) {
            throw new IllegalArgumentException("a GeoMap draws at least one layer");
        }
        for (Map<String, Object> l : layers) {
            Object path = l.get("path");
            if (!(path instanceof String p) || !p.startsWith("/")) {
                throw new IllegalArgumentException("a GeoMap layer reads a data model path such as /ships: " + path);
            }
        }
        for (Map<String, Object> l : layers) {
            if (l.containsKey("pick")) {
                checkPick(l.get("pick"));
            }
            if (l.containsKey("hexes")) {
                checkHexes(l.get("hexes"));
                if (l.containsKey("cluster")) {
                    throw new IllegalArgumentException("a hex layer draws hexagons, which never cluster: " + l.get("path"));
                }
            }
            if (l.containsKey("filter")) {
                Surfaces.checkRowFilter(l.get("filter"), "a GeoMap layer's filter");
            }
            if (l.containsKey("labels")) {
                checkLabels(l.get("labels"));
            }
            if (l.containsKey("fitNew") && !(l.get("fitNew") instanceof Boolean)) {
                throw new IllegalArgumentException("a GeoMap layer's fitNew is true or false: " + l.get("fitNew"));
            }
        }
        Map<String, Object> m = component(id, "GeoMap");
        m.put("layers", List.copyOf(layers));
        options(m, "GeoMap", options);
        Map<String, Object> built = Surfaces.bindings(GeoCatalog.catalog(), m);
        if (built.containsKey("draw")) {
            checkDraw(built.get("draw"));
        }
        if (built.containsKey("selectHexOnly") && !(built.get("selectHexOnly") instanceof Boolean)) {
            throw new IllegalArgumentException("a GeoMap's selectHexOnly is true or false: " + built.get("selectHexOnly"));
        }
        if (built.containsKey("selectOpen")) {
            checkOpenTarget(built.get("selectOpen"), "a GeoMap's selectOpen");
        }
        if (built.containsKey("related")) {
            checkRelated(built.get("related"));
        }
        if (built.containsKey("legendToggle")) {
            checkLegendToggle(built.get("legendToggle"));
            if (Boolean.FALSE.equals(built.get("legend"))) {
                throw new IllegalArgumentException("a GeoMap's legendToggle shows or hides the legend's entries, and this map draws no legend");
            }
        }
        return built;
    }

    /**
     * One layer: the path of its features, the kind it draws (a kind, a {@code *} prefix, or null for every feature at the
     * path), its legend name, its default style in the GeoFeature's grammar, and the zoom below which its points cluster
     * (null for none).
     */
    public static Map<String, Object> layer(String path, String kind, String label, Map<String, Object> style, Number clusterBelow) {
        return layer(path, kind, label, style, clusterBelow, null);
    }

    /**
     * A {@link #layer(String, String, String, Map, Number)} that reads the person's pick set (GEO-M-10): {@code pick}
     * from {@link #pick(String, String, boolean)}, or null for none.
     */
    public static Map<String, Object> layer(String path, String kind, String label, Map<String, Object> style, Number clusterBelow, Map<String, Object> pick) {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("path", path);
        if (kind != null && !kind.isBlank()) {
            l.put("kind", kind);
        }
        if (label != null && !label.isBlank()) {
            l.put("label", label);
        }
        if (style != null && !style.isEmpty()) {
            GeoFeature.checkStyle(style, "layer.style");
            l.put("style", Map.copyOf(style));
        }
        if (clusterBelow != null) {
            double z = clusterBelow.doubleValue();
            if (!(z >= 0 && z <= 22)) {
                throw new IllegalArgumentException("a layer clusters below a zoom from 0 to 22: " + clusterBelow);
            }
            l.put("cluster", Map.of("below", clusterBelow));
        }
        if (pick != null) {
            checkPick(pick);
            l.put("pick", Map.copyOf(pick));
        }
        return Surfaces.binding(GeoCatalog.catalog(), "GeoMap.layers[]", l, GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("layers").path("items"));
    }

    /**
     * A hex layer (srad/agentspaces-geo.md GEO-M-11): the rows at {@code path} name hexes of {@link HexGrid} in their
     * column {@code hexes.id} and are drawn as hexagons coloured by {@code hexes.value} on the look's sequential ramp;
     * {@code kind} (null for every row) keeps the rows whose kind column matches; {@code style} takes the GeoFeature
     * grammar (its opacity is the fill's); {@code filter} (from {@link Surfaces#rowFilter}, or null) keeps the rows whose
     * columns equal a value at a data model path, as a heatmap's selected cell writes it (GEO-M-12).
     */
    public static Map<String, Object> hexLayer(String path, String kind, String label, Map<String, Object> style, Map<String, Object> hexes, Map<String, Object> filter) {
        Map<String, Object> l = new LinkedHashMap<>(layer(path, kind, label, style, null, null));
        checkHexes(hexes);
        l.put("hexes", Map.copyOf(hexes));
        if (filter != null) {
            Surfaces.checkRowFilter(filter, "a GeoMap layer's filter");
            l.put("filter", Map.copyOf(filter));
        }
        return Surfaces.binding(GeoCatalog.catalog(), "GeoMap.layers[]", l, GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("layers").path("items"));
    }

    /**
     * A layer with a filter (GEO-M-12): {@code layer} as {@link #layer} or {@link #hexLayer} built it, keeping only the rows
     * or features whose columns (a feature's properties, then its id, kind and label) equal the value at the filter's path.
     */
    public static Map<String, Object> filtered(Map<String, Object> layer, Map<String, Object> filter) {
        Surfaces.checkRowFilter(filter, "a GeoMap layer's filter");
        Map<String, Object> l = new LinkedHashMap<>(layer);
        l.put("filter", Map.copyOf(filter));
        return Surfaces.binding(GeoCatalog.catalog(), "GeoMap.layers[]", l, GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("layers").path("items"));
    }

    /**
     * A layer whose point labels are kept to some of its features (kismet-life-patterns §10.13): {@code filter} (from
     * {@link Surfaces#rowFilter}, or null) shows the labels of the features whose columns equal the value at its path, and
     * {@code hideWhileOpen} (null or empty for none) names the GeoLayout windows, by page, while any of which is open the
     * layer shows no label but the selected and the hovered feature's. The features themselves always draw.
     */
    public static Map<String, Object> labelled(Map<String, Object> layer, Map<String, Object> filter, List<String> hideWhileOpen) {
        Map<String, Object> labels = new LinkedHashMap<>();
        if (filter != null) {
            labels.put("filter", Map.copyOf(filter));
        }
        if (hideWhileOpen != null && !hideWhileOpen.isEmpty()) {
            labels.put("hideWhileOpen", List.copyOf(hideWhileOpen));
        }
        checkLabels(labels);
        Map<String, Object> l = new LinkedHashMap<>(layer);
        l.put("labels", labels);
        return Surfaces.binding(GeoCatalog.catalog(), "GeoMap.layers[]", l, GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("layers").path("items"));
    }

    /**
     * A layer that fits the view once over the features it did not hold at the map's last drawing (a data set shown again,
     * a new extent); the first drawing moves nothing.
     */
    public static Map<String, Object> fittingNew(Map<String, Object> layer) {
        Map<String, Object> l = new LinkedHashMap<>(layer);
        l.put("fitNew", true);
        return Surfaces.binding(GeoCatalog.catalog(), "GeoMap.layers[]", l, GeoCatalog.catalog().path("components").path("GeoMap").path("properties").path("layers").path("items"));
    }

    private static void checkLabels(Object value) {
        if (!(value instanceof Map<?, ?> m) || m.isEmpty()) {
            throw new IllegalArgumentException("a GeoMap layer's labels is an object with a filter, hideWhileOpen or both: " + value);
        }
        for (Object k : m.keySet()) {
            if (!"filter".equals(k) && !"hideWhileOpen".equals(k)) {
                throw new IllegalArgumentException("a GeoMap layer's labels takes filter and hideWhileOpen, not " + k);
            }
        }
        if (m.containsKey("filter")) {
            Surfaces.checkRowFilter(m.get("filter"), "a GeoMap layer's labels filter");
        }
        if (m.containsKey("hideWhileOpen")) {
            if (!(m.get("hideWhileOpen") instanceof List<?> pages) || pages.isEmpty() || pages.size() > 16
                    || pages.stream().anyMatch(p -> !(p instanceof String s) || s.isBlank()) || pages.stream().distinct().count() != pages.size()) {
                throw new IllegalArgumentException("a GeoMap layer's labels hideWhileOpen names 1 to 16 distinct window pages: " + m.get("hideWhileOpen"));
            }
        }
    }

    /**
     * How a hex layer reads its rows (GEO-M-11): the column {@code id} that holds the hex id, the column {@code value} that
     * colours it, the edge {@code size} it keeps (null for every size; {@link HexGrid#R9}, {@link HexGrid#R8}), and the
     * column {@code label} that names a hex in its card (null for the hex id).
     */
    public static Map<String, Object> hexes(String id, String value, Integer size, String label) {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("id", id);
        h.put("value", value);
        if (size != null) {
            h.put("size", size);
        }
        if (label != null && !label.isBlank()) {
            h.put("label", label);
        }
        checkHexes(h);
        return Map.copyOf(h);
    }

    private static void checkHexes(Object value) {
        if (!(value instanceof Map<?, ?> h) || !List.of("id", "value", "size", "label", "card").containsAll(h.keySet())) {
            throw new IllegalArgumentException("a GeoMap layer's hexes is {id, value, size?, label?, card?}: " + value);
        }
        if (h.containsKey("card")) {
            // the card's columns, each {key, title, help?} (kismet-life-patterns §10.13: a hex card read "D 3" and "ObservedWeeks 4";
            // the owner, 2026-12-17: help says what a title means, on hover and focus)
            if (!(h.get("card") instanceof List<?> card) || card.isEmpty() || card.size() > 16 || card.stream().anyMatch(c -> !(c instanceof Map<?, ?> m)
                    || !m.keySet().containsAll(Set.of("key", "title")) || !Set.of("key", "title", "help").containsAll(m.keySet())
                    || !(m.get("key") instanceof String k) || k.isBlank() || !(m.get("title") instanceof String t) || t.isBlank()
                    || (m.containsKey("help") && !(m.get("help") instanceof String hp && !hp.isBlank())))) {
                throw new IllegalArgumentException("a GeoMap layer's hexes.card lists 1 to 16 columns, each {key, title, help?}: " + h.get("card"));
            }
        }
        for (String k : List.of("id", "value")) {
            if (!(h.get(k) instanceof String c) || c.isBlank()) {
                throw new IllegalArgumentException("a GeoMap layer's hexes." + k + " names a column of the rows: " + h.get(k));
            }
        }
        if (h.containsKey("size")) {
            Object v = h.get("size");
            boolean whole = v instanceof Integer || v instanceof Long || v instanceof Short || v instanceof Byte;
            if (!whole || ((Number) v).longValue() < 1 || ((Number) v).longValue() > HexGrid.MAX_SIZE) {
                throw new IllegalArgumentException("a GeoMap layer's hexes.size is a whole number from 1 to " + HexGrid.MAX_SIZE + ": " + v);
            }
        }
        if (h.containsKey("label") && !(h.get("label") instanceof String)) {
            throw new IllegalArgumentException("a GeoMap layer's hexes.label names a column of the rows: " + h.get("label"));
        }
    }

    /** How a layer shows the pick set: only the picked features, or every feature with the picked ones recoloured. */
    public static final List<String> PICK_SHOWS = List.of("picked", "all");

    /**
     * How a layer reads the person's pick set (GEO-M-10): {@code by} names the feature property whose value is a pick key;
     * {@code show} is {@code picked} (draw only the picked features) or {@code all} (draw every feature, the picked ones in
     * their pick hue); {@code fit} makes a change of the set fit the view over this layer's picked features. The set itself
     * lives in the browser's memory only (the catalog's state rule, {@code picked}).
     */
    public static Map<String, Object> pick(String by, String show, boolean fit) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("by", by);
        p.put("show", show);
        if (fit) {
            p.put("fit", true);
        }
        checkPick(p);
        return Map.copyOf(p);
    }

    private static void checkPick(Object value) {
        if (!(value instanceof Map<?, ?> p)) {
            throw new IllegalArgumentException("a GeoMap layer's pick is an object with by and show: " + value);
        }
        for (Object k : p.keySet()) {
            if (!List.of("by", "show", "fit", "once").contains(k)) {
                throw new IllegalArgumentException("a GeoMap layer's pick has no property " + k);
            }
        }
        if (!(p.get("by") instanceof String by) || by.isBlank()) {
            throw new IllegalArgumentException("a GeoMap layer's pick.by names the feature property that holds the pick key");
        }
        if (!(p.get("show") instanceof String show) || !PICK_SHOWS.contains(show)) {
            throw new IllegalArgumentException("a GeoMap layer's pick.show is picked or all: " + p.get("show"));
        }
        if (p.containsKey("once") && !(p.get("once") instanceof Boolean)) {
            throw new IllegalArgumentException("a GeoMap layer's pick.once is true or false: " + p.get("once"));
        }
        if (p.containsKey("fit") && !(p.get("fit") instanceof Boolean)) {
            throw new IllegalArgumentException("a GeoMap layer's pick.fit is true or false: " + p.get("fit"));
        }
    }

    /** The view a map opens on: a centre as longitude and latitude, as GeoJSON, and a zoom. */
    public static Map<String, Object> home(double lon, double lat, double zoom) {
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90 || zoom < 0 || zoom > 22) {
            throw new IllegalArgumentException("a home view is a longitude, a latitude and a zoom from 0 to 22");
        }
        return Map.of("center", List.of(lon, lat), "zoom", zoom);
    }

    /**
     * A GeoMap's draw control (GEO-F-21): the action Save dispatches with the drawn shape, its name and its geometry, the
     * shapes offered ({@code circle}, {@code polygon}; null or empty for both), the control's words (null for "Draw an
     * area"), and the most corners a polygon takes (null for 100, else 3 to 200). The renderer draws the control; the agent
     * that handles the action validates every field it receives.
     */
    public static Map<String, Object> draw(String action, List<String> shapes, String label, Integer maxVertices) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("action", action);
        if (shapes != null && !shapes.isEmpty()) {
            d.put("shapes", List.copyOf(shapes));
        }
        if (label != null && !label.isBlank()) {
            d.put("label", label);
        }
        if (maxVertices != null) {
            d.put("maxVertices", maxVertices);
        }
        checkDraw(d);
        return Map.copyOf(d);
    }

    private static void checkDraw(Object value) {
        if (!(value instanceof Map<?, ?> d)) {
            throw new IllegalArgumentException("a GeoMap's draw is an object with an action: " + value);
        }
        for (Object k : d.keySet()) {
            if (!List.of("action", "shapes", "label", "maxVertices").contains(k)) {
                throw new IllegalArgumentException("a GeoMap's draw has no property " + k);
            }
        }
        if (!(d.get("action") instanceof String a) || a.isBlank()) {
            throw new IllegalArgumentException("a GeoMap's draw names the action its Save dispatches");
        }
        if (d.containsKey("shapes")) {
            if (!(d.get("shapes") instanceof List<?> shapes) || shapes.isEmpty() || !DRAW_SHAPES.containsAll(shapes)
                    || shapes.stream().distinct().count() != shapes.size()) {
                throw new IllegalArgumentException("a GeoMap's draw.shapes is one or both of circle and polygon, each once");
            }
        }
        if (d.containsKey("label") && !(d.get("label") instanceof String)) {
            throw new IllegalArgumentException("a GeoMap's draw.label is the control's words");
        }
        if (d.containsKey("maxVertices")) {
            Object v = d.get("maxVertices");
            boolean whole = v instanceof Integer || v instanceof Long || v instanceof Short || v instanceof Byte;
            if (!whole || ((Number) v).longValue() < DRAW_MIN_VERTICES || ((Number) v).longValue() > DRAW_MAX_VERTICES) {
                throw new IllegalArgumentException("a GeoMap's draw.maxVertices is a whole number from " + DRAW_MIN_VERTICES + " to " + DRAW_MAX_VERTICES + ": " + v);
            }
        }
    }

    /** The most characters a legend toggle's words take (srad/agentspaces-geo.md GEO-M-14). */
    public static final int LEGEND_TOGGLE_MAX_LABEL = 24;

    /**
     * A GeoMap's legend toggle (srad/agentspaces-geo.md GEO-M-14): a button with these words (null or blank for "Layers",
     * at most {@link #LEGEND_TOGGLE_MAX_LABEL} characters, one line) that shows or hides the legend's layer entries; in a
     * GeoLayout it is an item of the bar's menu. {@code hidden} starts the entries hidden until the person shows them; the
     * person's choice is kept per page in the browser.
     */
    public static Map<String, Object> legendToggle(String label, boolean hidden) {
        Map<String, Object> t = new LinkedHashMap<>();
        if (label != null && !label.isBlank()) {
            t.put("label", label.strip());
        }
        if (hidden) {
            t.put("hidden", true);
        }
        checkLegendToggle(t);
        return Map.copyOf(t);
    }

    /** A map's related toggle (the owner, 2026-12-17): the kind its card lists, the toggle's words, and the meters of a place. */
    private static void checkRelated(Object value) {
        if (!(value instanceof Map<?, ?> r)) {
            throw new IllegalArgumentException("a GeoMap's related is an object with a kind: " + value);
        }
        for (Object k : r.keySet()) {
            if (!List.of("kind", "label", "near").contains(k)) {
                throw new IllegalArgumentException("a GeoMap's related has no property " + k);
            }
        }
        if (!(r.get("kind") instanceof String kind) || kind.isBlank() || kind.indexOf('*') >= 0 && kind.indexOf('*') != kind.length() - 1) {
            throw new IllegalArgumentException("a GeoMap's related.kind is a kind or a prefix ending in *: " + r.get("kind"));
        }
        if (r.containsKey("label") && (!(r.get("label") instanceof String l) || l.isBlank() || l.length() > 24 || l.chars().anyMatch(Character::isISOControl))) {
            throw new IllegalArgumentException("a GeoMap's related.label is a few words on one line: " + r.get("label"));
        }
        if (r.containsKey("near") && !(r.get("near") instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()) && n.intValue() >= 0 && n.intValue() <= 5000)) {
            throw new IllegalArgumentException("a GeoMap's related.near is whole meters from 0 to 5000: " + r.get("near"));
        }
    }

    private static void checkLegendToggle(Object value) {
        if (!(value instanceof Map<?, ?> t)) {
            throw new IllegalArgumentException("a GeoMap's legendToggle is an object with a label and hidden: " + value);
        }
        for (Object k : t.keySet()) {
            if (!List.of("label", "hidden").contains(k)) {
                throw new IllegalArgumentException("a GeoMap's legendToggle has no property " + k);
            }
        }
        if (t.containsKey("label")) {
            if (!(t.get("label") instanceof String l) || l.isBlank()) {
                throw new IllegalArgumentException("a GeoMap's legendToggle.label is the button's words: " + t.get("label"));
            }
            if (l.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("a GeoMap's legendToggle.label is one line of text");
            }
            if (l.codePointCount(0, l.length()) > LEGEND_TOGGLE_MAX_LABEL) {
                throw new IllegalArgumentException("a GeoMap's legendToggle.label is at most " + LEGEND_TOGGLE_MAX_LABEL + " characters: " + l);
            }
        }
        if (t.containsKey("hidden") && !(t.get("hidden") instanceof Boolean)) {
            throw new IllegalArgumentException("a GeoMap's legendToggle.hidden is true or false: " + t.get("hidden"));
        }
    }

    /** The details card of a map's selection; {@code ask} names the Chat whose box its Ask fills, or null. */
    public static Map<String, Object> featureCard(String id, String map, String ask) {
        Map<String, Object> m = component(id, "FeatureCard");
        m.put("map", Surfaces.componentId(map));
        if (ask != null && !ask.isBlank()) {
            m.put("ask", ask);
        }
        return Surfaces.bindings(GeoCatalog.catalog(), m);
    }

    /** A search over a map's features by label, id and the named properties. */
    public static Map<String, Object> featureSearch(String id, String map, List<String> fields) {
        Map<String, Object> m = component(id, "FeatureSearch");
        m.put("map", Surfaces.componentId(map));
        if (fields != null && !fields.isEmpty()) {
            m.put("fields", List.copyOf(fields));
        }
        return Surfaces.bindings(GeoCatalog.catalog(), m);
    }

    /**
     * A watchbox over the features at a path: newest first, of a kind or a {@code *} prefix (null for every one); options
     * are the catalog's other properties (label, fields, max, map, area, areaFeature, areaPath, actions, expectSeconds,
     * done, sort, emptyText); {@code sort} (GEO-W-07) is a feature property, a leading - for descending.
     */
    public static Map<String, Object> watchbox(String id, String path, String kind, Map<String, Object> options) {
        if (path == null || !path.startsWith("/")) {
            throw new IllegalArgumentException("a Watchbox reads a data model path such as /incidents: " + path);
        }
        Map<String, Object> m = component(id, "Watchbox");
        m.put("path", path);
        if (kind != null && !kind.isBlank()) {
            m.put("kind", kind);
        }
        if (options != null && options.get("area") instanceof List<?> box) {
            if (box.size() != 4 || !box.stream().allMatch(x -> x instanceof Number)) {
                throw new IllegalArgumentException("a Watchbox's area is [west, south, east, north]");
            }
            double w = ((Number) box.get(0)).doubleValue(), s = ((Number) box.get(1)).doubleValue(), e = ((Number) box.get(2)).doubleValue(), n = ((Number) box.get(3)).doubleValue();
            if (w < -180 || e > 180 || w > e || s < -90 || n > 90 || s > n) {
                throw new IllegalArgumentException("a Watchbox's area runs west to east within -180 to 180 and south to north within -90 to 90");
            }
        }
        if (options != null && options.containsKey("area") && options.containsKey("areaFeature")) {
            throw new IllegalArgumentException("a Watchbox watches a box or a polygon feature, not both");
        }
        if (options != null && options.containsKey("done")) {
            checkDone(options.get("done"));
        }
        if (options != null && options.get("actions") instanceof List<?> actions) {
            for (Object a : actions) {
                if (a instanceof Map<?, ?> action && action.containsKey("pick")) {
                    checkPickAction(action.get("pick"));
                }
                if (a instanceof Map<?, ?> action && action.containsKey("open")) {
                    checkOpenTarget(action.get("open"), "a Watchbox action's open");
                }
                if (a instanceof Map<?, ?> action && action.containsKey("done") && !(action.get("done") instanceof String words && !words.isBlank())) {
                    throw new IllegalArgumentException("a Watchbox action's done is the words shown once its answer came, such as Message sent!: " + action.get("done"));
                }
            }
        }
        if (options != null && options.containsKey("sort") && !(options.get("sort") instanceof String sort && !sort.isBlank() && !"-".equals(sort))) {
            throw new IllegalArgumentException("a Watchbox's sort is a feature property, a leading - for descending: " + options.get("sort"));
        }
        if (options != null && options.containsKey("emptyText") && !(options.get("emptyText") instanceof String)) {
            throw new IllegalArgumentException("a Watchbox's emptyText is the words it says while it lists nothing");
        }
        options(m, "Watchbox", options);
        return Surfaces.bindings(GeoCatalog.catalog(), m);
    }

    /**
     * A watchbox's done rows: a row whose feature property {@code field} is truthy is drawn calmer, shows the property's
     * value, and keeps only the row actions named in {@code keep} (null or empty for none).
     */
    public static Map<String, Object> done(String field, List<String> keep) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("field", field);
        if (keep != null && !keep.isEmpty()) {
            d.put("keep", List.copyOf(keep));
        }
        checkDone(d);
        return Map.copyOf(d);
    }

    private static void checkDone(Object value) {
        if (!(value instanceof Map<?, ?> d)) {
            throw new IllegalArgumentException("a Watchbox's done is an object with a field: " + value);
        }
        for (Object k : d.keySet()) {
            if (!List.of("field", "keep").contains(k)) {
                throw new IllegalArgumentException("a Watchbox's done has no property " + k);
            }
        }
        if (!(d.get("field") instanceof String f) || f.isBlank()) {
            throw new IllegalArgumentException("a Watchbox's done names the feature property that marks a row done");
        }
        if (d.containsKey("keep")) {
            if (!(d.get("keep") instanceof List<?> keep) || !keep.stream().allMatch(k -> k instanceof String n && !n.isBlank())
                    || keep.stream().distinct().count() != keep.size()) {
                throw new IllegalArgumentException("a Watchbox's done.keep names row actions, each once");
            }
        }
    }

    /** A row action of a watchbox: the action's name, dispatched with the feature's id and kind, and its button's words. */
    public static Map<String, Object> rowAction(String name, String label) {
        if (name == null || name.isBlank() || label == null || label.isBlank()) {
            throw new IllegalArgumentException("a row action has a name and a label");
        }
        return Map.of("name", name, "label", label);
    }

    /**
     * A row action of a watchbox that sets the person's pick set rather than dispatching (GEO-W-08): the action's name, its
     * button's words, and the feature property that lists the keys to pick (the first eight are taken).
     */
    public static Map<String, Object> pickAction(String name, String label, String from) {
        Map<String, Object> a = new LinkedHashMap<>(rowAction(name, label));
        Map<String, Object> pick = Map.of("from", from == null ? "" : from);
        checkPickAction(pick);
        a.put("pick", pick);
        return Map.copyOf(a);
    }

    private static void checkOpenTarget(Object value, String where) {
        if (!(value instanceof Map<?, ?> o) || !List.of("page", "tab").containsAll(o.keySet())) {
            throw new IllegalArgumentException(where + " is {page, tab?}: " + value);
        }
        if (!(o.get("page") instanceof String p) || p.isBlank()) {
            throw new IllegalArgumentException(where + ".page is a non-blank page id: " + value);
        }
        if (o.containsKey("tab") && (!(o.get("tab") instanceof String t) || t.isBlank())) {
            throw new IllegalArgumentException(where + ".tab is a non-blank tab title: " + value);
        }
    }

    private static void checkPickAction(Object value) {
        if (!(value instanceof Map<?, ?> p) || p.size() != 1 || !(p.get("from") instanceof String from) || from.isBlank()) {
            throw new IllegalArgumentException("a Watchbox action's pick is {from: <the feature property that lists the keys>}: " + value);
        }
    }

    /** A menu of a map's layers. */
    public static Map<String, Object> layerMenu(String id, String map) {
        Map<String, Object> m = component(id, "LayerMenu");
        m.put("map", Surfaces.componentId(map));
        return Surfaces.bindings(GeoCatalog.catalog(), m);
    }

    private static Map<String, Object> component(String id, String name) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", Surfaces.componentId(id));
        m.put("component", name);
        return m;
    }

    private static void options(Map<String, Object> m, String name, Map<String, Object> options) {
        if (options == null) {
            return;
        }
        JsonNode declared = GeoCatalog.catalog().path("components").path(name).path("properties");
        for (Map.Entry<String, Object> e : options.entrySet()) {
            // id and component are the builder's own arguments, though the closed catalog declares both on every component
            if (!declared.has(e.getKey()) || "component".equals(e.getKey()) || "id".equals(e.getKey())) {
                throw new IllegalArgumentException(name + " has no property " + e.getKey() + " in " + GeoCatalog.ID);
            }
            m.put(e.getKey(), e.getValue());
        }
    }
}

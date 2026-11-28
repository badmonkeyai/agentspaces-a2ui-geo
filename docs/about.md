# About agentspaces-a2ui-geo

Written for: Java developers whose agents publish objects for a map, and anyone who writes a reader of them.

## The GeoFeature

A `GeoFeature` is a GeoJSON Feature ([RFC 7946](https://www.rfc-editor.org/rfc/rfc7946) §3.2) with foreign members (§6.1). Its type IRI is `https://badmonkey.ai/agentspaces/a2ui-geo/v1/GeoFeature`, and its default space is `features`. A newer entry with the same `id` replaces the older one, so a moving object is one entry that you rewrite as it moves.

Its fields, in order:

| Field | What it holds |
|---|---|
| `schemaVersion` | 1 |
| `type` | `Feature`, as GeoJSON |
| `id` | 1 to 128 characters, no control character |
| `geometry` | a Point, MultiPoint, LineString, MultiLineString, Polygon or MultiPolygon of WGS 84 positions, with no member but `type`, `coordinates` and an optional `bbox` |
| `properties` | the free fields a details card shows: at most 64 KiB, two levels deep, with no null value |
| `kind` | a dotted lower-case name such as `track.ship.cargo`, which picks the layer, the style and the card |
| `label` | at most 120 characters, drawn as text and searched |
| `style` | `color`, `fill` and `stroke` (hex `#rrggbb`), `opacity` (0 to 1), `width` (1 to 8), `size` (1 to 64), `heading` (0 to 360), `icon` (`dot`, `pin`, `truck`, `van`, `car`, `plane`, `ship`, `person`, `arrow`) |
| `at` | when the object was observed: an instant as Java's `Instant` prints it, such as `2026-11-12T09:14:03Z` |
| `severity` | `info`, `warning`, `serious` or `critical`; left out when absent |
| `links` | at most 64 edges `{rel, id}` to other features; left out when empty |

The positions have these rules:

- A position is `[longitude, latitude]`, with an optional altitude in metres.
- Its numbers are finite, with the longitude from -180 to 180 and the latitude from -90 to 90.
- A line has at least two positions.
- A polygon's ring has at least four positions, and its last position is its first.
- A geometry holds at most 10,000 positions.
- A GeometryCollection is refused: publish one feature per geometry.
- A geometry has no member but `type`, `coordinates` and an optional `bbox` of 4 or 6 finite numbers (RFC 7946 §5). Any other member is refused, so nothing in a geometry gets past the bounds above to a page.
- The member name `crs` is reserved, and refused in a geometry. Version 1 has no such field, and its absence means WGS 84. A later version that adds another reference system names it there, so no stored feature needs a migration.

The constructor checks every rule, and a refusal names the field. The style is a closed grammar, so no CSS, URL or markup reaches a page from a feature.

## The FeatureKind

A `FeatureKind` names a kind's look once for an application. It has the legend's label, a default style that a feature's own style overrides, and the fields its details card shows first.

- A kind covers every feature whose kind is it, or it followed by a dot and more. So `track.ship` covers `track.ship.cargo`, but not `track.shipyard`.
- `FeatureKind.matches(pattern, kind)` is a binding's filter. A pattern that ends in `*` takes every kind that starts with what comes before the `*`.

## The schema and the vector

- **The schema.** `records/geo-feature.schema.json` in the jar is the record's JSON Schema (2020-12), for readers in other languages. It says what a schema can say, including that a geometry holds only `type`, `coordinates` and `bbox`. The record also checks closed rings, the position count, and the size and depth of the properties.
- **The vector.** `src/test/resources/vectors/geo_feature_cbor.hex` pins one feature's canonical CBOR, and `geo_feature.json` holds the same feature's fields. The Python (`agentspaces.geo`), TypeScript (`geo` in `@agentspaces/client`) and Ruby (`AgentSpaces::Geo`) builders encode that JSON to those bytes. Their maps are in canonical order, and their record fields are in declared order.

## The agentspaces-geo catalog

`catalogs/agentspaces-geo/catalog.json` in the jar is an A2UI 1.0 catalog document of five components. Every component schema says `additionalProperties: false`, so any 1.0 validator refuses a property the catalog does not declare, such as a `GeoMap`'s `styleUrl`. Each component also declares 1.0's envelope properties (`id`, `catalogId`, `accessibility`, `metadata`). The shared types (`ComponentId`, `HexColor`, `Zoom`, `FieldNames`) and `anyComponent` are under `$defs`. `GeoSurfaces` builds each component and refuses a property the catalog does not declare. It also refuses a v0.9.1 `{"path": ...}` or `{"call": ...}` in any property or option, however deep, and names where it sits. A surface on this catalog also draws the basic, `agentspaces-viz` and `agentspaces-widgets` components, so a map page can hold a chat, a file tree and charts.

| Component | What a person sees and does |
|---|---|
| `GeoMap` | The feature layers on a basemap: points as icons or dots, lines as paths, polygons as filled shapes with an outline. Points cluster below a zoom a layer sets. A click selects a feature with a ring; a click on empty map, or Escape, clears it. The wheel, a pinch, the + and − buttons and keys pan and zoom; Ctrl and drag rotates and tilts. The browser keeps the view per app, and Home returns to the design's view. A legend hides a layer and says when one is capped, and a table view lists the features. With `timeSlider`, a window (all, 15 min, 1 h, 6 h, 24 h) and a slider for its end show the features observed then. With `draw`, a person draws a circle or a polygon, names it, and Save hands it to the agent's action (see below). |
| `FeatureCard` | The selected feature's label, kind, severity, age and properties, its kind's fields first, every value as text. Centre, Follow, Copy id, and Ask, which puts "About <label> (<id>)" in a chat's box. It follows the feature's updates and says when the feature is gone. |
| `FeatureSearch` | A box that finds the map's features by label, id and the named properties as a person types, ignoring case and accents. It shows up to ten results with their kinds. Picking one, or Enter for the first, selects it and flies the map to it. |
| `Watchbox` | The features at a path, newest first: the severity as a ring and a word, the label, the kind, the age, and the property line the design names. A new arrival slides in highlighted, or a pill counts it when the person has scrolled down. A click selects the feature on the map, from another window of a GeoLayout too. It may watch an area (`area`, a box, or `areaFeature`, a polygon), listing what is inside, drawing the area on the map, and marking an arrival inside as an entry. Row actions are dispatched with the feature's id and kind. A row's label shows in full up to four lines, and the age sits on the meta line. A row whose feature property `done.field` is truthy is drawn calmer, says that value, and keeps only the actions `done.keep` names. It says when nothing has come yet (`emptyText`, else that it waits), and when the feed stopped (`expectSeconds`). |
| `LayerMenu` | The map's layers, a toggle each, with the count and a note when a layer holds fewer than matched. |

How the components work together:

- **They share the map's state.** Each of the other four names its map by id. They share the state through the data model under `/_geo/<map id>/`: `selected`, `focus`, `follow` and `hidden`.
- **The colours have a fixed order.** A feature's colour comes from its own style, else its kind's, else its layer's, else the look's categorical hues in the layers' fixed order.
- **A drawn area goes to the agent.** `draw` (`GeoSurfaces.draw`) names the action Save dispatches. It may also set the shapes (`circle`, `polygon`), the control's words, and `maxVertices` (3 to 200, default 100).
  - The context is `{shape, name, geometry, center?, radiusMeters?}`. `geometry` is a GeoJSON Polygon with a closed ring, and a circle travels as 64 vertices plus its centre and radius.
  - Coordinates are rounded to 6 decimals. The name is 1 to 80 characters of plain text, drawn as text.
  - The agent checks every field before it keeps the area. The overlay clears on Save, and the feature the agent publishes stays.
- **The legend's entries may hide as a whole.** `legendToggle` (`GeoSurfaces.legendToggle(label, hidden)`) draws a button with the design's words (1 to 24 characters, default "Layers") that shows or hides the legend's layer entries, each layer's swatch, name and count, so a map of many layers keeps its foot clear.
  - In a GeoLayout the button is the last item of the bar's menu, its label under the chart icon; elsewhere it is the legend's first item. It is a toggle button, pressed while the entries show, that names the entries it controls.
  - `hidden: true` starts the entries hidden. The person's choice is kept per page in the browser and wins over `hidden` on the next visit.
  - While the entries are hidden, the button says how many layers are turned off. The Picked group, Home, Table and the legend's notes stay either way, and an entry still hides or shows its own layer. A map with `legend: false` takes no toggle.
- **A basemap is a name, never a URL.** The open names are `osm`, `osm-dark` and `plain`, and a host registers others with `registerBasemap`. The look's default is `osm-dark` for a dark look. A basemap that fails to load leaves the features on a plain background, and the legend says so.

```java
List<Map<String, Object>> components = List.of(
        GeoSurfaces.featureSearch("find", "harbour", List.of("mmsi")),
        GeoSurfaces.geoMap("harbour", List.of(
                GeoSurfaces.layer("/berths", "area.berth", "Berths", Map.of(), null),
                GeoSurfaces.layer("/ships", "track.ship*", "Ships", Map.of("icon", "ship"), 9)),
                Map.of("home", GeoSurfaces.home(-3.0, 53.4, 12), "kinds", "/kinds")),
        GeoSurfaces.featureCard("details", "harbour", "chat"),
        GeoSurfaces.layerMenu("layers", "harbour"));
```

## The GeoLayout

A published app lays its pages out as a GeoLayout with `Publish.geo` in `agentspaces-a2ui`:

```java
options.put(Publish.LAYOUT, Publish.geo("watch", List.of(
        Publish.geoWindow("ask", "Ask", "chat", true, "left"),
        Publish.geoWindow("incidents", "Incidents", "bell", true, "left"),
        Publish.geoWindow("files", "Files", "folder", false, "right"))));
```

The page it gives:

- **The bar.** One top bar holds the app's title, the map's search, each window as a menu item, and the page's tools.
- **The map.** The map's page sits full screen under the bar. It holds exactly one GeoMap.
- **The windows.** Each window is another page of the app, as a card over the map:
  - a person drags it by its header, resizes it from its corner, folds it, closes it, and opens it again from the bar, and a click raises it;
  - it opens docked to a side, two on one side stacking, and a drag frees it;
  - the browser keeps each window's place, size, fold and open state per app.
- **The details window.** The map opens the selected feature's card as a window of its own, which Escape closes. A design names neither the search's place nor that window.
- **The keyboard.** F6 moves between the bar, the map and each open window.
- **Narrow pages.** Below 900 px the windows are sheets, one at a time.

## Reading features on a page

A host that puts a space's features into a page's data model, under the path a `GeoMap` layer or a `Watchbox` names, reads each entry through the record and keeps these rules:

- An entry that breaks a rule is refused, counted and logged once. It is never drawn in part.
- The newest entry per feature id wins.
- An area keeps the features whose bounds meet the box.
- A time window keeps the features observed within it.
- A cap keeps the newest features, at most 5,000.
- The data carries `<name>Total` beside the rows, so a legend can say "showing 5,000 of 12,400".

## Asking a feature index

A space past what a page holds is answered by the [feature index](../../agentspaces-geo-index/README.md), an agent that folds the space into a database. Two records of this package carry the question and the answer, invoked as the index card's action `featureindex_FeatureQuery` on the space `featureQueries`:

- **`FeatureQuery`:** an area box, a kind or a `*` pattern, a text, a time window, a page of at most 5,000 with a cursor, a feature whose past positions to return, and the `space` whose features are asked (empty for the one the index folds; at most 128 characters). A blank `requestId` becomes a random one.
- **`FeatureQueryResult`:** the page newest first, the total, the next cursor, at most 10,000 positions, and in `folds` the space the answering index folds.

An index asked about a space it does not fold answers with no features, a total of 0, and its own space in `folds`. A host checks `folds` against the space its binding names, and reads that space itself when they differ, so one space's features never fill a page bound to another.

The two share only `schemaVersion` and `requestId`, because a remote action ties an answer to its question by the fields both share. That is why the question's space is `space` and the answer's is `folds`. `GeoRecords.PACKAGE_MAPPING` names both by this package's namespace in a peer's schema registry.

## What comes next

The design is the AgentSpaces geo SRAD. These are open:

- a search that asks the index for one person's query, which needs a reply path for that session alone;
- the map posting its bounds, so a page can read the features in view;
- PMTiles basemaps a host serves itself.

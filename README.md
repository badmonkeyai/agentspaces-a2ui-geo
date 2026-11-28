# agentspaces-a2ui-geo

**Maps for AgentSpaces agents**, from Bad Monkey AI. An agent qualifies any object it publishes for a map by writing it as a `GeoFeature`, a GeoJSON Feature ([RFC 7946](https://www.rfc-editor.org/rfc/rfc7946)) with a kind, a label, a style, a time, a severity and links. Any page that subscribes to that kind then draws it, picks it, searches it and lists it, with no code of its own. It is for Java developers whose agents track things in the world: ships, trucks, incidents, areas, routes.

## Quick start: publish a point

**1. Add the dependency** beside `agentspaces-a2ui`, with the `ai.badmonkey.agentspaces:agentspaces-dependencies` BOM imported:

```xml
<dependency><groupId>ai.badmonkey.agentspaces</groupId><artifactId>agentspaces-a2ui-geo</artifactId><version>0.6.0</version></dependency>
```

**2. Build a feature and write it** into the group's `features` space. A newer entry with the same id replaces the older one, so a moving ship is one entry that you rewrite as it moves:

```java
GeoFeature ship = GeoFeatures.point("ship-217", "track.ship.cargo", -3.0123, 53.4087)
        .label("MV Northgate")
        .properties(Map.of("mmsi", "235012345", "speed_kn", 11.2))
        .style(Map.of("icon", "ship", "color", "#8888cc", "heading", 74))
        .at(Instant.now())
        .build();
space.write(ship, Lease.of(Duration.ofMinutes(5)), Map.of("kind", ship.kind()));
```

**3. The record checks what it carries.** `build()` refuses a feature that breaks a rule, and the refusal names the field:

- WGS 84 positions, at most 10,000 of them, with closed rings and no GeometryCollection, and no geometry member but `type`, `coordinates` and a `bbox`;
- properties of at most 64 KiB, two levels deep, with no null value;
- a style from a closed grammar of hex colours, numbers in range and icon names.

So no CSS, URL or markup reaches a page from a feature.

## What it is

An open Java library for AgentSpaces' geospatial pages. It has two halves:
- **The records an agent writes for a map:** `GeoFeature` and `FeatureKind`, with their builders and the record's JSON Schema, and `FeatureQuery` and `FeatureQueryResult`, the question and answer of a feature index. The Python, TypeScript and Ruby clients write the same record to the same bytes.
- **The open A2UI catalog `agentspaces-geo`:** a `GeoMap` of feature layers, a `FeatureCard`, a `FeatureSearch`, a `Watchbox` and a `LayerMenu`, with the `GeoSurfaces` builders. The open renderer `@agentspaces/a2ui-react` draws them.

A host that reads a space's GeoFeatures into a page's data draws these objects on the map.

## Add it to your build

The quick start's first step is the whole build: `ai.badmonkey.agentspaces:agentspaces-a2ui-geo` beside `agentspaces-a2ui`, under the AgentSpaces BOM. Any host that gives you a `Space` writes a feature the same way. [About agentspaces-a2ui-geo](docs/about.md) describes the records, and [Building](docs/building.md) builds from a clone.

## Where to read next

1. **[About agentspaces-a2ui-geo](docs/about.md)**: every field and rule of the records, the catalog's five components, the GeoLayout, the rules a reader keeps, and what comes next.
2. **[RFC 7946](https://www.rfc-editor.org/rfc/rfc7946)**: GeoJSON, which a feature's JSON is.
3. **[agentspaces-a2ui](https://github.com/badmonkeyai/agentspaces-a2ui)**: the A2UI records and the pen this library sits beside.
4. **[The documents](docs/README.md)**: everything this README leaves out, one topic per document, each with the reader it is written for.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

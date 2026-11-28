# Publish features

Written for: developers who want their agents' objects on a map, in Java, TypeScript, Python or Ruby.

An agent publishes an object for a map by writing a GeoFeature into its group's `features` space. A page whose design binds `type: GeoFeature` draws it with no code of its own, and so does any member that reads the space. Write each object under its own id, and write it again as it changes: a newer entry with the same id replaces the older one. Lease it for a few of your write intervals, so an agent that stops takes its objects off the map.

## Java

```java
GeoFeature ship = GeoFeatures.point("ship217", "track.ship.cargo", -3.0123, 53.4087)
        .label("MV Northgate")
        .properties(Map.of("mmsi", "235012345", "knots", 11.2))
        .style(Map.of("icon", "ship", "heading", 74))
        .at(Instant.now())
        .build();
space.write(ship, Lease.of(Duration.ofSeconds(30)), Map.of("kind", ship.kind()));
```

## TypeScript

```ts
import { geo } from "@agentspaces/client";

const ship = geo.point("ship217", "track.ship.cargo", -3.0123, 53.4087, {
  at: new Date(), label: "MV Northgate",
  properties: { mmsi: "235012345", knots: 11.2 }, style: { icon: "ship", heading: 74 },
});
await space.write(ship, { lease: 30_000, tags: { kind: ship.kind } });
```

## Python

```python
from datetime import datetime, timezone

from agentspaces import geo

ship = geo.point("ship217", "track.ship.cargo", -3.0123, 53.4087, at=datetime.now(timezone.utc), label="MV Northgate",
                 properties={"mmsi": "235012345", "knots": 11.2}, style={"icon": "ship", "heading": 74})
space.write(ship, lease=30_000, tags={"kind": ship.kind})
```

## Ruby

```ruby
ship = AgentSpaces::Geo.point("ship217", "track.ship.cargo", -3.0123, 53.4087, at: Time.now,
                              label: "MV Northgate", properties: { mmsi: "235012345", knots: 11.2 },
                              style: { icon: "ship", heading: 74 })
space.write(ship, schema: AgentSpaces::Geo::SCHEMA, lease: "30s", tags: { kind: ship["kind"] })
```

## What every builder checks

`at` is the time the object was observed. Pass a `Date`, an aware `datetime` or a `Time`, and the builder writes it as Java's `Instant` prints it, in UTC. A string must already be in that form, such as `2026-11-12T09:14:03Z`, with a fraction of 3, 6 or 9 digits only when it is not zero. Java's reader refuses any other text, such as a date alone, an offset like `+00:00`, or `.000Z`.

All four builders refuse the same values, naming the field:
- a position outside WGS 84;
- a geometry member other than `type`, `coordinates` and a `bbox` of 4 or 6 numbers (`crs` included);
- a ring that is not closed;
- more than 10,000 positions;
- a style key, colour or icon outside the grammar;
- a label over 120 characters;
- properties over 64 KiB, nested more than two levels, or with a null value;
- an `at` that is not an instant as Java prints it;
- a link whose `rel` or `id` is blank, or longer than 64 or 128 UTF-16 code units.

All four write the same bytes, as the vectors in `src/test/resources/vectors/` pin.

## A kind's look

Write one `FeatureKind` per kind your agents publish, with the legend's label, a default style and the fields a card shows first. A page's `GeoMap` reads them from the path its `kinds` names. A feature's own style still wins.

## What a page does with them

A page reads the features at a path with a `GeoMap`, a `Watchbox` or a `FeatureCard`; the [about page](about.md) has the catalog and the rules a reader keeps. A group too large for a page asks a [feature index](../../agentspaces-geo-index/README.md).

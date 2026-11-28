# Building

Written for: contributors who build this repository.

```bash
mvn -B -ntp verify                                       # the records, the schema, the vector, the catalog and its goldens: 20 tests
mvn -B -ntp verify -Pcentral-publish -Dgpg.skip=true     # plus the sources and javadoc jars, unsigned, as CI runs it
mvn -q clean install                                     # into the local repository, for a host that builds on it
node tools/docs-lint.mjs .                               # the README's shape and this folder's index
```

Java 21 and Maven. The build needs the AgentSpaces artifacts of the same version: the `agentspaces-dependencies` BOM, `agentspaces-a2ui`, `agentspaces-api` and `agentspaces-common`.

## What the tests pin

- **The bytes.** `GeoFeatureTest` encodes one feature and compares the bytes with `src/test/resources/vectors/geo_feature_cbor.hex`, and its fields with `geo_feature.json`. A missing vector file is written on the next run, so delete a vector only when its bytes are meant to change, and say why in the pull request. The Python, TypeScript and Ruby clients carry copies of both files, so a change here is a change there.
- **The schema.** The same test checks that the schema in the jar lists the record's icons, style keys, severities and kind pattern.
- **The catalog.** `GeoCatalogTest` checks the catalog document (every component closed, every local `$ref` reached) and every builder, including that each refuses a v0.9.1 binding or call, and pins each component's golden surface in four states (full, empty, loading, error) in `src/test/resources/golden/surfaces.json`. The open renderer's generator reads that file beside agentspaces-a2ui's, and its conformance test draws each one, so a change here is a change there.

## Source files

Every Java source, the POM, and the workflows carry the Apache 2.0 header. The JSON documents (the schema and the vector's JSON) and the hex vector are data that JSON and hex cannot annotate; `LICENSE` covers them.

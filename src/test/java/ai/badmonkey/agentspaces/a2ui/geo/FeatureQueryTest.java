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

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The feature index's question and answer (srad/agentspaces-geo.md GEO-X-02, X-03), and how the records are named. */
class FeatureQueryTest {

    static final Instant T = Instant.parse("2026-11-12T09:00:00Z");

    @Test
    void aQuestionHoldsItsBoundsAndDefaults() {
        FeatureQuery all = FeatureQuery.all();
        assertThat(all.limit()).isEqualTo(5000);
        assertThat(all.area()).isEmpty();
        assertThat(all.kind()).isEmpty();
        assertThat(all.requestId()).as("a random id when blank").hasSize(36).isNotEqualTo(FeatureQuery.all().requestId());
        FeatureQuery q = new FeatureQuery(1, "", List.of(-3.1, 53.35, -2.9, 53.5), "track.ship*", "northgate", T.minusSeconds(3600), T, 100, "", "ship217", " tracks ");
        assertThat(q.kind()).isEqualTo("track.ship*");
        assertThat(q.space()).as("trimmed").isEqualTo("tracks");
        assertThat(all.space()).as("blank asks the space the index folds").isEmpty();
        assertThat(all.asks("features")).isTrue();
        assertThat(q.asks("tracks")).isTrue();
        assertThat(q.asks("features")).as("an index over another space does not answer for this one").isFalse();
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "", "", null, null, 0, "", "", "s".repeat(129))).hasMessageContaining("space");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "", "", null, null, 0, "", "", "a\nb")).hasMessageContaining("space");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(1.0, 2.0), "", "", null, null, 0, "", "", "")).hasMessageContaining("[west, south, east, north]");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(10.0, 0.0, -10.0, 5.0), "", "", null, null, 0, "", "", "")).hasMessageContaining("west to east");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "Track Ship", "", null, null, 0, "", "", "")).hasMessageContaining("kind");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "", "x".repeat(201), null, null, 0, "", "", "")).hasMessageContaining("200");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "", "", T, T.minusSeconds(1), 0, "", "", "")).hasMessageContaining("since");
        assertThatThrownBy(() -> new FeatureQuery(1, "", List.of(), "", "", null, null, 5001, "", "", "")).hasMessageContaining("5000");
        assertThatThrownBy(() -> new FeatureQuery(2, "", List.of(), "", "", null, null, 0, "", "", "")).hasMessageContaining("schemaVersion");
    }

    @Test
    void anAnswerCarriesAPageItsTotalAndATrail() throws Exception {
        GeoFeature ship = GeoFeatures.point("ship217", "track.ship.cargo", -3.0123, 53.4087).at(T).build();
        FeatureQueryResult r = new FeatureQueryResult(1, "q1", List.of(ship), 12, "1", List.of(new FeatureQueryResult.TrailPoint(-3.0, 53.4, T.minusSeconds(60))), "features");
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        assertThat(json.readValue(json.writeValueAsString(r), FeatureQueryResult.class)).isEqualTo(r);
        assertThat(r.folds()).isEqualTo("features");
        assertThat(new FeatureQueryResult(1, "q1", List.of(), 0, "", List.of(), null).folds()).isEmpty();
        assertThatThrownBy(() -> new FeatureQueryResult(1, "q1", List.of(ship), 0, "", List.of(), "")).hasMessageContaining("total");
        List<FeatureQueryResult.TrailPoint> flood = java.util.Collections.nCopies(FeatureQueryResult.MAX_TRAIL + 1, new FeatureQueryResult.TrailPoint(0, 0, T));
        assertThatThrownBy(() -> new FeatureQueryResult(1, "q1", List.of(), 0, "", flood, "")).hasMessageContaining("10000 positions");
        assertThatThrownBy(() -> new FeatureQueryResult(1, "q1", List.of(), 0, "", List.of(), "f".repeat(129))).hasMessageContaining("folds");
        assertThatThrownBy(() -> new FeatureQueryResult.TrailPoint(200, 0, T)).hasMessageContaining("longitude");
    }

    /**
     * A remote action ties an answer to its question by the fields both share: the request id alone (and the version).
     * The question's space and the answer's folded space have different names for that reason.
     */
    @Test
    void theQuestionAndTheAnswerShareOnlyTheirVersionAndRequestId() {
        java.util.Set<String> q = java.util.Arrays.stream(FeatureQuery.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).collect(java.util.stream.Collectors.toSet());
        java.util.Set<String> r = java.util.Arrays.stream(FeatureQueryResult.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).collect(java.util.stream.Collectors.toSet());
        q.retainAll(r);
        assertThat(q).containsExactlyInAnyOrder("schemaVersion", "requestId");
    }

    @Test
    void theRecordsAreNamedByTheOpenNamespace() {
        assertThat(GeoRecords.PACKAGE_MAPPING).containsEntry("ai.badmonkey.agentspaces.a2ui.geo", "https://badmonkey.ai/agentspaces/a2ui-geo/v1/");
        assertThat(GeoRecords.RECORDS).containsExactly(GeoFeature.class, FeatureKind.class, FeatureQuery.class, FeatureQueryResult.class);
        assertThat(FeatureQuery.IRI).isEqualTo("https://badmonkey.ai/agentspaces/a2ui-geo/v1/FeatureQuery");
        assertThat(ai.badmonkey.agentspaces.space.local.NamespaceSchemaRegistry.of(GeoRecords.PACKAGE_MAPPING).register(GeoFeature.class)).isEqualTo(GeoFeature.IRI);
    }
}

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
import java.util.List;

/**
 * The feature index's answer to a {@link FeatureQuery}: its question's {@code requestId}, a page of features newest first,
 * how many matched, the cursor of the next page in {@code next} (empty at the end), and the asked feature's past
 * {@code positions}, oldest first and at most 10,000 of them (the newest), and in {@code folds} the space the answering
 * index folds. An index asked about another space answers with no features, a total of 0, and its own space in
 * {@code folds}, so a host checks {@code folds} against the space it asked about. No other field shares a name with the
 * question's (the question's space is {@code space}, the answer's {@code folds}), so a remote action ties the answer
 * to its question by the request id alone. Type IRI
 * {@code https://badmonkey.ai/agentspaces/a2ui-geo/v1/FeatureQueryResult}.
 */
public record FeatureQueryResult(int schemaVersion, String requestId, List<GeoFeature> features, long total, String next, List<TrailPoint> positions,
                                 String folds) {

    public static final String IRI = GeoFeature.NAMESPACE + "FeatureQueryResult";
    /** The most past positions an answer carries, so a long-lived feature's trail cannot flood the asker. */
    public static final int MAX_TRAIL = 10_000;

    /** One past position of a feature: where it was, and when. */
    public record TrailPoint(double lon, double lat, Instant at) {
        public TrailPoint {
            if (!Double.isFinite(lon) || !Double.isFinite(lat) || lon < -180 || lon > 180 || lat < -90 || lat > 90) {
                throw new IllegalArgumentException("a trail point is a longitude and a latitude: " + lon + ", " + lat);
            }
            java.util.Objects.requireNonNull(at, "at");
        }
    }

    public FeatureQueryResult {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("a FeatureQueryResult has schemaVersion 1: " + schemaVersion);
        }
        java.util.Objects.requireNonNull(requestId, "requestId");
        features = features == null ? List.of() : List.copyOf(features);
        if (features.size() > FeatureQuery.MAX_LIMIT) {
            throw new IllegalArgumentException("a FeatureQueryResult carries at most 5000 features: " + features.size());
        }
        if (total < features.size()) {
            throw new IllegalArgumentException("a FeatureQueryResult's total counts at least the features it carries");
        }
        next = next == null ? "" : next;
        positions = positions == null ? List.of() : List.copyOf(positions);
        if (positions.size() > MAX_TRAIL) {
            throw new IllegalArgumentException("a FeatureQueryResult carries at most 10000 positions: " + positions.size());
        }
        folds = folds == null ? "" : folds.trim();
        if (folds.length() > FeatureQuery.MAX_SPACE || folds.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new IllegalArgumentException("a FeatureQueryResult's folds is a space name of at most 128 characters with no control character");
        }
    }
}

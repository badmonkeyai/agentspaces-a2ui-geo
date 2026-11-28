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
import java.util.regex.Pattern;

/**
 * A question to the feature index (srad/agentspaces-geo.md GEO-X-02): the features inside an area, of a kind or a
 * {@code *} prefix, whose label, id or properties hold a text, observed in a window of time, a page at a time; and, when
 * {@code trail} names a feature, its past positions (GEO-X-03). Every key is optional; an empty question asks for every
 * feature, a page at a time. Type IRI {@code https://badmonkey.ai/agentspaces/a2ui-geo/v1/FeatureQuery}.
 *
 * @param schemaVersion 1
 * @param requestId     ties the answer to this question: a remote action matches an answer by the fields both records
 *                      share, so the question and the answer share this one alone (a random id when blank)
 * @param area          a box [west, south, east, north], or empty for everywhere
 * @param kind          a kind, a prefix ending in {@code *}, or empty for every kind
 * @param text          words every answer's label, id or properties hold (folded: case and accents ignored), or empty
 * @param since         the earliest {@code at}, or null
 * @param until         the latest {@code at}, or null
 * @param limit         the most features in the answer, 1 to 5,000 (0 for 5,000)
 * @param cursor        where the previous page ended, or empty for the first
 * @param trail         a feature id whose past positions the answer carries, or empty
 * @param space         the space whose features are asked, at most 128 characters; empty for the one the index folds.
 *                      An index that folds another space answers with no features and names its own in
 *                      {@link FeatureQueryResult#folds()}, so a host never draws one space's features as another's
 */
public record FeatureQuery(int schemaVersion, String requestId, List<Double> area, String kind, String text, Instant since, Instant until, int limit, String cursor, String trail,
                           String space) {

    public static final String IRI = GeoFeature.NAMESPACE + "FeatureQuery";
    public static final int MAX_LIMIT = 5000;
    /** The longest space name a question or an answer carries. */
    public static final int MAX_SPACE = 128;
    private static final Pattern KIND = Pattern.compile("[a-z][a-z0-9_-]*(\\.[a-z0-9_-]+)*\\.?\\*?|\\*");

    public FeatureQuery {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("a FeatureQuery has schemaVersion 1: " + schemaVersion);
        }
        requestId = requestId == null || requestId.isBlank() ? java.util.UUID.randomUUID().toString() : requestId.trim();
        if (requestId.length() > 64) {
            throw new IllegalArgumentException("a FeatureQuery's requestId is at most 64 characters");
        }
        area = area == null ? List.of() : List.copyOf(area);
        if (!area.isEmpty()) {
            if (area.size() != 4 || area.stream().anyMatch(v -> v == null || !Double.isFinite(v))) {
                throw new IllegalArgumentException("a FeatureQuery's area is [west, south, east, north]");
            }
            if (area.get(0) < -180 || area.get(2) > 180 || area.get(0) > area.get(2) || area.get(1) < -90 || area.get(3) > 90 || area.get(1) > area.get(3)) {
                throw new IllegalArgumentException("a FeatureQuery's area runs west to east within -180 to 180 and south to north within -90 to 90");
            }
        }
        kind = kind == null ? "" : kind.trim();
        if (!kind.isEmpty() && (kind.length() > 64 || !KIND.matcher(kind).matches())) {
            throw new IllegalArgumentException("a FeatureQuery's kind is a kind or a prefix ending in *: " + kind);
        }
        text = text == null ? "" : text.trim();
        if (text.length() > 200) {
            throw new IllegalArgumentException("a FeatureQuery's text is at most 200 characters");
        }
        if (since != null && until != null && since.isAfter(until)) {
            throw new IllegalArgumentException("a FeatureQuery's since is not after its until");
        }
        limit = limit <= 0 ? MAX_LIMIT : limit;
        if (limit > MAX_LIMIT) {
            throw new IllegalArgumentException("a FeatureQuery asks for at most 5000 features a page: " + limit);
        }
        cursor = cursor == null ? "" : cursor;
        trail = trail == null ? "" : trail;
        space = space == null ? "" : space.trim();
        if (space.length() > MAX_SPACE || space.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new IllegalArgumentException("a FeatureQuery's space is at most 128 characters with no control character");
        }
    }

    /** Every feature of the space the index folds, a page of 5,000. */
    public static FeatureQuery all() {
        return new FeatureQuery(1, null, null, null, null, null, null, 0, null, null, null);
    }

    /** Whether an index that folds {@code folded} answers this question: it names no space, or that one. */
    public boolean asks(String folded) {
        return space.isEmpty() || space.equals(folded);
    }
}

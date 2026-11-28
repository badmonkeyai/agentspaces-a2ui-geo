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

import java.util.List;
import java.util.Map;

/**
 * A kind's look, named once for an app (GEO-F-08): its label for the legend, a default style a feature's own style
 * overrides, and the properties its details card shows first. Type IRI
 * {@code https://badmonkey.ai/agentspaces/a2ui-geo/v1/FeatureKind}. A kind names every feature whose kind is it or
 * starts with it and a dot, so {@code track.ship} covers {@code track.ship.cargo}.
 *
 * @param schemaVersion 1
 * @param kind          a dotted lower-case name
 * @param label         the legend's words
 * @param style         the default style, in the grammar of {@link GeoFeature#style}
 * @param fields        the property names the details card shows first, in order
 */
public record FeatureKind(int schemaVersion, String kind, String label, Map<String, Object> style, List<String> fields) {

    public static final String IRI = GeoFeature.NAMESPACE + "FeatureKind";

    public FeatureKind {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("a FeatureKind has schemaVersion 1: " + schemaVersion);
        }
        if (kind == null || kind.length() > 64 || !GeoFeature.KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("a FeatureKind's kind is a dotted lower-case name such as track.ship: " + kind);
        }
        label = label == null || label.isBlank() ? kind : label;
        style = style == null ? Map.of() : Map.copyOf(style);
        GeoFeature.checkStyle(style, "style");
        fields = fields == null ? List.of() : List.copyOf(fields);
    }

    /** Whether this kind covers a feature's kind: the same, or it followed by a dot and more. */
    public boolean matches(String featureKind) {
        return featureKind != null && (featureKind.equals(kind) || featureKind.startsWith(kind + "."));
    }

    /**
     * Whether a binding's kind filter takes a feature's kind (GEO-F-02): a pattern ending in {@code *} takes every kind
     * that starts with what comes before it; any other pattern takes its kind alone.
     */
    public static boolean matches(String pattern, String featureKind) {
        if (pattern == null || featureKind == null) {
            return false;
        }
        return pattern.endsWith("*") ? featureKind.startsWith(pattern.substring(0, pattern.length() - 1)) : pattern.equals(featureKind);
    }
}

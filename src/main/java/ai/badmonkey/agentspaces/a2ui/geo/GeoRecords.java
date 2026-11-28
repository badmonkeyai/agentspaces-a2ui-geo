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
 * The open records of agentspaces-a2ui-geo and how a peer names them on the wire: every record of this package by
 * {@link GeoFeature#NAMESPACE} and its simple name. A peer that writes or reads them, in any language, maps the package
 * to the namespace in its schema registry ({@link #PACKAGE_MAPPING}, for a {@code NamespaceSchemaRegistry}), so the
 * feature index and every client agree on {@code https://badmonkey.ai/agentspaces/a2ui-geo/v1/GeoFeature}.
 */
public final class GeoRecords {

    /** The records, in the order the SPEC lists them. */
    public static final List<Class<?>> RECORDS = List.of(GeoFeature.class, FeatureKind.class, FeatureQuery.class, FeatureQueryResult.class);
    /** This package to the open namespace, for a NamespaceSchemaRegistry. */
    public static final Map<String, String> PACKAGE_MAPPING = Map.of(GeoRecords.class.getPackageName(), GeoFeature.NAMESPACE);
    /** The space the feature index takes its questions from. */
    public static final String QUERY_SPACE = "featureQueries";

    private GeoRecords() {
    }
}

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The open catalog {@code agentspaces-geo} (srad/agentspaces-geo.md §6.2, phase 2): {@code GeoMap}, {@code FeatureCard},
 * {@code FeatureSearch}, {@code Watchbox} and {@code LayerMenu}, an A2UI 1.0 catalog document in this jar. A surface names it as its
 * catalog, and draws the basic catalog's components beside its own. {@link GeoSurfaces} builds each component.
 */
public final class GeoCatalog {

    public static final String ID = "agentspaces-geo";
    public static final String CATALOG_PATH = "/catalogs/agentspaces-geo/catalog.json";
    public static final List<String> COMPONENTS = List.of("GeoMap", "FeatureCard", "FeatureSearch", "Watchbox", "LayerMenu");
    /** Where a map shares its state with the components that name it: {@code /_geo/<map id>/selected} and its siblings. */
    public static final String STATE_ROOT = "/_geo/";
    /**
     * The most keys a person's pick set holds (the catalog's state rule, {@code picked}): the look's categorical hues fix
     * eight, one per picked key.
     */
    public static final int MAX_PICKED = 8;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static volatile JsonNode catalog;

    private GeoCatalog() {
    }

    /** The catalog document. */
    public static JsonNode catalog() {
        JsonNode c = catalog;
        if (c == null) {
            try (InputStream in = GeoCatalog.class.getResourceAsStream(CATALOG_PATH)) {
                if (in == null) {
                    throw new IllegalStateException(CATALOG_PATH + " is not on the classpath");
                }
                c = JSON.readTree(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            catalog = c;
        }
        return c;
    }

    /** The component names the catalog declares, in the catalog's order. */
    public static List<String> componentNames() {
        List<String> out = new ArrayList<>();
        catalog().path("components").fieldNames().forEachRemaining(out::add);
        return out;
    }

    /**
     * The data model path of one piece of a map's shared state: {@code selected}, {@code focus}, {@code follow},
     * {@code hidden} or {@code picked} (the pick set, held in the browser's memory only).
     */
    public static String statePath(String mapId, String piece) {
        return STATE_ROOT + mapId + "/" + piece;
    }
}

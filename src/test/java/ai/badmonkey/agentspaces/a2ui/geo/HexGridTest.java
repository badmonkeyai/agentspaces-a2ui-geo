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
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * The pure hex grid of srad/agentspaces-geo.md GEO-M-13 (the Java half; test/hexgrid.test.mjs is the TypeScript one): the shared
 * vectors pass, the file is the generator's, and the grid holds its own geometry, so the vectors are not merely the
 * code's echo.
 */
class HexGridTest {

    static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void everySharedVectorPasses() throws IOException {
        JsonNode v = JSON.readTree(Files.readString(HexGridVectors.FILE));
        assertThat(v.get("points")).hasSize(200);
        assertThat(v.get("radius").asDouble()).isEqualTo(HexGrid.R);
        assertThat(v.get("maxLat").asDouble()).isEqualTo(HexGrid.MAX_LAT);
        int checked = 0;
        for (JsonNode p : v.get("points")) {
            double lat = p.get("lat").asDouble();
            double lon = p.get("lon").asDouble();
            for (JsonNode h : p.get("hexes")) {
                int size = h.get("size").asInt();
                String id = h.get("id").asText();
                assertThat(HexGrid.hex(lat, lon, size)).as(lat + ", " + lon + " at " + size).isEqualTo(id);
                assertThat(HexGrid.center(id)).containsExactly(h.get("center").get(0).asDouble(), h.get("center").get(1).asDouble());
                double[][] b = HexGrid.boundary(id);
                for (int j = 0; j < 6; j++) {
                    JsonNode c = h.get("boundary").get(j);
                    assertThat(b[j]).as(id + " corner " + j).containsExactly(c.get(0).asDouble(), c.get(1).asDouble());
                }
                checked++;
            }
        }
        assertThat(checked).isEqualTo(400);
        for (JsonNode f : v.get("refused")) {
            assertThatThrownBy(() -> HexGrid.hex(f.get("lat").asDouble(), f.get("lon").asDouble(), f.get("size").asInt()))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith(f.get("error").asText());
        }
    }

    @Test
    void theVectorFileIsTheGeneratorsOutput() throws IOException {
        assertThat(Files.readString(HexGridVectors.FILE, StandardCharsets.UTF_8)).as("run HexGridVectors to write the file again").isEqualTo(HexGridVectors.text());
    }

    @Test
    void aPointIsInTheHexWhoseCentreIsNearestOfItsNeighbours() {
        Random r = new Random(7);
        for (int i = 0; i < 5_000; i++) {
            double lat = 39.6 + r.nextDouble() * 0.3;
            double lon = -105.2 + r.nextDouble() * 0.4;
            for (int size : HexGridVectors.SIZES) {
                HexGrid.Cell c = HexGrid.cell(lat, lon, size);
                double[] p = mercator(lat, lon);
                double own = dist2(p, HexGrid.centre(c));
                for (String n : HexGrid.neighbours(c.id())) {
                    assertThat(own).as(lat + ", " + lon + " in " + c + " against " + n).isLessThanOrEqualTo(dist2(p, HexGrid.centre(HexGrid.parse(n))) + 1e-6);
                }
                // so it lies within the hexagon's circumradius of its centre
                assertThat(Math.sqrt(own)).isLessThanOrEqualTo(size + 1e-6);
            }
        }
    }

    @Test
    void aCentreIsInItsOwnHexAndTheGroundEdgeAtDenverIsAsPlanned() {
        String id = HexGrid.hex(39.7392, -104.9848, HexGrid.R9);
        double[] c = HexGrid.center(id);
        assertThat(HexGrid.hex(c[0], c[1], HexGrid.R9)).isEqualTo(id);
        double[][] b = HexGrid.boundary(id);
        // the north corner is due north of the centre, and the corners run clockwise: NE, SE, S, SW, NW
        assertThat(b[0][1]).isCloseTo(c[1], within(1e-6));
        assertThat(b[0][0]).isGreaterThan(c[0]);
        assertThat(b[1][1]).isGreaterThan(c[1]);
        assertThat(b[3][0]).isLessThan(c[0]);
        assertThat(b[4][1]).isLessThan(c[1]);
        // the r9 ground edge is about 173 m at Denver, the r8 about 461 m (HexGrid.R9, HexGrid.R8)
        assertThat(groundMetres(b[0], b[1])).isCloseTo(173, within(1.0));
        double[][] b8 = HexGrid.boundary(HexGrid.hex(39.7392, -104.9848, HexGrid.R8));
        assertThat(groundMetres(b8[0], b8[1])).isCloseTo(461, within(2.0));
    }

    @Test
    void neighboursAreSixAtOneStepAndShareTwoCorners() {
        String id = HexGrid.hex(39.7472, -104.9502, HexGrid.R9);
        List<String> ns = HexGrid.neighbours(id);
        assertThat(ns).hasSize(6).doesNotHaveDuplicates().doesNotContain(id);
        double[][] own = HexGrid.boundary(id);
        for (String n : ns) {
            assertThat(HexGrid.distance(id, n)).isEqualTo(1);
            int shared = 0;
            for (double[] a : own) {
                for (double[] b : HexGrid.boundary(n)) {
                    if (Math.abs(a[0] - b[0]) <= 1e-6 && Math.abs(a[1] - b[1]) <= 1e-6) {
                        shared++;
                    }
                }
            }
            assertThat(shared).as(n).isEqualTo(2);
        }
        assertThat(HexGrid.distance(id, id)).isZero();
        HexGrid.Cell c = HexGrid.parse(id);
        assertThat(HexGrid.distance(id, new HexGrid.Cell(c.size(), c.q() + 3, c.r() - 1).id())).isEqualTo(3);
        assertThatThrownBy(() -> HexGrid.distance(id, HexGrid.hex(39.7472, -104.9502, HexGrid.R8))).hasMessageContaining("two sizes");
    }

    @Test
    void theAntimeridianIsOneLineAndThePolesAreRefused() {
        for (double lat : new double[]{0, 51.5, -36.8}) {
            assertThat(HexGrid.hex(lat, 180, HexGrid.R9)).isEqualTo(HexGrid.hex(lat, -180, HexGrid.R9));
        }
        // a hex on the line keeps its corners in one piece, just beyond -180
        double[][] b = HexGrid.boundary(HexGrid.hex(0, 180, HexGrid.R8));
        assertThat(List.of(b)).anySatisfy(p -> assertThat(p[1]).isLessThan(-180)).allSatisfy(p -> assertThat(p[1]).isLessThan(-179.98));
        assertThatThrownBy(() -> HexGrid.hex(90, 0, HexGrid.R9)).hasMessageContaining("poles");
        assertThatThrownBy(() -> HexGrid.hex(-90, 0, HexGrid.R9)).hasMessageContaining("poles");
        assertThatThrownBy(() -> HexGrid.hex(Double.NaN, 0, HexGrid.R9)).hasMessageStartingWith("latitude is not a finite number");
        assertThatThrownBy(() -> HexGrid.hex(0, Double.POSITIVE_INFINITY, HexGrid.R9)).hasMessageStartingWith("longitude is not a finite number");
        assertThat(HexGrid.hex(HexGrid.MAX_LAT, 0, HexGrid.R9)).startsWith("hx:225:");
    }

    @Test
    void tiesGoToTheSmallerQThenTheSmallerR() {
        assertThat(HexGrid.round(0.5, 0)).containsExactly(0, 0);
        assertThat(HexGrid.round(-0.5, 0)).containsExactly(-1, 0);
        assertThat(HexGrid.round(0, 0.5)).containsExactly(0, 0);
        assertThat(HexGrid.round(0.5, -0.5)).containsExactly(0, 0);      // (0,0) and (1,-1) tie
        assertThat(HexGrid.round(-0.5, 0.5)).containsExactly(-1, 1);     // (-1,1) and (0,0) tie
        assertThat(HexGrid.round(0.9, 0.05)).containsExactly(1, 0);
        assertThat(HexGrid.round(0.2, 0.2)).containsExactly(0, 0);
        assertThat(HexGrid.round(0.5, 0.5)).containsExactly(0, 1);       // (0,1) and (1,0) tie
    }

    @Test
    void anIdCarriesItsGridAndSizeAndReadsBackOneWayOnly() {
        String id = HexGrid.hex(39.7462, -104.9918, HexGrid.R9);
        assertThat(id).matches("hx:225:-?\\d+,-?\\d+");
        HexGrid.Cell c = HexGrid.parse(id);
        assertThat(c.id()).isEqualTo(id);
        assertThat(c.size()).isEqualTo(225);
        for (String bad : new String[]{null, "", "h3:9:8928308280fffff", "hx:225:1", "hx:225:1,2,3", "hx:0:1,2", "hx:225:01,2", "hx:225:+1,2", "hx:225:a,b",
            "hx:225:1,2:3"}) {
            assertThatThrownBy(() -> HexGrid.parse(bad)).as(String.valueOf(bad)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(HexGrid.ring(id)).hasSize(7).first().isEqualTo(HexGrid.ring(id).get(6));
        assertThat(HexGrid.ring(id).get(0)).containsExactly(HexGrid.boundary(id)[0][1], HexGrid.boundary(id)[0][0]);
    }

    @Test
    void distinctPointsAcrossAKilometreFillTheExpectedNumberOfHexes() {
        // a 2 km x 2 km square at Denver holds about (2000 x 2000) / (2.598 x 173^2) = 51 r9 hexes, edge hexes included
        Set<String> seen = new HashSet<>();
        for (int i = 0; i <= 200; i++) {
            for (int j = 0; j <= 200; j++) {
                seen.add(HexGrid.hex(39.7300 + i * (2000 / 111_320.0) / 200, -104.9900 + j * (2000 / 85_620.0) / 200, HexGrid.R9));
            }
        }
        assertThat(seen.size()).isBetween(51, 75);
    }

    private static double[] mercator(double lat, double lon) {
        return new double[]{HexGrid.R * (lon * HexGrid.D2R), HexGrid.R * StrictMath.log(StrictMath.tan(HexGrid.QUARTER_PI + (lat * HexGrid.D2R) / 2))};
    }

    private static double dist2(double[] a, double[] b) {
        double dx = a[0] - b[0];
        double dy = a[1] - b[1];
        return dx * dx + dy * dy;
    }

    /** The ground distance between two {lat, lon} points, haversine on the mean Earth. */
    private static double groundMetres(double[] a, double[] b) {
        double p1 = Math.toRadians(a[0]);
        double p2 = Math.toRadians(b[0]);
        double dp = p2 - p1;
        double dl = Math.toRadians(b[1] - a[1]);
        double h = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * 6_371_008.8 * Math.asin(Math.sqrt(h));
    }
}

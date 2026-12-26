package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Checks scattering against textbook results and an independent numerical method. */
class BeamTest {

    private static Potential natural(List<Double> edges, List<Double> levels, List<Double> deltas) {
        return new Potential(Units.NATURAL, 1, false, false, edges, levels, deltas);
    }

    private static Potential barrier(double height, double width) {
        return natural(List.of(0.0, width), List.of(0.0, height, 0.0), List.of(0.0, 0.0));
    }

    private static double t(Potential v, double energy) {
        return new Beam(v, energy, false).transmission();
    }

    @Test
    void aBarrierFollowsTheTextbookFormula() {
        double v0 = 2;
        for (double width : new double[] { 0.1, 0.7, 3 }) {
            for (double e : new double[] { 0.01, 0.5, 1.9999, 2.0001, 3, 10 }) {
                double x = 2 * (v0 - e);
                double s = x > 0 ? Math.sinh(Math.sqrt(x) * width) : Math.sin(Math.sqrt(-x) * width);
                double expected = 1 / (1 + v0 * v0 * s * s / (4 * e * Math.abs(v0 - e)));
                assertEquals(1, t(barrier(v0, width), e) / expected, 1e-9);
            }
            // At the top of the barrier the solution inside is a straight line.
            assertEquals(1 / (1 + v0 * width * width / 2), t(barrier(v0, width), v0), 1e-12);
        }
    }

    @Test
    void aStepThrowsSomeBackEvenDownhill() {
        Potential down = natural(List.of(0.0), List.of(1.0, 0.0), List.of(0.0));
        double k1 = Math.sqrt(2 * 0.2);
        double k2 = Math.sqrt(2 * 1.2);
        Beam beam = new Beam(down, 1.2, false);
        assertEquals(Math.pow((k1 - k2) / (k1 + k2), 2), beam.reflection(), 1e-14);
        assertEquals(4 * k1 * k2 / Math.pow(k1 + k2, 2), beam.transmission(), 1e-14);
        assertEquals(beam.transmission(), new Beam(down, 1.2, true).transmission(), 1e-14);
    }

    @Test
    void aDeltaLetsTheSameThroughWhetherItAttractsOrRepels() {
        for (double strength : new double[] { -1.5, 1.5 }) {
            Potential delta = natural(List.of(0.3), List.of(0.0, 0.0), List.of(strength));
            assertEquals(1 / (1 + strength * strength / (2 * 0.8)), t(delta, 0.8), 1e-14);
        }
    }

    @Test
    void nothingGoesThroughAWallOrIntoAHigherPlateau() {
        Potential wall = new Potential(Units.NATURAL, 1, false, true, List.of(0.0, 1.0), List.of(0.0, 0.5, 0.0),
                List.of(0.0, 0.0));
        Beam beam = new Beam(wall, 0.8, false);
        assertEquals(0, beam.transmission());
        assertEquals(1, beam.reflection());
        assertEquals(0, beam.real().at(1.0));
        assertEquals(0, beam.imaginary().at(5));
        // The wave and its echo are equally strong, so they stand still.
        double most = 0;
        for (double x = -20; x < 0; x += 0.01) {
            most = Math.max(most, density(beam, x));
        }
        assertEquals(4, most, 1e-3);
        Beam up = new Beam(natural(List.of(0.0), List.of(0.0, 1.0), List.of(0.0)), 0.5, false);
        assertEquals(0, up.transmission());
        assertEquals(2, Math.sqrt(density(up, 0)) * Math.sqrt(2), 1e-12);
        assertEquals(density(up, 0) * Math.exp(-2 * 1.5), density(up, 1.5), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> new Beam(wall, 0.8, true));
        assertFalse(Beam.canEnter(up.potential(), 0.5, true));
    }

    private static double density(Beam beam, double x) {
        double re = beam.real().at(x);
        double im = beam.imaginary().at(x);
        return re * re + im * im;
    }

    private static Potential random(Random random) {
        int n = 1 + random.nextInt(6);
        List<Double> edges = new ArrayList<>();
        List<Double> levels = new ArrayList<>(List.of(random.nextDouble() * 2));
        List<Double> deltas = new ArrayList<>();
        double x = random.nextDouble();
        for (int i = 0; i < n; i++) {
            edges.add(x);
            x += 0.05 + random.nextDouble();
            levels.add(random.nextDouble() * 8 - 3);
            deltas.add(random.nextInt(3) == 0 ? random.nextDouble() * 4 - 2 : 0);
        }
        levels.set(n, random.nextDouble() * 2);
        return natural(edges, levels, deltas);
    }

    @Test
    void whatGoesInComesOutAndTheTwoSidesAgree() {
        Random random = new Random(3);
        for (int trial = 0; trial < 300; trial++) {
            Potential v = random(random);
            double energy = Math.max(v.level(0), v.level(v.size())) + 0.01 + 4 * random.nextDouble();
            Beam left = new Beam(v, energy, false);
            Beam right = new Beam(v, energy, true);
            assertEquals(1, left.transmission() + left.reflection(), 1e-10);
            assertEquals(left.transmission(), right.transmission(), 1e-10);
            // The flow is the same everywhere: in what comes in less what goes back, inside, and in what goes out.
            for (Beam beam : List.of(left, right)) {
                double in = Math.sqrt(2 * (energy - v.level(beam.fromRight() ? v.size() : 0)));
                for (double x = v.edge(0) - 1; x < v.edge(v.size() - 1) + 1; x += 0.137) {
                    double flow = beam.real().at(x) * beam.imaginary().slopeAt(x)
                            - beam.imaginary().at(x) * beam.real().slopeAt(x);
                    assertEquals(beam.transmission(), (beam.fromRight() ? -flow : flow) / in, 1e-9);
                }
                for (Solution part : List.of(beam.real(), beam.imaginary())) {
                    for (int i = 0; i < v.size(); i++) {
                        assertEquals(part.at(v.edge(i) - 1e-9), part.atEdge(i), 1e-6);
                        assertEquals(part.at(v.edge(i)), part.atEdge(i), 1e-9);
                        assertEquals(part.jumpFromDelta(i), part.slopeAfter(i) - part.slopeBefore(i), 1e-9);
                    }
                }
            }
        }
    }

    /** Steps the equation along a fine grid (Numerov would need care at the edges, so this is Runge-Kutta). */
    private static double onAGrid(Potential v, double energy) {
        double out = Math.sqrt(2 * (energy - v.level(v.size())));
        double[] y = { 1, 0, 0, out };
        for (int i = v.size() - 1; i >= 0; i--) {
            y[2] -= 2 * v.delta(i) * y[0];
            y[3] -= 2 * v.delta(i) * y[1];
            if (i > 0) {
                int steps = 2000;
                double h = -(v.edge(i) - v.edge(i - 1)) / steps;
                double q = 2 * (v.level(i) - energy);
                for (int step = 0; step < steps; step++) {
                    for (int part = 0; part < 2; part++) {
                        double p = y[part];
                        double s = y[part + 2];
                        double s2 = s + h / 2 * q * p;
                        double p2 = p + h / 2 * s;
                        double s3 = s + h / 2 * q * p2;
                        double p3 = p + h / 2 * s2;
                        double s4 = s + h * q * p3;
                        double p4 = p + h * s3;
                        y[part] = p + h / 6 * (s + 2 * s2 + 2 * s3 + s4);
                        y[part + 2] = s + h / 6 * q * (p + 2 * p2 + 2 * p3 + p4);
                    }
                }
            }
        }
        double in = Math.sqrt(2 * (energy - v.level(0)));
        return 4 * out / in / (Math.pow(y[0] + y[3] / in, 2) + Math.pow(y[1] - y[2] / in, 2));
    }

    @Test
    void aSeparateMethodAgrees() {
        Random random = new Random(8);
        for (int trial = 0; trial < 60; trial++) {
            Potential v = random(random);
            double energy = Math.max(v.level(0), v.level(v.size())) + 0.1 + 4 * random.nextDouble();
            assertEquals(1, onAGrid(v, energy) / t(v, energy), 1e-6);
        }
    }

    @Test
    void aVeryThickBarrierIsSafe() {
        double k = Math.sqrt(2 * 0.5);
        assertEquals(1, t(barrier(1, 200), 0.5) / (4 * Math.exp(-400 * k)), 1e-9);
        Beam beam = new Beam(barrier(1, 5000), 0.5, false);
        assertEquals(0, beam.transmission());
        assertEquals(1, beam.reflection(), 1e-12);
        assertTrue(Double.isFinite(beam.real().at(2500)) && Double.isFinite(beam.imaginary().slopeAt(6000)));
    }

    @Test
    void theCurveFindsEveryResonanceHoweverNarrow() {
        for (double thickness : new double[] { 0.3, 1, 3, 5 }) {
            // Two equal barriers let everything through at some energies between them.
            Potential two = natural(List.of(0.0, thickness, thickness + 2, 2 * thickness + 2),
                    List.of(0.0, 10.0, 0.0, 10.0, 0.0), List.of(0.0, 0.0, 0.0, 0.0));
            Transmission curve = Transmission.between(two, 0, 9.9);
            int peaks = 0;
            double[] t = curve.transmission();
            for (int i = 1; i < t.length - 1; i++) {
                if (t[i] >= t[i - 1] && t[i] > t[i + 1] && t[i] > 0.9) {
                    peaks++;
                }
            }
            // The well between them is 2 wide and 10 deep, and would hold this many levels.
            int levels = Solver.energies(Potential.finiteWell(Units.NATURAL, 2, 10), 50).size();
            assertTrue(peaks >= levels - 1 && peaks <= levels, thickness + ": " + peaks + " of " + levels);
        }
    }

    @Test
    void aPairOfResonancesIsNotMissed() {
        // Three equal barriers: two wells, so every resonance is a close pair.
        Potential three = natural(List.of(0.0, 2.0, 4.0, 6.0, 8.0, 10.0),
                List.of(0.0, 10.0, 0.0, 10.0, 0.0, 10.0, 0.0), List.of(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
        Transmission curve = Transmission.between(three, 0, 4);
        double first = 0;
        double[] t = curve.transmission();
        for (int i = 0; i < t.length; i++) {
            if (curve.energies()[i] < 2) {
                first = Math.max(first, t[i]);
            }
        }
        assertTrue(first > 0.9, "the lowest pair reaches " + first);
    }

    @Test
    void theCurveIsQuick() {
        List<Double> edges = new ArrayList<>();
        List<Double> levels = new ArrayList<>(List.of(0.0));
        List<Double> deltas = new ArrayList<>();
        for (int i = 0; i < Potential.MAX_EDGES; i++) {
            edges.add(0.3 * i);
            levels.add(i % 2 == 0 ? 8.0 : 0.0);
            deltas.add(0.0);
        }
        Potential crystal = natural(edges, levels, deltas);
        long start = System.nanoTime();
        Transmission.between(crystal, 0, 30);
        assertTrue(System.nanoTime() - start < 2e9);
    }
}

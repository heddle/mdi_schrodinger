package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Checks the solver against textbook results and an independent numerical method. */
class SolverTest {

    private static Potential natural(boolean left, boolean right, List<Double> edges, List<Double> levels,
            List<Double> deltas) {
        return new Potential(Units.NATURAL, 1, left, right, edges, levels, deltas);
    }

    @Test
    void aBoxHasLevelsInTheRatioOfSquares() {
        Potential box = Potential.box(Units.ELECTRON, 1);
        List<Double> e = Solver.energies(box, 20);
        assertEquals(20, e.size());
        // The usual number for an electron in a box 1 nm wide.
        assertEquals(0.37603, e.get(0), 1e-5);
        for (int n = 1; n <= 20; n++) {
            assertEquals(n * n * e.get(0), e.get(n - 1), 1e-11 * n * n);
            Wave wave = Solver.state(box, n - 1, e.get(n - 1));
            assertEquals(Math.sqrt(2) * Math.sin(n * Math.PI * 0.3), wave.at(0.3), 1e-9);
            Wave.Averages a = wave.averages();
            assertEquals(0.5, a.x(), 1e-10);
            assertEquals(Math.sqrt(1 / 12.0 - 1 / (2 * Math.pow(n * Math.PI, 2))), a.sigmaX(), 1e-9);
            assertEquals(n * Math.PI, a.sigmaK(), 1e-8);
        }
    }

    @Test
    void aFiniteWellObeysItsTranscendentalEquations() {
        Potential well = Potential.finiteWell(Units.NATURAL, 2, 20);
        List<Double> e = Solver.energies(well, 50);
        // z0 = sqrt(2 * 20) = 6.32, and there is one level for each quarter turn begun.
        assertEquals(5, e.size());
        for (int n = 0; n < e.size(); n++) {
            double z = Math.sqrt(2 * e.get(n));
            double kappa = Math.sqrt(2 * (20 - e.get(n)));
            double residual = n % 2 == 0 ? z * Math.sin(z) - kappa * Math.cos(z)
                    : z * Math.cos(z) + kappa * Math.sin(z);
            assertEquals(0, residual, 1e-11);
        }
    }

    @Test
    void anAttractiveDeltaHasOneBoundState() {
        Potential delta = natural(false, false, List.of(0.0), List.of(0.0, 0.0), List.of(-1.5));
        List<Double> e = Solver.energies(delta, 50);
        assertEquals(1, e.size());
        assertEquals(-1.5 * 1.5 / 2, e.get(0), 1e-13);
        Wave wave = Solver.state(delta, 0, e.get(0));
        assertEquals(Math.sqrt(1.5) * Math.exp(-1.5 * 0.7), wave.at(-0.7), 1e-12);
        assertEquals(-3 * wave.atEdge(0), wave.slopeAfter(0) - wave.slopeBefore(0), 1e-12);
        Wave.Averages a = wave.averages();
        assertEquals(1.5 * 1.5 / 2, a.kinetic(), 1e-10);
        assertEquals(1 / (Math.sqrt(2) * 1.5), a.sigmaX(), 1e-9);
        assertEquals(1, a.forbidden(), 1e-12);
        Potential repulsive = delta.withDelta(0, 1.5);
        assertTrue(Solver.energies(repulsive, 50).isEmpty());
    }

    @Test
    void twoDeltasBindTwiceOnlyWhenFarEnoughApart() {
        // The odd state needs a separation above 1/strength, with h-bar = m = 1.
        for (double apart : new double[] { 0.9, 1.1, 5, 60 }) {
            Potential two = natural(false, false, List.of(0.0, apart), List.of(0.0, 0.0, 0.0), List.of(-1.0, -1.0));
            List<Double> e = Solver.energies(two, 50);
            assertEquals(apart > 1 ? 2 : 1, e.size(), "apart " + apart);
            for (int n = 0; n < e.size(); n++) {
                double k = Math.sqrt(-2 * e.get(n));
                assertEquals(1 + (n == 0 ? 1 : -1) * Math.exp(-k * apart), k, 1e-9);
            }
        }
    }

    @Test
    void aDeltaInTheMiddleOfABoxLeavesOddStatesAlone() {
        Potential box = natural(true, true, List.of(0.0, 0.5, 1.0), List.of(0.0, 0.0, 0.0, 0.0),
                List.of(0.0, 30.0, 0.0));
        List<Double> e = Solver.energies(box, 8);
        for (int n = 2; n <= 8; n += 2) {
            assertEquals(Math.pow(n * Math.PI, 2) / 2, e.get(n - 1), 1e-10 * e.get(n - 1));
            assertTrue(e.get(n - 2) < e.get(n - 1));
            assertTrue(e.get(n - 2) > Math.pow((n - 1) * Math.PI, 2) / 2);
        }
    }

    @Test
    void deepWellsFarApartKeepBothStatesOfAPair() {
        for (double gap : new double[] { 0.5, 2, 5, 9 }) {
            Potential two = natural(false, false, List.of(-1 - gap / 2, -gap / 2, gap / 2, 1 + gap / 2),
                    List.of(30.0, 0.0, 30.0, 0.0, 30.0), List.of(0.0, 0.0, 0.0, 0.0));
            List<Double> e = Solver.energies(two, 50);
            assertEquals(6, e.size());
            for (int n = 0; n < 2; n++) {
                Wave wave = Solver.state(two, n, e.get(n));
                int parity = n == 0 ? 1 : -1;
                assertEquals(wave.at(0.5 + gap / 2), parity * wave.at(-0.5 - gap / 2), 1e-12);
                assertEquals(0.5, wave.probability(0) + wave.probability(1) + wave.probability(2) / 2, 1e-9);
                assertSound(wave, 1e-6);
            }
        }
    }

    @Test
    void randomPotentialsGiveSoundOrthogonalStates() {
        Random random = new Random(7);
        for (int trial = 0; trial < 150; trial++) {
            Potential v = random(random);
            List<Double> e = Solver.energies(v, 6);
            List<Wave> waves = new ArrayList<>();
            for (int n = 0; n < e.size(); n++) {
                Wave wave = Solver.state(v, n, e.get(n));
                assertSound(wave, 1e-6);
                waves.add(wave);
            }
            for (int a = 0; a < waves.size(); a++) {
                for (int b = 0; b < a; b++) {
                    // Barely bound states reach too far for this simple sum.
                    if (v.threshold() - e.get(a) > 0.3) {
                        assertEquals(0, overlap(waves.get(a), waves.get(b)), 2e-3, "trial " + trial + " " + v);
                    }
                }
            }
        }
    }

    /** Compares with a grid, counting eigenvalues of its matrix below each energy. */
    @Test
    void levelsAgreeWithAGrid() {
        Random random = new Random(11);
        for (int trial = 0; trial < 25; trial++) {
            Potential v = random(random);
            List<Double> e = Solver.energies(v, 5);
            for (int n = 0; n < e.size(); n++) {
                double gapBelow = n == 0 ? 1 : e.get(n) - e.get(n - 1);
                double gapAbove = Math.min(v.threshold(), n + 1 < e.size() ? e.get(n + 1) : e.get(n) + 1) - e.get(n);
                double slack = 0.02 + 0.02 * Math.abs(e.get(n) - v.floor());
                if (gapBelow > 2 * slack && gapAbove > 2 * slack && v.threshold() - e.get(n) > 0.5) {
                    assertEquals(n, gridCount(v, e.get(n) - slack), "below level " + n + " of " + v);
                    assertEquals(n + 1, gridCount(v, e.get(n) + slack), "above level " + n + " of " + v);
                }
            }
        }
    }

    @Test
    void theEndOfATrialChangesSignAcrossALevel() {
        Potential well = Potential.finiteWell(Units.ELECTRON, 1, 10);
        double e = Solver.energies(well, 9).get(1);
        Wave low = Solver.trial(well, e - 0.01);
        Wave high = Solver.trial(well, e + 0.01);
        assertTrue(low.at(4) * high.at(4) < 0);
        assertTrue(Math.abs(low.at(4)) > 10);
        for (Wave wave : List.of(low, high)) {
            for (int i = 0; i < 2; i++) {
                assertEquals(wave.slopeBefore(i), wave.slopeAfter(i), 1e-9);
                assertEquals(wave.at(well.edge(i) - 1e-9), wave.at(well.edge(i)), 1e-6);
            }
        }
    }

    private static Potential random(Random random) {
        int n = 2 + random.nextInt(5);
        boolean left = random.nextInt(3) == 0;
        boolean right = random.nextInt(3) == 0;
        List<Double> edges = new ArrayList<>();
        List<Double> levels = new ArrayList<>();
        List<Double> deltas = new ArrayList<>();
        double x = -2;
        for (int i = 0; i < n; i++) {
            edges.add(x);
            x += 0.2 + 1.3 * random.nextDouble();
            levels.add(i == 0 ? 25.0 + 10 * random.nextDouble() : 20 * random.nextDouble());
            deltas.add(random.nextInt(3) == 0 ? 6 * random.nextDouble() - 3 : 0.0);
        }
        levels.add(25.0 + 10 * random.nextDouble());
        return natural(left, right, edges, levels, deltas);
    }

    private static void assertSound(Wave wave, double tolerance) {
        Potential v = wave.potential();
        String what = "at " + wave.energy() + " in " + v;
        Wave.Averages a = wave.averages();
        assertEquals(1, a.regions().stream().mapToDouble(Double::doubleValue).sum(), 1e-9, what);
        assertEquals(wave.energy(), a.kinetic() + a.potential(), tolerance * (1 + Math.abs(wave.energy())), what);
        assertTrue(a.uncertaintyProduct() > 0.5 - 1e-9, what);
        for (int i = 0; i < v.size(); i++) {
            if (!v.isWall(i)) {
                double size = 1 + Math.abs(wave.slopeBefore(i)) + Math.abs(wave.jumpFromDelta(i));
                assertEquals(wave.jumpFromDelta(i), wave.slopeAfter(i) - wave.slopeBefore(i), tolerance * size, what);
            }
            assertEquals(wave.atEdge(i), wave.at(v.edge(i) - 1e-10), tolerance, what);
            assertEquals(wave.atEdge(i), wave.at(v.edge(i)), tolerance, what);
        }
    }

    private static double overlap(Wave a, Wave b) {
        double sum = 0;
        double step = 0.002;
        for (double x = -20; x < 20; x += step) {
            sum += a.at(x) * b.at(x) * step;
        }
        return sum;
    }

    private static int gridCount(Potential v, double energy) {
        double h = 0.0025;
        double from = v.leftWall() ? v.edge(0) : v.edge(0) - 6;
        double to = v.rightWall() ? v.edge(v.size() - 1) : v.edge(v.size() - 1) + 6;
        int points = (int) Math.round((to - from) / h) - 1;
        h = (to - from) / (points + 1);
        double t = v.kinetic() / (h * h);
        double[] extra = new double[points + 2];
        for (int i = 0; i < v.size(); i++) {
            int near = (int) Math.round((v.edge(i) - from) / h);
            if (near > 0 && near <= points) {
                extra[near] += v.delta(i) / h;
            }
        }
        int count = 0;
        double pivot = 1;
        for (int i = 1; i <= points; i++) {
            pivot = 2 * t + v.level(v.regionAt(from + i * h)) + extra[i] - energy - (i == 1 ? 0 : t * t / pivot);
            if (pivot < 0) {
                count++;
            }
        }
        return count;
    }
}

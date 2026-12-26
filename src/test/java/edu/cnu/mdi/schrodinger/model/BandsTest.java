package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Checks bands against textbook results, long finite rows, and what they must obey. */
class BandsTest {

    private static Potential natural(List<Double> edges, List<Double> levels, List<Double> deltas) {
        return new Potential(Units.NATURAL, 1, false, false, edges, levels, deltas);
    }

    private static Bands bands(Potential v, double period, int most) {
        return new Bands(new Bands.Cell(v, period), most);
    }

    @Test
    void withNothingThereTheBandsTouch() {
        Bands free = bands(natural(List.of(0.0), List.of(0.3, 0.3), List.of(0.0)), 2, 5);
        for (int n = 0; n < 5; n++) {
            Bands.Band band = free.bands().get(n);
            assertEquals(0.3 + Math.pow(n * Math.PI / 2, 2) / 2, band.low(), 1e-6);
            assertEquals(0.3 + Math.pow((n + 1) * Math.PI / 2, 2) / 2, band.high(), 1e-6);
        }
        assertEquals(1, free.bands().get(0).lowMass(), 1e-3);
        assertTrue(Double.isNaN(free.bands().get(1).lowMass()));
        assertEquals(1, free.kAt(0.3 + 0.5), 1e-9);
    }

    @Test
    void aRowOfDeltasFollowsKronigAndPenney() {
        for (double strength : new double[] { 1.5, -1.5 }) {
            Bands comb = bands(natural(List.of(0.0), List.of(0.0, 0.0), List.of(strength)), 1, 4);
            for (Bands.Band band : comb.bands()) {
                for (int i = 0; i < band.k().length; i++) {
                    double e = band.energy()[i];
                    double q = Math.sqrt(2 * Math.abs(e));
                    double right = e > 0 ? Math.cos(q) + strength * Math.sin(q) / q
                            : Math.cosh(q) + strength * Math.sinh(q) / q;
                    assertEquals(Math.cos(band.k()[i]), right, 1e-7);
                }
            }
            // One end of every gap is where the wave is zero at the deltas and does not feel them.
            double same = Math.PI * Math.PI / 2;
            assertEquals(same, strength > 0 ? comb.bands().get(0).high() : comb.bands().get(1).low(), 1e-9);
        }
    }

    @Test
    void aSmoothCrystalMatchesMathieu() {
        // V0 cos squared is the Mathieu equation. With q = 1, its ends are a0, b1, a1, b2 and a2.
        double[] ends = { -0.4551386, -0.1102488, 1.8591081, 3.9170248, 4.3713010 };
        // In units where period is pi and h-bar squared over 2m is 1/2: E = a/2 + V0/2, with q = V0/2.
        Shape row = new Shape(Shape.Kind.ROW, List.of(2.0, Math.PI, 6.0));
        Study study = Study.lab(1).withShape(row, Units.NATURAL, 1);
        Bands crystal = new Bands(Bands.cell(study), 3);
        double[] found = { crystal.bands().get(0).low(), crystal.bands().get(0).high(), crystal.bands().get(1).low(),
                crystal.bands().get(1).high(), crystal.bands().get(2).low() };
        for (int i = 0; i < ends.length; i++) {
            assertEquals(ends[i] / 2 + 1, found[i], 2e-6);
        }
    }

    @Test
    void theLevelsOfALongRowLieInTheBands() {
        Random random = new Random(2);
        for (int trial = 0; trial < 20; trial++) {
            double w = 0.8 + random.nextDouble();
            double gap = 0.3 + random.nextDouble();
            double height = 9 + 6 * random.nextDouble();
            List<Double> edges = new ArrayList<>();
            List<Double> levels = new ArrayList<>(List.of(height));
            List<Double> deltas = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                edges.add(i * (w + gap));
                edges.add(i * (w + gap) + w);
                levels.addAll(List.of(0.0, height));
                deltas.addAll(List.of(0.0, 0.0));
            }
            Potential row = natural(edges, levels, deltas);
            Bands.Cell cell = Bands.cell(new Study("", "", row, 1, 0));
            assertEquals(2, cell.potential().size());
            assertEquals(w + gap, cell.period(), 1e-9);
            Bands crystal = new Bands(cell, 6);
            List<Double> found = Solver.energies(row, 30);
            assertTrue(found.size() >= 20, found.toString());
            for (double e : found) {
                assertTrue(crystal.bandAt(e) > 0, e + " is not in a band");
            }
            // They nearly fill the first one.
            Bands.Band first = crystal.bands().get(0);
            assertTrue(found.get(19) - found.get(0) > 0.9 * (first.high() - first.low()));
        }
    }

    @Test
    void bandsNeverOverlapAndGapsStopEverything() {
        Random random = new Random(5);
        for (int trial = 0; trial < 40; trial++) {
            Potential v = natural(List.of(0.0, 0.4, 1.1), List.of(0.0, random.nextGaussian() * 6,
                    random.nextGaussian() * 6, 0.0), List.of(random.nextGaussian(), 0.0, random.nextGaussian()));
            Bands crystal = bands(v, trial % 4 == 0 ? 1.1 : 1.1 + random.nextDouble(), 6);
            double last = Double.NEGATIVE_INFINITY;
            for (Bands.Band band : crystal.bands()) {
                assertTrue(band.low() >= last - 1e-7 && band.high() > band.low());
                double middle = (band.low() + band.high()) / 2;
                assertTrue(Math.abs(crystal.halfTrace(middle)) < 1);
                if (band.low() - last > 1e-4 && last > -1e9) {
                    assertTrue(Math.abs(crystal.halfTrace((last + band.low()) / 2)) > 1);
                }
                last = band.high();
            }
            assertTrue(Math.abs(crystal.halfTrace(crystal.bands().get(0).low() - 1)) > 1);
        }
    }

    @Test
    void theMassIsTheCurvatureOfTheBand() {
        Bands crystal = bands(natural(List.of(0.0, 0.5), List.of(0.0, 6.0, 0.0), List.of(0.0, 0.0)), 1.5, 2);
        Bands.Band first = crystal.bands().get(0);
        double e = first.low() + 1e-5 * (first.high() - first.low());
        double k = crystal.kAt(e);
        assertEquals(k * k / 2 / (e - first.low()), first.lowMass(), 1e-3 * first.lowMass());
        // Electrons that hardly hop are heavy.
        Bands far = bands(natural(List.of(0.0, 1.5), List.of(0.0, 6.0, 0.0), List.of(0.0, 0.0)), 2.5, 2);
        assertTrue(far.bands().get(0).lowMass() > 4 * first.lowMass());
    }

    @Test
    void thickBarriersAreSafe() {
        Bands crystal = bands(natural(List.of(0.0, 300.0), List.of(0.0, 8.0, 0.0), List.of(0.0, 0.0)), 302, 2);
        double level = Solver.energies(Potential.finiteWell(Units.NATURAL, 2, 8), 1).get(0);
        assertEquals(level, crystal.bands().get(0).low(), 1e-9);
        assertEquals(level, crystal.bands().get(0).high(), 1e-9);
    }

    @Test
    void whatCannotRepeatIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Bands.cell(Study.lab(1)));
        assertThrows(IllegalArgumentException.class, () -> Bands.cell(Study.lab(12)));
        assertThrows(IllegalArgumentException.class,
                () -> Bands.cell(Study.lab(3).withCrystal(new Study.Crystal(0.01))));
        assertEquals(1.2, Bands.cell(Study.lab(15)).period(), 1e-12);
    }
}

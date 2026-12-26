package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.cnu.mdi.schrodinger.model.Shape.Kind;

/** Checks smooth potentials against the exact answers that some of them have. */
class ShapeTest {

    private static Potential natural(Kind kind, Double... values) {
        return new Shape(kind, List.of(values)).potential(Units.NATURAL, 1);
    }

    private static List<Double> levels(Potential v) {
        return Solver.energies(v, 30);
    }

    @Test
    void aBowlHasEvenlySpacedLevels() {
        List<Double> levels = levels(natural(Kind.BOWL, 1.0, 12.0));
        for (int n = 0; n < 6; n++) {
            assertEquals(n + 0.5, levels.get(n), 1e-5);
        }
        Potential heavy = new Shape(Kind.BOWL, List.of(0.5, 6.0)).potential(Units.ELECTRON, 5);
        assertEquals(0.75, levels(heavy).get(1), 1e-6);
        Wave.Averages lowest = Solver.state(natural(Kind.BOWL, 1.0, 12.0), 0, levels.get(0)).averages();
        assertEquals(0.5, lowest.uncertaintyProduct(), 1e-5);
        assertEquals(0.25, lowest.kinetic(), 1e-5);
    }

    @Test
    void aMoleculeFollowsTheMorseFormula() {
        List<Double> levels = levels(natural(Kind.MORSE, 20.0, 1.0));
        double omega = Math.sqrt(2 * 20.0);
        assertEquals(6, levels.size());
        for (int n = 0; n < 5; n++) {
            assertEquals(omega * (n + 0.5) - (n + 0.5) * (n + 0.5) / 2, levels.get(n), 2e-5);
        }
    }

    @Test
    void oneOverCoshSquaredIsSolvedExactly() {
        // Depth l(l + 1)/2 holds levels at -j squared over 2.
        Potential v = natural(Kind.SECH, -6.0, 1.0);
        List<Double> levels = levels(v);
        for (int j = 3; j >= 2; j--) {
            assertEquals(-j * j / 2.0, levels.get(3 - j), 1e-5);
        }
        // With a whole l nothing is thrown back, and in between something is.
        for (double e : new double[] { 0.05, 0.4, 3 }) {
            assertEquals(1, new Beam(v, e, false).transmission(), 1e-5);
            double half = Math.PI / 2 * Math.sqrt(1 + 8 * 2.0);
            double s = Math.pow(Math.sinh(Math.PI * Math.sqrt(2 * e)), 2);
            assertEquals(s / (s + Math.pow(Math.cos(half), 2)),
                    new Beam(natural(Kind.SECH, -2.0, 1.0), e, false).transmission(), 1e-5);
        }
        // A barrier has a formula of the same form.
        double s = Math.pow(Math.sinh(Math.PI * Math.sqrt(2 * 1.5)), 2);
        double c = Math.pow(Math.cosh(Math.PI / 2 * Math.sqrt(8 * 2.0 - 1)), 2);
        assertEquals(s / (s + c), new Beam(natural(Kind.SECH, 2.0, 1.0), 1.5, false).transmission(), 1e-5);
    }

    @Test
    void aRampHasLevelsAtTheZerosOfTheAiryFunction() {
        List<Double> levels = levels(natural(Kind.RAMP, 1.0, 12.0));
        double[] zeros = { 2.338107410, 4.087949444, 5.520559828, 6.786708090 };
        for (int n = 0; n < zeros.length; n++) {
            assertEquals(zeros[n] * Math.cbrt(0.5), levels.get(n), 1e-6);
        }
    }

    @Test
    void aDoubleWellComesInPairs() {
        List<Double> levels = levels(natural(Kind.DOUBLE_WELL, 10.0, 4.0, 30.0));
        double pair = levels.get(1) - levels.get(0);
        assertTrue(pair > 0 && pair < 1e-3 * (levels.get(2) - levels.get(1)));
        Potential v = natural(Kind.DOUBLE_WELL, 10.0, 4.0, 30.0);
        assertTrue(v.isSymmetric() && v.isSmooth());
        assertEquals(0, Solver.state(v, 1, levels.get(1)).at(0), 1e-12);
    }

    @Test
    void theErrorFallsWithTheFourthPower() {
        // The same bowl with a rim four times as high is twice as wide, so its steps are twice as thick.
        double fine = Math.abs(levels(natural(Kind.BOWL, 1.0, 50.0)).get(0) - 0.5);
        double coarse = Math.abs(levels(natural(Kind.BOWL, 1.0, 800.0)).get(0) - 0.5);
        assertTrue(coarse > 100 * fine && coarse < 600 * fine, fine + " and " + coarse);
    }

    @Test
    void aPacketInABowlKeepsItsShape() {
        Motion motion = Motion.packet(natural(Kind.BOWL, 1.0, 20.0), 0.5, false,
                new Start(-2.0, Math.sqrt(0.5), false));
        for (double t : new double[] { 0, 1, 2.5, Math.PI, 5 }) {
            Motion.Snapshot s = motion.at(t);
            assertEquals(-2 * Math.cos(t), s.mean(), 1e-4);
            assertEquals(Math.sqrt(0.5), s.sigma(), 1e-4);
        }
    }

    @Test
    void everyExampleWorksAndCanBeSaved() throws IOException {
        for (Kind kind : Kind.values()) {
            for (Units units : Units.values()) {
                Shape shape = kind.example(units);
                Potential v = shape.potential(units, 1);
                assertTrue(v.isSmooth());
                assertTrue(levels(v).size() >= 2, kind + " in " + units + " has " + levels(v).size());
                Study study = Study.lab(1).withShape(shape, units, 2).withCrystal(new Study.Crystal(50.0));
                Study again = Study.fromJson(study.toJson());
                assertEquals(study, again);
                assertTrue(!study.toJson().contains("edges"));
            }
        }
    }

    @Test
    void impossibleShapesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Shape(Kind.BOWL, List.of(1.0)));
        assertThrows(IllegalArgumentException.class, () -> natural(Kind.BOWL, -1.0, 2.0));
        assertThrows(IllegalArgumentException.class, () -> natural(Kind.SECH, 0.0, 1.0));
        assertThrows(IllegalArgumentException.class, () -> natural(Kind.SECH, 1.0, 1e-4));
        assertThrows(IllegalArgumentException.class, () -> natural(Kind.DOUBLE_WELL, 5.0, 1.0, 4.0));
        assertThrows(IllegalArgumentException.class, () -> natural(Kind.ROW, 5.0, 1.0, 2.5));
        assertThrows(IOException.class, () -> Study.fromJson("{\"version\":1,\"shape\":{\"kind\":\"BOWL\"}}"));
        assertThrows(IOException.class, () -> Study.fromJson("{\"version\":1,\"shape\":{\"kind\":\"CONE\",\"values\":[1]}}"));
    }
}

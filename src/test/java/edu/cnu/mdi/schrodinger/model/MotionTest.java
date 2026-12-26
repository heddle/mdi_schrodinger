package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Checks moving waves against exact results, against scattering, and against a grid method. */
class MotionTest {

    private static Potential natural(List<Double> edges, List<Double> levels, List<Double> deltas) {
        return new Potential(Units.NATURAL, 1, false, false, edges, levels, deltas);
    }

    private static double total(Motion.Snapshot s) {
        return s.left() + s.inside() + s.right();
    }

    @Test
    void aFreePacketFollowsTheTextbookFormula() {
        for (boolean fromRight : new boolean[] { false, true }) {
            Potential nothing = natural(List.of(0.0), List.of(0.0, 0.0), List.of(0.0));
            Motion motion = Motion.packet(nothing, 2, fromRight, Start.AUTOMATIC);
            double k = fromRight ? -2 : 2;
            double sigma = motion.width();
            assertEquals(4, sigma, 1e-12);
            assertEquals(1, motion.expectedThrough(), 1e-4);
            for (double share : new double[] { 0, 0.3, 1 }) {
                double t = share * motion.duration();
                Motion.Snapshot s = motion.at(t);
                double wide = sigma * Math.sqrt(1 + Math.pow(t / (2 * sigma * sigma), 2));
                assertEquals(1, total(s), 1e-9);
                assertEquals(motion.center() + k * t, s.mean(), 2e-3);
                assertEquals(1, s.sigma() / wide, 1e-3);
                for (int i = 0; i < s.re().length; i++) {
                    double d = motion.x()[i] - motion.center() - k * t;
                    double expected = Math.exp(-d * d / (2 * wide * wide)) / (wide * Math.sqrt(2 * Math.PI));
                    assertEquals(expected, s.re()[i] * s.re()[i] + s.im()[i] * s.im()[i], 1e-4);
                }
            }
            // Half of v squared, and the little that the spread in speed adds.
            assertEquals(2 + 1 / (8 * sigma * sigma), motion.meanEnergy(), 1e-5);
            assertEquals(2 / (2 * sigma), motion.energySpread(), 2e-3);
        }
    }

    @Test
    void asMuchGetsThroughAsScatteringSays() {
        Random random = new Random(4);
        for (int trial = 0; trial < 12; trial++) {
            double w = 0.3 + random.nextDouble();
            Potential v = natural(List.of(0.0, w, w + 0.5),
                    List.of(0.0, 4 * random.nextDouble(), -2 * random.nextDouble(), trial % 2 == 0 ? 0.0 : 0.4),
                    List.of(0.0, random.nextDouble() - 0.5, 0.0));
            boolean fromRight = random.nextBoolean();
            Motion motion = Motion.packet(v, 1 + 2 * random.nextDouble(), fromRight, Start.AUTOMATIC);
            Motion.Snapshot end = motion.at(motion.duration());
            assertEquals(Motion.Kind.PASSING, motion.kind());
            assertEquals(1, total(end), 1e-9);
            assertEquals(motion.expectedThrough(), fromRight ? end.left() : end.right(), 0.004, v.toString());
        }
    }

    /** Crank-Nicolson on a grid, where edges fall halfway between points and a delta is one tall point. */
    private static double[] onAGrid(Potential v, Motion motion, double energy, double time, double[] where) {
        double h = 0.02;
        double low = motion.low() - 60;
        int n = (int) Math.round((motion.high() + 60 - low) / h);
        double dt = 0.004;
        int steps = (int) Math.round(time / dt);
        dt = time / steps;
        double[] re = new double[n];
        double[] im = new double[n];
        double[] potential = new double[n];
        double k = Math.sqrt(2 * (energy - v.level(0)));
        double norm = Math.pow(2 * Math.PI * motion.width() * motion.width(), -0.25);
        for (int i = 0; i < n; i++) {
            double x = low + i * h;
            double s = x - motion.center();
            double bell = norm * Math.exp(-s * s / (4 * motion.width() * motion.width()));
            re[i] = bell * Math.cos(k * s);
            im[i] = bell * Math.sin(k * s);
            for (int part = 0; part < 10; part++) {
                potential[i] += v.level(v.regionAt(x + (part - 4.5) * h / 10)) / 10;
            }
        }
        for (int e = 0; e < v.size(); e++) {
            double at = (v.edge(e) - low) / h;
            int i = (int) at;
            potential[i] += v.delta(e) / h * (1 - at + i);
            potential[i + 1] += v.delta(e) / h * (at - i);
        }
        // (1 + iH dt/2) new = (1 - iH dt/2) old, with H = -1/2 d2/dx2 + V.
        double off = -dt / (4 * h * h);
        double[] cr = new double[n];
        double[] ci = new double[n];
        double[] dr = new double[n];
        double[] di = new double[n];
        for (int step = 0; step < steps; step++) {
            for (int i = 0; i < n; i++) {
                double b = dt / 2 * (1 / (h * h) + potential[i]);
                double aroundRe = (i > 0 ? re[i - 1] : 0) + (i < n - 1 ? re[i + 1] : 0);
                double aroundIm = (i > 0 ? im[i - 1] : 0) + (i < n - 1 ? im[i + 1] : 0);
                double rr = re[i] + b * im[i] + off * aroundIm;
                double ri = im[i] - b * re[i] - off * aroundRe;
                // The matrix has 1 + ib on the diagonal and i off beside it.
                double mr = 1;
                double mi = b;
                if (i > 0) {
                    mr += off * ci[i - 1];
                    mi -= off * cr[i - 1];
                    rr += off * di[i - 1];
                    ri -= off * dr[i - 1];
                }
                double size = mr * mr + mi * mi;
                cr[i] = off * mi / size;
                ci[i] = off * mr / size;
                dr[i] = (rr * mr + ri * mi) / size;
                di[i] = (ri * mr - rr * mi) / size;
            }
            re[n - 1] = dr[n - 1];
            im[n - 1] = di[n - 1];
            for (int i = n - 2; i >= 0; i--) {
                re[i] = dr[i] - cr[i] * re[i + 1] + ci[i] * im[i + 1];
                im[i] = di[i] - cr[i] * im[i + 1] - ci[i] * re[i + 1];
            }
        }
        double[] density = new double[where.length];
        for (int j = 0; j < where.length; j++) {
            double at = (where[j] - low) / h;
            int i = (int) at;
            double f = at - i;
            density[j] = Math.pow(re[i] * (1 - f) + re[i + 1] * f, 2) + Math.pow(im[i] * (1 - f) + im[i + 1] * f, 2);
        }
        return density;
    }

    @Test
    void aSeparateMethodAgrees() {
        Potential v = natural(List.of(0.0, 1.0, 3.0, 3.5), List.of(0.0, 1.5, -1.0, 2.0, 0.3),
                List.of(0.0, 0.0, 0.0, -0.4));
        Motion motion = Motion.packet(v, 1.2, false, new Start(null, 3.0, false));
        for (double share : new double[] { 0.35, 0.6 }) {
            double t = share * motion.duration();
            double[] other = onAGrid(v, motion, 1.2, t, motion.x());
            Motion.Snapshot s = motion.at(t);
            double most = 0;
            double worst = 0;
            for (int i = 0; i < other.length; i++) {
                double density = s.re()[i] * s.re()[i] + s.im()[i] * s.im()[i];
                most = Math.max(most, density);
                worst = Math.max(worst, Math.abs(density - other[i]));
            }
            assertTrue(worst < 0.01 * most, "off by " + worst + " of " + most);
        }
    }

    @Test
    void aPacketInABoxComesBackTogether() {
        Potential box = Potential.box(Units.ELECTRON, 1);
        double e1 = box.kinetic() * Math.PI * Math.PI;
        Motion motion = Motion.packet(box, 100 * e1, false, new Start(0.3, 0.05, false));
        double back = 2 * Math.PI * Units.ELECTRON.hbar() / e1;
        assertEquals(Motion.Kind.INSIDE, motion.kind());
        assertTrue(motion.duration() >= back);
        Motion.Snapshot start = motion.at(0);
        Motion.Snapshot again = motion.at(back);
        for (int i = 0; i < start.re().length; i++) {
            assertEquals(start.re()[i], again.re()[i], 1e-6);
        }
        assertEquals(0.3, start.mean(), 1e-6);
        assertEquals(0.05, start.sigma(), 1e-6);
        // Halfway there it is whole too, but on the other side.
        assertEquals(0.7, motion.at(back / 2).mean(), 1e-6);
        assertTrue(motion.at(back * 0.13).sigma() > 0.2);
    }

    @Test
    void twoLevelsSwingAtTheirDifference() {
        Potential well = Potential.finiteWell(Units.NATURAL, 2, 10);
        List<Double> levels = Solver.energies(well, 10);
        Motion motion = Motion.mix(well, 1, levels);
        double period = 2 * Math.PI / (levels.get(1) - levels.get(0));
        assertEquals(period, motion.pace(), 1e-12);
        assertTrue(motion.at(0).mean() < -0.2);
        assertEquals(-motion.at(0).mean(), motion.at(period / 2).mean(), 1e-9);
        assertEquals(motion.at(0).mean(), motion.at(period).mean(), 1e-9);
        assertEquals(1, total(motion.at(0.3 * period)), 1e-9);
        assertEquals((levels.get(0) + levels.get(1)) / 2, motion.meanEnergy(), 1e-12);
        assertEquals((levels.get(1) - levels.get(0)) / 2, motion.energySpread(), 1e-12);
        assertEquals(2, motion.states());
    }

    @Test
    void oddPotentialsAreFollowedOrRefused() {
        Random random = new Random(9);
        int refused = 0;
        for (int trial = 0; trial < 80; trial++) {
            int n = 1 + random.nextInt(4);
            List<Double> edges = new ArrayList<>();
            List<Double> levels = new ArrayList<>();
            List<Double> deltas = new ArrayList<>();
            double size = Math.pow(10, random.nextInt(4) - 2);
            for (int i = 0; i <= n; i++) {
                levels.add(random.nextGaussian() * Math.pow(10, random.nextInt(4) - 2) / (size * size));
                if (i < n) {
                    edges.add((i + random.nextDouble() * 0.9) * size);
                    deltas.add(random.nextInt(3) == 0 ? random.nextGaussian() / size : 0.0);
                }
            }
            Potential v = new Potential(Units.NATURAL, 1, random.nextInt(3) == 0, n > 1 && random.nextInt(3) == 0,
                    edges, levels, deltas);
            double energy = v.lowest() + random.nextDouble() * 20 / (size * size);
            try {
                Motion motion = Motion.packet(v, energy, random.nextBoolean(), Start.AUTOMATIC);
                for (double share : new double[] { 0, 1 }) {
                    assertEquals(1, total(motion.at(share * motion.duration())), 1e-5, v + " at " + energy);
                }
            } catch (IllegalArgumentException e) {
                refused++;
            }
        }
        assertTrue(refused < 12, refused + " refused");
    }

    @Test
    void manyEdgesAreQuick() {
        Potential crystal = Potential.box(Units.NATURAL, 12).withWalls(false, false);
        for (int i = 1; i <= 38; i++) {
            crystal = crystal.withNewEdge(0.3 * i);
        }
        for (int i = 1; i < 40; i += 2) {
            crystal = crystal.withLevel(i, 8);
        }
        assertEquals(Potential.MAX_EDGES, crystal.size());
        Potential full = crystal;
        assertThrows(IllegalArgumentException.class, () -> full.withNewEdge(11.9));
        long start = System.nanoTime();
        Motion motion = Motion.packet(crystal, 6, false, Start.AUTOMATIC);
        long built = System.nanoTime();
        Motion.Snapshot s = motion.at(1);
        long drawn = System.nanoTime();
        assertEquals(1, total(s), 1e-6);
        assertTrue(built - start < 3e9 && drawn - built < 1e9);
    }

    @Test
    void impossibleStartsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Start(Double.NaN, null, false));
        assertThrows(IllegalArgumentException.class, () -> new Start(null, 0.0, false));
        assertThrows(IllegalArgumentException.class,
                () -> Motion.packet(Potential.box(Units.NATURAL, 1000), 1, false, new Start(500.0, 1e-3, false)));
    }
}

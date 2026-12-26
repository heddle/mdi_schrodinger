package edu.cnu.mdi.schrodinger.model;

import java.util.Map;
import java.util.TreeMap;

/**
 * The transmission at every energy in a range. It is the same from either side.
 *
 * <p>Resonances can be far narrower than any even spacing of points. Each one adds
 * a zero to the solution inside the potential, so counting the zeros finds them
 * all. More points are then added wherever the curve is steep.</p>
 *
 * @param energies     from low to high, closer together where the curve is steep
 * @param transmission the share that gets through at each
 */
public record Transmission(double[] energies, double[] transmission) {

    private static final int GRID = 400;
    private static final int MOST = 12000;

    private record Point(double transmission, double phase) {
    }

    /** Works out the curve, where the low end must not be below the threshold. */
    public static Transmission between(Potential v, double low, double high) {
        double from = low + 1e-9 * (high - low);
        if (v.leftWall() || v.rightWall()) {
            return new Transmission(new double[] { from, high }, new double[] { 0, 0 });
        }
        boolean fromRight = v.level(v.size()) < v.level(0);
        TreeMap<Double, Point> points = new TreeMap<>();
        double lastEnergy = from;
        int lastNodes = new March(v, from).nodes;
        points.put(from, point(v, from, fromRight));
        for (int i = 1; i <= GRID; i++) {
            double energy = i == GRID ? high : from + (high - from) * i / GRID;
            int nodes = new March(v, energy).nodes;
            for (int n = lastNodes; n < nodes; n++) {
                double resonance = whereZeroAppears(v, n, lastEnergy, energy);
                points.put(resonance, point(v, resonance, fromRight));
            }
            points.put(energy, point(v, energy, fromRight));
            lastEnergy = energy;
            lastNodes = nodes;
        }
        refine(v, points, fromRight);
        double[] energies = new double[points.size()];
        double[] values = new double[points.size()];
        int i = 0;
        for (Map.Entry<Double, Point> entry : points.entrySet()) {
            energies[i] = entry.getKey();
            values[i++] = entry.getValue().transmission();
        }
        return new Transmission(energies, values);
    }

    private static Point point(Potential v, double energy, boolean fromRight) {
        Beam beam = new Beam(v, energy, fromRight);
        return new Point(beam.transmission(), beam.phase());
    }

    /** The energy at which the number of zeros first goes above n. */
    private static double whereZeroAppears(Potential v, int n, double low, double high) {
        while (true) {
            double middle = low + (high - low) / 2;
            if (middle <= low || middle >= high) {
                return high;
            }
            if (new March(v, middle).nodes > n) {
                high = middle;
            } else {
                low = middle;
            }
        }
    }

    private static void refine(Potential v, TreeMap<Double, Point> points, boolean fromRight) {
        Map.Entry<Double, Point> left = points.firstEntry();
        while (true) {
            Map.Entry<Double, Point> right = points.higherEntry(left.getKey());
            if (right == null) {
                return;
            }
            double a = left.getKey();
            double b = right.getKey();
            double middle = a + (b - a) / 2;
            double turn = Math.abs(Math.IEEEremainder(right.getValue().phase() - left.getValue().phase(), 2 * Math.PI));
            boolean steep = Math.abs(right.getValue().transmission() - left.getValue().transmission()) > 0.03
                    || turn > 0.6;
            if (steep && middle > a && middle < b && points.size() < MOST) {
                points.put(middle, point(v, middle, fromRight));
            } else {
                left = right;
            }
        }
    }
}

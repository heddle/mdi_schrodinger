package edu.cnu.mdi.schrodinger.view;

import java.util.function.DoubleUnaryOperator;

import edu.cnu.mdi.schrodinger.model.Beam;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Solution;

/** Points along a wave, with a gap at each edge where it may jump. */
final class Sampler {

    private static final int POINTS = 1200;

    private final double[] x;
    private final double[] y;
    private int count;

    private Sampler(int size) {
        x = new double[size];
        y = new double[size];
    }

    private void add(double px, double py) {
        x[count] = px;
        y[count++] = py;
    }

    static double[][] wave(Solution wave, double low, double high) {
        Potential v = wave.potential();
        return sample(v, low, high, wave::at, i -> wave.atEdge(i), i -> wave.atEdge(i), false);
    }

    static double[][] density(Solution wave, double low, double high) {
        double[][] points = wave(wave, low, high);
        for (int i = 0; i < points[1].length; i++) {
            points[1][i] *= points[1][i];
        }
        return points;
    }

    static double[][] density(Beam beam, double low, double high) {
        double[][] points = density(beam.real(), low, high);
        double[][] other = density(beam.imaginary(), low, high);
        for (int i = 0; i < points[1].length; i++) {
            points[1][i] += other[1][i];
        }
        return points;
    }

    static double[][] slope(Solution wave, double low, double high) {
        return sample(wave.potential(), low, high, wave::slopeAt, wave::slopeBefore, wave::slopeAfter, true);
    }

    private interface AtEdge {
        double value(int edge);
    }

    private static double[][] sample(Potential v, double low, double high, DoubleUnaryOperator value,
            AtEdge before, AtEdge after, boolean gaps) {
        Sampler s = new Sampler(POINTS + 1 + 3 * v.size());
        int edge = 0;
        for (int i = 0; i <= POINTS; i++) {
            double x = low + (high - low) * i / POINTS;
            while (edge < v.size() && v.edge(edge) <= x) {
                if (v.edge(edge) >= low) {
                    s.add(v.edge(edge), before.value(edge));
                    if (gaps && Math.abs(after.value(edge) - before.value(edge)) > 1e-9 * (1
                            + Math.abs(before.value(edge)))) {
                        s.add(v.edge(edge), Double.NaN);
                    }
                    s.add(v.edge(edge), after.value(edge));
                }
                edge++;
            }
            double y = value.applyAsDouble(x);
            s.add(x, Double.isNaN(y) ? 0 : y);
        }
        return new double[][] { java.util.Arrays.copyOf(s.x, s.count), java.util.Arrays.copyOf(s.y, s.count) };
    }
}

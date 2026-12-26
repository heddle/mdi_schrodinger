package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * A solution of the Schrodinger equation at one energy, known exactly
 * everywhere from its values at the edges.
 */
public final class Wave implements Solution {

    /** Points and weights of ten-point Gauss-Legendre integration, positive half. */
    static final double[][] GAUSS = {
            { 0.1488743389816312, 0.2955242247147529 }, { 0.4333953941292472, 0.2692667193099963 },
            { 0.6794095682990244, 0.2190863625159820 }, { 0.8650633666889845, 0.1494513491505806 },
            { 0.9739065285171717, 0.0666713443086881 } };

    private final Potential v;
    private final double energy;
    private final boolean bound;
    private final double[] psi;
    private final double[] before;
    private final double[] after;

    private Wave(Potential v, double energy, boolean bound, double[] psi, double[] before, double[] after) {
        this.v = v;
        this.energy = energy;
        this.bound = bound;
        this.psi = psi;
        this.before = before;
        this.after = after;
        double total = 0;
        for (int region = 0; region <= v.size(); region++) {
            if (bound || region < v.size()) {
                total += integral(region, x -> 1, false);
            }
        }
        double scale = 1 / Math.sqrt(total);
        for (int i = 0; i < psi.length; i++) {
            psi[i] *= scale;
            before[i] *= scale;
            after[i] *= scale;
        }
    }

    static Wave trial(Potential v, double energy) {
        if (energy > v.threshold()) {
            throw new IllegalArgumentException("The energy is above the threshold.");
        }
        March left = new March(v, energy);
        int n = v.size();
        double[][] values = scaled(left, 0, n, max(left.log));
        return new Wave(v, energy, false, values[0], values[1], values[2]);
    }

    static Wave bound(Potential v, int n, double energy) {
        March left = new March(v, energy);
        return v.isSymmetric() ? symmetric(v, n, energy, left) : matched(v, energy, left);
    }

    /**
     * Follows the solution to the middle and mirrors it. With two deep wells
     * far apart, the energies of a pair can be too close to tell apart, but one
     * state is still even and the other odd.
     */
    private static Wave symmetric(Potential v, int n, double energy, March left) {
        int size = v.size();
        int half = size / 2;
        int parity = n % 2 == 0 ? 1 : -1;
        double top = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < (size + 1) / 2; i++) {
            top = Math.max(top, left.log[i]);
        }
        double[][] values = scaled(left, 0, (size + 1) / 2, top);
        for (int i = 0; i < half; i++) {
            int j = size - 1 - i;
            values[0][j] = parity * values[0][i];
            values[1][j] = -parity * values[2][i];
            values[2][j] = -parity * values[1][i];
        }
        if (size % 2 != 0) {
            if (parity > 0) {
                values[2][half] = -values[1][half];
            } else {
                values[0][half] = 0;
                values[2][half] = values[1][half];
            }
        }
        return new Wave(v, energy, true, values[0], values[1], values[2]);
    }

    /**
     * Joins the solution from the left to the one from the right at the edge
     * where both are largest. Each is accurate only while it grows, and that is
     * where rounding in the energy matters least.
     */
    private static Wave matched(Potential v, double energy, March left) {
        Potential mirror = v.mirrored();
        March right = new March(mirror, energy);
        int n = v.size();
        double length = Math.max(v.span(), Potential.CLOSEST);
        int join = 0;
        double best = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            int j = n - 1 - i;
            double size = left.log[i] + Math.log(Math.hypot(left.psi[i], length * slope(left, i, v)))
                    + right.log[j] + Math.log(Math.hypot(right.psi[j], length * slope(right, j, mirror)));
            if (size > best) {
                best = size;
                join = i;
            }
        }
        double[][] values = scaled(left, 0, join + 1, left.log[join]);
        double[][] other = scaled(right, 0, n - join, right.log[n - 1 - join]);
        int j = n - 1 - join;
        // The slopes on the right side of the joining edge. At a wall the inner slope is the one to match.
        boolean lastWall = join == n - 1 && v.rightWall();
        double y = values[0][join];
        double s = length * (lastWall ? values[1][join] : values[2][join]);
        double y2 = other[0][j];
        double s2 = -length * (lastWall ? other[2][j] : other[1][j]);
        double ratio = (y * y2 + s * s2) / (y2 * y2 + s2 * s2);
        for (int i = join; i < n; i++) {
            int m = n - 1 - i;
            if (i > join) {
                values[0][i] = ratio * other[0][m];
                values[1][i] = -ratio * other[2][m];
            }
            if (i > join || !lastWall) {
                values[2][i] = -ratio * other[1][m];
            }
        }
        return new Wave(v, energy, true, values[0], values[1], values[2]);
    }

    /** A slope at an edge that is not the zero outside a wall. */
    private static double slope(March march, int i, Potential v) {
        return i == 0 && v.leftWall() ? march.after[i] : march.before[i];
    }

    private static double max(double[] values) {
        double max = Double.NEGATIVE_INFINITY;
        for (double value : values) {
            max = Math.max(max, value);
        }
        return max;
    }

    private static double[][] scaled(March march, int from, int to, double top) {
        double[][] values = new double[3][march.psi.length];
        for (int i = from; i < to; i++) {
            double scale = Math.exp(march.log[i] - top);
            values[0][i] = march.psi[i] * scale;
            values[1][i] = march.before[i] * scale;
            values[2][i] = march.after[i] * scale;
        }
        return values;
    }

    @Override
    public Potential potential() {
        return v;
    }

    @Override
    public double energy() {
        return energy;
    }

    /** Whether this is a bound state, not a trial that may grow without limit on the right. */
    public boolean isBound() {
        return bound;
    }

    @Override
    public double at(double x) {
        return inRegion(v.regionAt(x), x, false);
    }

    @Override
    public double slopeAt(double x) {
        return inRegion(v.regionAt(x), x, true);
    }

    @Override
    public double atEdge(int i) {
        return psi[i];
    }

    @Override
    public double slopeBefore(int i) {
        return before[i];
    }

    @Override
    public double slopeAfter(int i) {
        return after[i];
    }

    private double wavenumber(int region) {
        return Math.sqrt(Math.abs(energy - v.level(region)) / v.kinetic());
    }

    /** The wavefunction or its slope at a place in a region, or on either edge of it. */
    double inRegion(int region, double x, boolean slope) {
        int n = v.size();
        if (v.level(region) == Double.POSITIVE_INFINITY) {
            return 0;
        }
        double k = wavenumber(region);
        if (region == 0) {
            double y = psi[0] * Math.exp(k * (x - v.edge(0)));
            return slope ? k * y : y;
        }
        double s = x - v.edge(region - 1);
        double y0 = psi[region - 1];
        double s0 = after[region - 1];
        if (region == n) {
            if (bound) {
                double y = y0 * Math.exp(-k * s);
                return slope ? -k * y : y;
            }
            return slope ? y0 * k * Math.sinh(k * s) + s0 * Math.cosh(k * s)
                    : y0 * Math.cosh(k * s) + s0 * sinhOver(k, s);
        }
        return between(k, energy >= v.level(region), v.edge(region) - v.edge(region - 1), s, y0, s0, psi[region],
                slope);
    }

    /**
     * A solution or its slope inside a region with an edge on either side.
     *
     * @param k     the wavenumber, or the rate of decay
     * @param above whether the energy is at or above the potential
     * @param w     the width of the region
     * @param s     how far from its left edge
     * @param y0    the solution at the left edge
     * @param s0    its slope there
     * @param y1    the solution at the right edge
     * @param slope whether the slope is wanted
     */
    static double between(double k, boolean above, double w, double s, double y0, double s0, double y1,
            boolean slope) {
        if (above) {
            return slope ? s0 * Math.cos(k * s) - k * y0 * Math.sin(k * s)
                    : y0 * Math.cos(k * s) + (k == 0 ? s0 * s : s0 * Math.sin(k * s) / k);
        }
        if (k * w < 1) {
            return slope ? y0 * k * Math.sinh(k * s) + s0 * Math.cosh(k * s)
                    : y0 * Math.cosh(k * s) + s0 * sinhOver(k, s);
        }
        // From both ends, because following a decaying wave from one end magnifies its rounding.
        double t = w - s;
        double whole = -Math.expm1(-2 * k * w);
        double fromLeft = y0 * Math.exp(-k * s) / whole;
        double fromRight = y1 * Math.exp(-k * t) / whole;
        double a = Math.exp(-2 * k * t);
        double b = Math.exp(-2 * k * s);
        return slope ? k * (fromRight * (1 + b) - fromLeft * (1 + a)) : fromLeft * (1 - a) + fromRight * (1 - b);
    }

    private static double sinhOver(double k, double s) {
        return k == 0 ? s : Math.sinh(k * s) / k;
    }

    /** Integrates a weight times the square of the wavefunction, or of its slope, over a region. */
    private double integral(int region, DoubleUnaryOperator weight, boolean slope) {
        double level = v.level(region);
        if (level == Double.POSITIVE_INFINITY) {
            return 0;
        }
        double k = wavenumber(region);
        double from;
        double to;
        if (region == 0) {
            to = v.edge(0);
            from = to - tail(k);
        } else if (region == v.size()) {
            from = v.edge(region - 1);
            to = from + tail(k);
        } else {
            from = v.edge(region - 1);
            to = v.edge(region);
        }
        int panels = (int) Math.min(2000, 1 + Math.ceil(k * (to - from)));
        double half = (to - from) / panels / 2;
        double sum = 0;
        for (int p = 0; p < panels; p++) {
            double middle = from + (2 * p + 1) * half;
            for (double[] point : GAUSS) {
                for (int side = -1; side <= 1; side += 2) {
                    double x = middle + side * half * point[0];
                    double y = inRegion(region, x, slope);
                    sum += point[1] * weight.applyAsDouble(x) * y * y;
                }
            }
        }
        return sum * half;
    }

    /** How far out a tail matters. */
    private double tail(double k) {
        return 22 / Math.max(k, 1e-9);
    }

    /** The probability of being in a region. */
    public double probability(int region) {
        return integral(region, x -> 1, false);
    }

    /** What measurements on this state give on average. Only for a bound state. */
    public Averages averages() {
        if (!bound) {
            throw new IllegalStateException("Only a bound state has averages.");
        }
        double x1 = 0;
        double slopes = 0;
        double potential = 0;
        double forbidden = 0;
        List<Double> shares = new ArrayList<>();
        for (int region = 0; region <= v.size(); region++) {
            double share = probability(region);
            shares.add(share);
            if (share > 0 || v.level(region) != Double.POSITIVE_INFINITY) {
                x1 += integral(region, x -> x, false);
                slopes += integral(region, x -> 1, true);
                potential += share * v.level(region);
                if (energy < v.level(region)) {
                    forbidden += share;
                }
            }
        }
        for (int i = 0; i < v.size(); i++) {
            potential += v.delta(i) * psi[i] * psi[i];
        }
        double mean = x1;
        double spread = 0;
        for (int region = 0; region <= v.size(); region++) {
            spread += integral(region, x -> (x - mean) * (x - mean), false);
        }
        return new Averages(mean, Math.sqrt(spread), Math.sqrt(slopes), v.kinetic() * slopes, potential,
                forbidden, List.copyOf(shares));
    }

    /**
     * What measurements on a bound state give on average.
     *
     * @param x         the mean position
     * @param sigmaX    the uncertainty in position
     * @param sigmaK    the uncertainty in momentum over h-bar. The mean momentum is zero.
     * @param kinetic   the mean kinetic energy
     * @param potential the mean potential energy, delta functions included
     * @param forbidden the probability of being where the potential is above the energy
     * @param regions   the probability of being in each region
     */
    public record Averages(double x, double sigmaX, double sigmaK, double kinetic, double potential,
            double forbidden, List<Double> regions) {

        /** The product of the uncertainties in units of h-bar, never below 1/2. */
        public double uncertaintyProduct() {
            return sigmaX * sigmaK;
        }
    }
}

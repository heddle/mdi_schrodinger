package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.List;

/**
 * The energy bands of a potential that repeats without end. From one copy to the
 * next, a wave there only turns its phase by k times the distance. That works at
 * energies where half the trace of the matrix that carries a solution across one
 * copy is between -1 and 1, and is then the cosine of that phase.
 */
public final class Bands {

    private static final int POINTS = 80;

    /**
     * One copy of what is repeated, and the distance to the next one.
     *
     * @param potential one copy. What fills the space to the next one is its level on the right.
     */
    public record Cell(Potential potential, double period) {
    }

    /**
     * One band.
     *
     * @param low      its lowest energy
     * @param high     its highest energy
     * @param lowMass  the effective mass at the bottom, as a multiple of the true one, or NaN if there is no gap below
     * @param highMass the size of the effective mass at the top, where it is negative, or NaN if there is no gap above
     * @param k        wavenumbers from 0 to pi over the period, or the other way around
     * @param energy   the energy at each
     */
    public record Band(double low, double high, double lowMass, double highMass, double[] k, double[] energy) {
    }

    private final Potential v;
    private final double period;
    private final List<Band> bands = new ArrayList<>();

    /**
     * Works out what a study repeats: one well of a smooth row, the part that already repeats in a row of
     * steps, or else the whole potential.
     *
     * @throws IllegalArgumentException with the reason, if it cannot be repeated
     */
    public static Cell cell(Study study) {
        Potential v = study.potential();
        Double given = study.crystal() == null ? null : study.crystal().period();
        if (study.shape() != null && study.shape().kind() == Shape.Kind.ROW) {
            return new Cell(study.shape().oneWell().potential(v.units(), v.mass()), study.shape().values().get(1));
        }
        if (v.leftWall() || v.rightWall()) {
            throw new IllegalArgumentException("Nothing can pass a wall from one copy to the next, so there are no bands.");
        }
        int n = v.size();
        if (v.level(0) != v.level(n)) {
            throw new IllegalArgumentException("V must be the same far left and far right to repeat it.");
        }
        if (given != null) {
            if (given < v.span()) {
                throw new IllegalArgumentException("The copies would overlap. They must be at least "
                        + (float) v.span() + " apart.");
            }
            return new Cell(v, given);
        }
        if (v.isSmooth()) {
            return new Cell(v, v.span());
        }
        for (int m = 1; m <= n / 2; m++) {
            if (repeats(v, m)) {
                return new Cell(new Potential(v.units(), v.mass(), false, false, v.edges().subList(0, m),
                        v.levels().subList(0, m + 1), v.deltas().subList(0, m)), v.edge(m) - v.edge(0));
            }
        }
        double pull = v.deltas().stream().mapToDouble(Math::abs).max().orElse(0);
        return new Cell(v, v.span() > 0 ? 2 * v.span() : pull > 0 ? 4 * v.kinetic() / pull : 1);
    }

    /** Whether the potential is already a row of copies with this many edges each. */
    private static boolean repeats(Potential v, int m) {
        int n = v.size();
        double period = v.edge(m) - v.edge(0);
        if (n % m != 0 || v.level(m) != v.level(0)) {
            return false;
        }
        for (int i = 0; i + m < n; i++) {
            if (Math.abs(v.edge(i + m) - v.edge(i) - period) > 1e-9 * v.span() || v.delta(i + m) != v.delta(i)
                    || v.level(i + m) != v.level(i)) {
                return false;
            }
        }
        return true;
    }

    /** Finds the lowest bands. Each is found by halving intervals that must hold its ends, so none is missed. */
    public Bands(Cell cell, int most) {
        v = cell.potential();
        period = cell.period();
        double pull = v.deltas().stream().mapToDouble(d -> Math.max(-d, 0)).sum();
        double bottom = v.lowest() - pull / period - pull * pull / v.kinetic();
        bottom -= 1e-9 * (Math.abs(bottom) + v.kinetic() / (period * period));
        // With a wall at either end of one copy, there is one level in every gap.
        List<Double> dividers = Solver.energies(walled(), most);
        double from = bottom;
        for (int n = 0; n < most; n++) {
            double to = dividers.get(n);
            int sign = n % 2 == 0 ? 1 : -1;
            double low = whereItFalls(from, to, sign, 1);
            double high = Math.max(low, whereItFalls(low, to, sign, -1));
            bands.add(band(low, high, sign));
            from = to;
        }
    }

    private Potential walled() {
        int n = v.size();
        double end = v.edge(0) + period;
        List<Double> edges = new ArrayList<>(v.edges());
        List<Double> levels = new ArrayList<>(v.levels());
        List<Double> deltas = new ArrayList<>(v.deltas());
        if (end - v.edge(n - 1) >= Potential.CLOSEST || n == 1) {
            edges.add(end);
            levels.add(0.0);
            deltas.add(0.0);
        }
        return new Potential(v.units(), v.mass(), true, true, edges, levels, deltas);
    }

    /** The energy at which the half trace, times the sign, falls below a value. */
    private double whereItFalls(double low, double high, int sign, double value) {
        while (true) {
            double middle = low + (high - low) / 2;
            if (middle <= low || middle >= high) {
                return high;
            }
            if (sign * halfTrace(middle) >= value) {
                low = middle;
            } else {
                high = middle;
            }
        }
    }

    private Band band(double low, double high, int sign) {
        double[] k = new double[POINTS + 1];
        double[] energy = new double[POINTS + 1];
        for (int i = 0; i <= POINTS; i++) {
            // Closer together at the ends, where the curve is flat.
            energy[i] = i == POINTS ? high : low + (high - low) * (1 - Math.cos(Math.PI * i / POINTS)) / 2;
            k[i] = i == 0 || i == POINTS ? ((sign > 0) == (i == 0) ? 0 : Math.PI / period) : wavenumber(energy[i]);
        }
        return new Band(low, high, mass(low, high - low), mass(high, low - high), k, energy);
    }

    /** From the slope of the half trace at the end of a band, where the energy goes with the square of k. */
    private double mass(double end, double width) {
        double step = 1e-4 * width;
        if (Math.abs(step) < 1e-10 * Math.max(Math.abs(end), v.kinetic() / (period * period))) {
            return Double.NaN;
        }
        double slope = Math.abs((halfTrace(end + step) - halfTrace(end)) / step);
        double mass = 2 * v.kinetic() * slope / (period * period);
        // Where two bands touch the slope is zero, and there is no such mass.
        return mass < 1e-3 ? Double.NaN : mass;
    }

    private double wavenumber(double energy) {
        return Math.acos(Math.max(-1, Math.min(1, halfTrace(energy)))) / period;
    }

    /** Half the trace of the matrix that carries a solution and its slope across one copy. */
    double halfTrace(double energy) {
        double c = v.kinetic();
        int n = v.size();
        double[] y = { 1, 0 };
        double[] s = { 0, 1 };
        double log = 0;
        for (int i = 0; i < n; i++) {
            double w = i < n - 1 ? v.edge(i + 1) - v.edge(i) : v.edge(0) + period - v.edge(n - 1);
            double q = (energy - v.level(i + 1)) / c;
            double k = Math.sqrt(Math.abs(q));
            double shrink = q < 0 ? Math.exp(-2 * k * w) : 0;
            double cos = q > 0 ? Math.cos(k * w) : q < 0 ? (1 + shrink) / 2 : 1;
            double sin = q > 0 ? Math.sin(k * w) / k : q < 0 ? -Math.expm1(-2 * k * w) / 2 / k : w;
            log += q < 0 ? k * w : 0;
            double size = 0;
            for (int part = 0; part < 2; part++) {
                double slope = s[part] + v.delta(i) / c * y[part];
                double value = y[part];
                y[part] = cos * value + sin * slope;
                s[part] = cos * slope - q * sin * value;
                size = Math.max(size, Math.max(Math.abs(y[part]), Math.abs(s[part])));
            }
            for (int part = 0; part < 2; part++) {
                y[part] /= size;
                s[part] /= size;
            }
            log += Math.log(size);
        }
        return (y[0] + s[1]) / 2 * Math.exp(Math.min(log, 700));
    }

    public List<Band> bands() {
        return List.copyOf(bands);
    }

    public double period() {
        return period;
    }

    public Potential potential() {
        return v;
    }

    /** The number of the band that holds an energy, from 1, or 0 if it is in a gap or not in a band found here. */
    public int bandAt(double energy) {
        for (int i = 0; i < bands.size(); i++) {
            if (energy >= bands.get(i).low() && energy <= bands.get(i).high()) {
                return i + 1;
            }
        }
        return 0;
    }

    /** The wavenumber at an energy in a band, from 0 to pi over the period. */
    public double kAt(double energy) {
        return wavenumber(energy);
    }
}

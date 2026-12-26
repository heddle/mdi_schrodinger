package edu.cnu.mdi.schrodinger.model;

/**
 * A scattering state: a wave of height 1 comes in from one side, and part of it
 * goes through while the rest is thrown back. It is exact in each region and
 * matched at the edges.
 *
 * <p>It is followed from the side it leaves by, back to the side it comes from.
 * In a barrier it grows that way, so rounding does no harm.</p>
 */
public final class Beam {

    private final Potential v;
    private final double energy;
    private final boolean fromRight;
    private final double transmission;
    private final double reflection;
    private final double phase;
    /** At each edge, the real parts and then the imaginary parts. */
    private final double[][] psi;
    private final double[][] before;
    private final double[][] after;

    /**
     * @param v         the potential
     * @param energy    the energy, which must be above the potential on the side the wave comes from
     * @param fromRight whether it comes from the right
     */
    public Beam(Potential v, double energy, boolean fromRight) {
        if (!canEnter(v, energy, fromRight)) {
            throw new IllegalArgumentException("Nothing can come in from that side at this energy.");
        }
        this.v = v;
        this.energy = energy;
        this.fromRight = fromRight;
        // Worked out for a wave from the left. One from the right is its mirror image.
        Potential u = fromRight ? v.mirrored() : v;
        int n = u.size();
        double c = u.kinetic();
        double[][] y = new double[2][n];
        double[][] left = new double[2][n];
        double[][] right = new double[2][n];
        double[] log = new double[n];

        boolean open = energy > u.level(n);
        double out = open ? Math.sqrt((energy - u.level(n)) / c) : 0;
        if (open) {
            y[0][n - 1] = 1;
            right[1][n - 1] = out;
        } else if (!u.rightWall()) {
            y[0][n - 1] = 1;
            right[0][n - 1] = -Math.sqrt((u.level(n) - energy) / c);
        } else {
            left[0][n - 1] = -1;
        }
        for (int part = 0; part < 2; part++) {
            if (!u.rightWall()) {
                left[part][n - 1] = right[part][n - 1] - u.delta(n - 1) / c * y[part][n - 1];
            }
        }
        for (int i = n - 2; i >= 0; i--) {
            double w = u.edge(i + 1) - u.edge(i);
            double q = (energy - u.level(i + 1)) / c;
            double k = Math.sqrt(Math.abs(q));
            boolean thick = q < 0 && k * w > 1;
            double size = 0;
            for (int part = 0; part < 2; part++) {
                double y1 = y[part][i + 1];
                double s1 = left[part][i + 1];
                double y0;
                double s0;
                if (thick) {
                    double growing = (y1 - s1 / k) / 2;
                    double falling = (y1 + s1 / k) / 2 * Math.exp(-2 * k * w);
                    y0 = growing + falling;
                    s0 = -k * (growing - falling);
                } else {
                    double cos = q > 0 ? Math.cos(k * w) : Math.cosh(k * w);
                    double sin = q > 0 ? Math.sin(k * w) / k : q < 0 ? Math.sinh(k * w) / k : w;
                    y0 = cos * y1 - sin * s1;
                    s0 = cos * s1 + q * sin * y1;
                }
                y[part][i] = y0;
                right[part][i] = s0;
                left[part][i] = s0 - u.delta(i) / c * y0;
                size = Math.max(size, Math.max(Math.abs(y0), Math.abs(left[part][i])));
            }
            for (int part = 0; part < 2; part++) {
                y[part][i] /= size;
                left[part][i] /= size;
                right[part][i] /= size;
            }
            log[i] = log[i + 1] + (thick ? k * w : 0) + Math.log(size);
        }

        // At the first edge the wave is a exp(ikx) coming in and b exp(-ikx) going back.
        double k = Math.sqrt((energy - u.level(0)) / c);
        double aReal = (y[0][0] + left[1][0] / k) / 2;
        double aImaginary = (y[1][0] - left[0][0] / k) / 2;
        double bReal = (y[0][0] - left[1][0] / k) / 2;
        double bImaginary = (y[1][0] + left[0][0] / k) / 2;
        double a2 = aReal * aReal + aImaginary * aImaginary;
        transmission = open ? Math.min(1, out / k / a2 * Math.exp(-2 * log[0])) : 0;
        reflection = open ? Math.min(1, (bReal * bReal + bImaginary * bImaginary) / a2) : 1;
        phase = Math.atan2(aImaginary, aReal);

        psi = new double[2][n];
        before = new double[2][n];
        after = new double[2][n];
        for (int i = 0; i < n; i++) {
            double scale = Math.exp(log[i] - log[0]) / a2;
            int j = fromRight ? n - 1 - i : i;
            divide(psi, j, y, i, aReal, aImaginary, scale);
            divide(fromRight ? after : before, j, left, i, aReal, aImaginary, fromRight ? -scale : scale);
            divide(fromRight ? before : after, j, right, i, aReal, aImaginary, fromRight ? -scale : scale);
        }
    }

    /** Divides by the incoming amplitude, whose square is already in the scale. */
    private static void divide(double[][] to, int j, double[][] from, int i, double re, double im, double scale) {
        to[0][j] = (from[0][i] * re + from[1][i] * im) * scale;
        to[1][j] = (from[1][i] * re - from[0][i] * im) * scale;
    }

    /** Whether a wave with this energy can come in from a side. */
    public static boolean canEnter(Potential v, double energy, boolean fromRight) {
        return energy > v.level(fromRight ? v.size() : 0);
    }

    public Potential potential() {
        return v;
    }

    public double energy() {
        return energy;
    }

    public boolean fromRight() {
        return fromRight;
    }

    /** The share of the particles that get through. */
    public double transmission() {
        return transmission;
    }

    /** The share of the particles that are thrown back. */
    public double reflection() {
        return reflection;
    }

    /** The phase that the incoming wave has for a transmitted one of phase 0. It turns by half a circle at a resonance. */
    double phase() {
        return phase;
    }

    /** The real part, which solves the equation by itself. */
    public Solution real() {
        return new Part(0);
    }

    /** The imaginary part, which solves the equation by itself. */
    public Solution imaginary() {
        return new Part(1);
    }

    private final class Part implements Solution {

        private final int part;

        Part(int part) {
            this.part = part;
        }

        @Override
        public Potential potential() {
            return v;
        }

        @Override
        public double energy() {
            return energy;
        }

        @Override
        public double at(double x) {
            return value(v.regionAt(x), x, false);
        }

        @Override
        public double slopeAt(double x) {
            return value(v.regionAt(x), x, true);
        }

        @Override
        public double atEdge(int i) {
            return psi[part][i];
        }

        @Override
        public double slopeBefore(int i) {
            return before[part][i];
        }

        @Override
        public double slopeAfter(int i) {
            return after[part][i];
        }

        private double value(int region, double x, boolean slope) {
            int n = v.size();
            double level = v.level(region);
            if (level == Double.POSITIVE_INFINITY) {
                return 0;
            }
            double k = Math.sqrt(Math.abs(energy - level) / v.kinetic());
            if (region > 0 && region < n) {
                return Wave.between(k, energy >= level, v.edge(region) - v.edge(region - 1), x - v.edge(region - 1),
                        psi[part][region - 1], after[part][region - 1], psi[part][region], slope);
            }
            int edge = region == 0 ? 0 : n - 1;
            double s = x - v.edge(edge);
            double y0 = psi[part][edge];
            if (energy <= level) {
                double y = y0 * Math.exp(-k * Math.abs(s));
                return slope ? (region == 0 ? k : -k) * y : y;
            }
            double s0 = region == 0 ? before[part][edge] : after[part][edge];
            return slope ? s0 * Math.cos(k * s) - k * y0 * Math.sin(k * s)
                    : y0 * Math.cos(k * s) + s0 * Math.sin(k * s) / k;
        }
    }
}

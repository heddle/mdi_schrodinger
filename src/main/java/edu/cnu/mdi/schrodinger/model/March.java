package edu.cnu.mdi.schrodinger.model;

/**
 * The solution at one energy that dies away to the left, or is zero at a left
 * wall, followed to the right through every region. It is exact in each region
 * and matched at the edges. At most energies it grows without limit on the far
 * side. Where it does not, the energy is a level.
 *
 * <p>At edge i the true values are the ones here times exp(log[i]), which keeps
 * thick barriers from overflowing.</p>
 */
final class March {

    /** The wavefunction at each edge. */
    final double[] psi;
    /** Its slope just left of each edge. */
    final double[] before;
    /** Its slope just right of each edge. */
    final double[] after;
    final double[] log;
    /** The number of zeros, not counting walls: the number of levels below this energy. */
    final int nodes;

    March(Potential v, double energy) {
        int n = v.size();
        double c = v.kinetic();
        psi = new double[n];
        before = new double[n];
        after = new double[n];
        log = new double[n];
        int zeros = 0;

        if (v.leftWall()) {
            after[0] = 1;
        } else {
            psi[0] = 1;
            before[0] = Math.sqrt(Math.max(0, v.level(0) - energy) / c);
            after[0] = before[0] + v.delta(0) / c;
        }
        for (int i = 1; i < n; i++) {
            double w = v.edge(i) - v.edge(i - 1);
            double q = (energy - v.level(i)) / c;
            double y = psi[i - 1];
            double s = after[i - 1];
            double grown = 0;
            double k = Math.sqrt(Math.abs(q));
            if (q < 0 && k * w > 1) {
                // The growing and falling parts are kept apart, because mixing them loses the smaller one.
                double growing = (y + s / k) / 2;
                double falling = (y - s / k) / 2;
                if (growing == 0) {
                    grown = -k * w;
                    psi[i] = falling;
                    before[i] = -k * falling;
                } else {
                    grown = k * w;
                    falling *= Math.exp(-2 * grown);
                    psi[i] = growing + falling;
                    before[i] = k * (growing - falling);
                }
            } else {
                double cos = q > 0 ? Math.cos(k * w) : Math.cosh(k * w);
                double sin = q > 0 ? Math.sin(k * w) / k : q < 0 ? Math.sinh(k * w) / k : w;
                psi[i] = cos * y + sin * s;
                before[i] = cos * s - q * sin * y;
            }
            zeros += zerosBetween(q, w, y, s, psi[i], before[i]);
            double size = Math.max(Math.abs(psi[i]), Math.abs(before[i]));
            psi[i] /= size;
            before[i] /= size;
            log[i] = log[i - 1] + grown + Math.log(size);
            after[i] = v.isWall(i) ? 0 : before[i] + v.delta(i) / c * psi[i];
        }
        if (!v.rightWall()) {
            // Beyond the last edge the growing part wins, and it may have the other sign.
            double k = Math.sqrt(Math.max(0, v.level(n) - energy) / c);
            double growing = after[n - 1] + k * psi[n - 1];
            if (sign(psi[n - 1], after[n - 1]) * growing < 0) {
                zeros++;
            }
        }
        nodes = zeros;
    }

    /** The sign of a value, or the one it is about to have if it is zero. */
    private static double sign(double y, double slope) {
        return Math.signum(y != 0 ? y : slope);
    }

    /**
     * The zeros after the start of a region, up to and including its end. The
     * phase gives the number, and the signs at the ends settle any doubt about
     * a zero close to an edge.
     */
    private static int zerosBetween(double q, double w, double y0, double s0, double y1, double s1) {
        boolean flips = sign(y0, s0) * sign(y1, s1) < 0;
        if (q <= 0) {
            return flips ? 1 : 0;
        }
        double k = Math.sqrt(q);
        double phase = Math.atan2(k * y0, s0);
        if (phase < 0) {
            phase += Math.PI;
        }
        if (phase >= Math.PI) {
            phase = 0;
        }
        double turns = (phase + k * w) / Math.PI;
        int whole = (int) Math.floor(turns);
        if ((whole % 2 != 0) == flips) {
            return whole;
        }
        return Math.max(flips ? 1 : 0, turns - whole < 0.5 ? whole - 1 : whole + 1);
    }
}

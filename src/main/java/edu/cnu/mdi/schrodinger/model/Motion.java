package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A wave that moves. It is a sum of exact states, each of which only turns its
 * phase, so it is right at any time without stepping there.
 *
 * <p>A particle that can escape has no separate states to add up. It is given
 * walls so far away that nothing gets back from them while it is watched.</p>
 */
public final class Motion {

    /** More states than this would be slow to draw. */
    static final int MOST_STATES = 1000;
    private static final int POINTS = 700;
    /** The number of steps, roughly, for the x axis. */
    public static final int VIEW_STEPS = 10;

    /** How the wave is described over time. */
    public enum Kind {
        /** A packet that comes from outside and meets the potential. */
        PASSING,
        /** A wave that starts inside. */
        INSIDE
    }

    /**
     * The wave at one time.
     *
     * @param re     the real part at each of {@link Motion#x()}
     * @param im     the imaginary part there
     * @param left   the probability of being left of the first edge
     * @param inside the probability of being between the first and last edges
     * @param right  the probability of being right of the last edge
     * @param mean   the mean position
     * @param sigma  the uncertainty in position
     */
    public record Snapshot(double[] re, double[] im, double left, double inside, double right, double mean,
            double sigma) {
    }

    /** What the wave is made of, before the walls are placed. */
    private record Plan(double center, double width, double k, double low, double high, double duration, double pace) {
    }

    private final Potential v;
    private final Kind kind;
    private final double low;
    private final double high;
    private final double duration;
    private final double pace;
    private final double center;
    private final double width;
    private double through = Double.NaN;

    private final double[] energies;
    private final double[] re;
    private final double[] im;
    private final double[] x;
    private final double[][] shape;
    /** Points and weights to integrate with over all space, with the states there. */
    private double[] nodes;
    private double[] weights;
    private int firstInside;
    private int firstRight;
    private final double[][] atNodes;

    /**
     * A packet with a bell shape. One that starts outside always sets off toward the potential.
     *
     * @param energy    its energy: the kinetic energy it moves with, plus the potential where it starts
     * @param right     whether it comes from the right and moves to the left
     * @param start     where it starts and how wide it is
     */
    public static Motion packet(Potential v, double energy, boolean right, Start start) {
        Potential u = v;
        Double given = start.center();
        boolean fromRight = given != null && !v.rightWall() && given > v.edge(v.size() - 1)
                || right && !(given != null && !v.leftWall() && given < v.edge(0));
        boolean passes = energy > v.level(fromRight ? v.size() : 0);
        Plan plan = plan(v, energy, fromRight, start, passes);
        // All but a hundred-thousandth of it at the start, which decides the energies it is made of.
        int from = v.regionAt(plan.center - 4.5 * plan.width);
        int to = v.regionAt(plan.center + 4.5 * plan.width);
        double floor = Double.POSITIVE_INFINITY;
        double top = Double.NEGATIVE_INFINITY;
        for (int region = from; region <= to; region++) {
            if (v.level(region) != Double.POSITIVE_INFINITY) {
                floor = Math.min(floor, v.level(region));
                top = Math.max(top, v.level(region));
            }
        }
        double c = v.kinetic();
        double k = Math.abs(plan.k);
        double most = top + c * Math.pow(k + 3.2 / plan.width, 2);
        double least = from == to && k > 3.2 / plan.width ? floor + c * Math.pow(k - 3.2 / plan.width, 2)
                : Double.NEGATIVE_INFINITY;
        double duration = plan.duration;
        int first;
        int end;
        while (true) {
            if (!v.leftWall() || !v.rightWall()) {
                u = boxed(v, plan, most, duration);
            }
            first = least > u.floor() ? Solver.countBelow(u, least) : 0;
            end = Solver.countBelow(u, most);
            if (end - first <= MOST_STATES) {
                break;
            }
            duration /= 2;
            if (duration < plan.pace / 20 || u == v) {
                throw new IllegalArgumentException("The packet is too narrow or too wide to follow here.");
            }
        }
        if (duration != plan.duration) {
            duration = round(duration, false);
        }
        if (end == first) {
            throw new IllegalArgumentException("There are no states to make this packet from.");
        }
        List<Double> energies = Solver.energies(u, first, end, Math.max(least, u.floor()), most);
        Potential box = u;
        int number = first;
        Wave[] states = IntStream.range(0, energies.size()).parallel()
                .mapToObj(i -> Solver.state(box, number + i, energies.get(i))).toArray(Wave[]::new);
        boolean outside = plan.center < v.edge(0) || plan.center > v.edge(v.size() - 1);
        Motion motion = new Motion(v, passes && outside ? Kind.PASSING : Kind.INSIDE, states, plan, duration, null);
        if (passes && outside && from == to) {
            motion.through = expected(v, plan);
        }
        return motion;
    }

    /** An equal mix of two levels, counting from 1. */
    public static Motion mix(Potential v, int lower, List<Double> levels) {
        double[] pair = { levels.get(lower - 1), levels.get(lower) };
        double period = 2 * Math.PI * v.units().hbar() / (pair[1] - pair[0]);
        double tail = 0;
        for (int side : new int[] { 0, v.size() }) {
            if (v.level(side) != Double.POSITIVE_INFINITY) {
                tail = Math.max(tail, 1 / Math.sqrt(Math.max(v.level(side) - pair[1], 1e-12) / v.kinetic()));
            }
        }
        double room = Math.min(3 * tail, Math.max(v.span(), tail)) + 0.05 * v.span();
        double[] view = widened(v.edge(0) - room, v.edge(v.size() - 1) + room);
        Plan plan = new Plan(Double.NaN, Double.NaN, 0, view[0], view[1],
                Double.isFinite(period) ? round(3 * period, true) : 1, Double.isFinite(period) ? period : 1);
        Wave[] states = { Solver.state(v, lower - 1, pair[0]), Solver.state(v, lower, pair[1]) };
        return new Motion(v, Kind.INSIDE, states, plan, plan.duration, new double[] { Math.sqrt(0.5), Math.sqrt(0.5) });
    }

    /** Chooses what was not given, what to show, and for how long. */
    private static Plan plan(Potential v, double energy, boolean fromRight, Start start, boolean passes) {
        int n = v.size();
        double c = v.kinetic();
        double first = v.edge(0);
        double last = v.edge(n - 1);
        double width;
        double center;
        if (passes) {
            double k = Math.sqrt((energy - v.level(fromRight ? n : 0)) / c);
            width = start.width() != null ? start.width() : 8 / k;
            center = start.center() != null ? start.center() : fromRight ? last + 5 * width : first - 5 * width;
        } else {
            // The widest of the lowest regions between the edges, if there is one.
            int best = -1;
            for (int i = 1; i < n; i++) {
                if (best < 0 || v.level(i) < v.level(best) || v.level(i) == v.level(best)
                        && v.edge(i) - v.edge(i - 1) > v.edge(best) - v.edge(best - 1)) {
                    best = i;
                }
            }
            // With its neighbors, as far as the energy reaches or nearly so.
            double most = v.lowest() + 0.1 * (Math.min(v.threshold(), v.highest()) - v.lowest());
            most = Math.max(most, energy);
            int from = best;
            int to = best;
            while (best > 0 && from > 1 && v.level(from - 1) < most) {
                from--;
            }
            while (best > 0 && to < n - 1 && v.level(to + 1) < most) {
                to++;
            }
            double room = best > 0 ? v.edge(to) - v.edge(from - 1)
                    : 10 / Math.sqrt(Math.max(Math.abs(v.threshold() - energy), 1e-9) / c);
            center = start.center() != null ? start.center() : best > 0 ? v.edge(to) - room / 2 : first;
            // Some wavelengths wide, but with room to move. Against a sharp edge it needs more than on a slope.
            double wave = 2 / Math.sqrt(Math.max(energy - v.level(v.regionAt(center)), 1e-9) / c);
            width = start.width() != null ? start.width()
                    : Math.max(room / 10, Math.min(wave, room / (v.isSmooth() ? 3 : 8)));
        }
        if (v.leftWall()) {
            center = Math.max(center, first + Math.min(width, 0.05 * Math.max(v.span(), width)));
        }
        if (v.rightWall()) {
            center = Math.min(center, last - Math.min(width, 0.05 * Math.max(v.span(), width)));
        }
        double here = v.level(v.regionAt(center));
        double k = energy > here ? Math.sqrt((energy - here) / c) : 0;
        double speed = 2 * c * Math.max(k, 1 / width) / v.units().hbar();
        double low;
        double high;
        double duration;
        double pace;
        if (v.leftWall() && v.rightWall()) {
            low = first - 0.05 * v.span();
            high = last + 0.05 * v.span();
            pace = v.span() / speed;
            // Long enough for a packet in an empty box to come back together.
            duration = round(1.05 * 2 * v.units().hbar() * v.span() * v.span() / (Math.PI * c), true);
        } else {
            double room = passes ? 9 * width : Math.max(4 * width, (v.isSmooth() ? 0.1 : 1) * v.span());
            low = v.leftWall() ? first - 0.05 * (v.span() + room) : Math.min(first - room, center - 4 * width);
            high = v.rightWall() ? last + 0.05 * (v.span() + room) : Math.max(last + room, center + 4 * width);
            pace = (high - low) / speed;
            duration = round(passes ? 1.3 * pace : 6 * pace, false);
        }
        double[] view = widened(low, high);
        return new Plan(center, width, fromRight ? -k : k, view[0], view[1], duration, pace);
    }

    /** Puts walls so far out that nothing the packet sends there gets back into view in time. */
    private static Potential boxed(Potential v, Plan plan, double most, double duration) {
        int n = v.size();
        double lowest = Math.min(v.leftWall() ? Double.POSITIVE_INFINITY : v.level(0),
                v.rightWall() ? Double.POSITIVE_INFINITY : v.level(n));
        double fastest = 2 * Math.sqrt(Math.max(0, most - lowest) * v.kinetic()) / v.units().hbar();
        double room = Math.max(fastest * duration / 2, 4 * plan.width) + 2 * plan.width;
        double left = plan.low - room;
        double right = plan.high + room;
        if (v.isSymmetric()) {
            // The states then come in even and odd pairs, however close their energies.
            double middle = (v.edge(0) + v.edge(n - 1)) / 2;
            double half = Math.max(middle - left, right - middle);
            left = middle - half;
            right = middle + half;
        }
        List<Double> edges = new ArrayList<>(v.edges());
        List<Double> levels = new ArrayList<>(v.levels());
        List<Double> deltas = new ArrayList<>(v.deltas());
        if (!v.leftWall()) {
            edges.add(0, left);
            levels.add(0, 0.0);
            deltas.add(0, 0.0);
        }
        if (!v.rightWall()) {
            edges.add(right);
            levels.add(0.0);
            deltas.add(0.0);
        }
        return new Potential(v.units(), v.mass(), true, true, edges, levels, deltas);
    }

    /** The next 1, 2 or 5 times a power of ten. */
    private static double step(double raw) {
        double power = Math.pow(10, Math.floor(Math.log10(raw)));
        for (double round : new double[] { 1, 2, 5 }) {
            if (raw <= round * power * 1.0001) {
                return round * power;
            }
        }
        return 10 * power;
    }

    /** Widens a view until an axis with about {@link #VIEW_STEPS} steps ends on both ends of it. */
    private static double[] widened(double low, double high) {
        double from = low;
        double to = high;
        double step = 0;
        while (step((to - from) / VIEW_STEPS) != step) {
            step = step((to - from) / VIEW_STEPS);
            from = Math.floor(low / step + 1e-9) * step;
            to = Math.ceil(high / step - 1e-9) * step;
        }
        return new double[] { from, to };
    }

    /** Rounds a time so that an axis with about six steps ends on it. */
    private static double round(double time, boolean up) {
        double step = step(time / 6);
        return (up ? Math.ceil(time / step - 1e-9) : Math.floor(time / step + 1e-9)) * step;
    }

    /** The share that should get through in the end: the transmission averaged over the energies in the packet. */
    private static double expected(Potential v, Plan plan) {
        if (v.leftWall() || v.rightWall()) {
            return 0;
        }
        double here = v.level(v.regionAt(plan.center));
        double c = v.kinetic();
        double k = Math.abs(plan.k);
        double from = Math.max(v.threshold(), here + c * Math.pow(Math.max(0, k - 3.5 / plan.width), 2));
        double to = here + c * Math.pow(k + 3.5 / plan.width, 2);
        Transmission curve = Transmission.between(v, from, to);
        double sum = 0;
        double lastK = 0;
        double last = 0;
        for (int i = 0; i < curve.energies().length; i++) {
            double k1 = Math.sqrt(Math.max(0, curve.energies()[i] - here) / c);
            double value = curve.transmission()[i] * Math.exp(-2 * Math.pow(plan.width * (k1 - k), 2));
            if (i > 0) {
                sum += (value + last) / 2 * (k1 - lastK);
            }
            lastK = k1;
            last = value;
        }
        return sum * plan.width * Math.sqrt(2 / Math.PI);
    }

    /** Adds up the states, with the given amounts, or as the packet needs them. */
    private Motion(Potential v, Kind kind, Wave[] states, Plan plan, double duration, double[] amounts) {
        this.v = v;
        this.kind = kind;
        this.duration = duration;
        low = plan.low;
        high = plan.high;
        pace = plan.pace;
        center = plan.center;
        width = plan.width;
        Potential u = states[0].potential();
        int shift = !v.leftWall() && u.leftWall() ? 1 : 0;
        int[] regions = nodes(v, u, states[states.length - 1].energy(), shift);
        x = points();
        atNodes = new double[states.length][];
        shape = new double[states.length][];
        IntStream.range(0, states.length).parallel().forEach(i -> {
            double[] y = new double[nodes.length];
            for (int p = 0; p < y.length; p++) {
                y[p] = states[i].inRegion(regions[p], nodes[p], false);
            }
            atNodes[i] = y;
            double[] seen = new double[x.length];
            for (int p = 0; p < seen.length; p++) {
                seen[p] = states[i].at(x[p]);
            }
            shape[i] = seen;
        });
        energies = new double[states.length];
        re = new double[states.length];
        im = new double[states.length];
        double total = 0;
        for (int i = 0; i < states.length; i++) {
            energies[i] = states[i].energy();
            if (amounts != null) {
                re[i] = amounts[i];
            } else {
                for (int p = 0; p < nodes.length; p++) {
                    double s = nodes[p] - plan.center;
                    if (Math.abs(s) < 12 * plan.width) {
                        double bell = weights[p] * atNodes[i][p] * Math.exp(-s * s / (4 * plan.width * plan.width));
                        re[i] += bell * Math.cos(plan.k * s);
                        im[i] += bell * Math.sin(plan.k * s);
                    }
                }
            }
            total += re[i] * re[i] + im[i] * im[i];
        }
        if (!(total > 1e-12 * width) && amounts == null) {
            throw new IllegalArgumentException("The packet is too narrow or too wide to follow here.");
        }
        double scale = 1 / Math.sqrt(total);
        for (int i = 0; i < re.length; i++) {
            re[i] *= scale;
            im[i] *= scale;
        }
    }

    /** Sets up the points to integrate with, and gives the region of the box that each is in. */
    private int[] nodes(Potential v, Potential u, double most, int shift) {
        List<double[]> points = new ArrayList<>();
        List<Integer> regions = new ArrayList<>();
        for (int region = 0; region <= u.size(); region++) {
            double level = u.level(region);
            if (region == 1 + shift) {
                firstInside = points.size();
            }
            if (region == v.size() + shift) {
                firstRight = points.size();
            }
            if (level == Double.POSITIVE_INFINITY) {
                continue;
            }
            double k = Math.sqrt(Math.abs(most - level) / u.kinetic());
            // Without a wall this is a tail that dies away.
            double tail = 22 / Math.max(k, 1e-9);
            double from = region > 0 ? u.edge(region - 1) : u.edge(0) - tail;
            double to = region < u.size() ? u.edge(region) : u.edge(u.size() - 1) + tail;
            int panels = (int) Math.min(5000, (u.isSmooth() ? 0 : 2) + Math.ceil(Math.max(k * (to - from), 1e-9) / 6));
            double half = (to - from) / panels / 2;
            for (int p = 0; p < panels; p++) {
                double middle = from + (2 * p + 1) * half;
                for (double[] point : Wave.GAUSS) {
                    points.add(new double[] { middle - half * point[0], half * point[1] });
                    points.add(new double[] { middle + half * point[0], half * point[1] });
                    regions.add(region);
                    regions.add(region);
                }
            }
        }
        if (v.size() == 1) {
            firstInside = firstRight;
        }
        nodes = points.stream().mapToDouble(p -> p[0]).toArray();
        weights = points.stream().mapToDouble(p -> p[1]).toArray();
        return regions.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Evenly spaced points to draw, and the edges, where the wave may have a corner. */
    private double[] points() {
        List<Double> points = new ArrayList<>();
        for (int i = 0; i <= POINTS; i++) {
            points.add(low + (high - low) * i / POINTS);
        }
        points.addAll(v.edges());
        return points.stream().mapToDouble(Double::doubleValue).sorted().toArray();
    }

    /** Adds up the states at a time, giving the real and the imaginary part. */
    private double[][] sum(double[][] states, int points, double time) {
        double[][] sum = new double[2][points];
        for (int i = 0; i < states.length; i++) {
            double turn = energies[i] * time / v.units().hbar();
            double cos = Math.cos(turn);
            double sin = Math.sin(turn);
            double a = re[i] * cos + im[i] * sin;
            double b = im[i] * cos - re[i] * sin;
            double[] y = states[i];
            for (int p = 0; p < points; p++) {
                sum[0][p] += a * y[p];
                sum[1][p] += b * y[p];
            }
        }
        return sum;
    }

    /** The wave at a time, before or after the start. */
    public Snapshot at(double time) {
        double[][] seen = sum(shape, x.length, time);
        double[][] all = sum(atNodes, nodes.length, time);
        double[] shares = new double[3];
        double mean = 0;
        double square = 0;
        double middle = (low + high) / 2;
        for (int p = 0; p < nodes.length; p++) {
            double chance = weights[p] * (all[0][p] * all[0][p] + all[1][p] * all[1][p]);
            shares[p < firstInside ? 0 : p < firstRight ? 1 : 2] += chance;
            mean += chance * (nodes[p] - middle);
            square += chance * (nodes[p] - middle) * (nodes[p] - middle);
        }
        return new Snapshot(seen[0], seen[1], shares[0], shares[1], shares[2], middle + mean,
                Math.sqrt(Math.max(0, square - mean * mean)));
    }

    /** The points where a snapshot gives the wave, from left to right. */
    public double[] x() {
        return x;
    }

    public Kind kind() {
        return kind;
    }

    /** The left end of the range worth looking at. */
    public double low() {
        return low;
    }

    public double high() {
        return high;
    }

    /** How long it can be watched. Later, echoes from the far walls could come into view. */
    public double duration() {
        return duration;
    }

    /** The time it takes for something to happen: to cross the view, or to swing back and forth. */
    public double pace() {
        return pace;
    }

    /** Where the packet starts, or NaN for a mix of levels. */
    public double center() {
        return center;
    }

    /** The uncertainty in its position at the start, or NaN for a mix of levels. */
    public double width() {
        return width;
    }

    /** The number of states added up. */
    public int states() {
        return energies.length;
    }

    public double meanEnergy() {
        double sum = 0;
        for (int i = 0; i < energies.length; i++) {
            sum += (re[i] * re[i] + im[i] * im[i]) * energies[i];
        }
        return sum;
    }

    /** The uncertainty in the energy, which stays the same. */
    public double energySpread() {
        double mean = meanEnergy();
        double sum = 0;
        for (int i = 0; i < energies.length; i++) {
            sum += (re[i] * re[i] + im[i] * im[i]) * (energies[i] - mean) * (energies[i] - mean);
        }
        return Math.sqrt(sum);
    }

    /** The share that scattering says should get through in the end, or NaN if that makes no sense here. */
    public double expectedThrough() {
        return through;
    }
}

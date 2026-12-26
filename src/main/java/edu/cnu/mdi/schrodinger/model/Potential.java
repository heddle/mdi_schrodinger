package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A potential that is constant between its edges, with an optional delta
 * function at each edge and an optional infinite wall at either end.
 *
 * @param units     the units of everything here
 * @param mass      the mass of the particle, in the mass of the units
 * @param leftWall  whether the potential is infinite left of the first edge
 * @param rightWall whether it is infinite right of the last edge
 * @param edges     where the potential changes, from left to right
 * @param levels    the potential in each region: one more than there are edges.
 *                  The value behind a wall has no effect, but is kept in case
 *                  the wall is taken away.
 * @param deltas    the strength of the delta function at each edge, as energy
 *                  times length, negative if it attracts; always 0 at a wall
 */
public record Potential(Units units, double mass, boolean leftWall, boolean rightWall,
        List<Double> edges, List<Double> levels, List<Double> deltas) {

    public static final int MAX_EDGES = 40;

    /** With more edges than anyone can add, even with two far walls, the steps stand for something smooth. */
    private static final int MOST_STEPS = 1000;

    /** Values beyond this are refused, which keeps the arithmetic safe. */
    public static final double LARGEST = 1e6;

    /** Edges must be at least this far apart. */
    public static final double CLOSEST = 1e-4;

    public Potential {
        Objects.requireNonNull(units, "units");
        int n = edges.size();
        require(n >= 1 && n <= MOST_STEPS, "There are too few or too many edges.");
        require(levels.size() == n + 1, "There must be one more level than there are edges.");
        require(deltas.size() == n, "There must be as many deltas as edges.");
        require(!(leftWall && rightWall && n == 1), "Two walls need two edges.");
        require(mass >= 1e-3 && mass <= 1e4, "The mass must be from 0.001 to 10000.");
        for (List<Double> list : List.of(edges, levels, deltas)) {
            for (Double value : list) {
                require(value != null && Math.abs(value) <= LARGEST, "Every value must be a number up to a million.");
            }
        }
        for (int i = 1; i < n; i++) {
            require(edges.get(i) - edges.get(i - 1) >= CLOSEST * 0.999999,
                    "The edges must go from left to right, at least " + CLOSEST + " apart.");
        }
        edges = List.copyOf(edges);
        levels = List.copyOf(levels);
        List<Double> active = new ArrayList<>(deltas);
        if (leftWall) {
            active.set(0, 0.0);
        }
        if (rightWall) {
            active.set(n - 1, 0.0);
        }
        deltas = List.copyOf(active);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    /** A well of the given width and depth, centered on 0, with its floor at 0. */
    public static Potential finiteWell(Units units, double width, double depth) {
        return new Potential(units, 1, false, false, List.of(-width / 2, width / 2),
                List.of(depth, 0.0, depth), List.of(0.0, 0.0));
    }

    /** A box from 0 to the given width. */
    public static Potential box(Units units, double width) {
        return new Potential(units, 1, true, true, List.of(0.0, width),
                List.of(0.0, 0.0, 0.0), List.of(0.0, 0.0));
    }

    public int size() {
        return edges.size();
    }

    public double edge(int i) {
        return edges.get(i);
    }

    public double delta(int i) {
        return deltas.get(i);
    }

    /** The potential in a region, where region i lies left of edge i. */
    public double level(int region) {
        return region == 0 && leftWall || region == size() && rightWall
                ? Double.POSITIVE_INFINITY : levels.get(region);
    }

    /** Whether this is a {@link Shape} made of many thin steps, whose edges mean nothing. */
    public boolean isSmooth() {
        return size() > MAX_EDGES + 2;
    }

    public boolean isWall(int edge) {
        return edge == 0 && leftWall || edge == size() - 1 && rightWall;
    }

    /** The constant h-bar squared over 2m. */
    public double kinetic() {
        return units.kinetic() / mass;
    }

    /** The distance from the first edge to the last. */
    public double span() {
        return edge(size() - 1) - edge(0);
    }

    /** The energy at which the particle can escape, infinite between two walls. */
    public double threshold() {
        return Math.min(level(0), level(size()));
    }

    /** The lowest value of the potential, not counting delta functions. */
    public double lowest() {
        double lowest = Double.POSITIVE_INFINITY;
        for (int i = 0; i <= size(); i++) {
            lowest = Math.min(lowest, level(i));
        }
        return lowest;
    }

    /** The highest value of the potential, not counting walls and delta functions. */
    public double highest() {
        double highest = Double.NEGATIVE_INFINITY;
        for (int i = 0; i <= size(); i++) {
            if (level(i) != Double.POSITIVE_INFINITY) {
                highest = Math.max(highest, level(i));
            }
        }
        return highest;
    }

    /** An energy no level lies below: all attractive deltas together would bind at least as deeply. */
    public double floor() {
        double pull = deltas.stream().mapToDouble(d -> Math.min(d, 0)).sum();
        return lowest() - pull * pull / (4 * kinetic());
    }

    /** The region that contains x. An edge belongs to the region on its right. */
    public int regionAt(double x) {
        int low = 0;
        int high = size();
        while (low < high) {
            int middle = (low + high) / 2;
            if (x >= edge(middle)) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    public Potential mirrored() {
        List<Double> e = new ArrayList<>(edges);
        List<Double> v = new ArrayList<>(levels);
        List<Double> d = new ArrayList<>(deltas);
        Collections.reverse(e);
        e.replaceAll(x -> -x);
        Collections.reverse(v);
        Collections.reverse(d);
        return new Potential(units, mass, rightWall, leftWall, e, v, d);
    }

    /** Whether the potential is the same on both sides of its middle. */
    public boolean isSymmetric() {
        int n = size();
        double middle = (edge(0) + edge(n - 1)) / 2;
        double tiny = 1e-12 * Math.max(span(), Math.abs(middle));
        if (leftWall != rightWall) {
            return false;
        }
        for (int i = 0; i <= n; i++) {
            if (level(i) != level(n - i)) {
                return false;
            }
        }
        for (int i = 0; i < n; i++) {
            if (Math.abs(edge(i) + edge(n - 1 - i) - 2 * middle) > tiny || delta(i) != delta(n - 1 - i)) {
                return false;
            }
        }
        return true;
    }

    public Potential withUnits(Units newUnits) {
        return new Potential(newUnits, mass, leftWall, rightWall, edges, levels, deltas);
    }

    public Potential withMass(double newMass) {
        return new Potential(units, newMass, leftWall, rightWall, edges, levels, deltas);
    }

    public Potential withWalls(boolean left, boolean right) {
        return new Potential(units, mass, left, right, edges, levels, deltas);
    }

    public Potential withEdge(int i, double x) {
        return new Potential(units, mass, leftWall, rightWall, replaced(edges, i, x), levels, deltas);
    }

    public Potential withLevel(int region, double energy) {
        return new Potential(units, mass, leftWall, rightWall, edges, replaced(levels, region, energy), deltas);
    }

    public Potential withDelta(int i, double strength) {
        return new Potential(units, mass, leftWall, rightWall, edges, levels, replaced(deltas, i, strength));
    }

    /** Adds an edge at x. The potential is the same on both sides of it until one is changed. */
    public Potential withNewEdge(double x) {
        int region = regionAt(x);
        require(size() < MAX_EDGES, "There can be at most " + MAX_EDGES + " edges.");
        require(level(region) != Double.POSITIVE_INFINITY, "An edge cannot go behind a wall.");
        List<Double> e = new ArrayList<>(edges);
        List<Double> v = new ArrayList<>(levels);
        List<Double> d = new ArrayList<>(deltas);
        e.add(region, x);
        v.add(region, levels.get(region));
        d.add(region, 0.0);
        return new Potential(units, mass, leftWall, rightWall, e, v, d);
    }

    /** Takes away an edge and its delta. The region on its right goes too, or the left one at the right end. */
    public Potential withoutEdge(int i) {
        require(size() > 1, "The last edge has to stay.");
        List<Double> e = new ArrayList<>(edges);
        List<Double> v = new ArrayList<>(levels);
        List<Double> d = new ArrayList<>(deltas);
        e.remove(i);
        v.remove(i == size() - 1 ? i : i + 1);
        d.remove(i);
        return new Potential(units, mass, leftWall, rightWall, e, v, d);
    }

    private static List<Double> replaced(List<Double> list, int i, double value) {
        List<Double> copy = new ArrayList<>(list);
        copy.set(i, value);
        return copy;
    }
}

package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.List;

/** Finds the bound states of a {@link Potential}. */
public final class Solver {

    private Solver() {
    }

    /** The number of levels below an energy, which must not be above the threshold. */
    public static int countBelow(Potential v, double energy) {
        return new March(v, energy).nodes;
    }

    /**
     * The energies of the bound states, lowest first, but at most the given
     * number of them. Each is found by halving an interval that is known to hold
     * it from the number of zeros, so none is missed, however close together.
     */
    public static List<Double> energies(Potential v, int most) {
        double top = v.threshold();
        double bottom = v.floor();
        if (top == Double.POSITIVE_INFINITY) {
            double step = v.kinetic() * Math.pow(Math.PI / v.span(), 2);
            top = bottom + step;
            while (countBelow(v, top) < most) {
                step *= 2;
                top = bottom + step;
            }
        }
        return energies(v, 0, Math.min(most, countBelow(v, top)), bottom, top);
    }

    /** The energies from one number up to another, counting from 0, which must all lie between two values. */
    static List<Double> energies(Potential v, int first, int end, double bottom, double top) {
        List<Double> energies = new ArrayList<>();
        double from = bottom;
        for (int n = first; n < end; n++) {
            double low = from;
            double high = top;
            while (true) {
                double middle = low + (high - low) / 2;
                if (middle <= low || middle >= high) {
                    break;
                }
                if (countBelow(v, middle) > n) {
                    high = middle;
                } else {
                    low = middle;
                }
            }
            energies.add(high);
            from = low;
        }
        return List.copyOf(energies);
    }

    /** The normalized state at a level, where n counts from 0. */
    public static Wave state(Potential v, int n, double energy) {
        return Wave.bound(v, n, energy);
    }

    /**
     * The solution at any energy up to the threshold that behaves on the left. It is
     * scaled to a total probability of 1 up to the last edge.
     */
    public static Wave trial(Potential v, double energy) {
        return Wave.trial(v, energy);
    }
}

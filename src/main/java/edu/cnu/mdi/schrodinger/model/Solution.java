package edu.cnu.mdi.schrodinger.model;

/** A real solution of the Schrodinger equation at one energy. */
public interface Solution {

    Potential potential();

    double energy();

    double at(double x);

    double slopeAt(double x);

    /** The wavefunction at an edge. */
    double atEdge(int i);

    /** The slope just left of an edge. */
    double slopeBefore(int i);

    /** The slope just right of an edge. */
    double slopeAfter(int i);

    /** The change in slope that the delta function at an edge calls for: 2m/h-bar squared times its strength times psi. */
    default double jumpFromDelta(int i) {
        return potential().delta(i) / potential().kinetic() * atEdge(i);
    }
}

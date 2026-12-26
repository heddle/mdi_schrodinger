package edu.cnu.mdi.schrodinger.model;

/** The units that lengths and energies are given in. */
public enum Units {
    /** Energies in eV and lengths in nm, with masses in electron masses. */
    ELECTRON("eV and nm", "eV", "nm", 0.0380998212),
    /** Dimensionless, with h-bar = 1 and masses in units of m. */
    NATURAL("\u0127 = m = 1", "", "", 0.5);

    private final String title;
    private final String energy;
    private final String length;
    private final double kinetic;

    Units(String title, String energy, String length, double kinetic) {
        this.title = title;
        this.energy = energy;
        this.length = length;
        this.kinetic = kinetic;
    }

    public String energy() {
        return energy;
    }

    public String length() {
        return length;
    }

    /** The constant h-bar squared over 2m, for a mass of 1. */
    public double kinetic() {
        return kinetic;
    }

    @Override
    public String toString() {
        return title;
    }
}

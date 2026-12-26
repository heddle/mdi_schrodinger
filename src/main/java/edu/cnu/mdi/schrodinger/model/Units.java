package edu.cnu.mdi.schrodinger.model;

/** The units that lengths and energies are given in. */
public enum Units {
    /** Energies in eV and lengths in nm, with masses in electron masses and times in fs. */
    ELECTRON("eV and nm", "eV", "nm", "fs", 0.0380998212, 0.6582119569),
    /** Dimensionless, with h-bar = 1 and masses in units of m. */
    NATURAL("\u0127 = m = 1", "", "", "", 0.5, 1);

    private final String title;
    private final String energy;
    private final String length;
    private final String time;
    private final double kinetic;
    private final double hbar;

    Units(String title, String energy, String length, String time, double kinetic, double hbar) {
        this.title = title;
        this.energy = energy;
        this.length = length;
        this.time = time;
        this.kinetic = kinetic;
        this.hbar = hbar;
    }

    public String energy() {
        return energy;
    }

    public String length() {
        return length;
    }

    public String time() {
        return time;
    }

    /** The constant h-bar, as energy times time. */
    public double hbar() {
        return hbar;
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

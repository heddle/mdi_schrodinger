package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link BandsView}. */
final class BandsViewInfo extends Info {

    BandsViewInfo() {
        section("How to use it",
                "The potential in the main view is repeated without end, like the atoms of a crystal. If it is already a "
                        + "row of equal wells or barriers, one of them is repeated.",
                "Repeats every sets the distance from one copy to the next. The space between is filled with V from the "
                        + "far right. Automatic chooses the distance.",
                "The blue curves are the bands: the energies that a wave in the crystal can have, against its wavenumber "
                        + "k. The shaded stripes are the same energies, and the white between them is the gaps.",
                "Click to choose an energy. The main view then shows the wave for the potential there, which is not "
                        + "repeated.",
                "Zoom in, or turn the mouse wheel, to look closely at a narrow band. Show all goes back.",
                "The dashed gray lines are the levels of the potential in the main view.",
                "Free particle shows what the curves would be with the potential spread out evenly.");
        section("The physics",
                "In a crystal |\u03c8|\u00b2 is the same in every copy, and \u03c8 only turns its phase by k times the "
                        + "distance from one to the next.",
                "Adding a whole turn makes no difference, so only k from \u2212\u03c0/a to \u03c0/a is needed, where a is "
                        + "the distance.",
                "At the edges of that range the echoes from all copies add up. This is where the gaps open.",
                "With N wells in a row, each level of one well becomes N. As N grows they fill a band.",
                "Wells far apart have narrow bands: the particle hardly gets from one to the next.",
                "Near the bottom of a band the particle moves like a free one with another mass. A flat curve means a "
                        + "heavy particle.",
                "If the electrons fill whole bands and there is a gap above, the crystal is an insulator, or a "
                        + "semiconductor if the gap is small. If a band is partly filled, it is a metal.");
        section("How it is worked out",
                "A wave is carried exactly across one copy. If the factors it can pick up have size 1, the energy is in a "
                        + "band.",
                "With walls around one copy there is one level in every gap. The program finds these first, so it misses "
                        + "no band, however narrow.");
    }

    @Override
    public String getTitle() {
        return "Bands";
    }

    @Override
    public String getPurpose() {
        return "Shows the energy bands and gaps of the potential repeated without end, as in a crystal.";
    }
}

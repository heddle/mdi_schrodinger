package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link WellView}. */
final class WellViewInfo extends Info {

    WellViewInfo() {
        section("Look at a level",
                "Click a level in the top plot, or press Lower and Higher. The plots below show \u03c8 and its slope "
                        + "\u03c8\u2032 on the same x axis.",
                "Bottom plot shows |\u03c8|\u00b2 instead of the slope: how likely the particle is to be found near each "
                        + "place. The shaded part is where E is below V, where a classical particle could never be.",
                "Blue is a level: a bound state, scaled so that the total probability is 1.");
        section("Try an energy of your own",
                "Drag the energy line in the top plot, move the slider, or type a number.",
                "Orange is a trial. It obeys the equation and dies away on the left, but on the right it runs away "
                        + "unless the energy is a level. Watch which way it runs as you pass one.",
                "Nearest level jumps to the closest level.",
                "Go above V on the left or the right, and the particle is no longer held. It is then a wave that comes in "
                        + "from far away, in green with its imaginary part in gray. Scattering shows how much gets "
                        + "through, and Wave Packet lets it move.");
        section("Change the potential",
                "Potential chooses steps, which you can drag, or a smooth shape with a few numbers to change.",
                "In the top plot, drag an edge sideways or a flat stretch up and down.",
                "In the tables, double-click a value to change it. Every edge can have a delta function of strength "
                        + "\u03b1, negative to attract.",
                "Add edge splits the region chosen in the table. Remove edge takes away the edge chosen.",
                "The dashed purple line is the edge shown in At an Edge.",
                "Undo with " + MENU_KEY + "+Z and redo with " + MENU_KEY + "+Shift+Z. File > Save Potential keeps "
                        + "your own.");
        section("The physics",
                "The equation is \u2212(\u0127\u00b2/2m)\u03c8\u2033 + V\u03c8 = E\u03c8. Where E is above V, \u03c8 bends "
                        + "toward the axis and wiggles. Where E is below V, it bends away and grows or dies "
                        + "exponentially.",
                "Only at certain energies does it die away on both sides, and those are the levels. That is why "
                        + "energy is quantized in a well.",
                "Level n has n \u2212 1 zeros, not counting walls. The program uses this to be sure that it misses none.",
                "With steps, the solution is exact in each region and joined at the edges. A smooth potential is made of "
                        + "some 400 thin steps, which gives its levels to about five figures.",
                "Levels up to number " + Workbench.MOST_LEVELS + " are found.");
    }

    @Override
    public String getTitle() {
        return "Potential and Wavefunction";
    }

    @Override
    public String getPurpose() {
        return "Solves the Schr\u00f6dinger equation in one dimension for steps, delta functions and smooth "
                + "potentials, and shows how the shape of the potential decides the energies.";
    }
}

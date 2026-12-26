package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link AveragesView}. */
final class AveragesViewInfo extends Info {

    AveragesViewInfo() {
        section("How to read it",
                "Each number is the average of many measurements, each on a new particle in the level shown.",
                "\u03c3x and \u03c3p say how widely the results would be spread.",
                "The last rows give the probability of finding the particle in each region, unless the "
                        + "potential is smooth.",
                "A trial energy that is not a level has no averages, because its \u03c8 cannot be scaled to a total "
                        + "probability of 1, or does not fit the walls.");
        section("The physics",
                "\u27e8T\u27e9 and \u27e8V\u27e9 always add up to E. A single measurement of either one can give other values.",
                "\u27e8p\u27e9 is zero in every bound state: moving left and right are equally likely.",
                "\u03c3x \u03c3p is never below 0.5 \u0127. Squeeze a particle into a narrower box, and \u03c3p and the "
                        + "energy go up.",
                "\u201cWhere E < V\u201d is the probability of being where a classical particle with this energy could never "
                        + "be. Choose |\u03c8|\u00b2 as the bottom plot in the main view to see it as the shaded area.",
                "The kinetic energy is found from the square of the slope, not from the curvature. At a wall or a delta "
                        + "function the curvature is infinite, and leaving that out is a common mistake.");
    }

    @Override
    public String getTitle() {
        return "Averages";
    }

    @Override
    public String getPurpose() {
        return "Gives the average energy, position and momentum in the level shown, and where the particle is likely "
                + "to be.";
    }
}

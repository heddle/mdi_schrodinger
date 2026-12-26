package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link ScatteringView}. */
final class ScatteringViewInfo extends Info {

    ScatteringViewInfo() {
        section("How to use it",
                "Click the plot to send in a wave with that energy, or drag the green line. The energy line in the "
                        + "main view does the same once it is above V on the side the wave comes from.",
                "The blue curve is the share of the particles that get through, and the orange one the share thrown "
                        + "back. They always add up to 1.",
                "The main view shows \u03c8, which now has a real and an imaginary part. Choose |\u03c8|\u00b2 as the bottom plot too, which "
                        + "is easier to read: it is flat where the wave only goes one way, and rippled where it meets its own echo.",
                "Zoom in, or turn the mouse wheel, to look closely at a narrow peak. Show all goes back.",
                "Logarithmic shows T as a power of ten, for barriers that let very little through.");
        section("The physics",
                "The wave coming in has height 1. It is spread over all space, so |\u03c8|\u00b2 is not a probability "
                        + "but a density in a steady beam.",
                "Below the top of a barrier \u03c8 dies away inside it, but not to zero. That is tunneling. For a thick "
                        + "barrier T falls by the same factor for each bit of thickness added.",
                "Any sudden change in V throws some of the wave back, even a step down.",
                "Between two barriers a wave can build up, and at the right energy the echoes cancel and nearly all of "
                        + "it gets through. These resonances lie close to the levels of the well between them.",
                "T is the same from the left and from the right, whatever the shape of the potential.",
                "If the wave speeds up or slows down on the way, T is not simply the height squared. It counts "
                        + "particles, so the speeds matter too.",
                "Resonances can be extremely narrow. The program finds them all by counting the zeros of \u03c8, and "
                        + "the thinnest are drawn as a single line.");
    }

    @Override
    public String getTitle() {
        return "Scattering";
    }

    @Override
    public String getPurpose() {
        return "Sends a wave in from one side, and shows how much gets through the potential at each energy.";
    }
}

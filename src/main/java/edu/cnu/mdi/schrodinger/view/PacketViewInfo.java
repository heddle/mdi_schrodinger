package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link PacketView}. */
final class PacketViewInfo extends Info {

    PacketViewInfo() {
        section("How to use it",
                "Press Play to let time run. Drag the green line in the lower plot to go to any time, back as well as "
                        + "forward.",
                "The packet has the energy shown in the main view. Raise it above V on the side it comes from, and it "
                        + "starts far away. Lower it, and it starts inside.",
                "Click in the upper plot to start it there, or type a place and a width. Automatic chooses both.",
                "Two levels mixed starts with the level shown and the next one up, half of each.",
                "The lower plot shows how much is on either side of the potential and inside it. For a wave that starts "
                        + "inside, it shows the mean position instead.",
                "Real and imaginary parts shows \u03c8 itself, with the real part in blue and the imaginary part in gray.",
                "The potential is only sketched behind the wave, with its own scale.");
        section("The physics",
                "A level alone does not move: only its phase turns, and |\u03c8|\u00b2 stays the same. Everything that "
                        + "moves is a mix of energies.",
                "Two levels swing back and forth with a period of h divided by the difference of their energies.",
                "A packet has a spread in position and so one in momentum: \u03c3x \u03c3p is at least \u0127/2, and "
                        + "exactly that at the start. The faster parts run ahead, so it gets wider.",
                "The packet does not break into particles at a barrier. The share on each side is the chance to find "
                        + "the whole particle there.",
                "Scattering gives the share that gets through at one energy. A packet has many, so its share is an "
                        + "average over them. The table shows that average, to compare with what happens.",
                "The rapid ripples in front of a barrier are the packet meeting its own echo.");
        section("How it is worked out",
                "The wave is a sum of exact states, each turning at its own rate. Nothing is done in small steps, so any "
                        + "time is as accurate as any other.",
                "If the particle can escape, walls are put far outside the picture to have separate states to add up. "
                        + "They are far enough away for nothing to come back while you watch.");
    }

    @Override
    public String getTitle() {
        return "Wave Packet";
    }

    @Override
    public String getPurpose() {
        return "Lets time run, for a particle that starts in one place or for a mix of two levels.";
    }
}

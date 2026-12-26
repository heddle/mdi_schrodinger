package edu.cnu.mdi.schrodinger.model;

/**
 * How a moving wave starts: as a packet, or as an equal mix of two neighboring levels.
 *
 * @param center where the packet starts, or null to have a place chosen
 * @param width  the uncertainty in its position, or null to have one chosen
 * @param mix    whether to mix two levels instead
 */
public record Start(Double center, Double width, boolean mix) {

    /** A packet with everything chosen for it. */
    public static final Start AUTOMATIC = new Start(null, null, false);

    public Start {
        if (center != null && !(Math.abs(center) <= Potential.LARGEST)) {
            throw new IllegalArgumentException("The packet must start at a number up to a million.");
        }
        if (width != null && !(width >= Potential.CLOSEST && width <= Potential.LARGEST)) {
            throw new IllegalArgumentException("The width must be a number from " + Potential.CLOSEST + " to a million.");
        }
    }

    public Start withCenter(Double newCenter) {
        return new Start(newCenter, width, mix);
    }

    public Start withWidth(Double newWidth) {
        return new Start(center, newWidth, mix);
    }

    public Start withMix(boolean newMix) {
        return new Start(center, width, newMix);
    }
}

package edu.cnu.mdi.schrodinger.view;

/** Information about the {@link EdgeView}. */
final class EdgeViewInfo extends Info {

    EdgeViewInfo() {
        section("How to use it",
                "Choose an edge from the list, click it in the top plot of the main view, or pick its row in the "
                        + "table there.",
                "The blue curve is \u03c8 close to the edge. The green dashed line has its slope just left of the edge, "
                        + "and the orange one its slope just right. If the slopes match, there is only one line.",
                "For a wave from far away, which is complex, this shows its real part. The imaginary part has to match "
                        + "in the same way.",
                "Drag the legend if it is in the way.");
        section("What has to match",
                "\u03c8 is always continuous. A jump would need infinite kinetic energy.",
                "At a finite step the slope is continuous too. Only the curvature jumps, because it is proportional to "
                        + "V \u2212 E.",
                "At a delta function of strength \u03b1, the slope jumps by (2m\u03b1/\u0127\u00b2)\u03c8. This comes from "
                        + "integrating the equation across the delta. If \u03c8 is zero there, nothing happens.",
                "At an infinite wall \u03c8 is zero, and the slope may jump, because the potential is infinite over a "
                        + "whole region.",
                "A trial that is not a level still matches at every edge. What it gets wrong is far away, or at the "
                        + "right wall.");
    }

    @Override
    public String getTitle() {
        return "At an Edge";
    }

    @Override
    public String getPurpose() {
        return "Shows whether the wavefunction and its slope match on the two sides of an edge.";
    }
}

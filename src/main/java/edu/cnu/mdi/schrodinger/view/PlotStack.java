package edu.cnu.mdi.schrodinger.view;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.util.List;

import javax.swing.JPanel;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Wave;

/** The potential, the wavefunction and its slope, one above the other on the same x axis. */
final class PlotStack extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient Workbench bench;
    final PotentialPlot potential;
    final WavePlot wave = new WavePlot("", "\u03c8");
    final WavePlot slope = new WavePlot("x", "\u03c8\u2032");
    private transient Scale xScale;
    private transient Scale energyScale;

    PlotStack(Workbench bench) {
        super(new GridBagLayout());
        this.bench = bench;
        potential = new PotentialPlot(bench);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weightx = 1;
        c.gridx = 0;
        c.weighty = 1.35;
        add(potential.panel(), c);
        c.weighty = 1;
        add(wave.panel(), c);
        add(slope.panel(), c);
        // The layout shares out only the space left over, so the plots must not ask for any.
        for (java.awt.Component child : getComponents()) {
            child.setPreferredSize(new java.awt.Dimension(300, 100));
        }
        for (WavePlot plot : List.of(wave, slope)) {
            plot.setDecorations(g -> {
                Potential v = bench.potential();
                plot.horizontal(g, 0, new java.awt.Color(0xcbd5e0), 1, false);
                for (int i = 0; i < v.size(); i++) {
                    boolean chosen = i == bench.edge();
                    plot.vertical(g, v.edge(i), chosen ? WavePlot.PURPLE : new java.awt.Color(0xcbd5e0),
                            chosen ? 1.5f : 1, true);
                }
            }, g -> { });
        }
        update();
    }

    void update() {
        Potential v = bench.potential();
        // The axes keep still under the mouse.
        if (!bench.dragging() || xScale == null) {
            xScale = xScale(v, bench.energies());
            energyScale = energyScale();
        }
        String length = v.units().length().isEmpty() ? "x" : "x (" + v.units().length() + ")";
        String energy = v.units().energy().isEmpty() ? "V(x)" : "V(x) (" + v.units().energy() + ")";
        slope.getParameters().setXLabel(length);
        potential.getParameters().setYLabel(energy);
        potential.setScales(xScale, energyScale);
        double[][] outline = PotentialPlot.outline(v, xScale.low(), xScale.high(),
                energyScale.high() + (energyScale.high() - energyScale.low()));
        potential.setTraces(List.of(new WavePlot.Trace(outline[0], outline[1], WavePlot.DARK, 2, false)));

        Wave w = bench.wave();
        java.awt.Color color = w.isBound() ? WavePlot.BLUE : WavePlot.ORANGE;
        boolean density = bench.density();
        double[][] psi = density ? Sampler.density(w, xScale.low(), xScale.high())
                : Sampler.wave(w, xScale.low(), xScale.high());
        double[][] dpsi = Sampler.slope(w, xScale.low(), xScale.high());
        wave.getParameters().setYLabel(density ? "|\u03c8|\u00b2" : "\u03c8");
        wave.setScales(xScale, yScale(psi, w, density));
        wave.setTraces(List.of(new WavePlot.Trace(psi[0], psi[1], color, 2, false)));
        slope.setScales(xScale, yScale(dpsi, w, false));
        slope.setTraces(List.of(new WavePlot.Trace(dpsi[0], dpsi[1], color, 2, false)));
    }

    /** From the first edge to the last, with room at the open ends for the wave to die away. */
    static Scale xScale(Potential v, List<Double> energies) {
        double span = v.span();
        double fade = energies.isEmpty() || v.threshold() == Double.POSITIVE_INFINITY ? 0
                : 1 / Math.sqrt(Math.max(1e-9, v.threshold() - energies.get(0)) / v.kinetic());
        double room = span > 0 ? Math.max(0.35 * span, Math.min(5 * fade, 1.5 * span)) : fade > 0 ? 6 * fade : 1;
        double low = v.edge(0) - (v.leftWall() ? 0.08 * Math.max(span, room) : room);
        double high = v.edge(v.size() - 1) + (v.rightWall() ? 0.08 * Math.max(span, room) : room);
        return Scale.around(low, high, 10);
    }

    /** From the bottom of the potential or the lowest level to the top, or a few levels up in a box. */
    private Scale energyScale() {
        Potential v = bench.potential();
        List<Double> energies = bench.energies();
        double low = v.lowest();
        double high = v.lowest();
        for (int region = 0; region <= v.size(); region++) {
            if (v.level(region) != Double.POSITIVE_INFINITY) {
                high = Math.max(high, v.level(region));
            }
        }
        if (!energies.isEmpty()) {
            low = Math.min(low, energies.get(0));
            if (v.threshold() == Double.POSITIVE_INFINITY) {
                high = Math.max(high, energies.get(Math.min(3, energies.size() - 1)));
            }
        }
        low = Math.min(low, bench.energy());
        high = Math.max(high, bench.energy());
        double room = 0.12 * (high - low);
        return Scale.around(low - room, high + room, 6);
    }

    /** Fits a bound state, or the part of a trial up to the last edge, where it has not run away. */
    private static Scale yScale(double[][] points, Wave w, boolean positive) {
        Potential v = w.potential();
        double last = v.edge(v.size() - 1);
        double least = 0;
        double most = 0;
        for (int i = 0; i < points[0].length; i++) {
            if (!Double.isNaN(points[1][i]) && (w.isBound() || points[0][i] <= last)) {
                least = Math.min(least, points[1][i]);
                most = Math.max(most, points[1][i]);
            }
        }
        // A trial needs room to be seen running off either way.
        double room = Math.max(most - least, 1e-6) * (w.isBound() ? 0.06 : 0.25);
        return Scale.around(positive ? 0 : least - room, most + room, 4);
    }

    void shutDown() {
        for (WavePlot plot : List.of(potential, wave, slope)) {
            plot.shutDown();
        }
    }
}

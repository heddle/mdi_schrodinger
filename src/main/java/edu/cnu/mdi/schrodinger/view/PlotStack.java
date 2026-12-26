package edu.cnu.mdi.schrodinger.view;

import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.JPanel;

import edu.cnu.mdi.schrodinger.model.Beam;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Wave;

/** The potential, the wavefunction, and its slope or its square, one above the other on the same x axis. */
final class PlotStack extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient Workbench bench;
    final PotentialPlot potential;
    final WavePlot wave = new WavePlot("", "\u03c8");
    /** The slope of the wavefunction, or its square. */
    final WavePlot below = new WavePlot("x", "\u03c8\u2032");
    /** Where the particle could not be if it were classical, under the square of the wavefunction. */
    private transient List<double[][]> shaded = List.of();
    private boolean shownDensity;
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
        add(below.panel(), c);
        // The layout shares out only the space left over, so the plots must not ask for any.
        for (java.awt.Component child : getComponents()) {
            child.setPreferredSize(new java.awt.Dimension(300, 100));
        }
        for (WavePlot plot : List.of(wave, below)) {
            plot.setDecorations(g -> {
                Potential v = bench.potential();
                if (plot == below) {
                    shade(g);
                }
                plot.horizontal(g, 0, new java.awt.Color(0xcbd5e0), 1, false);
                for (int i = 0; i < v.size() && !v.isSmooth(); i++) {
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
        below.getParameters().setXLabel(length);
        potential.getParameters().setYLabel(energy);
        potential.setScales(xScale, energyScale);
        double[][] outline = PotentialPlot.outline(v, xScale.low(), xScale.high(),
                energyScale.high() + (energyScale.high() - energyScale.low()));
        potential.setTraces(List.of(new WavePlot.Trace(outline[0], outline[1], WavePlot.DARK, 2, false)));

        if (bench.beam() != null) {
            show(bench.beam());
        } else {
            show(bench.wave());
        }
        if (bench.density() != shownDensity) {
            shownDensity = bench.density();
            below.placeBoxesAfresh();
        }
    }

    private void show(Wave w) {
        double low = xScale.low();
        double high = xScale.high();
        java.awt.Color color = w.isBound() ? WavePlot.BLUE : WavePlot.ORANGE;
        // Only a bound state is worth fitting in beyond the last edge. A trial runs away there.
        Potential v = w.potential();
        double last = w.isBound() ? Double.POSITIVE_INFINITY : v.edge(v.size() - 1);
        // A trial needs room to be seen running off either way.
        double room = w.isBound() ? 0.06 : 0.25;
        double[][] psi = Sampler.wave(w, low, high);
        wave.setScales(xScale, yScale(last, room, false, psi));
        wave.setTraces(List.of(new WavePlot.Trace(psi[0], psi[1], color, 2, false)));
        wave.setNames();
        if (bench.density()) {
            // The square of a trial is no probability, so no part of it means anything.
            showDensity(Sampler.density(w, low, high), color, last, room, w.isBound());
        } else {
            double[][] dpsi = Sampler.slope(w, low, high);
            showSlope(List.of(new WavePlot.Trace(dpsi[0], dpsi[1], color, 2, false)), yScale(last, room, false, dpsi));
        }
    }

    /** A wave that comes in from far away has a real and an imaginary part. */
    private void show(Beam beam) {
        double low = xScale.low();
        double high = xScale.high();
        double[][] re = Sampler.wave(beam.real(), low, high);
        double[][] im = Sampler.wave(beam.imaginary(), low, high);
        wave.setScales(xScale, yScale(Double.POSITIVE_INFINITY, 0.06, false, re, im));
        wave.setTraces(parts(re, im));
        wave.setNames("Real part", "Imaginary part");
        if (bench.density()) {
            showDensity(Sampler.density(beam, low, high), WavePlot.GREEN, Double.POSITIVE_INFINITY, 0.06, true);
        } else {
            double[][] dre = Sampler.slope(beam.real(), low, high);
            double[][] dim = Sampler.slope(beam.imaginary(), low, high);
            showSlope(parts(dre, dim), yScale(Double.POSITIVE_INFINITY, 0.06, false, dre, dim));
        }
    }

    private void showSlope(List<WavePlot.Trace> traces, Scale scale) {
        shaded = List.of();
        below.getParameters().setYLabel("\u03c8\u2032");
        below.setScales(xScale, scale);
        below.setTraces(traces);
        below.setNames();
    }

    private void showDensity(double[][] points, java.awt.Color color, double last, double room, boolean shade) {
        shaded = shade ? forbidden(bench.potential(), bench.energy(), points) : List.of();
        below.getParameters().setYLabel("|\u03c8|\u00b2");
        below.setScales(xScale, yScale(last, room, true, points));
        below.setTraces(List.of(new WavePlot.Trace(points[0], points[1], color, 2, false)));
        if (shaded.isEmpty()) {
            below.setNames();
        } else {
            below.setNames("|\u03c8|\u00b2, shaded where E < V");
        }
    }

    /** The stretches of a line where the potential is above the energy. */
    static List<double[][]> forbidden(Potential v, double energy, double[][] points) {
        List<double[][]> found = new ArrayList<>();
        int start = -1;
        int n = points[0].length;
        for (int i = 0; i < n; i++) {
            boolean over = false;
            if (i + 1 < n) {
                double level = v.level(v.regionAt((points[0][i] + points[0][i + 1]) / 2));
                // A stretch of no length, at an edge, goes on with what was before.
                over = points[0][i] == points[0][i + 1] ? start >= 0 : level > energy && level < Double.POSITIVE_INFINITY;
            }
            if (over && start < 0) {
                start = i;
            } else if (!over && start >= 0) {
                found.add(new double[][] { Arrays.copyOfRange(points[0], start, i + 1),
                        Arrays.copyOfRange(points[1], start, i + 1) });
                start = -1;
            }
        }
        return found;
    }

    private void shade(Graphics2D g) {
        java.awt.Color color = bench.beam() != null ? WavePlot.GREEN : WavePlot.BLUE;
        g.setColor(new java.awt.Color(color.getRed(), color.getGreen(), color.getBlue(), 70));
        double zero = below.screenY(0);
        for (double[][] part : shaded) {
            Path2D path = new Path2D.Double();
            path.moveTo(below.screenX(part[0][0]), zero);
            for (int i = 0; i < part[0].length; i++) {
                path.lineTo(below.screenX(part[0][i]), below.screenY(part[1][i]));
            }
            path.lineTo(below.screenX(part[0][part[0].length - 1]), zero);
            path.closePath();
            g.fill(path);
        }
    }

    private static List<WavePlot.Trace> parts(double[][] re, double[][] im) {
        return List.of(new WavePlot.Trace(re[0], re[1], WavePlot.GREEN, 2, false),
                new WavePlot.Trace(im[0], im[1], WavePlot.GRAY, 1.5f, false));
    }

    /** From the first edge to the last, with room at the open ends for the wave to die away. */
    static Scale xScale(Potential v, List<Double> energies) {
        double span = v.span();
        double fade = energies.isEmpty() || v.threshold() == Double.POSITIVE_INFINITY ? 0
                : 1 / Math.sqrt(Math.max(1e-9, v.threshold() - energies.get(0)) / v.kinetic());
        double room = span > 0 ? Math.max(0.35 * span, Math.min(5 * fade, 1.5 * span)) : fade > 0 ? 6 * fade : 1;
        if (energies.isEmpty() && v.threshold() < Double.POSITIVE_INFINITY) {
            // Nothing is bound, so there should be room for a few waves to come in and go out.
            double typical = 0.3 * (Workbench.beamTop(v) - v.threshold());
            room = Math.max(0.6 * span, 3 * Math.PI / Math.sqrt(typical / v.kinetic()));
        }
        if (v.isSmooth()) {
            // Its ends are flat, and there is not much to see there.
            double[] ends = interesting(v);
            double width = ends[1] - ends[0];
            room = (energies.isEmpty() ? 0.6 : 0.25) * width;
            return Scale.around(v.leftWall() ? v.edge(0) - 0.08 * width : ends[0] - room, ends[1] + room, 10);
        }
        double low = v.edge(0) - (v.leftWall() ? 0.08 * Math.max(span, room) : room);
        double high = v.edge(v.size() - 1) + (v.rightWall() ? 0.08 * Math.max(span, room) : room);
        return Scale.around(low, high, 10);
    }

    /** Where a smooth potential starts and stops being different from its flat ends. */
    private static double[] interesting(Potential v) {
        double small = 1e-3 * (Math.max(v.highest(), v.threshold()) - v.lowest());
        if (v.leftWall()) {
            small = 1e-3 * (v.threshold() - v.lowest());
        }
        int n = v.size();
        int first = 1;
        while (!v.leftWall() && first < n - 1 && Math.abs(v.level(first) - v.level(0)) < small) {
            first++;
        }
        int last = n - 1;
        while (last > first && Math.abs(v.level(last) - v.level(n)) < small) {
            last--;
        }
        return new double[] { v.edge(first - 1), v.edge(last) };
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
        if (v.isSmooth() && v.leftWall()) {
            // It may climb far up the wall, where there is nothing to see.
            high = Math.min(high, v.threshold() + 0.4 * (v.threshold() - v.lowest()));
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

    /** Fits everything up to a place, with some room to spare. */
    private static Scale yScale(double last, double share, boolean positive, double[][]... lines) {
        double least = 0;
        double most = 0;
        for (double[][] points : lines) {
            for (int i = 0; i < points[0].length; i++) {
                if (!Double.isNaN(points[1][i]) && points[0][i] <= last) {
                    least = Math.min(least, points[1][i]);
                    most = Math.max(most, points[1][i]);
                }
            }
        }
        double room = Math.max(most - least, 1e-6) * share;
        return Scale.around(positive ? 0 : least - room, most + room, 4);
    }

    void shutDown() {
        for (WavePlot plot : List.of(potential, wave, below)) {
            plot.shutDown();
        }
    }
}

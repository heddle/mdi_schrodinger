package edu.cnu.mdi.schrodinger.view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Solution;
import edu.cnu.mdi.schrodinger.model.Wave;
import edu.cnu.mdi.util.PropertyUtils;
import edu.cnu.mdi.view.AbstractViewInfo;
import edu.cnu.mdi.view.BaseView;

/** A close look at one edge: whether the wavefunction and its slope match there. */
public final class EdgeView extends BaseView {

    private static final long serialVersionUID = 1L;

    private final transient Workbench bench;
    final JComboBox<String> edges = new JComboBox<>();
    final WavePlot plot = new WavePlot("x", "\u03c8");
    /** Below: psi and its slope, on the left and right of the edge. */
    final JLabel[][] values = new JLabel[2][2];
    private final JLabel[] names = { new JLabel(), new JLabel() };
    final JLabel verdict = new JLabel(" ", SwingConstants.CENTER);
    private boolean loading;
    private int shownEdge = -1;
    private int shownLevel = -1;

    EdgeView(Workbench bench) {
        super(PropertyUtils.TITLE, "At an Edge",
                PropertyUtils.WIDTH, 480,
                PropertyUtils.HEIGHT, 400,
                PropertyUtils.USECONTAINER, false,
                PropertyUtils.VISIBLE, true);
        this.bench = bench;
        JPanel north = new JPanel(new BorderLayout());
        JPanel choice = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        choice.add(new JLabel("Edge at"));
        choice.add(edges);
        north.add(choice, BorderLayout.CENTER);
        north.add(getInfoButton(), BorderLayout.EAST);

        JPanel table = new JPanel(new GridLayout(3, 3, 4, 2));
        table.add(new JLabel(""));
        table.add(new JLabel("Just left", SwingConstants.RIGHT));
        table.add(new JLabel("Just right", SwingConstants.RIGHT));
        for (int row = 0; row < 2; row++) {
            table.add(names[row]);
            for (int side = 0; side < 2; side++) {
                values[row][side] = new JLabel(" ", SwingConstants.RIGHT);
                table.add(values[row][side]);
            }
        }
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        south.add(table, BorderLayout.CENTER);
        // Two lines are kept free so that the plot does not jump about.
        verdict.setPreferredSize(new Dimension(100, 2 * verdict.getFontMetrics(verdict.getFont()).getHeight() + 4));
        south.add(verdict, BorderLayout.SOUTH);

        add(north, BorderLayout.NORTH);
        add(plot.panel(), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        plot.setDecorations(g -> {
            plot.horizontal(g, 0, new java.awt.Color(0xcbd5e0), 1, false);
            if (!bench.potential().isSmooth()) {
                plot.vertical(g, bench.potential().edge(bench.edge()), WavePlot.PURPLE, 1.5f, true);
            }
        }, g -> { });
        addViewPopupTrigger(plot);
        edges.addActionListener(e -> {
            if (!loading) {
                bench.selectEdge(edges.getSelectedIndex());
            }
        });
        bench.addListener(this::update);
        update();
    }

    private void update() {
        Potential v = bench.potential();
        Solution w = bench.solution();
        int i = bench.edge();
        edges.setEnabled(!v.isSmooth());
        if (v.isSmooth()) {
            loading = true;
            edges.setModel(new DefaultComboBoxModel<>(new String[] { "none" }));
            loading = false;
            for (JLabel[] row : values) {
                for (JLabel value : row) {
                    value.setText("\u2013");
                }
            }
            plot.setTraces(List.of());
            plot.setNames();
            verdict.setText("<html><center>A smooth potential has no edges. \u03c8 and its slope match everywhere, "
                    + "and the curvature changes smoothly too.</center></html>");
            return;
        }
        loading = true;
        try {
            List<String> places = new ArrayList<>();
            for (int k = 0; k < v.size(); k++) {
                places.add("x = " + Scale.plain(v.edge(k)).replace('-', '\u2212')
                        + (v.units().length().isEmpty() ? "" : " " + v.units().length())
                        + (v.isWall(k) ? " (wall)" : v.delta(k) != 0 ? " (delta)" : ""));
            }
            edges.setModel(new DefaultComboBoxModel<>(places.toArray(new String[0])));
            edges.setSelectedIndex(i);
        } finally {
            loading = false;
        }
        // A wave from far away is complex, but its real part has to match by itself.
        String psiName = bench.beam() != null ? "Real part of \u03c8" : "\u03c8";
        names[0].setText(psiName);
        names[1].setText(bench.beam() != null ? "Its slope" : "Slope \u03c8\u2032");
        double y = w.atEdge(i);
        double before = w.slopeBefore(i);
        double after = w.slopeAfter(i);
        values[0][0].setText(Scale.number(y));
        values[0][1].setText(Scale.number(y));
        values[1][0].setText(Scale.number(before));
        values[1][1].setText(Scale.number(after));
        verdict.setText("<html><center>" + verdict(v, w, i) + "</center></html>");

        double x = v.edge(i);
        double reach = reach(v, w, i);
        Scale across = Scale.around(x - reach, x + reach, 5);
        double low = across.low();
        double high = across.high();
        double[][] psi = Sampler.wave(w, low, high);
        List<WavePlot.Trace> traces = new ArrayList<>();
        double most = Math.abs(y);
        double least = y;
        double top = y;
        for (double value : psi[1]) {
            least = Math.min(least, value);
            top = Math.max(top, value);
            most = Math.max(most, Math.abs(value));
        }
        // The straight lines go on past the edge. If they are the same line, only one is drawn.
        boolean same = Math.abs(after - before) <= 1e-6 * Math.max(Math.abs(before), Math.abs(after));
        traces.add(new WavePlot.Trace(psi[0], psi[1], WavePlot.BLUE, 2.5f, false));
        traces.add(line(x, y, before, low, high, WavePlot.GREEN));
        if (!same) {
            traces.add(line(x, y, after, low, high, WavePlot.ORANGE));
        }
        double room = Math.max(0.15 * (top - least), 1e-3 * Math.max(most, 1e-6));
        plot.getParameters().setXLabel(v.units().length().isEmpty() ? "x" : "x (" + v.units().length() + ")");
        plot.setScales(across, Scale.around(least - room, top + room, 5));
        plot.setTraces(traces);
        // Another edge or level is another picture. While the energy is dragged the legend should keep still.
        int level = w instanceof Wave wave && wave.isBound() ? bench.study().level() : shownLevel;
        if (i != shownEdge || level != shownLevel) {
            shownEdge = i;
            shownLevel = level;
            plot.placeBoxesAfresh();
        }
        if (same) {
            plot.setNames(psiName, "Slope, same on both sides");
        } else {
            plot.setNames(psiName, "Slope just left", "Slope just right");
        }
    }

    private static WavePlot.Trace line(double x, double y, double slope, double low, double high,
            java.awt.Color color) {
        return new WavePlot.Trace(new double[] { low, high }, new double[] { y + slope * (low - x),
                y + slope * (high - x) }, color, 1.5f, true);
    }

    /** How far to look on either side: not past the next edge, and not far enough to see many wiggles. */
    private static double reach(Potential v, Solution w, int i) {
        double reach = Double.POSITIVE_INFINITY;
        if (i > 0) {
            reach = v.edge(i) - v.edge(i - 1);
        }
        if (i < v.size() - 1) {
            reach = Math.min(reach, v.edge(i + 1) - v.edge(i));
        }
        for (int region = i; region <= i + 1; region++) {
            if (v.level(region) != Double.POSITIVE_INFINITY) {
                double k = Math.sqrt(Math.abs(w.energy() - v.level(region)) / v.kinetic());
                reach = Math.min(reach, 2 / Math.max(k, 1e-6));
            }
        }
        return 0.5 * reach;
    }

    static String verdict(Potential v, Solution w, int i) {
        if (v.isWall(i)) {
            boolean zero = w.atEdge(i) == 0 || w instanceof Wave wave && wave.isBound();
            return zero ? "At an infinite wall \u03c8 is zero, and its slope may jump."
                    : "\u03c8 should be zero at this wall, but is not. This energy is not a level.";
        }
        if (v.delta(i) != 0) {
            return "\u03c8 matches. Its slope jumps by " + Scale.number(w.slopeAfter(i) - w.slopeBefore(i))
                    + ".<br>The delta calls for (2m\u03b1/\u0127\u00b2)\u03c8 = " + Scale.number(w.jumpFromDelta(i)) + ".";
        }
        return v.level(i) == v.level(i + 1) ? "Nothing changes here, so \u03c8 and its slope both match."
                : "\u03c8 and its slope both match. Only the curvature jumps.";
    }

    @Override
    public AbstractViewInfo getViewInfo() {
        return new EdgeViewInfo();
    }

    @Override
    public Component getImageComponent() {
        return plot.getParent();
    }

    @Override
    public void prepareForExit() {
        plot.shutDown();
        super.prepareForExit();
    }
}

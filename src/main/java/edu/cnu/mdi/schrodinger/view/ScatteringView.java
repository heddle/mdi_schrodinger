package edu.cnu.mdi.schrodinger.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import edu.cnu.mdi.schrodinger.model.Beam;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Transmission;
import edu.cnu.mdi.util.PropertyUtils;
import edu.cnu.mdi.view.AbstractViewInfo;
import edu.cnu.mdi.view.BaseView;

/** How much of a wave gets through the potential, at every energy. */
public final class ScatteringView extends BaseView {

    private static final long serialVersionUID = 1L;
    private static final int REACH = 5;
    /** The lowest power of ten shown. */
    private static final double DEEPEST = -12;

    private final transient Workbench bench;
    final WavePlot plot = new WavePlot("E", "Share");
    final JComboBox<String> side = new JComboBox<>(new String[] { "the left", "the right" });
    final JCheckBox log = new JCheckBox("Logarithmic");
    final JButton zoomIn = new JButton("Zoom in");
    final JButton showAll = new JButton("Show all");
    /** T, R, and the wavelengths coming in and going out. */
    final JLabel[] values = new JLabel[4];
    final JLabel verdict = new JLabel(" ", SwingConstants.CENTER);
    private transient Potential shown;
    private transient Scale range;
    /** The energies zoomed in on, or null to show all of them. */
    private transient Scale zoom;
    private transient Transmission curve;
    private boolean dragging;
    private boolean loading;

    ScatteringView(Workbench bench) {
        super(PropertyUtils.TITLE, "Scattering",
                PropertyUtils.WIDTH, 480,
                PropertyUtils.HEIGHT, 520,
                PropertyUtils.USECONTAINER, false,
                PropertyUtils.VISIBLE, true);
        this.bench = bench;
        JPanel choice = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        choice.add(new JLabel("Comes in from"));
        choice.add(side);
        choice.add(log);
        JPanel look = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        look.add(zoomIn);
        look.add(showAll);
        zoomIn.setToolTipText("Zooms in on the green line. The mouse wheel zooms in on the mouse.");
        JPanel rows = new JPanel(new GridLayout(2, 1));
        rows.add(choice);
        rows.add(look);
        JPanel north = new JPanel(new BorderLayout());
        north.add(rows, BorderLayout.CENTER);
        north.add(getInfoButton(), BorderLayout.EAST);

        JPanel table = new JPanel(new GridLayout(4, 2, 4, 2));
        String[] names = { "Transmission T", "Reflection R", "Wavelength coming in", "Wavelength going out" };
        for (int i = 0; i < names.length; i++) {
            values[i] = new JLabel(" ", SwingConstants.RIGHT);
            table.add(new JLabel(names[i]));
            table.add(values[i]);
        }
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        south.add(table, BorderLayout.CENTER);
        // Three lines are kept free so that the plot does not jump about.
        verdict.setPreferredSize(new Dimension(100, 3 * verdict.getFontMetrics(verdict.getFont()).getHeight() + 4));
        south.add(verdict, BorderLayout.SOUTH);

        add(north, BorderLayout.NORTH);
        add(plot.panel(), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        plot.setDecorations(this::drawBehind, this::drawFront);
        addViewPopupTrigger(plot);
        EnergyMouse mouse = new EnergyMouse();
        plot.addMouseListener(mouse);
        plot.addMouseMotionListener(mouse);
        plot.addMouseWheelListener(mouse);
        side.addActionListener(e -> {
            if (!loading) {
                bench.comeFromRight(side.getSelectedIndex() == 1);
            }
        });
        log.addActionListener(e -> {
            update();
            plot.placeBoxesAfresh();
        });
        zoomIn.addActionListener(e -> zoom(bench.energy(), true));
        showAll.addActionListener(e -> showAll());
        bench.addListener(this::update);
        update();
    }

    private void update() {
        Potential v = bench.potential();
        Beam beam = bench.beam();
        loading = true;
        try {
            boolean right = beam != null ? beam.fromRight() : bench.study().fromRight();
            side.setSelectedIndex(right ? 1 : 0);
            // With the energy below the potential on one side, nothing can come from there.
            side.setEnabled(beam != null && Beam.canEnter(v, beam.energy(), !right));
        } finally {
            loading = false;
        }
        if (zoom != null && zoom.high() <= v.threshold()) {
            zoom = null;
        }
        showCurve(v);
        zoomIn.setEnabled(beam != null);
        showAll.setEnabled(zoom != null);
        String length = v.units().length().isEmpty() ? "" : " " + v.units().length();
        if (beam == null) {
            for (JLabel value : values) {
                value.setText("\u2013");
            }
        } else {
            double in = v.level(beam.fromRight() ? v.size() : 0);
            double out = v.level(beam.fromRight() ? 0 : v.size());
            values[0].setText(share(beam.transmission()));
            values[1].setText(share(beam.reflection()));
            values[2].setText(Scale.number(wavelength(v, beam.energy() - in)) + length);
            values[3].setText(beam.energy() > out ? Scale.number(wavelength(v, beam.energy() - out)) + length : "\u2013");
        }
        verdict.setText("<html><center>" + verdict(v, beam) + "</center></html>");
    }

    void showAll() {
        zoom = null;
        update();
    }

    /** Halves or doubles the range of energies, roughly, keeping one energy in it. */
    private void zoom(double center, boolean in) {
        Potential v = bench.potential();
        if (v.threshold() == Double.POSITIVE_INFINITY) {
            return;
        }
        Scale all = everything(v);
        Scale next = range.zoomed(center, in, v.threshold());
        if (next.high() - next.low() >= all.high() - all.low()) {
            zoom = null;
        } else if (next.high() - next.low() > 1e-5 * (all.high() - all.low())) {
            zoom = next;
        }
        update();
    }

    private Scale everything(Potential v) {
        return Scale.around(v.threshold(), Math.max(Workbench.beamTop(v), bench.energy()), 6);
    }

    private void showCurve(Potential v) {
        String unit = v.units().energy();
        plot.getParameters().setXLabel(unit.isEmpty() ? "E" : "E (" + unit + ")");
        plot.getParameters().setYLabel(log.isSelected() ? "Power of ten of T" : "Share");
        if (v.threshold() == Double.POSITIVE_INFINITY) {
            shown = null;
            plot.setScales(new Scale(0, 1, 0.2, 1), new Scale(0, 1.2, 0.2, 1));
            plot.setTraces(List.of());
            plot.setNames();
            return;
        }
        // The axis keeps still under the mouse.
        Scale wanted = dragging && range != null ? range : zoom != null ? zoom : everything(v);
        if (!v.equals(shown) || !wanted.equals(range)) {
            shown = v;
            range = wanted;
            curve = Transmission.between(v, Math.max(v.threshold(), range.low()), range.high());
        }
        double[] e = curve.energies();
        double[] t = new double[e.length];
        double[] r = new double[e.length];
        double least = 0;
        for (int i = 0; i < e.length; i++) {
            double value = curve.transmission()[i];
            t[i] = !log.isSelected() ? value : value > 0 ? Math.log10(value) : Double.NaN;
            r[i] = 1 - value;
            // The very start is always at zero, and would stretch the axis for nothing.
            if (e[i] > v.threshold() + 0.01 * (range.high() - v.threshold()) && !Double.isNaN(t[i])) {
                least = Math.min(least, t[i]);
            }
        }
        WavePlot.Trace through = new WavePlot.Trace(e, t, WavePlot.BLUE, 2, false);
        if (log.isSelected()) {
            plot.setScales(range, Scale.around(Math.max(DEEPEST, Math.min(-1, least)), 0.1, 6));
            plot.setTraces(List.of(through));
            plot.setNames("T");
        } else {
            plot.setScales(range, new Scale(0, 1.2, 0.2, 1));
            // T is drawn last, to be on top.
            plot.setTraces(List.of(new WavePlot.Trace(e, r, WavePlot.ORANGE, 1.5f, true), through));
            plot.setNames("Reflection R", "Transmission T");
        }
    }

    private void drawBehind(Graphics2D g2) {
        Potential v = bench.potential();
        double top = v.highest();
        if (v.threshold() < Double.POSITIVE_INFINITY && top > v.threshold()) {
            plot.vertical(g2, top, new Color(0xa0aec0), 1, true);
            g2.setColor(WavePlot.GRAY);
            Rectangle frame = plot.getActiveBounds();
            g2.drawString("top of V", (float) plot.screenX(top) + 4, frame.y + g2.getFontMetrics().getAscent() + 3);
        }
    }

    private void drawFront(Graphics2D g2) {
        if (bench.beam() != null) {
            plot.vertical(g2, bench.energy(), WavePlot.GREEN, 2, false);
        }
    }

    private static double wavelength(Potential v, double kinetic) {
        return 2 * Math.PI / Math.sqrt(kinetic / v.kinetic());
    }

    /** A share that may be very small. */
    static String share(double value) {
        return value > 0 && value < 1e-3 ? String.format(Locale.US, "%.3e", value).replace('-', '\u2212')
                : String.format(Locale.US, "%.4f", value);
    }

    static String verdict(Potential v, Beam beam) {
        if (v.threshold() == Double.POSITIVE_INFINITY) {
            return "The particle is shut in between two walls, so nothing can come in.";
        }
        if (beam == null) {
            return "This energy is too low to come in from far away. Click the plot, or drag the energy above "
                    + Scale.plain(v.threshold()).replace('-', '\u2212')
                    + (v.units().energy().isEmpty() ? "" : " " + v.units().energy()) + ".";
        }
        double far = v.level(beam.fromRight() ? 0 : v.size());
        if (far == Double.POSITIVE_INFINITY) {
            return "The wall throws everything back. The wave and its echo are equally strong, and make a standing wave.";
        }
        if (beam.energy() <= far) {
            return "E is not above V on the far side, so everything comes back, though \u03c8 reaches a little way in.";
        }
        boolean blocked = beam.energy() < v.highest() || v.deltas().stream().anyMatch(d -> d > 0);
        if (blocked) {
            return beam.transmission() > 0.5
                    ? "A classical particle could not get past, yet most of the wave does."
                    : "Tunneling: a classical particle could not get past, but part of the wave does.";
        }
        return beam.reflection() < 1e-4 ? "Practically nothing is thrown back."
                : "A classical particle would always get past, but part of the wave is thrown back.";
    }

    /** Sets the energy by a click, or by dragging its line. */
    private final class EnergyMouse extends MouseAdapter {

        /** Turns of the wheel not acted on yet. A trackpad sends many small ones. */
        private double turned;

        private boolean onLine(MouseEvent e) {
            return bench.beam() != null && plot.getActiveBounds() != null
                    && plot.getActiveBounds().contains(e.getPoint())
                    && Math.abs(plot.screenX(bench.energy()) - e.getX()) <= REACH;
        }

        private void go(MouseEvent e) {
            Potential v = bench.potential();
            if (v.threshold() < Double.POSITIVE_INFINITY) {
                Rectangle frame = plot.getActiveBounds();
                double x = plot.dataX(Math.max(frame.x, Math.min(frame.x + frame.width, e.getX())));
                bench.tryEnergy(Math.max(x, v.threshold() + 1e-3 * (range.high() - range.low())));
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            plot.setCursor(Cursor.getPredefinedCursor(onLine(e) ? Cursor.E_RESIZE_CURSOR : Cursor.DEFAULT_CURSOR));
        }

        @Override
        public void mousePressed(MouseEvent e) {
            dragging = SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger() && onLine(e);
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (dragging) {
                go(e);
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (dragging) {
                dragging = false;
                update();
            }
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            turned += e.getPreciseWheelRotation();
            if (Math.abs(turned) >= 1 && plot.getActiveBounds() != null) {
                boolean in = turned < 0;
                turned = 0;
                zoom(plot.dataX(e.getX()), in);
            }
        }

        @Override
        public void mouseClicked(MouseEvent e) {
            if (SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger() && plot.getActiveBounds() != null
                    && plot.getActiveBounds().contains(e.getPoint())) {
                go(e);
            }
        }
    }

    @Override
    public AbstractViewInfo getViewInfo() {
        return new ScatteringViewInfo();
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

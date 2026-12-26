package edu.cnu.mdi.schrodinger.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

import edu.cnu.mdi.schrodinger.model.Bands;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Shape;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.util.PropertyUtils;
import edu.cnu.mdi.view.AbstractViewInfo;
import edu.cnu.mdi.view.BaseView;

/** The energy bands of the potential repeated without end. */
public final class BandsView extends BaseView {

    private static final long serialVersionUID = 1L;
    /** The number of bands found. */
    private static final int BANDS = 6;
    private static final int SHOWN = 4;

    private record Key(Potential potential, Study.Crystal crystal) {
    }

    private final transient Workbench bench;
    final WavePlot plot = new WavePlot("k", "E");
    final JTextField period = new JTextField(6);
    final JButton automatic = new JButton("Automatic");
    final JButton zoomIn = new JButton("Zoom in");
    final JButton showAll = new JButton("Show all");
    final JCheckBox free = new JCheckBox("Free particle");
    final DefaultTableModel rows = new DefaultTableModel(
            new String[] { "Band", "From", "To", "Gap above", "Mass at bottom" }, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JLabel verdict = new JLabel(" ", SwingConstants.CENTER);
    /** Waits until the potential has stopped changing before working everything out. */
    private final Timer settled = new Timer(100, e -> workOut());
    private transient Key shown;
    private transient Bands bands;
    private transient Scale range;
    /** The energies zoomed in on, or null to show all of them. */
    private transient Scale zoom;
    private String problem = "";
    private boolean loading;

    BandsView(Workbench bench) {
        super(PropertyUtils.TITLE, "Bands",
                PropertyUtils.WIDTH, 480,
                PropertyUtils.HEIGHT, 620,
                PropertyUtils.USECONTAINER, false,
                PropertyUtils.VISIBLE, true);
        this.bench = bench;
        settled.setRepeats(false);
        JPanel choice = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        choice.add(new JLabel("Repeats every"));
        choice.add(period);
        choice.add(automatic);
        JPanel look = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        look.add(zoomIn);
        look.add(showAll);
        look.add(free);
        zoomIn.setToolTipText("Zooms in on the green line. The mouse wheel zooms in on the mouse.");
        JPanel both = new JPanel(new java.awt.GridLayout(2, 1));
        both.add(choice);
        both.add(look);
        JPanel north = new JPanel(new BorderLayout());
        north.add(both, BorderLayout.CENTER);
        north.add(getInfoButton(), BorderLayout.EAST);

        JTable table = new JTable(rows);
        table.getTableHeader().setReorderingAllowed(false);
        JScrollPane pane = new JScrollPane(table);
        pane.setPreferredSize(new Dimension(300,
                BANDS * table.getRowHeight() + table.getTableHeader().getPreferredSize().height + 4));
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        south.add(pane, BorderLayout.CENTER);
        // Two lines are kept free so that the plot does not jump about.
        verdict.setPreferredSize(new Dimension(100, 2 * verdict.getFontMetrics(verdict.getFont()).getHeight() + 4));
        south.add(verdict, BorderLayout.SOUTH);

        add(north, BorderLayout.NORTH);
        add(plot.panel(), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        plot.setDecorations(this::drawBehind, this::drawFront);
        plot.setToolTipText("Click to choose an energy");
        addViewPopupTrigger(plot);
        plot.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger() && bands != null
                        && plot.getActiveBounds() != null && plot.getActiveBounds().contains(e.getPoint())) {
                    bench.tryEnergy(plot.dataY(e.getY()));
                }
            }
        });
        plot.addMouseWheelListener(new MouseAdapter() {
            /** Turns of the wheel not acted on yet. A trackpad sends many small ones. */
            private double turned;

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                turned += e.getPreciseWheelRotation();
                if (Math.abs(turned) >= 1 && plot.getActiveBounds() != null) {
                    boolean in = turned < 0;
                    turned = 0;
                    zoom(plot.dataY(e.getY()), in);
                }
            }
        });
        zoomIn.addActionListener(e -> {
            if (bands != null) {
                // The green line goes to the middle, or a band near the bottom would be cut in half.
                double half = (range.high() - range.low()) / 2;
                range = new Scale(bench.energy() - half, bench.energy() + half, range.step(), range.decimals());
                zoom(bench.energy(), true);
            }
        });
        showAll.addActionListener(e -> {
            zoom = null;
            draw();
        });
        period.addActionListener(e -> read());
        period.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                read();
            }
        });
        automatic.addActionListener(e -> bench.repeatEvery(null));
        free.addActionListener(e -> {
            draw();
            plot.placeBoxesAfresh();
        });
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                update();
            }
        });
        bench.addListener(this::update);
        update();
    }

    private Key key() {
        return new Key(bench.potential(), bench.study().crystal());
    }

    private void update() {
        if (key().equals(shown)) {
            draw();
        } else {
            settled.restart();
        }
    }

    private void read() {
        if (loading || !period.isEnabled() || period.getText().equals(period.getClientProperty("shown"))) {
            return;
        }
        try {
            bench.repeatEvery(period.getText().isBlank() ? null : (Double) Scale.parse(period.getText()));
        } catch (NumberFormatException e) {
            say("\u201c" + period.getText() + "\u201d is not a number.");
        } catch (IllegalArgumentException e) {
            say(e.getMessage());
        }
    }

    private void say(String text) {
        verdict.setText("<html><center>" + text.replace("<", "&lt;") + "</center></html>");
    }

    /** Finds the bands now, if anything has changed. */
    void workOut() {
        settled.stop();
        Key key = key();
        if (key.equals(shown) || !isVisible()) {
            return;
        }
        shown = key;
        zoom = null;
        Study study = bench.study();
        boolean row = study.shape() != null && study.shape().kind() == Shape.Kind.ROW;
        try {
            Bands.Cell cell = Bands.cell(study);
            bands = new Bands(cell, BANDS);
            show(shortest(cell.period()));
        } catch (IllegalArgumentException e) {
            bands = null;
            problem = e.getMessage();
            show(study.crystal() == null || study.crystal().period() == null ? ""
                    : shortest(study.crystal().period()));
        }
        // A row of wells has its own spacing.
        period.setEnabled(!row);
        automatic.setEnabled(!row && study.crystal() != null && study.crystal().period() != null);
        rows.setRowCount(0);
        if (bands != null) {
            List<Bands.Band> all = bands.bands();
            for (int i = 0; i < all.size(); i++) {
                Bands.Band band = all.get(i);
                double gap = i + 1 < all.size() ? all.get(i + 1).low() - band.high() : Double.NaN;
                // Rounding leaves something tiny where two bands touch.
                boolean touches = gap < 1e-7 * (all.get(all.size() - 1).high() - all.get(0).low());
                rows.addRow(new String[] { String.valueOf(i + 1), Scale.number(band.low()), Scale.number(band.high()),
                        Double.isNaN(gap) ? "\u2013" : touches ? "0" : Scale.number(gap),
                        Double.isNaN(band.lowMass()) ? "\u2013" : Scale.number(band.lowMass()) + " m" });
            }
        }
        draw();
        plot.placeBoxesAfresh();
    }

    private void show(String text) {
        loading = true;
        period.setText(text);
        period.putClientProperty("shown", text);
        loading = false;
    }

    private static String shortest(double value) {
        return new java.math.BigDecimal(value).round(new java.math.MathContext(6)).stripTrailingZeros().toPlainString();
    }

    Bands bands() {
        return bands;
    }

    private Scale everything() {
        List<Bands.Band> all = bands.bands();
        double low = all.get(0).low();
        double high = all.get(SHOWN - 1).high();
        double room = 0.05 * (high - low);
        return Scale.around(low - room, high + room, 8);
    }

    /** Halves or doubles the range of energies, roughly, keeping one energy in it. */
    private void zoom(double center, boolean in) {
        if (bands == null) {
            return;
        }
        Scale all = everything();
        Scale next = range.zoomed(center, in, all.low());
        if (next.high() - next.low() >= all.high() - all.low()) {
            zoom = null;
        } else if (next.high() - next.low() > 1e-5 * (all.high() - all.low())) {
            zoom = next;
        }
        draw();
    }

    private void draw() {
        Potential v = bench.potential();
        String energy = v.units().energy();
        plot.getParameters().setXLabel(v.units().length().isEmpty() ? "k" : "k (1/" + v.units().length() + ")");
        plot.getParameters().setYLabel(energy.isEmpty() ? "E" : "E (" + energy + ")");
        zoomIn.setEnabled(bands != null);
        showAll.setEnabled(bands != null && zoom != null);
        if (bands == null) {
            plot.setTraces(List.of());
            plot.setNames();
            say(problem);
            return;
        }
        List<Bands.Band> all = bands.bands();
        range = zoom != null ? zoom : everything();
        double edge = Math.PI / bands.period();
        List<WavePlot.Trace> traces = new ArrayList<>();
        for (Bands.Band band : all) {
            // The same to the left as to the right.
            int n = band.k().length;
            double[] k = new double[2 * n + 1];
            double[] e = new double[2 * n + 1];
            for (int i = 0; i < n; i++) {
                k[i] = -band.k()[i];
                e[i] = band.energy()[i];
                k[n + 1 + i] = band.k()[i];
                e[n + 1 + i] = band.energy()[i];
            }
            e[n] = Double.NaN;
            traces.add(new WavePlot.Trace(k, e, WavePlot.BLUE, 2.5f, false));
        }
        if (free.isSelected()) {
            traces.add(1, folded(edge, everything().high()));
        }
        // The ends of the range of k are the edges of the first zone, whatever numbers they are.
        plot.setScales(new Scale(-edge, edge, edge / 2, decimals(edge / 2)), range);
        plot.setTraces(traces);
        if (free.isSelected()) {
            plot.setNames("Bands", "Free particle");
        } else {
            plot.setNames();
        }
        say(verdict(energy.isEmpty() ? "" : " " + energy, v.units().length().isEmpty() ? "" : " 1/" + v.units().length()));
    }

    private static int decimals(double step) {
        return (int) Math.max(1, 2 - Math.floor(Math.log10(step)));
    }

    /** The energy of a free particle, with k moved back into the range shown. */
    private WavePlot.Trace folded(double edge, double top) {
        Potential one = bands.potential();
        // Next to the crystal, its mean potential is what a fast particle feels.
        double mean = 0;
        for (int i = 0; i < one.size(); i++) {
            double end = i + 1 < one.size() ? one.edge(i + 1) : one.edge(0) + bands.period();
            mean += (one.level(i + 1) * (end - one.edge(i)) + one.delta(i)) / bands.period();
        }
        List<double[]> points = new ArrayList<>();
        for (int zone = -BANDS; zone <= BANDS; zone++) {
            for (int i = 0; i <= 60; i++) {
                double k = -edge + 2 * edge * i / 60;
                double whole = k + 2 * edge * zone;
                double e = mean + one.kinetic() * whole * whole;
                points.add(new double[] { k, e <= top + (top - mean) ? e : Double.NaN });
            }
            points.add(new double[] { 0, Double.NaN });
        }
        return new WavePlot.Trace(points.stream().mapToDouble(p -> p[0]).toArray(),
                points.stream().mapToDouble(p -> p[1]).toArray(), WavePlot.ORANGE, 1.2f, true);
    }

    private String verdict(String energy, String wavenumber) {
        double e = bench.energy();
        int band = bands.bandAt(e);
        String here = "E = " + Scale.number(e) + energy + " ";
        if (band > 0) {
            return here + "is in band " + band + ", at k = \u00b1" + Scale.number(bands.kAt(e)) + wavenumber
                    + ". Such a wave goes on through the crystal forever.";
        }
        if (e < bands.bands().get(0).low()) {
            return here + "is below the first band.";
        }
        if (e > bands.bands().get(BANDS - 1).high()) {
            return here + "is above the bands found here.";
        }
        return here + "is in a gap. A wave with this energy dies away in the crystal.";
    }

    private void drawBehind(Graphics2D g2) {
        if (bands == null) {
            return;
        }
        Rectangle frame = plot.getActiveBounds();
        g2.setColor(new Color(0xe6eefa));
        for (Bands.Band band : bands.bands()) {
            double top = plot.screenY(band.high());
            g2.fill(new Rectangle2D.Double(frame.x, top, frame.width, Math.max(1, plot.screenY(band.low()) - top)));
        }
        for (double level : bench.energies()) {
            plot.horizontal(g2, level, new Color(0x94a3b8), 1, true);
        }
    }

    private void drawFront(Graphics2D g2) {
        if (bands == null) {
            return;
        }
        double e = bench.energy();
        plot.horizontal(g2, e, WavePlot.GREEN, 1.5f, false);
        if (bands.bandAt(e) > 0) {
            for (int side = -1; side <= 1; side += 2) {
                double x = plot.screenX(side * bands.kAt(e));
                g2.fill(new java.awt.geom.Ellipse2D.Double(x - 4, plot.screenY(e) - 4, 8, 8));
            }
        }
    }

    @Override
    public AbstractViewInfo getViewInfo() {
        return new BandsViewInfo();
    }

    @Override
    public Component getImageComponent() {
        return plot.getParent();
    }

    @Override
    public void prepareForExit() {
        settled.stop();
        plot.shutDown();
        super.prepareForExit();
    }
}

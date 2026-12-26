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
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import edu.cnu.mdi.schrodinger.model.Motion;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Start;
import edu.cnu.mdi.util.PropertyUtils;
import edu.cnu.mdi.view.AbstractViewInfo;
import edu.cnu.mdi.view.BaseView;

/** A wave that moves: a packet that meets the potential, or two levels mixed. */
public final class PacketView extends BaseView {

    private static final long serialVersionUID = 1L;
    /** How much faster each choice of speed is than normal. */
    private static final double[] SPEEDS = { 0.25, 1, 4 };

    /** Everything the motion depends on. */
    private record Key(Potential potential, double energy, int level, boolean right, Start start) {
    }

    /**
     * What is worked out for a key.
     *
     * @param motion  the motion, or null if there is none
     * @param problem the reason why there is none
     * @param t       times, from the start to the end
     * @param shares  the shares left, inside and right at each time, but the mean position first if it starts inside
     * @param highest the most that the density ever gets to
     */
    private record Result(Key key, boolean mix, int lower, Motion motion, String problem, double[] t, double[][] shares,
            double highest) {
    }

    private final transient Workbench bench;
    final WavePlot plot = new WavePlot("x", "|\u03c8|\u00b2");
    final WavePlot history = new WavePlot("t", "Probability");
    final JComboBox<String> kind = new JComboBox<>(new String[] { "A packet", "Two levels mixed" });
    final JComboBox<String> side = new JComboBox<>(new String[] { "from the left", "from the right" });
    final JTextField center = new JTextField(6);
    final JTextField width = new JTextField(6);
    final JButton automatic = new JButton("Automatic");
    final JButton play = new JButton("Play");
    final JButton rewind = new JButton("Start over");
    private final JComboBox<String> speed = new JComboBox<>(new String[] { "Slow", "Normal", "Fast" });
    final JCheckBox parts = new JCheckBox("Real and imaginary parts");
    private final JLabel[] names = new JLabel[6];
    final JLabel[] values = new JLabel[6];
    final JLabel message = new JLabel(" ", SwingConstants.CENTER);

    /** Waits until the potential has stopped changing before working everything out. */
    private final Timer settled = new Timer(150, e -> workOutLater());
    private final Timer clock = new Timer(33, e -> tick());
    private long lastTick;
    private transient Key shown;
    private transient Motion motion;
    private transient SwingWorker<Result, Void> worker;
    private double time;
    private double highest;
    private boolean loading;

    PacketView(Workbench bench) {
        super(PropertyUtils.TITLE, "Wave Packet",
                PropertyUtils.WIDTH, 480,
                PropertyUtils.HEIGHT, 640,
                PropertyUtils.USECONTAINER, false,
                PropertyUtils.VISIBLE, true);
        this.bench = bench;
        settled.setRepeats(false);
        speed.setSelectedIndex(1);

        JPanel start = row(new JLabel("Start"), kind, side);
        JPanel place = row(new JLabel("Center"), center, new JLabel("Width \u03c3x"), width, automatic);
        JPanel run = row(play, rewind, speed, parts);
        JPanel rows = new JPanel(new GridLayout(3, 1));
        rows.add(start);
        rows.add(place);
        rows.add(run);
        JPanel north = new JPanel(new BorderLayout());
        north.add(rows, BorderLayout.CENTER);
        JPanel corner = new JPanel(new BorderLayout());
        corner.add(getInfoButton(), BorderLayout.NORTH);
        north.add(corner, BorderLayout.EAST);

        JPanel plots = new JPanel(new GridLayout(2, 1));
        plots.add(plot.panel());
        plots.add(history.panel());

        JPanel table = new JPanel(new GridLayout(values.length, 2, 4, 2));
        for (int i = 0; i < values.length; i++) {
            names[i] = new JLabel(" ");
            values[i] = new JLabel(" ", SwingConstants.RIGHT);
            table.add(names[i]);
            table.add(values[i]);
        }
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        south.add(table, BorderLayout.CENTER);
        // Two lines are kept free so that the plots do not jump about.
        message.setPreferredSize(new Dimension(100, 2 * message.getFontMetrics(message.getFont()).getHeight() + 4));
        south.add(message, BorderLayout.SOUTH);

        add(north, BorderLayout.NORTH);
        add(plots, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        plot.setDecorations(this::drawBehind, this::drawFront);
        history.setDecorations(g -> { }, g -> {
            if (motion != null) {
                history.vertical(g, time, WavePlot.GREEN, 2, false);
            }
        });
        addViewPopupTrigger(plot);
        addViewPopupTrigger(history);
        listen();
        bench.addListener(this::update);
        update();
    }

    private static JPanel row(Component... parts) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        for (Component part : parts) {
            row.add(part);
        }
        return row;
    }

    private void listen() {
        kind.addActionListener(e -> {
            if (!loading) {
                bench.startPacket(bench.start().withMix(kind.getSelectedIndex() == 1));
            }
        });
        side.addActionListener(e -> {
            if (!loading) {
                // A place on the old side would bring it back from there.
                bench.startPacket(bench.start().withCenter(null));
                bench.comeFromRight(side.getSelectedIndex() == 1);
            }
        });
        automatic.addActionListener(e -> bench.startPacket(Start.AUTOMATIC));
        for (JTextField field : new JTextField[] { center, width }) {
            field.addActionListener(e -> read(field));
            field.addFocusListener(new FocusAdapter() {
                @Override
                public void focusLost(FocusEvent e) {
                    read(field);
                }
            });
        }
        play.addActionListener(e -> {
            if (clock.isRunning()) {
                stop();
            } else {
                start();
            }
        });
        rewind.addActionListener(e -> goTo(0));
        parts.addActionListener(e -> {
            scale();
            showWave();
        });
        plot.setToolTipText("Click to start the packet there");
        plot.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger() && inside(plot, e) && motion != null
                        && !bench.start().mix()) {
                    double pixel = plot.getWorld().width / plot.getActiveBounds().width;
                    double step = Scale.around(0, pixel, 1).step();
                    bench.startPacket(bench.start().withCenter(
                            Double.valueOf(Scale.plain(Math.rint(plot.dataX(e.getX()) / step) * step))));
                }
            }
        });
        history.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
        MouseAdapter scrub = new MouseAdapter() {
            private boolean held;

            @Override
            public void mousePressed(MouseEvent e) {
                held = SwingUtilities.isLeftMouseButton(e) && !e.isPopupTrigger() && inside(history, e);
                mouseDragged(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (held) {
                    stop();
                    goTo(history.dataX(e.getX()));
                }
            }
        };
        history.addMouseListener(scrub);
        history.addMouseMotionListener(scrub);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                update();
            }
        });
    }

    private static boolean inside(WavePlot plot, MouseEvent e) {
        return plot.getActiveBounds() != null && plot.getActiveBounds().contains(e.getPoint());
    }

    private void read(JTextField field) {
        if (loading || motion == null && field.getText().isBlank()) {
            return;
        }
        String now = field == center ? centerText() : widthText();
        if (field.getText().trim().equals(now)) {
            return;
        }
        try {
            Double value = field.getText().isBlank() ? null : Scale.parse(field.getText());
            Start start = bench.start();
            bench.startPacket(field == center ? start.withCenter(value) : start.withWidth(value));
        } catch (NumberFormatException e) {
            say("\u201c" + field.getText() + "\u201d is not a number.");
        } catch (IllegalArgumentException e) {
            say(e.getMessage());
        }
    }

    private String centerText() {
        return motion == null || Double.isNaN(motion.center()) ? "" : shortest(motion.center());
    }

    private String widthText() {
        return motion == null || Double.isNaN(motion.width()) ? "" : shortest(motion.width());
    }

    private static String shortest(double value) {
        return new java.math.BigDecimal(value).round(new java.math.MathContext(5)).stripTrailingZeros()
                .toPlainString().replaceFirst("^-?0$", "0");
    }

    private void say(String text) {
        message.setText("<html><center>" + text.replace("<", "&lt;") + "</center></html>");
    }

    private Key key() {
        boolean right = bench.beam() != null ? bench.beam().fromRight() : bench.study().fromRight();
        return new Key(bench.potential(), bench.energy(), bench.level(), right, bench.start());
    }

    private void update() {
        if (!key().equals(shown)) {
            stop();
            // Behind other views it would be work for nothing. It catches up when it is next painted.
            if (isSeen()) {
                settled.restart();
            }
        }
    }

    /** Whether any of this view can be seen past the views in front of it. */
    private boolean isSeen() {
        if (!isVisible() || getParent() == null) {
            return false;
        }
        for (int i = 0; i <= 8; i++) {
            for (int j = 0; j <= 8; j++) {
                int x = getX() + 2 + (getWidth() - 5) * i / 8;
                int y = getY() + 2 + (getHeight() - 5) * j / 8;
                if (getParent().getComponentAt(x, y) == this) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Works out the motion in the background, if anything has changed, and shows it when it is ready. */
    private void workOutLater() {
        Key key = key();
        // It may have been painted for a moment only, while other views moved in front of it.
        if (key.equals(shown) || worker != null || !isSeen()) {
            return;
        }
        List<Double> energies = bench.energies();
        say("Working it out\u2026");
        worker = new SwingWorker<>() {
            @Override
            protected Result doInBackground() {
                return solve(key, energies);
            }

            @Override
            protected void done() {
                worker = null;
                if (!key().equals(key)) {
                    // Something changed in the meantime.
                    update();
                } else if (!key.equals(shown)) {
                    try {
                        show(get());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (java.util.concurrent.ExecutionException e) {
                        throw new IllegalStateException(e.getCause());
                    }
                }
            }
        };
        worker.execute();
    }

    /** Works out the motion now, if anything has changed. */
    void workOut() {
        settled.stop();
        Key key = key();
        if (!key.equals(shown)) {
            show(solve(key, bench.energies()));
        }
    }

    private static Result solve(Key key, List<Double> energies) {
        boolean mix = key.start().mix() && energies.size() > 1;
        int lower = Math.max(1, Math.min(key.level(), energies.size() - 1));
        Motion m;
        try {
            m = mix ? Motion.mix(key.potential(), lower, energies)
                    : Motion.packet(key.potential(), key.energy(), key.right(), key.start());
        } catch (IllegalArgumentException e) {
            return new Result(key, mix, lower, null, e.getMessage(), null, null, 0);
        }
        int count = (int) Math.max(150, Math.min(600, 20 * m.duration() / m.pace()));
        double[] t = new double[count + 1];
        double[][] y = new double[3][count + 1];
        double[] most = new double[count + 1];
        IntStream.rangeClosed(0, count).parallel().forEach(i -> {
            t[i] = m.duration() * i / count;
            Motion.Snapshot s = m.at(t[i]);
            y[0][i] = m.kind() == Motion.Kind.PASSING ? s.left() : s.mean();
            y[1][i] = s.inside();
            y[2][i] = s.right();
            for (int p = 0; p < s.re().length; p++) {
                most[i] = Math.max(most[i], s.re()[p] * s.re()[p] + s.im()[p] * s.im()[p]);
            }
        });
        return new Result(key, mix, lower, m, null, t, y, java.util.Arrays.stream(most).max().orElse(1));
    }

    private void show(Result result) {
        Key key = result.key();
        shown = key;
        stop();
        time = 0;
        Potential v = key.potential();
        boolean mix = result.mix();
        int lower = result.lower();
        motion = result.motion();
        highest = result.highest();
        loading = true;
        try {
            kind.setEnabled(bench.energies().size() > 1);
            kind.setSelectedIndex(mix ? 1 : 0);
            kind.setToolTipText(mix ? "Levels " + lower + " and " + (lower + 1) + ", half each" : null);
            side.setEnabled(!mix);
            side.setSelectedIndex(key.right() ? 1 : 0);
            center.setEnabled(!mix);
            width.setEnabled(!mix);
            automatic.setEnabled(!mix && (key.start().center() != null || key.start().width() != null));
            if (motion != null) {
                center.setText(centerText());
                width.setText(widthText());
            }
        } finally {
            loading = false;
        }
        for (Component control : new Component[] { play, rewind, parts }) {
            control.setEnabled(motion != null);
        }
        labels(v);
        if (motion == null) {
            plot.setTraces(List.of());
            history.setTraces(List.of());
            history.setNames();
            say(result.problem());
            return;
        }
        showHistory(v, result.t(), result.shares());
        history.placeBoxesAfresh();
        scale();
        showWave();
        say(mix ? "Levels " + lower + " and " + (lower + 1) + ", half each. Alone, neither of them would move."
                : motion.kind() == Motion.Kind.PASSING
                        ? "Press Play, or drag the green line. Click in the upper plot to start somewhere else."
                        : "It starts inside. Press Play, or drag the green line.");
    }

    private void labels(Potential v) {
        String[] text = { "Left of the potential", "Inside it", "Right of it", "Mean position", "Energy",
                "Gets through, says Scattering" };
        for (int i = 0; i < text.length; i++) {
            names[i].setText(text[i]);
            values[i].setText("\u2013");
        }
        String length = v.units().length().isEmpty() ? "" : " (" + v.units().length() + ")";
        String unit = v.units().time().isEmpty() ? "" : " (" + v.units().time() + ")";
        plot.getParameters().setXLabel("x" + length);
        history.getParameters().setXLabel("t" + unit);
        history.getParameters().setYLabel(passing() ? "Probability" : "\u27e8x\u27e9" + length);
    }

    private boolean passing() {
        return motion != null && motion.kind() == Motion.Kind.PASSING;
    }

    /** Plots how the wave gets on over the whole time. */
    private void showHistory(Potential v, double[] t, double[][] y) {
        Motion m = motion;
        Scale across = Scale.around(0, m.duration(), 6);
        if (passing()) {
            List<WavePlot.Trace> traces = new ArrayList<>();
            traces.add(new WavePlot.Trace(t, y[0], WavePlot.BLUE, 2, false));
            traces.add(new WavePlot.Trace(t, y[2], WavePlot.ORANGE, 2, false));
            boolean room = v.size() > 1;
            if (room) {
                traces.add(new WavePlot.Trace(t, y[1], WavePlot.PURPLE, 2, true));
            }
            history.setScales(across, new Scale(0, 1.2, 0.2, 1));
            history.setTraces(traces);
            if (room) {
                history.setNames("Left", "Right", "Inside");
            } else {
                history.setNames("Left", "Right");
            }
        } else {
            double least = Double.POSITIVE_INFINITY;
            double greatest = Double.NEGATIVE_INFINITY;
            for (double mean : y[0]) {
                least = Math.min(least, mean);
                greatest = Math.max(greatest, mean);
            }
            // A mean that hardly moves should look like that.
            double small = 0.1 * (m.high() - m.low());
            double middle = (least + greatest) / 2;
            history.setScales(across, Scale.around(Math.min(least, middle - small), Math.max(greatest, middle + small), 5));
            history.setTraces(List.of(new WavePlot.Trace(t, y[0], WavePlot.BLUE, 2, false)));
            history.setNames();
        }
    }

    private void scale() {
        if (motion == null) {
            return;
        }
        Scale round = Scale.around(motion.low(), motion.high(), Motion.VIEW_STEPS);
        double most = 1.05 * highest;
        plot.setScales(round, parts.isSelected() ? Scale.around(-Math.sqrt(most), Math.sqrt(most), 4)
                : Scale.around(0, most, 4));
        plot.getParameters().setYLabel(parts.isSelected() ? "\u03c8" : "|\u03c8|\u00b2");
    }

    private void showWave() {
        if (motion == null) {
            return;
        }
        Motion.Snapshot s = motion.at(time);
        if (parts.isSelected()) {
            plot.setTraces(List.of(new WavePlot.Trace(motion.x(), s.re(), WavePlot.BLUE, 2, false),
                    new WavePlot.Trace(motion.x(), s.im(), WavePlot.GRAY, 1.5f, false)));
        } else {
            double[] density = new double[s.re().length];
            for (int i = 0; i < density.length; i++) {
                density[i] = s.re()[i] * s.re()[i] + s.im()[i] * s.im()[i];
            }
            plot.setTraces(List.of(new WavePlot.Trace(motion.x(), density, WavePlot.BLUE, 2, false)));
        }
        Potential v = shown.potential();
        String length = v.units().length().isEmpty() ? "" : " " + v.units().length();
        String energy = v.units().energy().isEmpty() ? "" : " " + v.units().energy();
        values[0].setText(v.leftWall() ? "\u2013" : ScatteringView.share(s.left()));
        values[1].setText(v.size() == 1 ? "\u2013" : ScatteringView.share(s.inside()));
        values[2].setText(v.rightWall() ? "\u2013" : ScatteringView.share(s.right()));
        values[3].setText(Scale.number(s.mean()) + " \u00b1 " + Scale.number(s.sigma()) + length);
        values[4].setText(Scale.number(motion.meanEnergy()) + " \u00b1 " + Scale.number(motion.energySpread()) + energy);
        values[5].setText(Double.isNaN(motion.expectedThrough()) ? "\u2013"
                : ScatteringView.share(motion.expectedThrough()));
        history.repaint();
    }

    double time() {
        return time;
    }

    Motion motion() {
        return motion;
    }

    void goTo(double newTime) {
        if (motion != null) {
            time = Math.max(0, Math.min(motion.duration(), newTime));
            showWave();
        }
    }

    private void start() {
        workOut();
        if (motion != null) {
            if (time >= motion.duration()) {
                goTo(0);
            }
            lastTick = System.nanoTime();
            clock.start();
            play.setText("Pause");
        }
    }

    private void stop() {
        clock.stop();
        play.setText("Play");
    }

    private void tick() {
        long now = System.nanoTime();
        // After a hitch it goes on from where it was instead of jumping.
        double seconds = Math.min(0.1, (now - lastTick) * 1e-9);
        lastTick = now;
        if (!isShowing() || motion == null) {
            stop();
            return;
        }
        double each = passing() || bench.start().mix() ? 4 : 2;
        goTo(time + seconds * SPEEDS[speed.getSelectedIndex()] * motion.pace() / each);
        if (time >= motion.duration()) {
            stop();
        }
    }

    /** Sketches the potential with an energy scale of its own, in the lower part of the plot. */
    private void drawBehind(Graphics2D g2) {
        if (!key().equals(shown) && !settled.isRunning() && worker == null) {
            settled.restart();
        }
        if (motion == null) {
            return;
        }
        Potential v = shown.potential();
        Rectangle frame = plot.getActiveBounds();
        double least = Math.min(v.lowest(), motion.meanEnergy());
        // One that climbs up a wall would leave no room for the rest.
        double top = v.isSmooth() && v.leftWall() ? v.threshold() + 0.4 * (v.threshold() - v.lowest()) : v.highest();
        double most = Math.max(top, motion.meanEnergy());
        double size = Math.max(most - least, 1e-9);
        double bottom = frame.y + frame.height;
        if (v.isSmooth()) {
            PotentialPlot.fill(g2, plot, v, e -> bottom - frame.height * (0.08 + 0.55 * (e - least) / size));
        }
        for (int region = 0; region <= v.size() && !v.isSmooth(); region++) {
            double left = region == 0 ? frame.x : plot.screenX(v.edge(region - 1));
            double right = region == v.size() ? frame.x + frame.width : plot.screenX(v.edge(region));
            boolean wall = v.level(region) == Double.POSITIVE_INFINITY;
            double upTo = wall ? frame.y : bottom - frame.height * (0.08 + 0.55 * (v.level(region) - least) / size);
            g2.setColor(wall ? new Color(0xa0aec0) : new Color(0xe2e8f0));
            // A narrow barrier must not vanish between two pixels.
            g2.fill(new Rectangle2D.Double(left, upTo, Math.max(region > 0 && region < v.size() ? 1.5 : 0, right - left),
                    bottom - upTo));
        }
        Rectangle2D world = plot.getWorld();
        double[][] line = PotentialPlot.outline(v, world.getMinX(), world.getMaxX(), most + 10 * size);
        Path2D path = new Path2D.Double();
        for (int i = 0; i < line[0].length; i++) {
            double y = Math.max(frame.y - 10, bottom - frame.height * (0.08 + 0.55 * (line[1][i] - least) / size));
            if (i == 0) {
                path.moveTo(plot.screenX(line[0][i]), y);
            } else {
                path.lineTo(plot.screenX(line[0][i]), y);
            }
        }
        g2.setColor(new Color(0x94a3b8));
        g2.setStroke(WavePlot.stroke(1, false));
        g2.draw(path);
        for (int i = 0; i < v.size(); i++) {
            if (v.delta(i) != 0) {
                plot.vertical(g2, v.edge(i), v.delta(i) > 0 ? WavePlot.DARK : WavePlot.GREEN, 1.5f, v.delta(i) < 0);
            }
        }
        double y = bottom - frame.height * (0.08 + 0.55 * (motion.meanEnergy() - least) / size);
        plot.horizontal(g2, plot.dataY(y), new Color(0x9ac7b0), 1, true);
        g2.setColor(WavePlot.GREEN);
        g2.drawString("mean E", frame.x + 6, (float) y - 3);
    }

    private void drawFront(Graphics2D g2) {
        if (motion != null) {
            String unit = shown.potential().units().time();
            String text = "t = " + Scale.number(time) + (unit.isEmpty() ? "" : " " + unit);
            Rectangle frame = plot.getActiveBounds();
            g2.setColor(WavePlot.DARK);
            g2.drawString(text, frame.x + 6, frame.y + g2.getFontMetrics().getAscent() + 4);
        }
    }

    @Override
    public AbstractViewInfo getViewInfo() {
        return new PacketViewInfo();
    }

    @Override
    public Component getImageComponent() {
        return plot.getParent().getParent();
    }

    @Override
    public void prepareForExit() {
        settled.stop();
        clock.stop();
        plot.shutDown();
        history.shutDown();
        super.prepareForExit();
    }
}

package edu.cnu.mdi.schrodinger.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

import javax.swing.SwingUtilities;

import edu.cnu.mdi.schrodinger.model.Potential;

/** The potential with its levels. Its edges, its steps and the energy can be dragged. */
final class PotentialPlot extends WavePlot {

    private static final long serialVersionUID = 1L;
    private static final int REACH = 5;

    /** What the mouse can take hold of. */
    enum Grip { NONE, EDGE, STEP, ENERGY, LEVEL }

    record Hold(Grip grip, int index) {
        static final Hold NOTHING = new Hold(Grip.NONE, 0);
    }

    private final transient Workbench bench;
    private transient Hold hold = Hold.NOTHING;

    PotentialPlot(Workbench bench) {
        super("", "Energy");
        this.bench = bench;
        setDecorations(this::drawBehind, this::drawFront);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setCursor(Cursor.getPredefinedCursor(switch (find(e.getX(), e.getY()).grip()) {
                case EDGE -> Cursor.E_RESIZE_CURSOR;
                case STEP, ENERGY -> Cursor.N_RESIZE_CURSOR;
                case LEVEL -> Cursor.HAND_CURSOR;
                case NONE -> Cursor.DEFAULT_CURSOR;
                }));
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.isPopupTrigger()) {
                    return;
                }
                hold = find(e.getX(), e.getY());
                switch (hold.grip()) {
                case EDGE -> {
                    bench.selectEdge(hold.index());
                    bench.beginDrag();
                }
                case STEP, ENERGY -> bench.beginDrag();
                case LEVEL -> bench.selectLevel(hold.index());
                case NONE -> { }
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                drag(e.getX(), e.getY());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (bench.dragging()) {
                    bench.endDrag(hold.grip() == Grip.EDGE ? "Move Edge" : "Change Potential");
                }
                hold = Hold.NOTHING;
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    /** The potential on a flat stretch, as drawn. */
    private double[] stretch(int region) {
        Potential v = bench.potential();
        Rectangle2D world = getWorld();
        return new double[] { region == 0 ? world.getMinX() : v.edge(region - 1),
                region == v.size() ? world.getMaxX() : v.edge(region) };
    }

    Hold find(int px, int py) {
        Rectangle frame = getActiveBounds();
        if (frame == null || !frame.contains(px, py)) {
            return Hold.NOTHING;
        }
        Potential v = bench.potential();
        int nearest = -1;
        double best = REACH + 0.5;
        for (int i = 0; i < v.size() && !v.isSmooth(); i++) {
            double away = Math.abs(screenX(v.edge(i)) - px);
            if (away < best) {
                best = away;
                nearest = i;
            }
        }
        if (nearest >= 0) {
            return new Hold(Grip.EDGE, nearest);
        }
        if (Math.abs(screenY(bench.energy()) - py) <= REACH) {
            return new Hold(Grip.ENERGY, 0);
        }
        int region = v.regionAt(dataX(px));
        if (!v.isSmooth() && v.level(region) != Double.POSITIVE_INFINITY && Math.abs(screenY(v.level(region)) - py) <= REACH) {
            return new Hold(Grip.STEP, region);
        }
        int level = 0;
        best = REACH + 0.5;
        for (int n = 1; n <= bench.energies().size(); n++) {
            double away = Math.abs(screenY(bench.energies().get(n - 1)) - py);
            if (away < best) {
                best = away;
                level = n;
            }
        }
        return level > 0 ? new Hold(Grip.LEVEL, level) : Hold.NOTHING;
    }

    private void drag(int px, int py) {
        Potential v = bench.potential();
        int i = hold.index();
        switch (hold.grip()) {
        case EDGE -> {
            double step = roundStep(getWorld().width / getActiveBounds().width);
            double x = Math.round(dataX(px) / step) * step;
            double low = i > 0 ? v.edge(i - 1) + step : getWorld().getMinX();
            double high = i < v.size() - 1 ? v.edge(i + 1) - step : getWorld().getMaxX();
            if (low <= high) {
                double to = tidy(Math.max(low, Math.min(high, x)));
                attempt(() -> bench.edit("Move Edge", p -> p.withEdge(i, to)));
            }
        }
        case STEP -> {
            double step = roundStep(getWorld().height / getActiveBounds().height);
            double inside = Math.max(getWorld().getMinY(), Math.min(getWorld().getMaxY(), dataY(py)));
            double to = tidy(Math.round(inside / step) * step);
            attempt(() -> bench.edit("Change Potential", p -> p.withLevel(i, to)));
        }
        case ENERGY -> bench.tryEnergy(dataY(py));
        default -> { }
        }
    }

    private static void attempt(Runnable change) {
        try {
            change.run();
        } catch (IllegalArgumentException e) {
            // The mouse asked for something impossible, so it stays where it was.
        }
    }

    /** The round number just above the size of a pixel. */
    private static double roundStep(double pixel) {
        return Math.max(Scale.around(0, pixel, 1).step(), Potential.CLOSEST);
    }

    private static double tidy(double value) {
        return Double.parseDouble(Scale.plain(value));
    }

    /** Points along the potential, with walls going off the top. */
    static double[][] outline(Potential v, double low, double high, double top) {
        List<double[]> points = new ArrayList<>();
        for (int region = 0; region <= v.size(); region++) {
            double level = Math.min(v.level(region), top);
            if (v.isSmooth() && region > 0 && region < v.size()) {
                // The middle of a thin step is where the curve it stands for goes through it.
                points.add(new double[] { (v.edge(region - 1) + v.edge(region)) / 2, level });
                continue;
            }
            points.add(new double[] { region == 0 ? low : v.edge(region - 1), level });
            points.add(new double[] { region == v.size() ? high : v.edge(region), level });
        }
        return new double[][] { points.stream().mapToDouble(p -> p[0]).toArray(),
                points.stream().mapToDouble(p -> p[1]).toArray() };
    }

    private void drawBehind(Graphics2D g2) {
        Potential v = bench.potential();
        Rectangle frame = getActiveBounds();
        int bottom = frame.y + frame.height;
        if (v.isSmooth()) {
            fill(g2, this, v, y -> screenY(y));
        }
        for (int region = 0; region <= v.size() && !v.isSmooth(); region++) {
            double[] ends = stretch(region);
            boolean wall = v.level(region) == Double.POSITIVE_INFINITY;
            double left = screenX(ends[0]);
            double top = wall ? frame.y : screenY(v.level(region));
            g2.setColor(wall ? new Color(0xa0aec0) : new Color(0xe2e8f0));
            g2.fill(new Rectangle2D.Double(left, top, screenX(ends[1]) - left, Math.max(0, bottom - top)));
        }
        FontMetrics fm = g2.getFontMetrics();
        double lastLabel = Double.POSITIVE_INFINITY;
        for (int n = 1; n <= bench.energies().size(); n++) {
            double e = bench.energies().get(n - 1);
            if (n != bench.level()) {
                horizontal(g2, e, new Color(0xa0aec0), 1, false);
            }
            double y = screenY(e);
            if (lastLabel - y >= fm.getHeight() - 2 && Math.abs(y - screenY(bench.energy())) >= fm.getHeight() - 2) {
                g2.setColor(GRAY);
                String label = "n = " + n;
                g2.drawString(label, frame.x + frame.width - fm.stringWidth(label) - 6, (float) y - 2);
                lastLabel = y;
            }
        }
    }

    /** Fills the space under a smooth potential, and behind its walls. */
    static void fill(Graphics2D g2, WavePlot plot, Potential v, DoubleUnaryOperator height) {
        Rectangle frame = plot.getActiveBounds();
        Rectangle2D world = plot.getWorld();
        int bottom = frame.y + frame.height;
        double[][] line = outline(v, world.getMinX(), world.getMaxX(), Double.POSITIVE_INFINITY);
        Path2D path = new Path2D.Double();
        path.moveTo(frame.x, bottom);
        for (int i = 0; i < line[0].length; i++) {
            path.lineTo(plot.screenX(line[0][i]), line[1][i] == Double.POSITIVE_INFINITY ? frame.y
                    : Math.max(frame.y - 10, height.applyAsDouble(line[1][i])));
        }
        path.lineTo(frame.x + frame.width, bottom);
        path.closePath();
        g2.setColor(new Color(0xe2e8f0));
        g2.fill(path);
        if (v.leftWall()) {
            g2.setColor(new Color(0xa0aec0));
            g2.fill(new Rectangle2D.Double(frame.x, frame.y, plot.screenX(v.edge(0)) - frame.x, frame.height));
        }
    }

    private void drawFront(Graphics2D g2) {
        Potential v = bench.potential();
        Rectangle frame = getActiveBounds();
        FontMetrics fm = g2.getFontMetrics();
        boolean level = bench.level() > 0;
        Color color = level ? BLUE : bench.beam() != null ? GREEN : ORANGE;
        double e = bench.energy();
        horizontal(g2, e, color, 2, bench.wave() != null && !level);
        String unit = v.units().energy().isEmpty() ? "" : " " + v.units().energy();
        String label = (level ? "n = " + bench.level() + ", " : "") + "E = " + Scale.number(e) + unit;
        float y = (float) screenY(e);
        g2.drawString(label, frame.x + frame.width - fm.stringWidth(label) - 6,
                y - fm.getHeight() < frame.y ? y + fm.getAscent() + 2 : y - 3);

        double largest = v.deltas().stream().mapToDouble(Math::abs).max().orElse(0);
        for (int i = 0; i < v.size(); i++) {
            if (i == bench.edge() && !v.isSmooth()) {
                vertical(g2, v.edge(i), PURPLE, 1.5f, true);
            }
            double delta = v.delta(i);
            if (delta != 0) {
                // From the nearer side of the step, with a length that shows the strength.
                double from = screenY(delta > 0 ? Math.max(v.level(i), v.level(i + 1))
                        : Math.min(v.level(i), v.level(i + 1)));
                double length = frame.height * (0.12 + 0.2 * Math.abs(delta) / largest) * Math.signum(delta);
                double to = Math.max(frame.y + 4, Math.min(frame.y + frame.height - 4, from - length));
                arrow(g2, screenX(v.edge(i)), from, to);
                String strength = "\u03b1 = " + Scale.plain(delta).replace('-', '\u2212');
                g2.drawString(strength, (float) screenX(v.edge(i)) + 8,
                        (float) (delta > 0 ? Math.max(to + 8, frame.y + 12) : Math.min(to, frame.y + frame.height - 6)));
            }
        }
    }

    private static void arrow(Graphics2D g2, double x, double from, double to) {
        double way = Math.signum(to - from);
        g2.setColor(GREEN);
        g2.setStroke(new BasicStroke(3));
        g2.draw(new Line2D.Double(x, from, x, to - 8 * way));
        Path2D head = new Path2D.Double();
        head.moveTo(x, to);
        head.lineTo(x - 6, to - 11 * way);
        head.lineTo(x + 6, to - 11 * way);
        head.closePath();
        g2.fill(head);
    }
}

package edu.cnu.mdi.schrodinger.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import edu.cnu.mdi.graphics.style.LineStyle;
import edu.cnu.mdi.graphics.style.SymbolType;
import edu.cnu.mdi.splot.fit.CurveDrawingMethod;
import edu.cnu.mdi.splot.pdata.ACurve;
import edu.cnu.mdi.splot.pdata.Curve;
import edu.cnu.mdi.splot.pdata.PlotData;
import edu.cnu.mdi.splot.pdata.PlotDataException;
import edu.cnu.mdi.splot.pdata.PlotDataType;
import edu.cnu.mdi.splot.plot.Legend;
import edu.cnu.mdi.splot.plot.PlotCanvas;
import edu.cnu.mdi.splot.plot.PlotPanel;
import edu.cnu.mdi.ui.fonts.Fonts;

/**
 * An sPlot whose axes are set from outside, so that several can be lined up,
 * and whose lines may have gaps where they jump.
 */
class WavePlot extends PlotCanvas {

    private static final long serialVersionUID = 1L;

    static final Color BLUE = new Color(0x2b5fb0);
    static final Color ORANGE = new Color(0xc05621);
    static final Color GREEN = new Color(0x2f855a);
    static final Color PURPLE = new Color(0x805ad5);
    static final Color GRAY = new Color(0x718096);
    static final Color DARK = new Color(0x2d3748);

    /** A line through points in the units of the axes. A NaN leaves a gap. */
    record Trace(double[] x, double[] y, Color color, float width, boolean dashed) {
    }

    private static final int MOST_NAMES = 3;

    private final transient Curve corners;
    /** This program's own, because the one in the canvas cannot be told where to go. */
    private final transient Legend legend = new Legend(this);
    /** Where the user has dragged the legend to, or null. */
    private java.awt.Point legendPlace;
    private int named;
    private transient List<Trace> traces = List.of();
    private transient Consumer<Graphics2D> behind = g -> { };
    private transient Consumer<Graphics2D> front = g -> { };

    WavePlot(String xLabel, String yLabel) {
        super(data(), "", xLabel, yLabel);
        corners = (Curve) getPlotData().getCurve("Corners");
        corners.setCurveDrawingMethod(CurveDrawingMethod.NONE);
        corners.getStyle().setSymbolType(SymbolType.NOSYMBOL);
        corners.addAll(new double[] { 0, 1 }, new double[] { 0, 1 });
        getParameters().setLegendDrawing(false)
                .setTitleFont(Fonts.tinyFont).setAxesFont(Fonts.mediumFont);
        // Its curve only holds the axes open, so it has no place in a legend.
        corners.setVisible(false);
        getParameters().setLegendFont(Fonts.mediumFont).setLegendLineLength(30);
        for (int i = 1; i <= MOST_NAMES; i++) {
            getPlotData().getCurve(i).setVisible(false);
            getPlotData().getCurve(i).getStyle().setSymbolType(SymbolType.NOSYMBOL);
        }
        LegendDragger dragger = new LegendDragger();
        addMouseListener(dragger);
        addMouseMotionListener(dragger);
        // Zooming one plot would put it out of line with the others.
        for (MouseWheelListener listener : getMouseWheelListeners()) {
            removeMouseWheelListener(listener);
        }
    }

    private static PlotData data() {
        try {
            return new PlotData(PlotDataType.XYXY, new String[] { "Corners", "Name 1", "Name 2", "Name 3" }, null);
        } catch (PlotDataException e) {
            throw new IllegalStateException("The plot could not be set up", e);
        }
    }

    /** The plot with its axis labels, but no title or toolbar. */
    PlotPanel panel() {
        PlotPanel panel = new PlotPanel(this, PlotPanel.VERYBARE);
        // The empty title would take up a line.
        for (java.awt.Component child : panel.getComponents()) {
            if (child.getBounds() != null
                    && ((java.awt.BorderLayout) panel.getLayout()).getConstraints(child) == java.awt.BorderLayout.NORTH) {
                child.setVisible(false);
            }
        }
        return panel;
    }

    void setScales(Scale x, Scale y) {
        // Starting a hair above keeps rounding from making a label of 0 something like -1E-16.
        getParameters().setXRange(x.low() + 1e-12 * (x.high() - x.low()), x.high())
                .setYRange(y.low() + 1e-12 * (y.high() - y.low()), y.high())
                .setMinExponentX(exponent(x)).setMinExponentY(exponent(y))
                .setNumDecimalX(x.decimals()).setNumDecimalY(y.decimals());
        getPlotTicks().setNumMajorTickX(x.steps() - 1);
        getPlotTicks().setNumMajorTickY(y.steps() - 1);
        setWorldSystem();
        repaint();
    }

    /** The size of number that needs an exponent. A tiny one never does, because it stands for 0. */
    private static int exponent(Scale scale) {
        return Math.max(Math.abs(scale.low()), Math.abs(scale.high())) >= 1e5 || scale.step() < 1e-4 ? 4 : 30;
    }

    void setTraces(List<Trace> newTraces) {
        traces = new ArrayList<>(newTraces);
        repaint();
    }

    /** Names the first lines in a legend, which keeps to the emptiest corner until it is dragged. */
    void setNames(String... names) {
        named = Math.min(MOST_NAMES, Math.min(names.length, traces.size()));
        for (int i = 0; i < MOST_NAMES; i++) {
            ACurve curve = getPlotData().getCurve(i + 1);
            curve.setVisible(i < named);
            if (i < named) {
                Trace trace = traces.get(i);
                curve.setName(names[i]);
                curve.setCurveDrawingMethod(CurveDrawingMethod.CONNECT);
                curve.getStyle().setLineColor(trace.color());
                curve.getStyle().setLineWidth(trace.width());
                curve.getStyle().setLineStyle(trace.dashed() ? LineStyle.DASH : LineStyle.SOLID);
            }
        }
        repaint();
    }

    /** The names in the legend. */
    List<String> names() {
        return getPlotData().getVisibleCurves().stream().map(ACurve::name).toList();
    }

    Rectangle legendBounds() {
        return new Rectangle(legend.x, legend.y, legend.width, legend.height);
    }

    private void drawLegend(Graphics2D g2) {
        if (named == 0) {
            return;
        }
        // Drawing it is what works out its size, so it is first drawn where nothing shows.
        Graphics2D nowhere = (Graphics2D) g2.create(0, 0, 0, 0);
        legend.draw(nowhere);
        nowhere.dispose();
        place(legendPlace != null ? legendPlace : emptiestCorner());
        g2.setStroke(stroke(1, false));
        legend.draw(g2);
    }

    /** Puts the legend as near to a place as it can be without leaving the frame. */
    private void place(java.awt.Point to) {
        Rectangle frame = getActiveBounds();
        legend.x = Math.max(frame.x + 1, Math.min(frame.x + frame.width - legend.width - 1, to.x));
        legend.y = Math.max(frame.y + 1, Math.min(frame.y + frame.height - legend.height - 1, to.y));
    }

    /** The corner where the legend would hide least of the lines. */
    private java.awt.Point emptiestCorner() {
        Rectangle frame = getActiveBounds();
        int gap = 10;
        java.awt.Point best = null;
        double least = Double.POSITIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            int x = corner % 2 == 0 ? frame.x + gap : frame.x + frame.width - legend.width - gap;
            int y = corner < 2 ? frame.y + gap : frame.y + frame.height - legend.height - gap;
            double hidden = 0;
            for (Trace trace : traces) {
                hidden += hidden(trace, new Rectangle(x - 4, y - 4, legend.width + 8, legend.height + 8));
            }
            if (hidden < least) {
                least = hidden;
                best = new java.awt.Point(x, y);
            }
        }
        return best;
    }

    /** How many columns of pixels in a box a line passes through. */
    private int hidden(Trace trace, Rectangle box) {
        int count = 0;
        int i = 0;
        for (int sx = box.x; sx <= box.x + box.width; sx++) {
            double x = dataX(sx);
            while (i < trace.x().length - 2 && trace.x()[i + 1] < x) {
                i++;
            }
            double width = trace.x()[i + 1] - trace.x()[i];
            double y = width == 0 ? trace.y()[i]
                    : trace.y()[i] + (trace.y()[i + 1] - trace.y()[i]) * (x - trace.x()[i]) / width;
            double sy = screenY(y);
            if (sy >= box.y && sy <= box.y + box.height) {
                count++;
            }
        }
        return count;
    }

    /** Moves the legend with the mouse. */
    private final class LegendDragger extends MouseAdapter {

        private java.awt.Point grip;

        @Override
        public void mousePressed(MouseEvent e) {
            grip = named > 0 && SwingUtilities.isLeftMouseButton(e) && legendBounds().contains(e.getPoint())
                    ? new java.awt.Point(e.getX() - legend.x, e.getY() - legend.y) : null;
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (grip != null) {
                place(new java.awt.Point(e.getX() - grip.x, e.getY() - grip.y));
                legendPlace = legend.getLocation();
                repaint();
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            grip = null;
        }
    }

    List<Trace> traces() {
        return traces;
    }

    /** Sets what is drawn under and over the lines. Both are cut off at the frame. */
    void setDecorations(Consumer<Graphics2D> under, Consumer<Graphics2D> over) {
        behind = under;
        front = over;
    }

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        Rectangle frame = getActiveBounds();
        if (frame == null || frame.width < 2 || frame.height < 2) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.clipRect(frame.x + 1, frame.y + 1, frame.width - 1, frame.height - 1);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setFont(Fonts.mediumFont);
            behind.accept(g2);
            for (Trace trace : traces) {
                draw(g2, trace);
            }
            front.accept(g2);
            drawLegend(g2);
        } finally {
            g2.dispose();
        }
    }

    private void draw(Graphics2D g2, Trace trace) {
        Rectangle frame = getActiveBounds();
        Path2D path = new Path2D.Double();
        boolean down = false;
        for (int i = 0; i < trace.x().length; i++) {
            double y = trace.y()[i];
            if (Double.isNaN(y)) {
                down = false;
                continue;
            }
            double sx = screenX(trace.x()[i]);
            // Far outside is as good as infinity, and safe to draw.
            double sy = Math.max(frame.y - 1e4, Math.min(frame.y + frame.height + 1e4, screenY(y)));
            if (down) {
                path.lineTo(sx, sy);
            } else {
                path.moveTo(sx, sy);
            }
            down = true;
        }
        g2.setColor(trace.color());
        g2.setStroke(stroke(trace.width(), trace.dashed()));
        g2.draw(path);
    }

    static BasicStroke stroke(float width, boolean dashed) {
        return dashed
                ? new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[] { 6, 4 }, 0)
                : new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND);
    }

    double screenX(double x) {
        Rectangle frame = getActiveBounds();
        return frame.x + (x - getWorld().x) / getWorld().width * frame.width;
    }

    double screenY(double y) {
        Rectangle frame = getActiveBounds();
        return frame.y + (getWorld().getMaxY() - y) / getWorld().height * frame.height;
    }

    double dataX(double sx) {
        Rectangle frame = getActiveBounds();
        return getWorld().x + (sx - frame.x) / frame.width * getWorld().width;
    }

    double dataY(double sy) {
        Rectangle frame = getActiveBounds();
        return getWorld().getMaxY() - (sy - frame.y) / frame.height * getWorld().height;
    }

    void vertical(Graphics2D g2, double x, Color color, float width, boolean dashed) {
        Rectangle frame = getActiveBounds();
        g2.setColor(color);
        g2.setStroke(stroke(width, dashed));
        g2.draw(new Line2D.Double(screenX(x), frame.y, screenX(x), frame.y + frame.height));
    }

    void horizontal(Graphics2D g2, double y, Color color, float width, boolean dashed) {
        Rectangle frame = getActiveBounds();
        g2.setColor(color);
        g2.setStroke(stroke(width, dashed));
        g2.draw(new Line2D.Double(frame.x, screenY(y), frame.x + frame.width, screenY(y)));
    }
}

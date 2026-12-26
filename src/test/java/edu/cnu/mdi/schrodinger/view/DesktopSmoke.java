package edu.cnu.mdi.schrodinger.view;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;
import javax.swing.JInternalFrame;
import javax.swing.SwingUtilities;

import edu.cnu.mdi.desktop.Desktop;
import edu.cnu.mdi.schrodinger.SchrodingerApp;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.util.PropertyUtils;

/** Explicit desktop check; needs a display. Uses mouse events and saves screenshots in target/. */
public final class DesktopSmoke {

    private static SchrodingerApp app;
    private static WellView view;
    private static EdgeView edge;
    private static AveragesView averages;

    public static void main(String[] args) {
        // The window toolkit can keep the process alive, so always exit explicitly.
        try {
            run();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
        System.out.println("Desktop smoke passed; screenshots are in target/.");
        System.exit(0);
    }

    private static void run() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            app = new SchrodingerApp(PropertyUtils.TITLE, "MDI Schr\u00f6dinger smoke test", PropertyUtils.FRACTION, 0.85);
            app.setVisible(true);
            for (JInternalFrame frame : Desktop.getInstance().getAllFrames()) {
                if (frame instanceof WellView found) {
                    view = found;
                } else if (frame instanceof EdgeView found) {
                    edge = found;
                } else if (frame instanceof AveragesView found) {
                    averages = found;
                }
            }
        });
        Workbench bench = view.bench();
        for (int i = 1; i <= Study.LABS; i++) {
            Study lab = Study.lab(i);
            edt(() -> bench.open("Open Lab", lab));
            screenshot("lab-" + i);
            check(edge.plot.names().size() == (i == 1 || i == 5 || i == 6 || i == 7 || i == 9 ? 3 : 2),
                    "legend of lab " + i + " " + edge.plot.names());
            check(edge.plot.getActiveBounds().contains(legend()), "legend in frame");
            check(averages.rows.getRowCount() > 0 == lab.level() > 0, "averages of lab " + i);
        }
        edt(() -> {
            java.awt.Rectangle a = view.plots().potential.getActiveBounds();
            for (WavePlot plot : new WavePlot[] { view.plots().wave, view.plots().slope }) {
                check(plot.getActiveBounds().x == a.x && plot.getActiveBounds().width == a.width, "plots in line");
            }
        });

        // Drag an edge, a step and the energy with the mouse.
        edt(() -> bench.open("Open Lab", Study.lab(4)));
        settle();
        PotentialPlot plot = view.plots().potential;
        double before = bench.potential().edge(2);
        drag(plot, (int) plot.screenX(before), (int) plot.screenY(6.5), 40, 0);
        check(bench.potential().edge(2) > before + 0.02, "the edge moved to " + bench.potential().edge(2));
        check(bench.edge() == 2 && edge.edges.getSelectedIndex() == 2, "the edge is chosen");
        double x = (bench.potential().edge(1) + bench.potential().edge(2)) / 2;
        drag(plot, (int) plot.screenX(x), (int) plot.screenY(3), 0, -30);
        check(bench.potential().level(2) > 3.2, "the step rose to " + bench.potential().level(2));
        drag(plot, (int) plot.screenX(x), (int) plot.screenY(bench.energy()), 0, -20);
        check(bench.level() == 0, "a trial energy");
        screenshot("dragged");
        edt(bench::undo);
        edt(bench::undo);
        check(bench.potential().equals(Study.lab(4).potential()), "two undos");
        press(plot, (int) plot.screenX(0), (int) plot.screenY(bench.energies().get(0)));
        check(bench.level() == 1, "clicked level 1, got " + bench.level());

        edt(() -> {
            bench.showDensity(true);
            view.controls().leftWall.doClick();
            view.controls().addEdge();
            view.controls().edges.setValueAt("-1.5", bench.edge(), 1);
            view.controls().regions.setValueAt("nonsense", 1, 1);
        });
        check(view.controls().problem.getText().contains("not a number"), "a reason is given");
        screenshot("edited");

        java.awt.Rectangle legend = legend();
        drag(edge.plot, legend.x + 5, legend.y + 5, 40, 30);
        screenshot("legend-dragged");
        check(legend().x == legend.x + 40 && legend().y == legend.y + 30, "the legend moved to " + legend());
        for (Info info : new Info[] { new WellViewInfo(), new EdgeViewInfo(), new AveragesViewInfo() }) {
            check(info.getAsHTML().length() > 500, "information");
        }
        edt(() -> app.setSize(1024, 640));
        settle();
        screenshot("small");
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new IllegalStateException("Failed: " + what);
        }
    }

    private static void edt(Runnable action) throws Exception {
        SwingUtilities.invokeAndWait(action);
    }

    /** Where sPlot has put the legend. Only sPlot itself can normally ask. */
    private static java.awt.Rectangle legend() throws Exception {
        java.lang.reflect.Method getter = edu.cnu.mdi.splot.plot.PlotCanvas.class.getDeclaredMethod("getLegend");
        getter.setAccessible(true);
        return ((java.awt.Rectangle) getter.invoke(edge.plot)).getBounds();
    }

    private static void settle() throws Exception {
        Thread.sleep(250);
        edt(() -> Toolkit.getDefaultToolkit().sync());
    }

    private static void drag(Component on, int x, int y, int dx, int dy) throws Exception {
        edt(() -> {
            send(on, MouseEvent.MOUSE_PRESSED, x, y);
            for (int i = 1; i <= 4; i++) {
                send(on, MouseEvent.MOUSE_DRAGGED, x + dx * i / 4, y + dy * i / 4);
            }
            send(on, MouseEvent.MOUSE_RELEASED, x + dx, y + dy);
        });
    }

    private static void press(Component on, int x, int y) throws Exception {
        drag(on, x, y, 0, 0);
    }

    private static void send(Component on, int id, int x, int y) {
        on.dispatchEvent(new MouseEvent(on, id, System.currentTimeMillis(), InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false,
                id == MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1));
    }

    private static void screenshot(String name) throws Exception {
        settle();
        edt(() -> {
            Container content = app.getRootPane();
            BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            content.paint(g);
            g.dispose();
            try {
                ImageIO.write(image, "png", new File("target/" + name + ".png"));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}

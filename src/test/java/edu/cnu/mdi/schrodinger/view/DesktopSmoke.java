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
import edu.cnu.mdi.schrodinger.model.Bands;
import edu.cnu.mdi.schrodinger.model.Motion;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Shape;
import edu.cnu.mdi.schrodinger.model.Start;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.schrodinger.model.Units;
import edu.cnu.mdi.util.PropertyUtils;

/** Explicit desktop check; needs a display. Uses mouse events and saves screenshots in target/. */
public final class DesktopSmoke {

    private static SchrodingerApp app;
    private static WellView view;
    private static EdgeView edge;
    private static AveragesView averages;
    private static ScatteringView scattering;
    private static PacketView packet;
    private static BandsView bands;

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
                } else if (frame instanceof ScatteringView found) {
                    scattering = found;
                } else if (frame instanceof PacketView found) {
                    packet = found;
                } else if (frame instanceof BandsView found) {
                    bands = found;
                }
            }
        });
        Workbench bench = view.bench();
        java.awt.Rectangle[] places = new java.awt.Rectangle[11];
        for (int i = 1; i <= Study.LABS; i++) {
            Study lab = Study.lab(i);
            edt(() -> view.open("Open Lab", lab));
            if (i > 22 && i != 24) {
                checkSmooth(i);
                continue;
            }
            if (i > 16) {
                checkMoving(i);
                continue;
            }
            screenshot("lab-" + i);
            if (i > 10) {
                checkScattering(i);
                continue;
            }
            check(edge.plot.names().size() == (i == 1 || i == 5 || i == 6 || i == 7 || i == 9 ? 3 : 2),
                    "legend of lab " + i + " " + edge.plot.names());
            check(edge.plot.getActiveBounds().contains(legend()), "legend in frame");
            check(averages.rows.getRowCount() > 0 == lab.level() > 0, "averages of lab " + i);
            places[i] = legend();
        }
        // The legend's place must not depend on what was open before.
        for (int i = 10; i >= 1; i--) {
            Study lab = Study.lab(i);
            edt(() -> view.open("Open Lab", lab));
            settle();
            check(legend().equals(places[i]), "legend of lab " + i + " at " + legend() + ", before at " + places[i]);
        }
        edt(() -> {
            java.awt.Rectangle a = view.plots().potential.getActiveBounds();
            for (WavePlot plot : new WavePlot[] { view.plots().wave, view.plots().below }) {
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

        edt(() -> view.open("Open Lab", Study.lab(4)));
        settle();
        java.awt.Rectangle legend = legend();
        // Toward the middle, because it cannot leave the frame.
        int way = legend.x > edge.plot.getWidth() / 2 ? -40 : 40;
        drag(edge.plot, legend.x + 5, legend.y + 5, way, 30);
        screenshot("legend-dragged");
        check(legend().x == legend.x + way && legend().y == legend.y + 30, "the legend moved to " + legend());
        java.awt.Point dragged = legend().getLocation();
        edt(() -> view.open("Open Lab", Study.lab(2)));
        settle();
        check(legend().getLocation().equals(dragged), "a dragged legend stays, but it is at " + legend());
        for (Info info : new Info[] { new WellViewInfo(), new EdgeViewInfo(), new AveragesViewInfo(),
                new ScatteringViewInfo(), new PacketViewInfo(), new BandsViewInfo() }) {
            check(info.getAsHTML().length() > 500, "information");
        }
        packetsWaitWhileCovered();
        oddPackets();
        edt(() -> view.open("Open Lab", Study.lab(18)));
        edt(packet::workOut);
        edt(() -> app.setSize(1024, 640));
        settle();
        screenshot("small");
    }

    private static void checkScattering(int lab) throws Exception {
        Workbench bench = view.bench();
        check(bench.beam() != null && averages.rows.getRowCount() == 0, "a wave comes in, lab " + lab);
        check(scattering.values[0].getText().equals(ScatteringView.share(bench.beam().transmission())), "T shown");
        check(view.plots().wave.names().size() == 2, "both parts are named");
        if (lab == 15) {
            // Drag the line, which must keep the axis still, then click somewhere else.
            WavePlot plot = scattering.plot;
            double width = plot.getWorld().width;
            double before = bench.energy();
            drag(plot, (int) Math.round(plot.screenX(before)), 200, 30, 0);
            check(bench.energy() > before && plot.getWorld().width == width, "the energy moved to " + bench.energy());
            edt(() -> bench.tryEnergy(0.2703));
            screenshot("resonance");
            edt(() -> scattering.log.doClick());
            screenshot("logarithmic");
            edt(() -> scattering.log.doClick());
            // The square is there with both parts of the wave.
            check(view.plots().wave.traces().size() == 2 && view.plots().below.traces().size() == 1, "both are shown");
            edt(() -> view.controls().below.setSelectedIndex(0));
            check(!bench.density() && view.plots().below.traces().size() == 2
                    && view.plots().below.names().isEmpty(), "the slope again");
            screenshot("slope");
            int x = (int) plot.screenX(6);
            edt(() -> send(plot, MouseEvent.MOUSE_CLICKED, x, 200));
            check(Math.abs(bench.energy() - 6) < 0.05, "clicked 6, got " + bench.energy());
        }
        if (lab == 16) {
            WavePlot plot = scattering.plot;
            double all = plot.getWorld().width;
            for (int i = 0; i < 5; i++) {
                edt(() -> scattering.zoomIn.doClick());
            }
            check(plot.getWorld().width < all / 20 && plot.getWorld().x < 1.87 && plot.getWorld().getMaxX() > 1.95,
                    "zoomed in to " + plot.getWorld());
            screenshot("first-band");
            edt(() -> plot.dispatchEvent(new java.awt.event.MouseWheelEvent(plot, MouseEvent.MOUSE_WHEEL, 0, 0,
                    150, 150, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1)));
            check(plot.getWorld().width < all / 5 && plot.getWorld().width > all / 30, "wheel " + plot.getWorld());
            edt(() -> scattering.showAll.doClick());
            check(plot.getWorld().width == all, "all of it again");
        }
        if (lab == 12) {
            edt(() -> scattering.side.setSelectedIndex(1));
            check(bench.beam().fromRight(), "from the right");
            screenshot("from-right");
        }
    }

    private static void checkSmooth(int lab) throws Exception {
        Workbench bench = view.bench();
        if (lab < 27) {
            screenshot("lab-" + lab);
            check(averages.rows.getRowCount() == (lab == 26 ? 0 : 9), "averages, lab " + lab);
            if (lab == 23) {
                edt(() -> view.controls().numbers[1].setText("4"));
                edt(() -> view.controls().numbers[1].postActionEvent());
                check(bench.potential().highest() == 4 && bench.canUndo(), "typed a rim");
                edt(() -> view.controls().numbers[1].setText("-4"));
                edt(() -> view.controls().numbers[1].postActionEvent());
                check(view.controls().problem.getText().contains("more than 0"), "a reason is given");
                edt(() -> view.controls().shape.setSelectedItem("Steps"));
                check(!bench.potential().isSmooth() && view.controls().leftWall.isShowing(), "steps again");
                for (Shape.Kind kind : Shape.Kind.values()) {
                    edt(() -> view.controls().shape.setSelectedItem(kind));
                    check(bench.study().shape().kind() == kind, "chose " + kind);
                    screenshot("shape-" + kind.name());
                }
            }
            return;
        }
        edt(bands::workOut);
        check(bands.bands() != null && bands.rows.getRowCount() == 6, "bands of lab " + lab);
        if (lab == 28) {
            edt(() -> bands.free.doClick());
        }
        screenshot("lab-" + lab);
        if (lab == 27) {
            Bands.Band first = bands.bands().bands().get(0);
            int y = (int) bands.plot.screenY((first.high() + bands.bands().bands().get(1).low()) / 2);
            edt(() -> send(bands.plot, MouseEvent.MOUSE_CLICKED, bands.plot.getWidth() / 2, y));
            check(bands.verdict.getText().contains("gap"), "in a gap, " + bands.verdict.getText());
            edt(() -> bench.tryEnergy((first.low() + first.high()) / 2));
            for (int i = 0; i < 6; i++) {
                edt(() -> bands.zoomIn.doClick());
            }
            check(bands.plot.getWorld().height < 0.4 && bands.plot.getWorld().y < first.low()
                    && bands.plot.getWorld().getMaxY() > first.high(), "zoomed in to " + bands.plot.getWorld());
            screenshot("band");
            edt(() -> bands.showAll.doClick());
            check(bands.plot.getWorld().height > 20, "all of it again");
            check(bands.verdict.getText().contains("in band 1"), "in a band, " + bands.verdict.getText());
        }
        if (lab == 28) {
            edt(() -> bands.free.doClick());
            edt(() -> bands.period.setText("2"));
            edt(() -> bands.period.postActionEvent());
            // This one waits for the view to notice by itself.
            await(() -> bands.bands().period() == 2);
            check(bands.bands().period() == 2, "typed a distance");
            edt(() -> bench.edit("Change Walls", v -> v.withWalls(true, false)));
            edt(bands::workOut);
            check(bands.bands() == null && bands.verdict.getText().contains("wall"), "a reason is given");
        }
    }

    private static void checkMoving(int lab) throws Exception {
        Workbench bench = view.bench();
        edt(packet::workOut);
        Motion motion = packet.motion();
        check(motion != null && packet.time() == 0, "a wave at rest at the start, lab " + lab);
        check(packet.kind.getSelectedIndex() == (lab == 20 || lab == 21 ? 1 : 0), "how lab " + lab + " starts");
        check(packet.history.names().size() == (lab == 17 ? 2 : lab < 20 ? 3 : 0), "legend " + packet.history.names());
        double middle = lab == 18 ? 0.25 : lab == 19 ? 0.4 : lab == 22 ? 5.5 / motion.duration() : 0.2;
        edt(() -> packet.goTo(middle * motion.duration()));
        screenshot("lab-" + lab);
        if (lab == 17) {
            edt(() -> packet.width.setText("0.4"));
            edt(() -> packet.width.postActionEvent());
            edt(packet::workOut);
            check(packet.motion().width() == 0.4, "typed a width");
            edt(() -> packet.width.setText("wide"));
            edt(() -> packet.width.postActionEvent());
            check(packet.message.getText().contains("not a number"), "a reason is given");
            edt(() -> packet.automatic.doClick());
            edt(packet::workOut);
            check(packet.motion().width() == motion.width(), "automatic again");
        }
        if (lab == 18) {
            edt(() -> packet.parts.doClick());
            screenshot("parts");
            edt(() -> packet.parts.doClick());
            edt(() -> packet.rewind.doClick());
            edt(() -> packet.play.doClick());
            Thread.sleep(700);
            edt(() -> packet.play.doClick());
            double reached = packet.time();
            double expected = 0.7 * motion.pace() / 4;
            check(reached > 0.4 * expected && reached < 2 * expected, "played to " + reached + ", not " + expected);
            Thread.sleep(150);
            check(packet.time() == reached, "it stays paused");
            // Drag the line in the lower plot, then click in the upper one.
            WavePlot history = packet.history;
            int y = history.getHeight() / 2;
            drag(history, (int) history.screenX(20), y, (int) (history.screenX(70) - history.screenX(20)), 0);
            check(Math.abs(packet.time() - 70) < 1, "dragged to " + packet.time());
            int x = (int) packet.plot.screenX(12);
            edt(() -> send(packet.plot, MouseEvent.MOUSE_CLICKED, x, packet.plot.getHeight() / 2));
            // This one waits for the view to notice by itself.
            await(() -> Math.abs(packet.motion().center() - 12) < 0.2);
            settle();
            check(Math.abs(packet.motion().center() - 12) < 0.2, "started at " + packet.motion().center());
            check(packet.motion().at(20).mean() < 9, "it moves toward the barrier");
            edt(() -> packet.side.setSelectedIndex(1));
            edt(packet::workOut);
            check(bench.study().fromRight() && packet.motion().center() > 1, "from the right");
        }
    }

    /** Behind the others, the packet view must not work. In front, it must catch up without being told. */
    private static void packetsWaitWhileCovered() throws Exception {
        Workbench bench = view.bench();
        edt(() -> view.open("Open Lab", Study.lab(26)));
        settle();
        Motion before = packet.motion();
        edt(() -> bench.tryEnergy(0.7));
        Thread.sleep(700);
        settle();
        check(packet.motion() == before, "a covered view does nothing");
        edt(packet::toFront);
        await(() -> packet.motion() != before);
        check(packet.motion() != before && Math.abs(packet.motion().meanEnergy() - 0.7) < 0.05, "it catches up in front");
    }

    private static void await(java.util.function.BooleanSupplier ready) throws Exception {
        for (int i = 0; i < 80; i++) {
            boolean[] done = { false };
            edt(() -> done[0] = ready.getAsBoolean());
            if (done[0]) {
                return;
            }
            Thread.sleep(50);
        }
    }

    /** Whatever is typed, there must be a wave or a reason. */
    private static void oddPackets() throws Exception {
        Workbench bench = view.bench();
        java.util.Random random = new java.util.Random(6);
        for (int i = 0; i < 40; i++) {
            double size = Math.pow(10, random.nextInt(5) - 2);
            double high = Math.pow(10, random.nextInt(5) - 2);
            Potential v = new Potential(Units.values()[i % 2], 1, random.nextBoolean(), random.nextBoolean(),
                    java.util.List.of(0.0, size), java.util.List.of(high * random.nextDouble(), -high, high),
                    java.util.List.of(0.0, i % 3 == 0 ? -high * size : 0.0));
            Start start = new Start(i % 4 == 0 ? (Double) (size * (3 * random.nextDouble() - 1)) : null, null, i % 5 == 0);
            edt(() -> bench.open("Open", new Study("", "", v, random.nextInt(3), high, random.nextBoolean(), start, null, null, false)));
            edt(packet::workOut);
            edt(() -> {
                check(packet.motion() != null || packet.message.getText().length() > 40, "a wave or a reason, " + v);
                if (packet.motion() != null) {
                    packet.goTo(packet.motion().duration());
                    check(packet.plot.getWorld().height > 0 && packet.history.getWorld().height > 0, "axes, " + v);
                }
            });
        }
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

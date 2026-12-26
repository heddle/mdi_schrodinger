import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import javax.swing.JButton;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

import edu.cnu.mdi.desktop.Desktop;
import edu.cnu.mdi.schrodinger.SchrodingerApp;
import edu.cnu.mdi.schrodinger.view.BandsView;
import edu.cnu.mdi.schrodinger.view.PacketView;
import edu.cnu.mdi.schrodinger.view.WellView;

/**
 * Desktop check loaded as a Java agent, so the packaged JAR starts normally. It
 * works the menus and buttons and reads only what a student can see.
 */
public final class ReleaseDesktopSmoke {
    private static final String STARTUP = "startup";
    // The macOS release job retries this status once.
    private static final int STARTUP_TIMEOUT = 75;
    private static final int LABS = 29;

    private static String phase = STARTUP;
    private static SchrodingerApp app;

    public static void premain(String args) {
        new Thread(ReleaseDesktopSmoke::verifyDownload, "Packaged app verification").start();
    }

    private static void verifyDownload() {
        try {
            await(() -> {
                app = Arrays.stream(Window.getWindows()).filter(SchrodingerApp.class::isInstance)
                        .map(SchrodingerApp.class::cast).findFirst().orElse(null);
                return app != null && app.isShowing();
            });
            await(() -> {
                // The views get their places a moment after the window opens.
                return Arrays.stream(Desktop.getInstance().getAllFrames()).filter(WellView.class::isInstance)
                        .anyMatch(view -> view.isShowing() && view.getHeight() == view.getParent().getHeight());
            });
            check(edt(() -> labs().getItemCount()) == LABS, LABS + " labs");
            System.out.println("Startup passed: the main view and the Labs menu are there.");

            phase = "bound states";
            openLab(3);
            await(() -> says(WellView.class, "Level 1: a bound state."));
            press(WellView.class, "\u25b2 Higher");
            await(() -> says(WellView.class, "Level 2: a bound state."));
            press(WellView.class, "\u25bc Lower");
            await(() -> says(WellView.class, "Level 1: a bound state."));
            System.out.println("Going up and down the levels passed.");

            phase = "labs";
            for (int lab = 1; lab <= LABS; lab++) {
                String title = openLab(lab);
                await(() -> says(WellView.class, title));
            }
            System.out.println("All " + LABS + " labs opened from the packaged app.");

            phase = "energy bands";
            openLab(27);
            await(() -> says(BandsView.class, "is in band 1"));
            System.out.println("Energy bands passed.");

            phase = "moving waves";
            openLab(17);
            await(() -> button(PacketView.class, "Play").isEnabled() && says(PacketView.class, "\u00b1"));
            String before = edt(() -> words(PacketView.class));
            press(PacketView.class, "Play");
            await(() -> says(PacketView.class, "\u00b1") && !words(PacketView.class).equals(before));
            press(PacketView.class, "Pause");
            System.out.println("Moving waves passed: the packet moves.");

            phase = "application shutdown";
            edt(() -> {
                app.dispatchEvent(new WindowEvent(app, WindowEvent.WINDOW_CLOSING));
                return null;
            });
        } catch (Throwable e) {
            System.err.println("Desktop smoke test failed during " + phase);
            e.printStackTrace();
            Runtime.getRuntime().halt(STARTUP.equals(phase) && e instanceof TimeoutException ? STARTUP_TIMEOUT : 1);
        }
    }

    private static JInternalFrame frame(Class<? extends JInternalFrame> type) {
        return Arrays.stream(Desktop.getInstance().getAllFrames()).filter(type::isInstance)
                .findFirst().orElseThrow();
    }

    private static JMenu labs() {
        for (int i = 0; i < app.getJMenuBar().getMenuCount(); i++) {
            JMenu menu = app.getJMenuBar().getMenu(i);
            if (menu != null && "Labs".equals(menu.getText())) {
                return menu;
            }
        }
        throw new AssertionError("There is no Labs menu");
    }

    /** Picks a lab from the menu, and gives its title. */
    private static String openLab(int number) throws Exception {
        return edt(() -> {
            JMenuItem item = labs().getItem(number - 1);
            item.doClick(0);
            return item.getText().substring(item.getText().indexOf(' ') + 1);
        });
    }

    private static <T extends Component> List<T> find(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            } else if (child instanceof Container group) {
                found.addAll(find(group, type));
            }
        }
        return found;
    }

    /** Everything written on the labels that show in a view. */
    private static String words(Class<? extends JInternalFrame> type) {
        return find(frame(type).getContentPane(), JLabel.class).stream().filter(JLabel::isShowing)
                .map(JLabel::getText).collect(Collectors.joining("\n"));
    }

    private static boolean says(Class<? extends JInternalFrame> type, String text) {
        return words(type).contains(text);
    }

    private static JButton button(Class<? extends JInternalFrame> type, String text) {
        return find(frame(type).getContentPane(), JButton.class).stream()
                .filter(candidate -> text.equals(candidate.getText())).findFirst().orElseThrow();
    }

    private static void press(Class<? extends JInternalFrame> type, String text) throws Exception {
        edt(() -> {
            JButton button = button(type, text);
            check(button.isShowing() && button.isEnabled(), text + " enabled and visible");
            button.doClick(0);
            return null;
        });
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        return edt(action, TimeUnit.SECONDS.toNanos(10));
    }

    private static <T> T edt(Callable<T> action, long nanos) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeLater(task);
        try {
            return task.get(nanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            // Tells a slow machine from a program that is stuck.
            Thread.getAllStackTraces().forEach((thread, stack) -> {
                if (thread.getName().startsWith("AWT-EventQueue") || thread.getName().equals("main")) {
                    System.err.println(thread.getName() + " is at");
                    Arrays.stream(stack).limit(40).forEach(frame -> System.err.println("    " + frame));
                }
            });
            throw e;
        }
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        do {
            // The window may be busy for a while, above all when a slow machine starts the program.
            if (edt(condition, Math.max(1, deadline - System.nanoTime()))) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new TimeoutException("Timed out waiting for desktop state");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}

package edu.cnu.mdi.schrodinger;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

import edu.cnu.mdi.app.BaseMDIApplication;
import edu.cnu.mdi.desktop.Desktop;
import edu.cnu.mdi.schrodinger.view.AveragesView;
import edu.cnu.mdi.schrodinger.view.EdgeView;
import edu.cnu.mdi.schrodinger.view.WellView;
import edu.cnu.mdi.ui.menu.MenuManager;
import edu.cnu.mdi.util.PropertyUtils;

/** MDI Schrodinger: bound states of wells, barriers and delta functions in one dimension. */
public final class SchrodingerApp extends BaseMDIApplication {

    private WellView well;
    private EdgeView edge;
    private AveragesView averages;

    public SchrodingerApp(Object... keyVals) {
        super(keyVals);
    }

    @Override
    protected void addInitialViews() {
        well = new WellView();
        edge = well.createEdgeView();
        averages = well.createAveragesView();
        JMenu file = MenuManager.getInstance().getFileMenu();
        int place = 0;
        for (JMenuItem item : well.fileItems()) {
            file.insert(item, place++);
        }
        file.insertSeparator(place);
        MenuManager.getInstance().addMenu(well.labsMenu());
        // Once the desktop has its size.
        SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(this::arrange));
    }

    /** The main view on the left, with the other two beside it. */
    private void arrange() {
        int width = Desktop.getInstance().getWidth();
        int height = Desktop.getInstance().getHeight();
        int split = (int) (width * 0.66);
        int half = (int) (height * 0.55);
        well.setBounds(0, 0, split, height);
        edge.setBounds(split, 0, width - split, half);
        averages.setBounds(split, half, width - split, height - half);
        well.toFront();
    }

    @Override
    protected boolean exitOnClose() {
        return true;
    }

    public static void main(String[] args) {
        BaseMDIApplication.launch(() -> new SchrodingerApp(
                PropertyUtils.TITLE, "MDI Schr\u00f6dinger",
                PropertyUtils.FRACTION, 0.9));
    }
}

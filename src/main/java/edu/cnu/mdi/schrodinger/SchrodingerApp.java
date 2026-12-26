package edu.cnu.mdi.schrodinger;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

import edu.cnu.mdi.app.BaseMDIApplication;
import edu.cnu.mdi.desktop.Desktop;
import edu.cnu.mdi.schrodinger.view.AveragesView;
import edu.cnu.mdi.schrodinger.view.BandsView;
import edu.cnu.mdi.schrodinger.view.EdgeView;
import edu.cnu.mdi.schrodinger.view.PacketView;
import edu.cnu.mdi.schrodinger.view.ScatteringView;
import edu.cnu.mdi.schrodinger.view.WellView;
import edu.cnu.mdi.ui.menu.MenuManager;
import edu.cnu.mdi.util.PropertyUtils;

/** MDI Schrodinger: bound states, scattering, moving waves and energy bands in one dimension. */
public final class SchrodingerApp extends BaseMDIApplication {

    private WellView well;
    private EdgeView edge;
    private AveragesView averages;
    private ScatteringView scattering;
    private PacketView packet;
    private BandsView bands;

    public SchrodingerApp(Object... keyVals) {
        super(keyVals);
    }

    @Override
    protected void addInitialViews() {
        well = new WellView();
        edge = well.createEdgeView();
        averages = well.createAveragesView();
        scattering = well.createScatteringView();
        packet = well.createPacketView();
        bands = well.createBandsView();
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

    /** The main view on the left. Beside it are the two for bound states, with the others behind them. */
    private void arrange() {
        int width = Desktop.getInstance().getWidth();
        int height = Desktop.getInstance().getHeight();
        int split = (int) (width * 0.66);
        int half = (int) (height * 0.55);
        well.setBounds(0, 0, split, height);
        // A little under the next one, so that nothing shows through between them.
        edge.setBounds(split, 0, width - split, half + 10);
        averages.setBounds(split, half, width - split, height - half);
        scattering.setBounds(split, 0, width - split, height);
        packet.setBounds(split, 0, width - split, height);
        bands.setBounds(split, 0, width - split, height);
        packet.toFront();
        scattering.toFront();
        edge.toFront();
        averages.toFront();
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

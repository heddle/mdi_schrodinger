package edu.cnu.mdi.schrodinger.view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Wave;
import edu.cnu.mdi.util.PropertyUtils;
import edu.cnu.mdi.view.AbstractViewInfo;
import edu.cnu.mdi.view.BaseView;

/** What measurements on the state shown would give on average. */
public final class AveragesView extends BaseView {

    private static final long serialVersionUID = 1L;

    private final transient Workbench bench;
    private final JLabel heading = new JLabel(" ");
    final DefaultTableModel rows = new DefaultTableModel(new String[] { "Quantity", "Value" }, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JScrollPane pane;

    AveragesView(Workbench bench) {
        super(PropertyUtils.TITLE, "Averages",
                PropertyUtils.WIDTH, 480,
                PropertyUtils.HEIGHT, 340,
                PropertyUtils.USECONTAINER, false,
                PropertyUtils.VISIBLE, true);
        this.bench = bench;
        JPanel north = new JPanel(new BorderLayout());
        heading.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        north.add(heading, BorderLayout.CENTER);
        north.add(getInfoButton(), BorderLayout.EAST);
        JTable table = new JTable(rows);
        table.getTableHeader().setReorderingAllowed(false);
        pane = new JScrollPane(table);
        add(north, BorderLayout.NORTH);
        add(pane, BorderLayout.CENTER);
        addViewPopupTrigger(table);
        bench.addListener(this::update);
        update();
    }

    private void update() {
        Wave w = bench.wave();
        List<String[]> lines = new ArrayList<>();
        if (w == null) {
            heading.setText("A wave from far away. See Scattering.");
        } else if (w.isBound()) {
            heading.setText("In level " + bench.level());
            lines.addAll(lines(w));
        } else {
            heading.setText("Not a level, so there is no state to average over.");
        }
        // Row by row, so that the table stays scrolled where it was.
        for (int i = 0; i < lines.size(); i++) {
            if (i < rows.getRowCount()) {
                rows.setValueAt(lines.get(i)[0], i, 0);
                rows.setValueAt(lines.get(i)[1], i, 1);
            } else {
                rows.addRow(lines.get(i));
            }
        }
        rows.setRowCount(lines.size());
    }

    private static List<String[]> lines(Wave w) {
        Potential v = w.potential();
        Wave.Averages a = w.averages();
        String energy = v.units().energy().isEmpty() ? "" : " " + v.units().energy();
        String length = v.units().length().isEmpty() ? "" : " " + v.units().length();
        String momentum = v.units().length().isEmpty() ? "" : " \u0127/" + v.units().length();
        List<String[]> lines = new ArrayList<>();
        // The size of the energies involved tells a true zero from rounding.
        double size = a.kinetic() + Math.abs(a.potential());
        lines.add(row("Energy E", clean(w.energy(), size) + energy));
        lines.add(row("Kinetic energy \u27e8T\u27e9", clean(a.kinetic(), size) + energy));
        lines.add(row("Potential energy \u27e8V\u27e9", clean(a.potential(), size) + energy));
        lines.add(row("Position \u27e8x\u27e9", clean(a.x(), a.sigmaX()) + length));
        lines.add(row("Uncertainty \u03c3x", Scale.number(a.sigmaX()) + length));
        lines.add(row("Momentum \u27e8p\u27e9", "0" + momentum));
        lines.add(row("Uncertainty \u03c3p", Scale.number(a.sigmaK()) + momentum));
        lines.add(row("\u03c3x \u03c3p (never below 0.5 \u0127)", Scale.number(a.uncertaintyProduct()) + " \u0127"));
        lines.add(row("Where E < V", percent(a.forbidden())));
        for (int region = 0; region <= v.size() && !v.isSmooth(); region++) {
            if (v.level(region) != Double.POSITIVE_INFINITY) {
                String where = region == 0 ? "x < " + Scale.plain(v.edge(0))
                        : region == v.size() ? "x > " + Scale.plain(v.edge(region - 1))
                        : "x from " + Scale.plain(v.edge(region - 1)) + " to " + Scale.plain(v.edge(region));
                lines.add(row("Found at " + where, percent(a.regions().get(region))));
            }
        }
        return lines;
    }

    private static String clean(double value, double size) {
        return Scale.number(Math.abs(value) < 1e-9 * size ? 0 : value);
    }

    private static String[] row(String name, String value) {
        return new String[] { name, value };
    }

    private static String percent(double share) {
        double hundred = 100 * share;
        return share < 1e-12 ? "0%" : hundred < 0.01 ? "less than 0.01%" : String.format(Locale.US, "%.2f%%", hundred);
    }

    @Override
    public AbstractViewInfo getViewInfo() {
        return new AveragesViewInfo();
    }

    @Override
    public Component getImageComponent() {
        return pane;
    }
}

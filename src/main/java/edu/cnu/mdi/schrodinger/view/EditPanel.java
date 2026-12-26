package edu.cnu.mdi.schrodinger.view;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.UnaryOperator;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.table.AbstractTableModel;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Units;

/** The controls beside the plots: the potential in numbers, and the energy. */
final class EditPanel extends JPanel implements Scrollable {

    private static final long serialVersionUID = 1L;
    private static final int TICKS = 2000;

    private final transient Workbench bench;
    final JComboBox<Units> units = new JComboBox<>(Units.values());
    final JTextField mass = new JTextField(6);
    final JCheckBox leftWall = new JCheckBox("Wall at left");
    final JCheckBox rightWall = new JCheckBox("Wall at right");
    final JTable regions = new JTable(new RegionTable());
    final JTable edges = new JTable(new EdgeTable());
    final JButton addEdge = new JButton("Add edge");
    final JButton removeEdge = new JButton("Remove edge");
    final JTextField energy = new JTextField(8);
    final JSlider slider = new JSlider(0, TICKS);
    final JButton lower = new JButton("\u25bc Lower");
    final JButton higher = new JButton("\u25b2 Higher");
    final JButton nearest = new JButton("Nearest level");
    final JCheckBox density = new JCheckBox("Plot |\u03c8|\u00b2 instead of \u03c8");
    final JLabel levelCount = new JLabel(" ");
    final JLabel state = new JLabel(" ");
    final JLabel problem = new JLabel(" ");
    final JButton undo = new JButton("Undo");
    final JButton redo = new JButton("Redo");
    private final JLabel edgeUnits = new JLabel();
    private final JLabel energyUnits = new JLabel();
    private int row;
    private boolean loading;

    EditPanel(Workbench bench) {
        super(new GridBagLayout());
        this.bench = bench;
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        put(pair(new JLabel("Units"), units));
        put(pair(new JLabel("Mass"), mass));
        put(pair(leftWall, rightWall));
        put(heading("Potential in each region"));
        put(framed(regions, 5));
        put(heading("Edges and delta functions"));
        put(framed(edges, 4));
        put(edgeUnits);
        put(pair(addEdge, removeEdge));
        put(heading("Energy"));
        put(pair(energy, energyUnits));
        put(slider);
        put(pair(lower, higher));
        put(nearest);
        put(state);
        put(levelCount);
        put(density);
        put(pair(undo, redo));
        problem.setForeground(new java.awt.Color(0xc53030));
        put(problem);
        GridBagConstraints rest = new GridBagConstraints();
        rest.gridy = row;
        rest.weighty = 1;
        add(new JLabel(), rest);

        mass.setToolTipText("In electron masses, or in units of m");
        regions.setToolTipText("Double-click a value to change it");
        edges.setToolTipText("Double-click a value to change it");
        addEdge.setToolTipText("Splits the region chosen in the table, or the widest one");
        slider.setToolTipText("Any energy. Where the particle can escape, it is a wave coming in from far away.");
        for (JTable table : new JTable[] { regions, edges }) {
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
            table.getTableHeader().setReorderingAllowed(false);
        }

        units.addActionListener(e -> edit("Change Units", v -> v.withUnits((Units) units.getSelectedItem())));
        commit(mass, () -> {
            double value = Scale.parse(mass.getText());
            edit("Change Mass", v -> v.withMass(value));
        });
        leftWall.addActionListener(e -> walls());
        rightWall.addActionListener(e -> walls());
        addEdge.addActionListener(e -> addEdge());
        removeEdge.addActionListener(e -> edit("Remove Edge", v -> v.withoutEdge(bench.edge())));
        edges.getSelectionModel().addListSelectionListener(e -> {
            if (!loading && edges.getSelectedRow() >= 0) {
                bench.selectEdge(edges.getSelectedRow());
            }
        });
        commit(energy, () -> bench.tryEnergy(Scale.parse(energy.getText())));
        slider.addChangeListener(e -> {
            if (!loading) {
                double share = slider.getValue() / (double) TICKS;
                bench.tryEnergy(bench.leastEnergy() + share * (sliderTop() - bench.leastEnergy()));
            }
        });
        lower.addActionListener(e -> bench.step(-1));
        higher.addActionListener(e -> bench.step(1));
        nearest.addActionListener(e -> bench.nearestLevel());
        density.addActionListener(e -> bench.showDensity(density.isSelected()));
        undo.addActionListener(e -> bench.undo());
        redo.addActionListener(e -> bench.redo());
        update();
    }

    private void put(JComponent component) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(2, 0, 2, 0);
        add(component, c);
    }

    private static JPanel pair(Component left, Component right) {
        JPanel panel = new JPanel(new GridLayout(1, 2, 6, 0));
        panel.add(left);
        panel.add(right);
        return panel;
    }

    private static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD));
        label.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        return label;
    }

    private static JScrollPane framed(JTable table, int rows) {
        JScrollPane pane = new JScrollPane(table);
        int height = rows * table.getRowHeight() + table.getTableHeader().getPreferredSize().height + 4;
        pane.setPreferredSize(new Dimension(230, height));
        pane.setMinimumSize(new Dimension(100, height));
        return pane;
    }

    /** Runs an action when a field is finished with, but only if its text was changed. */
    private void commit(JTextField field, Runnable action) {
        Runnable finish = () -> {
            if (!loading && !field.getText().equals(field.getClientProperty("shown"))) {
                try {
                    action.run();
                } catch (NumberFormatException e) {
                    refuse("\u201c" + field.getText() + "\u201d is not a number.");
                }
            }
        };
        field.addActionListener(e -> finish.run());
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                finish.run();
            }
        });
    }

    private void show(JTextField field, String text) {
        field.setText(text);
        field.putClientProperty("shown", text);
    }

    private void edit(String name, UnaryOperator<Potential> change) {
        if (loading) {
            return;
        }
        try {
            bench.edit(name, change);
        } catch (IllegalArgumentException e) {
            refuse(e.getMessage());
        }
    }

    private void refuse(String reason) {
        update();
        problem.setText("<html><body style='width:170px'>" + reason.replace("&", "&amp;").replace("<", "&lt;")
                + "</body></html>");
    }

    private void walls() {
        edit("Change Walls", v -> v.withWalls(leftWall.isSelected(), rightWall.isSelected()));
    }

    /** Puts an edge in the middle of the chosen region, or of the widest one if none is chosen. */
    void addEdge() {
        Potential v = bench.potential();
        int region = regions.getSelectedRow();
        if (region < 0 || region > v.size() || v.level(region) == Double.POSITIVE_INFINITY) {
            region = v.size() == 1 ? 1 : 0;
            double widest = 0;
            for (int i = 1; i < v.size(); i++) {
                if (v.edge(i) - v.edge(i - 1) > widest) {
                    widest = v.edge(i) - v.edge(i - 1);
                    region = i;
                }
            }
        }
        double out = v.span() > 0 ? v.span() / 2 : 1;
        double x = region == 0 ? v.edge(0) - out : region == v.size() ? v.edge(v.size() - 1) + out
                : (v.edge(region - 1) + v.edge(region)) / 2;
        int place = region;
        edit("Add Edge", p -> p.withNewEdge(Double.parseDouble(Scale.plain(x))));
        bench.selectEdge(place);
    }

    /** The top of the slider: not far above the interesting energies, to keep it easy to use. */
    private double sliderTop() {
        if (bench.potential().threshold() < Double.POSITIVE_INFINITY) {
            return Math.max(Workbench.beamTop(bench.potential()), bench.energy());
        }
        double top = bench.mostEnergy();
        if (bench.energies().size() > 8) {
            top = Math.max(bench.energies().get(7) * 1.02, bench.energy());
        }
        return top;
    }

    void update() {
        Potential v = bench.potential();
        loading = true;
        try {
            units.setSelectedItem(v.units());
            show(mass, Scale.plain(v.mass()));
            leftWall.setSelected(v.leftWall());
            rightWall.setSelected(v.rightWall());
            leftWall.setEnabled(v.size() > 1 || !v.rightWall());
            rightWall.setEnabled(v.size() > 1 || !v.leftWall());
            int region = regions.getSelectedRow();
            ((AbstractTableModel) regions.getModel()).fireTableDataChanged();
            if (region >= 0 && region <= v.size()) {
                regions.setRowSelectionInterval(region, region);
            }
            ((AbstractTableModel) edges.getModel()).fireTableDataChanged();
            edges.setRowSelectionInterval(bench.edge(), bench.edge());
            edges.scrollRectToVisible(edges.getCellRect(bench.edge(), 0, true));
            removeEdge.setEnabled(v.size() > (v.leftWall() && v.rightWall() ? 2 : 1));
            addEdge.setEnabled(v.size() < Potential.MAX_EDGES);
            String e = v.units().energy();
            edgeUnits.setText(e.isEmpty() ? "\u03b1 is energy \u00d7 length" : "x in nm, \u03b1 in eV\u00b7nm");
            energyUnits.setText(e);
            show(energy, Scale.plain(bench.energy()));
            double least = bench.leastEnergy();
            slider.setValue((int) Math.round(TICKS * (bench.energy() - least) / (sliderTop() - least)));

            int count = bench.energies().size();
            lower.setEnabled(bench.level() > 1
                    || bench.level() == 0 && count > 0 && bench.energies().get(0) < bench.energy());
            higher.setEnabled(bench.level() > 0 ? bench.level() < count
                    : count > 0 && bench.energies().get(count - 1) > bench.energy());
            nearest.setEnabled(bench.level() == 0 && count > 0);
            boolean box = v.threshold() == Double.POSITIVE_INFINITY;
            levelCount.setText(box ? "Levels go on without end." : count == Workbench.MOST_LEVELS
                    ? "At least " + count + " bound states." : count == 0 ? "No bound states."
                    : count == 1 ? "1 bound state." : count + " bound states.");
            state.setText(bench.beam() != null
                    ? "Scattering: T = " + ScatteringView.share(bench.beam().transmission())
                    : bench.level() > 0 ? "Level " + bench.level() + ": a bound state."
                    : v.rightWall() ? "Not a level: \u03c8 misses 0 at the wall."
                    : "Not a level: \u03c8 runs away.");
            density.setSelected(bench.density());
            undo.setEnabled(bench.canUndo());
            redo.setEnabled(bench.canRedo());
            undo.setToolTipText(bench.canUndo() ? bench.undoName() : null);
            redo.setToolTipText(bench.canRedo() ? bench.redoName() : null);
            problem.setText(" ");
        } finally {
            loading = false;
        }
    }

    /** The potential in each region, from left to right. */
    private final class RegionTable extends AbstractTableModel {

        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return bench.potential().size() + 1;
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "Where" : "V";
        }

        @Override
        public Object getValueAt(int region, int column) {
            Potential v = bench.potential();
            if (column == 1) {
                return v.level(region) == Double.POSITIVE_INFINITY ? "\u221e" : Scale.plain(v.levels().get(region));
            }
            return region == 0 ? "x < " + Scale.plain(v.edge(0))
                    : region == v.size() ? "x > " + Scale.plain(v.edge(region - 1))
                    : Scale.plain(v.edge(region - 1)) + " to " + Scale.plain(v.edge(region));
        }

        @Override
        public boolean isCellEditable(int region, int column) {
            return column == 1 && bench.potential().level(region) != Double.POSITIVE_INFINITY;
        }

        @Override
        public void setValueAt(Object value, int region, int column) {
            change(value, "Change Potential", (v, number) -> v.withLevel(region, number));
        }
    }

    /** Where each edge is, and the strength of its delta function. */
    private final class EdgeTable extends AbstractTableModel {

        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return bench.potential().size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "Edge at x" : "Delta \u03b1";
        }

        @Override
        public Object getValueAt(int edge, int column) {
            Potential v = bench.potential();
            return column == 0 ? Scale.plain(v.edge(edge)) : v.isWall(edge) ? "wall" : Scale.plain(v.delta(edge));
        }

        @Override
        public boolean isCellEditable(int edge, int column) {
            return column == 0 || !bench.potential().isWall(edge);
        }

        @Override
        public void setValueAt(Object value, int edge, int column) {
            if (column == 0) {
                change(value, "Move Edge", (v, number) -> v.withEdge(edge, number));
            } else {
                change(value, "Change Delta", (v, number) -> v.withDelta(edge, number));
            }
        }
    }

    private interface NumberChange {
        Potential apply(Potential v, double number);
    }

    private void change(Object text, String name, NumberChange change) {
        try {
            double number = Scale.parse(String.valueOf(text));
            edit(name, v -> change.apply(v, number));
        } catch (NumberFormatException e) {
            refuse("\u201c" + text + "\u201d is not a number.");
        }
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(java.awt.Rectangle visible, int orientation, int direction) {
        return 16;
    }

    @Override
    public int getScrollableBlockIncrement(java.awt.Rectangle visible, int orientation, int direction) {
        return Math.max(16, visible.height - 32);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() != null && getParent().getHeight() > getPreferredSize().height;
    }
}

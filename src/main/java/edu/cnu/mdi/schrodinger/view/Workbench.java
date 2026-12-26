package edu.cnu.mdi.schrodinger.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.UndoManager;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Solver;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.schrodinger.model.Wave;

/** The potential being studied, its levels, and which one is shown. The views all follow this. */
final class Workbench {

    static final int MOST_LEVELS = 30;

    private final List<Runnable> listeners = new ArrayList<>();
    private final UndoManager undo = new UndoManager();

    private Study study;
    private List<Double> energies = List.of();
    private Wave wave;
    private int edge;
    private boolean density;
    /** What a drag started from, or null when nothing is being dragged. */
    private Study dragged;

    Workbench(Study start) {
        study = start;
        solve();
    }

    void addListener(Runnable listener) {
        listeners.add(listener);
    }

    private void changed() {
        listeners.forEach(Runnable::run);
    }

    Study study() {
        return study;
    }

    Potential potential() {
        return study.potential();
    }

    /** The energies of the bound states found, lowest first. */
    List<Double> energies() {
        return energies;
    }

    /** The level shown, counting from 1, or 0 for a trial energy. */
    int level() {
        return study.level();
    }

    double energy() {
        return level() > 0 ? energies.get(level() - 1) : study.energy();
    }

    Wave wave() {
        return wave;
    }

    /** The lowest trial energy. */
    double leastEnergy() {
        Potential v = potential();
        double floor = Math.min(v.floor(), v.lowest());
        double top = mostEnergy();
        return floor < v.lowest() ? floor : v.lowest() - 0.05 * Math.max(top - v.lowest(), 1e-6);
    }

    /** The highest trial energy: where the particle can escape, or a little above the levels found. */
    double mostEnergy() {
        double threshold = potential().threshold();
        return threshold < Double.POSITIVE_INFINITY ? threshold : energies.get(energies.size() - 1) * 1.02;
    }

    boolean dragging() {
        return dragged != null;
    }

    int edge() {
        return edge;
    }

    void selectEdge(int i) {
        if (i != edge && i >= 0 && i < potential().size()) {
            edge = i;
            changed();
        }
    }

    boolean density() {
        return density;
    }

    void showDensity(boolean show) {
        if (density != show) {
            density = show;
            changed();
        }
    }

    void selectLevel(int n) {
        if (n >= 1 && n <= energies.size() && n != level()) {
            show(n, 0);
        }
    }

    /** Shows the solution at any energy, brought into range if it is outside. */
    void tryEnergy(double energy) {
        if (Double.isFinite(energy)) {
            show(0, energy);
        }
    }

    void nearestLevel() {
        double now = energy();
        int nearest = 0;
        for (int n = 1; n <= energies.size(); n++) {
            if (nearest == 0 || Math.abs(energies.get(n - 1) - now) < Math.abs(energies.get(nearest - 1) - now)) {
                nearest = n;
            }
        }
        selectLevel(nearest);
    }

    /** Goes to the next level above (1) or below (-1) the energy shown. */
    void step(int way) {
        int target = level() + way;
        if (level() == 0) {
            int below = (int) energies.stream().filter(e -> e < study.energy()).count();
            target = way > 0 ? below + 1 : below;
        }
        selectLevel(target);
    }

    private void show(int level, double energy) {
        study = new Study(study.title(), study.notes(), study.potential(), level, energy);
        look();
        changed();
    }

    /**
     * Changes the potential.
     *
     * @throws IllegalArgumentException with the reason, if the result is not allowed
     */
    void edit(String name, UnaryOperator<Potential> change) {
        Study before = study;
        Potential next = change.apply(before.potential());
        if (next.equals(before.potential())) {
            return;
        }
        study = new Study(before.title(), before.notes(), next, before.level(), before.energy());
        solve();
        if (dragged == null) {
            remember(name, before);
        }
        changed();
    }

    /** Makes the changes until {@link #endDrag} a single one to undo. */
    void beginDrag() {
        dragged = study;
    }

    void endDrag(String name) {
        Study before = dragged;
        dragged = null;
        if (before != null && !before.potential().equals(study.potential())) {
            remember(name, before);
        }
        changed();
    }

    void open(String name, Study next) {
        Study before = study;
        study = next;
        edge = 0;
        solve();
        remember(name, before);
        changed();
    }

    private void remember(String name, Study before) {
        undo.addEdit(new Change(name, before, study));
    }

    boolean canUndo() {
        return undo.canUndo();
    }

    boolean canRedo() {
        return undo.canRedo();
    }

    String undoName() {
        return undo.getUndoPresentationName();
    }

    String redoName() {
        return undo.getRedoPresentationName();
    }

    void undo() {
        if (undo.canUndo() && dragged == null) {
            undo.undo();
        }
    }

    void redo() {
        if (undo.canRedo() && dragged == null) {
            undo.redo();
        }
    }

    private void solve() {
        energies = Solver.energies(study.potential(), MOST_LEVELS);
        edge = Math.min(edge, study.potential().size() - 1);
        look();
    }

    /** Works out the wave, first moving to a level or energy that exists if need be. */
    private void look() {
        Potential v = study.potential();
        if (level() > 0 && !energies.isEmpty()) {
            int n = Math.min(level(), energies.size());
            if (n != level()) {
                study = new Study(study.title(), study.notes(), v, n, 0);
            }
            wave = Solver.state(v, n - 1, energies.get(n - 1));
        } else {
            double wanted = level() > 0 ? (v.lowest() + mostEnergy()) / 2 : study.energy();
            double energy = Math.max(leastEnergy(), Math.min(mostEnergy(), wanted));
            study = new Study(study.title(), study.notes(), v, 0, energy);
            wave = Solver.trial(v, energy);
        }
    }

    private final class Change extends AbstractUndoableEdit {

        private static final long serialVersionUID = 1L;
        private final String name;
        private final transient Study before;
        private final transient Study after;

        Change(String name, Study before, Study after) {
            this.name = name;
            this.before = before;
            this.after = after;
        }

        @Override
        public String getPresentationName() {
            return name;
        }

        @Override
        public void undo() {
            super.undo();
            restore(before);
        }

        @Override
        public void redo() {
            super.redo();
            restore(after);
        }

        private void restore(Study state) {
            study = state;
            solve();
            changed();
        }
    }
}

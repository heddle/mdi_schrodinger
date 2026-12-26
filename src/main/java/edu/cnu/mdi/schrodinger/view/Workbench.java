package edu.cnu.mdi.schrodinger.view;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

import javax.swing.undo.AbstractUndoableEdit;
import javax.swing.undo.UndoManager;

import edu.cnu.mdi.schrodinger.model.Beam;
import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Shape;
import edu.cnu.mdi.schrodinger.model.Solution;
import edu.cnu.mdi.schrodinger.model.Solver;
import edu.cnu.mdi.schrodinger.model.Start;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.schrodinger.model.Wave;

/** The potential being studied, its levels, and which one is shown. The views all follow this. */
final class Workbench {

    static final int MOST_LEVELS = 30;

    private final List<Runnable> listeners = new ArrayList<>();
    private final UndoManager undo = new UndoManager();

    private Study study;
    private List<Double> energies = List.of();
    /** A bound state or a trial, or null if there is a beam. */
    private Wave wave;
    /** A wave coming in from one side, or null if the energy is too low for that. */
    private Beam beam;
    private int edge;
    /** The steps to go back to from a smooth shape. */
    private Potential lastSteps = Study.lab(3).potential();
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

    /** The bound state or trial shown, or null if the energy is high enough to come in from far away. */
    Wave wave() {
        return wave;
    }

    /** The scattering state shown, or null if there is a {@link #wave}. */
    Beam beam() {
        return beam;
    }

    /** A real solution at the energy shown: the wave, or the real part of the beam. */
    Solution solution() {
        return beam != null ? beam.real() : wave;
    }

    /** The lowest trial energy. */
    double leastEnergy() {
        Potential v = potential();
        double floor = Math.min(v.floor(), v.lowest());
        double top = v.threshold() < Double.POSITIVE_INFINITY ? v.threshold() : mostEnergy();
        return floor < v.lowest() ? floor : v.lowest() - 0.05 * Math.max(top - v.lowest(), 1e-6);
    }

    /** The highest energy that can be tried: well above everything in the way, or a little above the levels in a box. */
    double mostEnergy() {
        double threshold = potential().threshold();
        return threshold < Double.POSITIVE_INFINITY ? threshold + 10 * (beamTop(potential()) - threshold)
                : energies.get(energies.size() - 1) * 1.02;
    }

    /** The top of the range of energies where scattering is interesting. There must be a side to come in from. */
    static double beamTop(Potential v) {
        double pull = v.deltas().stream().mapToDouble(Math::abs).max().orElse(0);
        // Nothing gets past a wall, however high a smooth potential climbs in front of it.
        double over = v.isSmooth() && (v.leftWall() || v.rightWall()) ? 0 : v.highest() - v.threshold();
        double scale = Math.max(Math.max(over, 0.4 * (v.threshold() - v.lowest())),
                1.5 * pull * pull / (4 * v.kinetic()));
        if (v.span() > 0) {
            // The energy at which half a wavelength fits in, unless that is far off the scale.
            double fits = v.kinetic() * Math.pow(Math.PI / v.span(), 2);
            scale = Math.max(scale, scale > 0 ? Math.min(fits, 10 * scale) : fits);
        }
        // With nothing in the way no energy stands out, so any handy range will do.
        return v.threshold() + 2 * (scale > 0 ? scale : 10 * v.kinetic());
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

    /** Whether |\u03c8|\u00b2 is shown under the wavefunction, and not its slope. */
    boolean density() {
        return study.density();
    }

    void showDensity(boolean show) {
        if (density() != show) {
            study = study.withDensity(show);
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

    /** Chooses the side a wave comes in from. It comes from the other one if it has to. */
    void comeFromRight(boolean right) {
        if (right != study.fromRight()) {
            study = study.withSide(right);
            look();
            changed();
        }
    }

    /** Chooses how a moving wave starts. */
    void startPacket(Start start) {
        if (!start.equals(start())) {
            study = study.withPacket(start);
            changed();
        }
    }

    Start start() {
        return study.packet() == null ? Start.AUTOMATIC : study.packet();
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
        study = study.showing(level, energy);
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
        if (before.shape() == null) {
            study = before.withPotential(next);
        } else {
            // Only the units and the mass can change this way. The shape has numbers of its own.
            study = before.withShape(before.shape(), next.units(), next.mass());
            if (study.potential().equals(before.potential())) {
                throw new IllegalArgumentException("A smooth potential has no edges, steps or walls to change.");
            }
        }
        solve();
        if (dragged == null) {
            remember(name, before);
        }
        changed();
    }

    /** Changes to a smooth shape, or back to the last steps if it is null. */
    void reshape(String name, Shape shape) {
        Study before = study;
        if (Objects.equals(shape, before.shape())) {
            return;
        }
        Potential v = before.potential();
        Study next = shape == null ? before.withPotential(lastSteps) : before.withShape(shape, v.units(), v.mass());
        if (before.shape() == null) {
            lastSteps = v;
        }
        study = next;
        solve();
        remember(name, before);
        changed();
    }

    /** Chooses how far apart copies of the potential are, or null to have it chosen. */
    void repeatEvery(Double period) {
        study = study.withCrystal(new Study.Crystal(period));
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
        undo.addEdit(new Change(name, before, study, true));
        changed();
    }

    private void remember(String name, Study before) {
        undo.addEdit(new Change(name, before, study, false));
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
                study = study.showing(n, 0);
            }
            wave = Solver.state(v, n - 1, energies.get(n - 1));
            beam = null;
        } else {
            double wanted = level() > 0 ? v.threshold() + 0.2 * (beamTop(v) - v.threshold()) : study.energy();
            double energy = Math.max(leastEnergy(), Math.min(mostEnergy(), wanted));
            study = study.showing(0, energy);
            if (energy > v.threshold()) {
                boolean right = study.fromRight();
                beam = new Beam(v, energy, Beam.canEnter(v, energy, right) ? right : !right);
                wave = null;
            } else {
                wave = Solver.trial(v, energy);
                beam = null;
            }
        }
    }

    private final class Change extends AbstractUndoableEdit {

        private static final long serialVersionUID = 1L;
        private final String name;
        private final transient Study before;
        private final transient Study after;
        /** Whether this put another study in place of the one before. */
        private final boolean opened;

        Change(String name, Study before, Study after, boolean opened) {
            this.name = name;
            this.before = before;
            this.after = after;
            this.opened = opened;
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
            // Undoing an edit should not change which plot is shown.
            study = opened ? state : state.withDensity(study.density());
            solve();
            changed();
        }
    }
}

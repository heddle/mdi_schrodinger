package edu.cnu.mdi.schrodinger.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import edu.cnu.mdi.schrodinger.model.Potential;
import edu.cnu.mdi.schrodinger.model.Shape;
import edu.cnu.mdi.schrodinger.model.Study;
import edu.cnu.mdi.schrodinger.model.Units;

class WorkbenchTest {

    private final Workbench bench = new Workbench(Study.lab(3));

    @Test
    void aDragIsOneUndo() {
        Study start = bench.study();
        bench.beginDrag();
        for (double x = 0.5; x < 0.8; x += 0.05) {
            double to = x;
            bench.edit("Move Edge", v -> v.withEdge(1, to));
        }
        assertFalse(bench.canUndo());
        bench.endDrag("Move Edge");
        assertNotEquals(start, bench.study());
        bench.undo();
        assertEquals(start, bench.study());
        assertFalse(bench.canUndo());
        bench.redo();
        assertNotEquals(start, bench.study());
    }

    @Test
    void aRefusedChangeChangesNothing() {
        Study start = bench.study();
        assertThrows(IllegalArgumentException.class, () -> bench.edit("Move Edge", v -> v.withEdge(1, -3)));
        assertEquals(start, bench.study());
        assertFalse(bench.canUndo());
    }

    @Test
    void levelsAreSteppedThrough() {
        bench.step(1);
        assertEquals(2, bench.level());
        double e2 = bench.energy();
        bench.tryEnergy(e2 + 0.1);
        assertEquals(0, bench.level());
        assertFalse(bench.wave().isBound());
        bench.nearestLevel();
        assertEquals(2, bench.level());
        bench.tryEnergy(e2 + 0.1);
        bench.step(-1);
        assertEquals(2, bench.level());
        bench.tryEnergy(e2 + 0.1);
        bench.step(1);
        assertEquals(3, bench.level());
        bench.tryEnergy(5);
        assertFalse(bench.wave().isBound());
        bench.step(1);
        assertEquals(0, bench.level());
    }

    @Test
    void aLevelThatGoesAwayGivesTheHighestOneLeft() {
        bench.selectLevel(4);
        bench.edit("Change Potential", v -> v.withLevel(0, 1).withLevel(2, 1));
        assertEquals(bench.energies().size(), bench.level());
        bench.edit("Change Potential", v -> v.withLevel(0, -1).withLevel(2, -1));
        assertEquals(0, bench.level());
        assertTrue(bench.energies().isEmpty());
        assertTrue(Double.isFinite(bench.energy()));
    }

    @Test
    void aboveTheThresholdAWaveComesIn() {
        bench.tryEnergy(5.5);
        assertTrue(bench.wave() == null);
        assertFalse(bench.beam().fromRight());
        bench.comeFromRight(true);
        assertTrue(bench.beam().fromRight() && bench.study().fromRight());
        // With a plateau on the right, it has to come from the left, but the choice is remembered.
        bench.edit("Change Potential", v -> v.withLevel(2, 6));
        assertFalse(bench.beam().fromRight());
        assertEquals(0, bench.beam().transmission());
        bench.undo();
        assertTrue(bench.beam().fromRight());
        bench.nearestLevel();
        assertEquals(4, bench.level());
        assertTrue(bench.beam() == null);
        bench.edit("Change Walls", v -> v.withWalls(true, true));
        bench.tryEnergy(1e9);
        assertTrue(bench.beam() == null);
    }

    @Test
    void theScatteringViewSaysWhatHappens() {
        for (int i = 11; i <= 16; i++) {
            bench.open("Open Lab", Study.lab(i));
            String text = ScatteringView.verdict(bench.potential(), bench.beam());
            assertTrue(text.contains("A classical particle") || text.contains("classical particle could not"), text);
        }
        assertEquals("1.000e\u221205", ScatteringView.share(1e-5));
        assertEquals("0.0000", ScatteringView.share(0));
    }

    @Test
    void everyLabOpensAtTheEnergyItAsksFor() {
        for (int i = 1; i <= Study.LABS; i++) {
            Study lab = Study.lab(i);
            bench.open("Open Lab", lab);
            assertEquals(lab, bench.study(), "lab " + i);
        }
    }

    @Test
    void aShapeCanBeChangedAndLeftAgain() {
        Potential steps = bench.potential();
        for (Shape.Kind kind : Shape.Kind.values()) {
            bench.reshape("Change Shape", kind.example(bench.potential().units()));
            assertTrue(bench.potential().isSmooth());
            bench.edit("Change Mass", v -> v.withMass(3));
            assertEquals(3, bench.potential().mass());
            assertEquals(kind, bench.study().shape().kind());
            assertThrows(IllegalArgumentException.class, () -> bench.edit("Change Walls", v -> v.withWalls(true, true)));
            bench.edit("Change Mass", v -> v.withMass(1));
        }
        bench.undo();
        bench.undo();
        bench.redo();
        assertEquals(3, bench.potential().mass());
        bench.reshape("Change Shape", null);
        assertEquals(steps, bench.potential());
    }

    @Test
    void theShadedAreaIsTheProbabilityWhereEIsBelowV() {
        for (int lab : new int[] { 1, 3, 4, 6, 8, 9, 10, 23, 25, 29 }) {
            Workbench b = new Workbench(Study.lab(lab));
            for (int n = 1; n <= Math.min(3, b.energies().size()); n++) {
                b.selectLevel(n);
                Potential v = b.potential();
                // A little farther out than the plot, to have all of the tails.
                double more = 0.5 * (v.span() + 1);
                double[][] points = Sampler.density(b.wave(), v.edge(0) - more, v.edge(v.size() - 1) + more);
                double area = 0;
                for (double[][] part : PlotStack.forbidden(v, b.energy(), points)) {
                    for (int i = 1; i < part[0].length; i++) {
                        area += (part[0][i] - part[0][i - 1]) * (part[1][i] + part[1][i - 1]) / 2;
                    }
                }
                assertEquals(b.wave().averages().forbidden(), area, 0.01, "lab " + lab + " level " + n);
            }
        }
    }

    @Test
    void theBottomPlotIsLeftAloneByUndo() {
        bench.edit("Change Mass", v -> v.withMass(2));
        bench.showDensity(true);
        bench.undo();
        assertTrue(bench.density());
        assertEquals(1, bench.potential().mass());
        bench.open("Open Lab", Study.lab(1));
        assertFalse(bench.density());
        bench.undo();
        assertTrue(bench.density());
    }

    @Test
    void scalesAreRound() {
        Scale s = Scale.around(-0.85, 0.85, 10);
        assertEquals(-1, s.low(), 1e-12);
        assertEquals(1, s.high(), 1e-12);
        assertEquals(0.2, s.step(), 1e-12);
        assertEquals(1, s.decimals());
        assertEquals("0", Scale.plain(-0.0));
        assertEquals("0.3", Scale.plain(0.1 + 0.2));
        assertEquals(-2.5, Scale.parse(" \u22122.5"));
    }

    @Test
    void zoomingAlwaysGetsSomewhere() {
        Random random = new Random(5);
        for (int trial = 0; trial < 200; trial++) {
            double least = random.nextDouble() * 10 - 5;
            Scale s = Scale.around(least, least + Math.pow(10, random.nextInt(6) - 2) * (1 + random.nextDouble()), 6);
            double keep = least + random.nextDouble() * (s.high() - least);
            for (int i = 0; i < 30; i++) {
                boolean in = i < 15;
                Scale next = s.zoomed(keep, in, least);
                double factor = (next.high() - next.low()) / (s.high() - s.low());
                assertTrue(in ? factor > 0.3 && factor < 0.8 : factor > 1.3 && factor < 3, "factor " + factor);
                double slack = 1e-9 * Math.max(1, Math.abs(keep));
                assertTrue(next.low() <= keep + slack && next.high() >= keep - slack, keep + " in " + next);
                assertTrue(next.low() > least - next.step() - slack, least + " under " + next);
                s = next;
            }
        }
    }

    /** Every plot and table must cope with whatever can be typed. */
    @Test
    void theViewsSurviveOddPotentials() throws Exception {
        SwingUtilities.invokeAndWait(this::tryOddPotentials);
    }

    private void tryOddPotentials() {
        PlotStack plots = new PlotStack(bench);
        EditPanel controls = new EditPanel(bench);
        bench.addListener(plots::update);
        bench.addListener(controls::update);
        Random random = new Random(3);
        for (int i = 0; i < 60; i++) {
            double size = Math.pow(10, random.nextInt(7) - 3);
            double high = Math.pow(10, random.nextInt(8) - 3);
            boolean left = random.nextBoolean();
            boolean right = random.nextBoolean();
            Potential v = new Potential(Units.values()[i % 2], 1, left, right, List.of(0.0, size, 2 * size),
                    List.of(high, 0.0, -high, high * random.nextDouble()),
                    List.of(0.0, i % 3 == 0 ? -high * size : 0.0, 0.0));
            bench.open("Open", new Study("", "", v, 1, 0));
            for (double share : new double[] { 0, 0.3, 1 }) {
                bench.tryEnergy(bench.leastEnergy() + share * (bench.mostEnergy() - bench.leastEnergy()));
                assertTrue(Double.isFinite(bench.solution().atEdge(1)), v.toString());
                assertTrue((bench.wave() == null) != (bench.beam() == null));
                for (WavePlot plot : List.of(plots.potential, plots.wave, plots.below)) {
                    assertTrue(plot.getWorld().width > 0 && plot.getWorld().height > 0, v.toString());
                }
            }
            bench.nearestLevel();
        }
        controls.addEdge();
        assertEquals(4, bench.potential().size());
    }
}

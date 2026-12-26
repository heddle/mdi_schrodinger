package edu.cnu.mdi.schrodinger.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Checks saved files, and that each lab does what its notes say. */
class StudyTest {

    private static List<Double> levels(Potential v) {
        return Solver.energies(v, 30);
    }

    private static Wave state(Potential v, int level) {
        return Solver.state(v, level - 1, levels(v).get(level - 1));
    }

    @Test
    void everyLabSurvivesSaving() throws IOException {
        for (int i = 1; i <= Study.LABS; i++) {
            Study lab = Study.lab(i);
            assertEquals(lab, Study.fromJson(lab.toJson()));
            assertTrue(!lab.title().isBlank() && !lab.notes().isBlank());
            assertTrue(lab.level() <= levels(lab.potential()).size());
        }
    }

    @Test
    void badFilesAreRefusedWithAReason() {
        String good = Study.lab(4).toJson();
        for (String bad : new String[] { "", "[]", "{", "{}", good.replace("\"version\": 1", "\"version\": 2"),
                good.replace("-0.5", "0.5"), good.replace("0.7", "null"), good.replace("\"mass\": 1.0", "\"mass\": 0"),
                good.replace("\"edges\"", "\"corners\""), good.replace("3.0", "1e99"),
                good.replace("\"level\": 2", "\"level\": -2") }) {
            IOException e = assertThrows(IOException.class, () -> Study.fromJson(bad), bad);
            assertTrue(e.getMessage() != null && !e.getMessage().isBlank());
        }
    }

    @Test
    void edgesCanBeAddedAndRemoved() {
        Potential v = Study.lab(4).potential();
        Potential more = v.withNewEdge(0.0);
        assertEquals(List.of(-0.5, 0.0, 0.2, 0.7), more.edges());
        assertEquals(List.of(8.0, 0.0, 0.0, 3.0, 8.0), more.levels());
        assertEquals(levels(v).get(0), levels(more).get(0), 1e-12);
        assertEquals(v, more.withoutEdge(1));
        assertEquals(List.of(8.0, 0.0, 8.0), v.withoutEdge(1).levels());
        assertThrows(IllegalArgumentException.class, () -> Study.lab(1).potential().withNewEdge(-1));
    }

    @Test
    void lab1WideningTheBoxDividesEveryEnergyByFour() {
        Potential box = Study.lab(1).potential();
        Potential wide = box.withEdge(1, 2);
        for (int n = 0; n < 10; n++) {
            assertEquals(levels(box).get(n) / 4, levels(wide).get(n), 1e-10);
        }
    }

    @Test
    void lab2StartsOffALevel() {
        Study lab = Study.lab(2);
        assertEquals(0, lab.level());
        assertEquals(4, levels(lab.potential()).size());
        assertTrue(levels(lab.potential()).stream().allMatch(e -> Math.abs(e - lab.energy()) > 0.05));
    }

    @Test
    void lab3HigherLevelsLeakMore() {
        Potential well = Study.lab(3).potential();
        double last = 0;
        for (int n = 1; n <= 4; n++) {
            double leak = state(well, n).averages().forbidden();
            assertTrue(leak > last);
            last = leak;
        }
        assertTrue(levels(well).get(0) < levels(Study.lab(1).potential()).get(0));
    }

    @Test
    void lab4SlopesMatchExceptAtAWall() {
        Potential v = Study.lab(4).potential();
        Wave open = state(v, 2);
        for (int i = 0; i < 3; i++) {
            assertEquals(open.slopeBefore(i), open.slopeAfter(i), 1e-9);
        }
        Wave walled = state(v.withWalls(false, true), 2);
        assertEquals(0, walled.atEdge(2), 1e-9);
        assertTrue(Math.abs(walled.slopeBefore(2)) > 0.5);
        assertEquals(0, walled.slopeAfter(2));
    }

    @Test
    void lab5TwiceTheDeltaBindsFourTimesAsDeep() {
        Potential weak = Study.lab(5).potential();
        Potential strong = weak.withDelta(0, -0.6);
        assertEquals(1, levels(weak).size());
        assertEquals(4 * levels(weak).get(0), levels(strong).get(0), 1e-10);
        assertEquals(state(weak, 1).averages().sigmaX() / 2, state(strong, 1).averages().sigmaX(), 1e-9);
    }

    @Test
    void lab6TheOddStateNeedsRoom() {
        Potential two = Study.lab(6).potential();
        double single = levels(Study.lab(5).potential()).get(0);
        assertTrue(levels(two).get(0) < single && levels(two).get(1) > single);
        assertEquals(1, levels(two.withEdge(0, 0.25 - 0.253)).size());
        assertEquals(2, levels(two.withEdge(0, 0.25 - 0.255)).size());
    }

    @Test
    void lab7EverySecondLevelStays() {
        Potential box = Study.lab(1).potential();
        Potential split = Study.lab(7).potential();
        assertEquals(levels(box).get(1), levels(split).get(1), 1e-9);
        assertTrue(levels(split).get(0) > levels(box).get(0) + 0.1);
        List<Double> strong = levels(split.withDelta(1, 1000));
        assertTrue(strong.get(1) - strong.get(0) < 0.01 && strong.get(2) - strong.get(1) > 1);
    }

    @Test
    void lab8AWiderBarrierShrinksTheGap() {
        Potential near = Study.lab(8).potential();
        Potential far = new Potential(near.units(), 1, false, false, List.of(-1.1, -0.3, 0.3, 1.1), near.levels(),
                near.deltas());
        assertTrue(levels(near).get(2) - levels(near).get(1) > 5 * (levels(near).get(1) - levels(near).get(0)));
        assertTrue(levels(far).get(1) - levels(far).get(0) < (levels(near).get(1) - levels(near).get(0)) / 3);
    }

    @Test
    void lab9TheWaveIsTallerWhereItIsSlow() {
        Study lab = Study.lab(9);
        assertEquals(5, lab.level());
        assertTrue(levels(lab.potential()).get(4) > 2);
        assertTrue(rightOverLeft(state(lab.potential(), 5)) > 1.4);
        assertEquals(1, rightOverLeft(state(lab.potential(), 6)), 0.02);
        assertTrue(levels(lab.potential()).get(0) < 2);
    }

    /** How much taller the wave is in the right half of lab 9. */
    private static double rightOverLeft(Wave wave) {
        double[] most = new double[2];
        for (double x = 0; x < 2; x += 0.001) {
            int side = x < 1 ? 0 : 1;
            most[side] = Math.max(most[side], Math.abs(wave.at(x)));
        }
        return most[1] / most[0];
    }

    @Test
    void lab10LevelsComeInSixes() {
        List<Double> e = levels(Study.lab(10).potential());
        assertTrue(e.size() >= 6);
        double next = e.size() > 6 ? e.get(6) : 8;
        assertTrue(next - e.get(5) > e.get(5) - e.get(0), e.toString());
    }

    private static double through(Potential v, double energy) {
        return new Beam(v, energy, false).transmission();
    }

    /** The energies below a limit at which nearly everything gets through, or all but nothing is lost. */
    private static List<Double> peaks(Potential v, double high, double least) {
        Transmission curve = Transmission.between(v, v.threshold(), high);
        double[] t = curve.transmission();
        List<Double> peaks = new java.util.ArrayList<>();
        for (int i = 1; i < t.length - 1; i++) {
            if (t[i] >= t[i - 1] && t[i] > t[i + 1] && t[i] > least) {
                peaks.add(curve.energies()[i]);
            }
        }
        return peaks;
    }

    @Test
    void theScatteringLabsStartWithAWaveComingIn() throws IOException {
        for (int i = 11; i <= 16; i++) {
            Study lab = Study.lab(i);
            assertEquals(0, lab.level());
            assertTrue(Beam.canEnter(lab.potential(), lab.energy(), lab.fromRight()));
            Study turned = lab.withSide(true);
            assertEquals(turned, Study.fromJson(turned.toJson()));
        }
    }

    @Test
    void lab11HalfWavesFitWhereEverythingGetsThrough() {
        Potential barrier = Study.lab(11).potential();
        assertEquals(barrier.highest() / 2, Study.lab(11).energy());
        assertTrue(through(barrier, 0.5) > 0.1 && through(barrier, 0.5) < 0.3);
        double oneHalfWave = 1 + barrier.kinetic() * Math.pow(Math.PI / 0.4, 2);
        assertEquals(1, through(barrier, oneHalfWave), 1e-12);
        double factor = through(barrier.withEdge(1, 1.0), 0.5) / through(barrier.withEdge(1, 0.9), 0.5);
        double next = through(barrier.withEdge(1, 1.1), 0.5) / through(barrier.withEdge(1, 1.0), 0.5);
        assertEquals(factor, next, 0.001);
    }

    @Test
    void lab12LessIsThrownBackAtHigherEnergy() {
        Potential step = Study.lab(12).potential();
        assertEquals(1.2, Study.lab(12).energy());
        assertEquals(0.1766, 1 - through(step, 1.2), 1e-4);
        assertTrue(1 - through(step, 3) < 0.02);
        assertEquals(through(step, 1.2), new Beam(step, 1.2, true).transmission(), 1e-14);
    }

    @Test
    void lab13TheSignDoesNotMatter() {
        Potential repels = Study.lab(13).potential();
        Potential attracts = repels.withDelta(0, -0.3);
        assertEquals(through(repels, 1), through(attracts, 1), 1e-14);
        assertEquals(0.5, through(repels, -levels(attracts).get(0)), 1e-10);
    }

    @Test
    void lab14SomeEnergiesDoNotSeeTheWell() {
        Potential well = Study.lab(14).potential();
        for (int halfWaves = 2; halfWaves <= 3; halfWaves++) {
            assertEquals(1, through(well, -5 + well.kinetic() * Math.pow(halfWaves * Math.PI / 0.5, 2)), 1e-12);
        }
        assertTrue(through(well, 0.05) < 0.6);
    }

    @Test
    void lab15TwoBarriersLetMoreThroughThanOne() {
        Potential two = Study.lab(15).potential();
        List<Double> peaks = peaks(two, 3, 0.9);
        assertEquals(3, peaks.size());
        List<Double> well = levels(Potential.finiteWell(Units.ELECTRON, 1, 5));
        for (int i = 0; i < 3; i++) {
            assertEquals(well.get(i), peaks.get(i), 0.01);
            assertTrue(through(two.withLevel(3, 0), peaks.get(i)) < 0.2);
        }
    }

    @Test
    void lab16EveryLevelOfLab10IsAPeak() {
        Potential six = Study.lab(16).potential();
        List<Double> peaks = peaks(six, 5, 0.9);
        List<Double> levels = levels(Study.lab(10).potential());
        assertEquals(6, peaks.size());
        for (int i = 0; i < 6; i++) {
            assertEquals(levels.get(i), peaks.get(i), 0.001);
        }
        assertTrue(through(six, 4) < 1e-6);
        // The fourth well is region 8: free space, then barriers and wells in turn.
        assertEquals(0.0, six.level(8));
        assertTrue(peaks(six.withLevel(8, 2), 5, 0.05).isEmpty());
    }

    private static Motion packet(Study lab, Start start) {
        double energy = lab.level() > 0 ? levels(lab.potential()).get(lab.level() - 1) : lab.energy();
        return Motion.packet(lab.potential(), energy, lab.fromRight(), start);
    }

    @Test
    void theMovingLabsSayHowTheyStart() throws IOException {
        for (int i = 1; i <= Study.LABS; i++) {
            assertEquals(i >= 17 && i <= 22 || i == 24, Study.lab(i).packet() != null);
            assertEquals(i >= 27, Study.lab(i).crystal() != null);
        }
        Study changed = Study.lab(1).withPacket(new Start(0.5, null, false));
        assertEquals(changed, Study.fromJson(changed.toJson()));
        assertThrows(IOException.class, () -> Study.fromJson(changed.toJson().replace("\"center\": 0.5", "\"width\": -1")));
    }

    @Test
    void lab17ANarrowPacketSpreadsFaster() {
        Study lab = Study.lab(17);
        Motion wide = packet(lab, lab.packet());
        assertEquals(5.93, wide.at(10).mean() - wide.at(0).mean(), 0.02);
        Motion narrow = packet(lab, lab.packet().withWidth(0.4));
        assertTrue(wide.at(10).sigma() / wide.at(0).sigma() < 1.1);
        assertTrue(narrow.at(10).sigma() / narrow.at(0).sigma() > 3);
    }

    @Test
    void lab18TheShareOnTheRightIsWhatScatteringSays() {
        Study lab = Study.lab(18);
        assertEquals(Study.lab(11).potential(), lab.potential());
        Motion motion = packet(lab, lab.packet());
        assertEquals(motion.expectedThrough(), motion.at(motion.duration()).right(), 1e-3);
        assertEquals(through(lab.potential(), 0.5), motion.expectedThrough(), 0.01);
    }

    @Test
    void lab19SomeOfItIsCaught() {
        Study lab = Study.lab(19);
        assertEquals(Study.lab(15).potential(), lab.potential());
        Motion motion = packet(lab, lab.packet());
        assertTrue(motion.at(22.5).inside() > 0.3);
        // It leaks out by the same factor in equal times.
        double factor = motion.at(45).inside() / motion.at(35).inside();
        assertEquals(factor, motion.at(55).inside() / motion.at(45).inside(), 0.03);
        assertTrue(factor < 0.5);
        Motion wide = packet(lab, lab.packet().withWidth(8.0));
        assertTrue(wide.expectedThrough() > motion.expectedThrough() + 0.2);
    }

    @Test
    void lab20TheSwingFollowsTheGap() {
        Study lab = Study.lab(20);
        List<Double> levels = levels(lab.potential());
        Motion motion = Motion.mix(lab.potential(), 1, levels);
        assertEquals(4.136 / (levels.get(1) - levels.get(0)), motion.pace(), 1e-3);
        assertTrue(Motion.mix(lab.potential(), 2, levels).pace() < motion.pace());
    }

    @Test
    void lab21ItChangesWells() {
        Potential v = Study.lab(21).potential();
        Motion motion = Motion.mix(v, 1, levels(v));
        assertTrue(motion.at(0).mean() < -0.5);
        assertTrue(motion.at(motion.pace() / 2).mean() > 0.5);
        assertTrue(levels(v).get(1) < 0.1 * v.level(2));
        Potential thin = v.withEdge(1, -0.1).withEdge(2, 0.1);
        assertTrue(Motion.mix(thin, 1, levels(thin)).pace() < motion.pace() / 3);
        assertTrue(Motion.mix(v, 3, levels(v)).pace() < motion.pace() / 3);
    }

    @Test
    void lab22ThePacketComesBack() {
        Study lab = Study.lab(22);
        Motion motion = packet(lab, lab.packet());
        assertEquals(4.1357 / levels(lab.potential()).get(0), 11.0, 0.01);
        assertTrue(motion.duration() > 11);
        assertTrue(motion.at(2).sigma() > 0.2);
        assertEquals(0.05, motion.at(11.0).sigma(), 0.01);
        assertEquals(0.3, motion.at(11.0).mean(), 0.05);
        assertEquals(0.7, motion.at(5.5).mean(), 0.05);
    }

    @Test
    void lab23TheTopLevelsNoticeTheRim() {
        Study lab = Study.lab(23);
        List<Double> levels = levels(lab.potential());
        assertEquals(0.5, levels.get(0), 1e-5);
        for (int n = 1; n < 6; n++) {
            assertEquals(1, levels.get(n) - levels.get(n - 1), 1e-3);
        }
        List<Double> low = levels(lab.shape().with(1, 4).potential(Units.NATURAL, 1));
        assertEquals(1, low.get(1) - low.get(0), 0.02);
        assertTrue(low.get(low.size() - 1) - low.get(low.size() - 2) < 0.97);
    }

    @Test
    void lab24ItSwingsWithoutSpreading() {
        Study lab = Study.lab(24);
        Motion motion = packet(lab, lab.packet());
        assertTrue(motion.duration() > 4 * Math.PI);
        for (double t = 0; t < 7; t += 0.7) {
            assertEquals(Math.sqrt(0.5), motion.at(t).sigma(), 1e-3);
            assertEquals(-2 * Math.cos(t), motion.at(t).mean(), 1e-3);
        }
        // Started anywhere, it is back after the same time.
        assertEquals(-1, packet(lab, lab.packet().withCenter(-1.0)).at(2 * Math.PI).mean(), 1e-3);
        for (double width : new double[] { 0.35, 1.4 }) {
            Motion breathing = packet(lab, lab.packet().withWidth(width));
            double quarter = breathing.at(Math.PI / 2).sigma() / breathing.at(0).sigma();
            assertTrue(width < 0.7 ? quarter > 3 : quarter < 0.4);
            assertEquals(width, breathing.at(Math.PI).sigma(), 0.01);
        }
    }

    @Test
    void lab25TheMoleculeIsLikeTheRealOne() {
        List<Double> levels = levels(Study.lab(25).potential());
        assertEquals(0.516, levels.get(1) - levels.get(0), 0.001);
        assertEquals(17, levels.size());
        assertTrue(levels.get(16) - levels.get(15) < 0.1);
        // The measured value is 4.478 eV.
        assertEquals(4.48, 4.75 - levels.get(0), 0.01);
    }

    @Test
    void lab26OneThreeAndSixThrowNothingBack() {
        Study lab = Study.lab(26);
        for (double e : new double[] { 0.01, 0.3, 2 }) {
            for (double depth : new double[] { -1, -3, -6 }) {
                assertEquals(1, through(lab.shape().with(0, depth).potential(Units.NATURAL, 1), e), 1e-4);
            }
        }
        assertTrue(through(lab.shape().with(0, -2).potential(Units.NATURAL, 1), 0.05) < 0.9);
    }

    @Test
    void lab27SixLevelsNearlyFillTheFirstBand() {
        Study lab = Study.lab(27);
        assertEquals(Study.lab(10).potential(), lab.potential());
        Bands.Cell cell = Bands.cell(lab);
        assertEquals(0.6, cell.period(), 1e-12);
        Bands.Band first = new Bands(cell, 3).bands().get(0);
        List<Double> levels = levels(lab.potential());
        assertTrue(levels.get(0) > first.low() && levels.get(5) < first.high() && levels.get(6) > first.high());
        assertTrue(levels.get(5) - levels.get(0) > 0.8 * (first.high() - first.low()));
    }

    @Test
    void lab28StrongerDeltasOpenWiderGaps() {
        Study lab = Study.lab(28);
        double last = -1;
        for (double strength : new double[] { 0, 0.3, 1 }) {
            Bands comb = new Bands(Bands.cell(lab.withPotential(lab.potential().withDelta(0, strength))), 3);
            double gap = comb.bands().get(1).low() - comb.bands().get(0).high();
            assertTrue(strength == 0 ? Math.abs(gap) < 1e-6 : gap > last + 0.1);
            last = gap;
        }
        Potential attracts = lab.potential().withDelta(0, -0.3);
        Bands.Band band = new Bands(Bands.cell(lab.withPotential(attracts)), 1).bands().get(0);
        double alone = levels(attracts).get(0);
        assertTrue(alone > band.low() && alone < band.high());
    }

    @Test
    void lab29OnlyTheFirstGapStaysOpen() {
        Study lab = Study.lab(29);
        List<Bands.Band> deep = new Bands(Bands.cell(lab), 3).bands();
        assertTrue(deep.get(0).lowMass() > 3 && deep.get(1).lowMass() < 1, deep.get(0).lowMass() + " " + deep.get(1).lowMass());
        List<Bands.Band> shallow = new Bands(Bands.cell(lab.withShape(lab.shape().with(0, 1), Units.ELECTRON, 1)), 3)
                .bands();
        assertEquals(1, shallow.get(0).lowMass(), 0.2);
        double first = shallow.get(1).low() - shallow.get(0).high();
        assertEquals(0.5, first, 0.05);
        assertTrue(shallow.get(2).low() - shallow.get(1).high() < 0.1 * first);
    }

    @Test
    void theBottomPlotIsSavedAndSomeLabsAskForTheSquare() throws Exception {
        for (int i = 1; i <= Study.LABS; i++) {
            assertEquals(List.of(3, 8, 12, 15, 26).contains(i), Study.lab(i).density(), "lab " + i);
        }
        Study study = Study.lab(1).withDensity(true);
        assertEquals(study, Study.fromJson(study.toJson()));
        assertEquals(Study.lab(1), Study.fromJson(Study.lab(1).toJson()));
        assertTrue(study.withPotential(Study.lab(2).potential()).showing(2, 0).withSide(true).density());
    }

    @Test
    void lab8ThePairDiffersInPsiButHardlyInItsSquare() {
        Potential v = Study.lab(8).potential();
        Wave even = Solver.state(v, 0, levels(v).get(0));
        Wave odd = Solver.state(v, 1, levels(v).get(1));
        double most = 0;
        double square = 0;
        for (double x = v.edge(0) - 0.3; x < v.edge(v.size() - 1) + 0.3; x += 0.01) {
            most = Math.max(most, even.at(x) * even.at(x));
            square = Math.max(square, Math.abs(even.at(x) * even.at(x) - odd.at(x) * odd.at(x)));
        }
        assertTrue(square < 0.15 * most, square + " of " + most);
    }

    @Test
    void labs12And26HaveRipplesOnlyWhereThereIsAnEcho() {
        Study step = Study.lab(12);
        Beam beam = new Beam(step.potential(), step.energy(), false);
        assertTrue(ripple(beam, step.potential().edge(0) - 5) > 0.1);
        assertEquals(0, ripple(beam, step.potential().edge(0) + 0.1), 1e-9);
        Study well = Study.lab(26);
        assertEquals(0, ripple(new Beam(well.potential(), 0.3, false), -30), 1e-3);
        Potential other = well.shape().with(0, -2).potential(Units.NATURAL, 1);
        assertTrue(ripple(new Beam(other, 0.3, false), -30) > 0.1);
    }

    /** How much the square of a wave goes up and down in the next few units. */
    private static double ripple(Beam beam, double from) {
        double least = Double.POSITIVE_INFINITY;
        double most = 0;
        for (double x = from; x < from + 4.9; x += 0.01) {
            double square = Math.pow(beam.real().at(x), 2) + Math.pow(beam.imaginary().at(x), 2);
            least = Math.min(least, square);
            most = Math.max(most, square);
        }
        return (most - least) / most;
    }
}

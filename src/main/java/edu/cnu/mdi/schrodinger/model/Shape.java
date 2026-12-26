package edu.cnu.mdi.schrodinger.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * A smooth potential. It is turned into a {@link Potential} of some hundreds of
 * thin steps, so that everything that works for steps works for it.
 *
 * @param kind   the formula
 * @param values its numbers, in the order of {@link Kind#parameters()}
 */
public record Shape(Kind kind, List<Double> values) {

    /** The number of steps. The error in an energy falls with its fourth power. */
    private static final int STEPS = 400;
    private static final int MOST_WELLS = 12;

    /** What a number of a shape means. */
    public enum Meaning { ENERGY, LENGTH, SLOPE, COUNT }

    public record Parameter(String name, Meaning meaning) {
    }

    /** The formulas to choose from. */
    public enum Kind {
        BOWL("Harmonic bowl", "V = \u00bdm\u03c9\u00b2x\u00b2, flat beyond the rim",
                new Parameter("Spacing \u0127\u03c9", Meaning.ENERGY), new Parameter("Rim height", Meaning.ENERGY)),
        GAUSSIAN("Gaussian", "V = V\u2080 exp(\u2212x\u00b2/2a\u00b2)",
                new Parameter("Height V\u2080", Meaning.ENERGY), new Parameter("Width a", Meaning.LENGTH)),
        SECH("1/cosh\u00b2", "V = V\u2080/cosh\u00b2(x/a)",
                new Parameter("Height V\u2080", Meaning.ENERGY), new Parameter("Width a", Meaning.LENGTH)),
        MORSE("Molecule (Morse)", "V = D(1 \u2212 exp(\u2212x/a))\u00b2",
                new Parameter("Depth D", Meaning.ENERGY), new Parameter("Width a", Meaning.LENGTH)),
        DOUBLE_WELL("Double well", "V = B((2x/d)\u00b2 \u2212 1)\u00b2, flat beyond the rim",
                new Parameter("Barrier B", Meaning.ENERGY), new Parameter("Distance d", Meaning.LENGTH),
                new Parameter("Rim height", Meaning.ENERGY)),
        RAMP("Ramp and wall", "V = Fx right of a wall, flat beyond the rim",
                new Parameter("Slope F", Meaning.SLOPE), new Parameter("Rim height", Meaning.ENERGY)),
        ROW("Row of smooth wells", "V = V\u2080 cos\u00b2(\u03c0x/a), from the left end",
                new Parameter("Height V\u2080", Meaning.ENERGY), new Parameter("Spacing a", Meaning.LENGTH),
                new Parameter("Number of wells", Meaning.COUNT));

        private final String title;
        private final String formula;
        private final List<Parameter> parameters;

        Kind(String title, String formula, Parameter... parameters) {
            this.title = title;
            this.formula = formula;
            this.parameters = List.of(parameters);
        }

        public String formula() {
            return formula;
        }

        public List<Parameter> parameters() {
            return parameters;
        }

        /** An example to start with. */
        public Shape example(Units units) {
            boolean natural = units == Units.NATURAL;
            return new Shape(this, switch (this) {
            case BOWL -> natural ? List.of(1.0, 10.0) : List.of(0.5, 5.0);
            case GAUSSIAN, SECH -> natural ? List.of(-6.0, 1.0) : List.of(-5.0, 0.3);
            case MORSE -> natural ? List.of(10.0, 1.0) : List.of(5.0, 0.3);
            case DOUBLE_WELL -> natural ? List.of(5.0, 3.0, 20.0) : List.of(1.0, 1.0, 5.0);
            case RAMP -> natural ? List.of(1.0, 8.0) : List.of(5.0, 10.0);
            case ROW -> natural ? List.of(10.0, 2.0, 6.0) : List.of(8.0, 0.6, 6.0);
            });
        }

        @Override
        public String toString() {
            return title;
        }
    }

    public Shape {
        if (kind == null || values == null || values.size() != kind.parameters().size() || values.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("The shape of the potential is not complete.");
        }
        values = List.copyOf(values);
        for (int i = 0; i < values.size(); i++) {
            double value = values.get(i);
            boolean either = (kind == Kind.GAUSSIAN || kind == Kind.SECH) && i == 0;
            if (!(Math.abs(value) <= Potential.LARGEST) || !(either ? value != 0 : value > 0)) {
                throw new IllegalArgumentException(kind.parameters().get(i).name() + " must be "
                        + (either ? "a number other than 0." : "more than 0 and at most a million."));
            }
        }
        if (kind == Kind.DOUBLE_WELL && values.get(2) < values.get(0)) {
            throw new IllegalArgumentException("The rim must be at least as high as the barrier.");
        }
        if (kind == Kind.ROW && (values.get(2) > MOST_WELLS || values.get(2) != Math.rint(values.get(2)))) {
            throw new IllegalArgumentException("The number of wells must be whole, from 1 to " + MOST_WELLS + ".");
        }
    }

    public Shape with(int i, double value) {
        List<Double> copy = new ArrayList<>(values);
        copy.set(i, value);
        return new Shape(kind, copy);
    }

    /** One well of a row, to be repeated without end. */
    public Shape oneWell() {
        return with(2, 1);
    }

    /** The potential as steps, for a particle of the given mass. */
    public Potential potential(Units units, double mass) {
        double a = values.get(0);
        double b = values.get(1);
        double c = units.kinetic() / mass;
        return switch (kind) {
        case BOWL -> {
            double end = 2 * Math.sqrt(c * b) / a;
            yield even(units, mass, end, STEPS, b, x -> b * (x / end) * (x / end));
        }
        case GAUSSIAN -> even(units, mass, 5 * b, STEPS, 0, x -> a * Math.exp(-x * x / (2 * b * b)));
        case SECH -> even(units, mass, 8 * b, STEPS, 0, x -> a / Math.pow(Math.cosh(x / b), 2));
        // On the left it is so steep that a wall where V is ten times D makes no difference.
        case MORSE -> steps(units, mass, -b * Math.log(1 + Math.sqrt(10)), 14 * b, a, true,
                x -> a * Math.pow(1 - Math.exp(-x / b), 2));
        case DOUBLE_WELL -> {
            double end = b / 2 * Math.sqrt(1 + Math.sqrt(values.get(2) / a));
            yield even(units, mass, end, STEPS, values.get(2), x -> a * Math.pow(4 * x * x / (b * b) - 1, 2));
        }
        case RAMP -> steps(units, mass, 0, b / a, b, true, x -> a * x);
        case ROW -> {
            int wells = values.get(2).intValue();
            int each = 2 * (int) Math.ceil(STEPS / 2.0 / wells);
            double half = wells * b / 2;
            yield even(units, mass, half, each * wells, a, x -> a * Math.pow(Math.cos(Math.PI * (x + half) / b), 2));
        }
        };
    }

    /** A potential that is the same on both sides of 0, exactly, so that its states are even and odd. */
    private static Potential even(Units units, double mass, double end, int count, double outside,
            DoubleUnaryOperator f) {
        List<Double> edges = new ArrayList<>();
        List<Double> levels = new ArrayList<>(List.of(outside));
        for (int i = 0; i <= count / 2; i++) {
            edges.add(i == count / 2 ? 0.0 : -end * (1 - 2.0 * i / count));
            if (i > 0) {
                levels.add(level(f, edges.get(i - 1), edges.get(i)));
            }
        }
        List<Double> otherEdges = new ArrayList<>(edges.subList(0, count / 2));
        List<Double> otherLevels = new ArrayList<>(levels);
        Collections.reverse(otherEdges);
        Collections.reverse(otherLevels);
        otherEdges.forEach(x -> edges.add(-x));
        levels.addAll(otherLevels);
        return build(units, mass, false, edges, levels);
    }

    private static Potential steps(Units units, double mass, double low, double high, double outside, boolean wall,
            DoubleUnaryOperator f) {
        List<Double> edges = new ArrayList<>();
        List<Double> levels = new ArrayList<>(List.of(outside));
        for (int i = 0; i <= STEPS; i++) {
            edges.add(low + (high - low) * i / STEPS);
            if (i > 0) {
                levels.add(level(f, edges.get(i - 1), edges.get(i)));
            }
        }
        levels.add(outside);
        return build(units, mass, wall, edges, levels);
    }

    private static Potential build(Units units, double mass, boolean wall, List<Double> edges, List<Double> levels) {
        if (!(edges.get(1) - edges.get(0) >= Potential.CLOSEST)) {
            throw new IllegalArgumentException("That is too narrow.");
        }
        return new Potential(units, mass, wall, false, edges, levels, Collections.nCopies(edges.size(), 0.0));
    }

    /**
     * The height of a step. With the mean value of the potential the energies would come out too high by
     * h squared over 12 times the mean of its curvature. This height is lower by just that much.
     */
    private static double level(DoubleUnaryOperator f, double from, double to) {
        return (8 * f.applyAsDouble((from + to) / 2) - f.applyAsDouble(from) - f.applyAsDouble(to)) / 6;
    }
}

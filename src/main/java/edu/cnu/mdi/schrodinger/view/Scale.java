package edu.cnu.mdi.schrodinger.view;

import java.util.Locale;

/**
 * A range for an axis that starts and ends on round numbers.
 *
 * @param low      where it starts
 * @param high     where it ends
 * @param step     the distance between labels
 * @param decimals how many decimals the labels need
 */
record Scale(double low, double high, double step, int decimals) {

    /** The smallest round range that holds the two values, with about the given number of steps. */
    static Scale around(double low, double high, int steps) {
        double size = high - low;
        if (!(size > 1e-12 * Math.max(1, Math.abs(low)))) {
            double pad = Math.max(1e-3, Math.abs(low) * 0.1);
            return around(low - pad, high + pad, steps);
        }
        double raw = size / steps;
        double power = Math.pow(10, Math.floor(Math.log10(raw)));
        double step = 10 * power;
        for (double round : new double[] { 1, 2, 5 }) {
            if (raw <= round * power * 1.0001) {
                step = round * power;
                break;
            }
        }
        int decimals = (int) Math.max(0, -Math.floor(Math.log10(step) + 1e-9));
        return new Scale(Math.floor(low / step + 1e-9) * step, Math.ceil(high / step - 1e-9) * step, step, decimals);
    }

    /**
     * A round range of five steps that is about half or twice as wide, and always really narrower or wider.
     *
     * @param center a value that stays in about the same place, if it is in the range
     * @param least  a value the range should not go far below
     */
    Scale zoomed(double center, boolean in, double least) {
        double width = high - low;
        double target = width * (in ? 0.5 : 2) / 5;
        double power = Math.pow(10, Math.floor(Math.log10(target)));
        double best = power;
        for (double round : new double[] { 2, 5, 10 }) {
            if (Math.abs(Math.log(round * power / target)) < Math.abs(Math.log(best / target))) {
                best = round * power;
            }
        }
        // Rounding the start moves it by half a step at most, which is a tenth of the range.
        double share = Math.max(0.1, Math.min(0.9, (center - low) / width));
        double start = Math.max(Math.rint((center - share * 5 * best) / best), Math.floor(least / best + 1e-9));
        int places = (int) Math.max(0, -Math.floor(Math.log10(best) + 1e-9));
        return new Scale(start * best, (start + 5) * best, best, places);
    }

    /** The number of steps from one end to the other. */
    int steps() {
        return (int) Math.round((high - low) / step);
    }

    /** A number with four significant figures or so, for reading. */
    static String number(double value) {
        double size = Math.abs(value);
        if (size < 1e-12) {
            return "0";
        }
        if (size >= 1e5 || size < 1e-3) {
            return String.format(Locale.US, "%.3e", value).replace('-', '\u2212');
        }
        int decimals = size >= 1000 ? 1 : size >= 100 ? 2 : size >= 10 ? 3 : 4;
        return String.format(Locale.US, "%." + decimals + "f", value).replace('-', '\u2212');
    }

    /** A number in the shortest form that loses nothing, for editing. */
    static String plain(double value) {
        String text = java.math.BigDecimal.valueOf(value).round(new java.math.MathContext(10))
                .stripTrailingZeros().toPlainString();
        return text.equals("-0") ? "0" : text;
    }

    /** Reads a number that may have been copied from the screen. */
    static double parse(String text) {
        double value = Double.parseDouble(text.trim().replace('\u2212', '-'));
        if (!Double.isFinite(value)) {
            throw new NumberFormatException();
        }
        return value;
    }
}

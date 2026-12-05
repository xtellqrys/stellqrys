package com.tanlauncher.tansclient.ui;

public final class NumericInput {
    private NumericInput() {}

    public static double parse(String text, double minimum, double maximum, boolean percentage) {
        String input = text.trim();
        if (percentage && input.endsWith("%")) {
            input = input.substring(0, input.length() - 1).trim();
        }
        double value;
        try {
            value = Double.parseDouble(input);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Enter a valid number.", error);
        }
        if (percentage) {
            value /= 100.0;
        }
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException("Value must be between "
                    + (percentage ? minimum * 100 : minimum) + " and "
                    + (percentage ? maximum * 100 : maximum) + (percentage ? "%." : "."));
        }
        return value;
    }

    public static int parseWholeNumber(String text, int minimum, int maximum, boolean percentSuffix) {
        String input = text.trim();
        if (percentSuffix && input.endsWith("%")) {
            input = input.substring(0, input.length() - 1).trim();
        }
        double value = parse(input, minimum, maximum, false);
        if (value != Math.rint(value)) {
            throw new IllegalArgumentException("Enter a whole number.");
        }
        return (int) value;
    }
}

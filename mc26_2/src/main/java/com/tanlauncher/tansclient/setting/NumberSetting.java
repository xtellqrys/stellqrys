package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class NumberSetting extends Setting<Double> {
    private final double minimum;
    private final double maximum;
    private final double step;
    private final String unit;

    public NumberSetting(
            String id,
            String label,
            String description,
            double defaultValue,
            double minimum,
            double maximum,
            double step
    ) {
        this(id, label, description, defaultValue, minimum, maximum, step, "");
    }

    public NumberSetting(
            String id,
            String label,
            String description,
            double defaultValue,
            double minimum,
            double maximum,
            double step,
            String unit
    ) {
        super(id, label, description, defaultValue);
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum) {
            throw new IllegalArgumentException("Number setting range must be finite and ordered.");
        }
        if (!Double.isFinite(step) || step <= 0) {
            throw new IllegalArgumentException("Number setting step must be positive and finite.");
        }
        this.minimum = minimum;
        this.maximum = maximum;
        this.step = step;
        this.unit = unit == null ? "" : unit;
        validate(defaultValue);
    }

    public double minimum() {
        return minimum;
    }

    public double maximum() {
        return maximum;
    }

    public double step() {
        return step;
    }

    public String unit() {
        return unit;
    }

    @Override
    protected Double validate(Double value) {
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException("Number setting value is outside its configured range.");
        }
        return value;
    }

    @Override
    protected JsonElement encode(Double value) {
        return new JsonPrimitive(value);
    }

    @Override
    protected Double decode(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected a numeric setting value.");
        }
        return json.getAsDouble();
    }
}

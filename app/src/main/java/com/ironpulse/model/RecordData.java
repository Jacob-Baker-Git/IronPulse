package com.ironpulse.model;
public class RecordData {
    private String name;
    private String weight;
    /** The value from before logged sets started raising it; null while hand-entered. */
    private String base;
    public RecordData(String name, String weight) { this.name=name; this.weight=weight; }
    public String getName() { return name; }
    public void setName(String n) { this.name=n; }
    public String getWeight() { return weight; }
    /** Sets the best by hand. */
    public void setWeight(String w) { this.weight=w; this.base=null; }

    public double weightKg() { return parse(weight); }

    /** Raises the best to a logged weight. False if it isn't an improvement. */
    public boolean raiseTo(double kg) {
        if (kg <= weightKg()) return false;
        if (base == null) base = weight == null ? "" : weight;
        weight = format(kg);
        return true;
    }

    /**
     * A logged set was corrected or deleted: falls back to the best remaining
     * logged weight, never below the value from before auto-tracking. Hand-entered
     * bests are left alone.
     */
    public void recompute(double bestLoggedKg) {
        if (base == null) return;
        if (bestLoggedKg > parse(base)) weight = format(bestLoggedKg);
        else { weight = base; base = null; }
    }

    private static double parse(String w) {
        try { return Double.parseDouble(w.replaceAll("[^0-9.]", "")); }
        catch (Exception e) { return 0; }
    }

    private static String format(double kg) {
        return kg == Math.floor(kg) ? String.valueOf((int) kg) : String.valueOf(kg);
    }
}

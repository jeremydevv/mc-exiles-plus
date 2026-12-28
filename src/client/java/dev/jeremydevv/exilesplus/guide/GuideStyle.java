package dev.jeremydevv.exilesplus.guide;

/** Saved values remain percentages of the normal far-distance style. */
record GuideStyle(double size, double fade, boolean leadArrow, boolean attackWarning, boolean turboWarning,
                  boolean permanentTurboDismiss, boolean turboSnoozed, int turboThreshold) {
    static final int DEFAULT_TURBO_THRESHOLD = 98;

    GuideStyle(double size, double fade, boolean leadArrow, boolean attackWarning, boolean turboWarning,
               boolean permanentTurboDismiss, boolean turboSnoozed) {
        this(size, fade, leadArrow, attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed,
                DEFAULT_TURBO_THRESHOLD);
    }

    GuideStyle(double size, double fade, boolean leadArrow) {
        this(size, fade, leadArrow, true, true, false, false);
    }

    static final float COMBAT_SCALE = .70f;
    static final float COMBAT_OPACITY = .40f;
    static final int MAX_ADJUSTMENT = 200;
    static final GuideStyle DEFAULT = new GuideStyle(100, 100, true);
    GuideStyle {
        if (turboThreshold < 1 || turboThreshold > 100)
            throw new IllegalArgumentException("Invalid Turbo threshold");
        double min = strengthAt(-MAX_ADJUSTMENT), max = strengthAt(MAX_ADJUSTMENT);
        if (!(size >= min && size <= max && fade >= min && fade <= max))
            throw new IllegalArgumentException("Invalid marker style");
    }

    // Opposite adjustments multiply and divide by the same factor. This keeps distant labels drawable.
    static double strengthAt(int adjustment) {
        double factor = 1 + Math.abs(adjustment) / 100.0;
        return adjustment < 0 ? 100 / factor : 100 * factor;
    }

    static int adjustmentFor(double strength) {
        return (int) Math.round(strength < 100 ? 100 - 10000 / strength : strength - 100);
    }

    GuideStyle withSize(double amount) { return new GuideStyle(amount, fade, leadArrow, attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed, turboThreshold); }
    GuideStyle withFade(double amount) { return new GuideStyle(size, amount, leadArrow, attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed, turboThreshold); }
    GuideStyle toggleArrow() { return new GuideStyle(size, fade, !leadArrow, attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed, turboThreshold); }
    GuideStyle toggleAttackWarning() { return new GuideStyle(size, fade, leadArrow, !attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed, turboThreshold); }

    GuideStyle toggleTurboWarning() { return new GuideStyle(size, fade, leadArrow, attackWarning, !turboWarning, permanentTurboDismiss, false, turboThreshold); }

    GuideStyle toggleTurboDismiss() {
        return new GuideStyle(size, fade, leadArrow, attackWarning, turboWarning, !permanentTurboDismiss, turboSnoozed, turboThreshold);
    }

    GuideStyle dismissTurbo() {
        return permanentTurboDismiss ? toggleTurboWarning() : withTurboSnoozed(true);
    }

    GuideStyle withTurboSnoozed(boolean snoozed) {
        return new GuideStyle(size, fade, leadArrow, attackWarning, turboWarning, permanentTurboDismiss, snoozed, turboThreshold);
    }

    GuideStyle withTurboThreshold(int threshold) {
        return new GuideStyle(size, fade, leadArrow, attackWarning, turboWarning, permanentTurboDismiss, turboSnoozed, threshold);
    }

    boolean showsTurbo() { return turboWarning && !turboSnoozed; }

    private static double far(double metres) {
        double t = Math.clamp((metres - 15) / 135, 0, 1);
        return t * (2 - t);
    }

    static int opacity(int alpha, boolean combat) {
        return combat ? Math.round(alpha * COMBAT_OPACITY) : alpha;
    }

    float scale(double metres, boolean selected, boolean combat) {
        return scale(metres, selected) * (combat ? COMBAT_SCALE : 1f);
    }

    float scale(double metres, boolean selected) {
        double minimum = (selected ? .64 : .56) * size / 100;
        return (float) (1 - (1 - minimum) * far(metres));
    }

    int alpha(double metres, boolean selected) {
        int near = MarkerSet.opacity(metres * metres);
        return (int) Math.round(near * (1 - (selected ? .16 : .25) * fade / 100 * far(metres)));
    }
}

package dev.jeremydevv.exilesplus.opening;

final class OpeningMotion {
    static final int SPIN = 3200, TRAVEL = 24, SECOND_STOP = 390;
    private static final int REVEAL = 1150, PAGE = 3600;

    record Frame(double distance, int crossed, boolean landed, int first, int count) {
        boolean summary() { return first >= 0; }
        boolean finished() { return count == 0; }
    }

    static int cardPitch(int width) { return Math.clamp((width * 2 + 6) / 13, 48, 96); }

    static int visibleRadius(int width, int pitch) { return (width + 2 * pitch - 1) / (2 * pitch) + 1; }

    static int lanes(int rewards) { return Math.min(rewards, 2); }

    static int stop(int lane) { return SPIN + lane * SECOND_STOP; }

    static Frame spin(long elapsed, int lane) {
        int duration = stop(lane);
        int travel = TRAVEL + lane * 5;
        double remaining = Math.clamp(1 - elapsed / (double) duration, 0, 1);
        double distance = travel * remaining * remaining * (0.4 + 0.6 * remaining);
        int crossed = (int) Math.floor(travel - distance + 0.5);
        return new Frame(distance, crossed, elapsed >= duration, -1, 1);
    }

    static Frame at(long elapsed, int rewards, int rows, boolean immediate) {
        long summaryStart = immediate ? 0 : stop(Math.max(0, lanes(rewards) - 1)) + REVEAL;
        if (elapsed < summaryStart) return spin(elapsed, 0);
        long first = (elapsed - summaryStart) / PAGE * rows;
        if (first >= rewards) return new Frame(0, TRAVEL, true, rewards, 0);
        return new Frame(0, TRAVEL, true, (int) first, Math.min(rows, rewards - (int) first));
    }
}

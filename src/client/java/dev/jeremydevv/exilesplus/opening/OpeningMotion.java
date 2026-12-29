package dev.jeremydevv.exilesplus.opening;

final class OpeningMotion {
    static final int SPIN = 3200, TRAVEL = 24, SECOND_STOP = 390;
    static final int REELS_PER_PAGE = 10;
    private static final int REVEAL = 1150, SUMMARY_PAGE = 3600;

    record Frame(double distance, int crossed, boolean landed) {}
    record Scene(int first, int count, long pageTime, boolean summary) {
        boolean finished() { return count == 0; }
    }

    record Layout(int lanes, int columns, int rows, int cardHeight, int labelSpace) {
        int bandHeight() { return 40 + rows * (cardHeight + labelSpace); }

        // Center the final row when it has fewer rewards than the rows above it.
        int left(int width, int lane) {
            int inRow = Math.min(columns, lanes - lane / columns * columns);
            return (width - inRow * width / columns) / 2 + (lane % columns) * width / columns;
        }

        int right(int width, int lane) {
            return left(width, lane) + width / columns;
        }
    }

    static Layout layout(int width, int height, int lanes) {
        int columns = 1;
        if (lanes > 2) {
            int rowsAtComfortableSize = Math.max(1, (height - 40) / 54);
            int columnsForHeight = Math.ceilDiv(lanes, rowsAtComfortableSize);
            int columnsForWidth = Math.min(Math.ceilDiv(lanes, 2), width / 144);
            columns = Math.clamp(Math.max(columnsForHeight, columnsForWidth), 2, Math.min(5, lanes));
        }
        int rows = Math.ceilDiv(lanes, columns);
        int labelSpace = lanes == 1 ? 46 : columns == 1 ? 30 : 24;
        int available = (height - 40) / rows - labelSpace;
        int preferred = lanes == 1 ? Math.clamp(height / 4, 36, 74) : 58;
        return new Layout(lanes, columns, rows, Math.max(12, Math.min(available, preferred)), labelSpace);
    }

    static int cardPitch(int width) { return Math.clamp((width * 2 + 6) / 13, 32, 96); }

    static int visibleRadius(int width, int pitch) { return (width + 2 * pitch - 1) / (2 * pitch) + 1; }

    static int stop(int lane) {
        return lane == 0 ? SPIN : SPIN + SECOND_STOP + (lane - 1) * 155;
    }

    static Frame spin(long elapsed, int lane) {
        int duration = stop(lane);
        int travel = TRAVEL + lane * 5;
        double remaining = Math.clamp(1 - elapsed / (double) duration, 0, 1);
        double distance = travel * remaining * remaining * (0.4 + 0.6 * remaining);
        int crossed = (int) Math.floor(travel - distance + 0.5);
        return new Frame(distance, crossed, elapsed >= duration);
    }

    static Scene scene(long elapsed, int rewards, int summaryRows, boolean immediate) {
        int first = 0;
        if (!immediate) {
            while (first < rewards) {
                int count = Math.min(REELS_PER_PAGE, rewards - first);
                int duration = stop(count - 1) + REVEAL;
                if (elapsed < duration) return new Scene(first, count, elapsed, false);
                first += count;
                elapsed -= duration;
            }
        }
        int start = (int) Math.min(rewards, elapsed / SUMMARY_PAGE * summaryRows);
        return new Scene(start, Math.min(summaryRows, rewards - start), elapsed, true);
    }
}

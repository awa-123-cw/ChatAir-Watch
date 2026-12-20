package info.flyun.chatair.watch;

/** Pixel-space motion shared by rotary, wheel and key input. No Android clock or UI required. */
final class CrownMotion {
    private static final int ACCELERATION_WINDOW_MS = 100;
    private static final int ANIMATION_MS = 128;

    private double scale = 1;
    private double destination;
    private long lastInput;
    private int direction;
    private int position;
    private long frameTime;

    void configure(boolean reverse, int sensitivity) {
        reset();
        double gain = sensitivity == 0 ? 0.55 : sensitivity == 2 ? 1.6 : 1;
        scale = reverse ? -gain : gain;
    }

    void reset() {
        direction = 0;
    }

    void add(int current, int limit, double pixels, long time) {
        int sign = pixels * scale > 0 ? 1 : -1;
        long elapsed = time - lastInput;
        double gain = 1;
        if (direction != sign || position != current) {
            // A reversal, touch or external scroll cancels the unplayed part of a turn.
            destination = current;
            frameTime = time;
        } else if (elapsed >= 0 && elapsed < ACCELERATION_WINDOW_MS) {
            gain += 0.75 * (1 - elapsed / (double) ACCELERATION_WINDOW_MS);
        }
        if (!pending()) frameTime = time;
        position = current;
        lastInput = time;
        direction = sign;
        // Keep fractional ticks. Clamp the accumulator itself so there is no edge backlog.
        destination = Math.max(0, Math.min(limit, destination + pixels * scale * gain));
    }

    int frame(int current, int limit, long time, boolean animate) {
        if (direction == 0 || current != position) {
            reset();
            return current;
        }
        destination = Math.min(limit, destination);
        int target = (int) Math.round(destination);
        long remaining = ANIMATION_MS - (frameTime - lastInput);
        long elapsed = Math.max(0, time - frameTime);
        if (animate && elapsed < remaining) {
            // Cubic ease-out over the remaining interval. New events extend the interval
            // without resetting the frame clock, even for multiple ticks per display frame.
            double t = 1 - elapsed / (double) remaining;
            position = (int) Math.round(target + (position - target) * t * t * t);
        } else {
            position = target;
        }
        frameTime = time;
        return position;
    }

    boolean pending() {
        return direction != 0 && position != Math.round(destination);
    }
}

package info.flyun.chatair.watch;

import java.util.regex.Pattern;

/** Discrete focus movement for the switcher only. Normal reading still uses CrownMotion. */
final class ChatNavigation {
    private static final Pattern SPACE = Pattern.compile("[\\s　]+");
    static final int MAX_TITLE = 40;

    static String title(String text) {
        String line = SPACE.matcher(text).replaceAll(" ").trim();
        if (line.codePointCount(0, line.length()) > MAX_TITLE) {
            line = line.substring(0, line.offsetByCodePoints(0, MAX_TITLE));
        }
        return line;
    }

    static int page(int position, int pageSize) {
        return Math.max(0, position) / pageSize * pageSize;
    }

    private double fraction;
    private long last;

    int steps(double delta, long time, int sensitivity, boolean reverse, boolean key) {
        if (Double.isNaN(delta) || Double.isInfinite(delta) || delta == 0) return 0;
        double signed = reverse ? -delta : delta;
        if (key) {
            fraction = 0;
            return signed > 0 ? 1 : -1;
        }
        if (time - last > 500 || time < last || signed * fraction < 0) fraction = 0;
        last = time;
        // A full detent always selects at least one item; accumulate tiny reported angles.
        double gain = sensitivity == 0 ? 0.65 : sensitivity == 2 ? 1.5 : 1;
        fraction += Math.abs(signed) >= 1 ? signed : signed * gain;
        int steps = (int) (fraction + Math.copySign(1e-6, fraction));
        fraction -= steps;
        return Math.max(-3, Math.min(3, steps));
    }

    static int move(int current, int count, int delta) {
        return Math.max(0, Math.min(count - 1, current + delta));
    }
}

package info.flyun.chatair.watch;

import android.app.Activity;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.ScrollView;

/** Called on the UI thread before dispatch to the currently focused child. */
final class CrownController {
    private final Activity activity;
    private final CrownMotion motion = new CrownMotion();
    private final Runnable frame = this::drawFrame;
    private final float pixelsPerTick;
    private ScrollView scroll;
    private boolean animate = true;
    private boolean scheduled;
    private boolean reverse;
    private int sensitivity;
    private ChatNavigation detents;
    private Selection selection;

    interface ScrollTarget {
        void onCrownStart();
    }

    interface Selection {
        void step(int delta);
        void confirm();
        void cancelTimer();
    }

    void select(Selection selection) {
        stop();
        this.selection = selection;
        detents = new ChatNavigation();
    }

    CrownController(Activity activity) {
        this.activity = activity;
        float density = activity.getResources().getDisplayMetrics().density;
        float factor = Build.VERSION.SDK_INT >= 26
                ? ViewConfiguration.get(activity).getScaledVerticalScrollFactor() : 48 * density;
        pixelsPerTick = factor > 0 ? factor : 48 * density;
    }

    void configure(boolean reverse, int sensitivity, boolean animate) {
        stop();
        motion.configure(reverse, sensitivity);
        this.reverse = reverse;
        this.sensitivity = sensitivity;
        this.animate = animate;
    }

    void bind(ScrollView scroll) {
        stop();
        selection = null;
        this.scroll = scroll;
    }

    boolean motion(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_SCROLL) return false;
        // Accept vendor devices reporting only the axis, or VSCROLL with a rotary source.
        float axis = Build.VERSION.SDK_INT >= 26 ? event.getAxisValue(MotionEvent.AXIS_SCROLL) : 0;
        if (axis == 0) axis = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
        if (axis == 0 || Float.isNaN(axis) || Float.isInfinite(axis)) return false;
        if (selection != null) {
            selection.step(detents.steps(-axis, event.getEventTime(), sensitivity, reverse, false));
            return true;
        }
        return move(-axis * (double) pixelsPerTick, event.getEventTime());
    }

    boolean key(KeyEvent event) {
        int code = event.getKeyCode();
        if (selection != null && event.hasNoModifiers()
                && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) selection.confirm();
            return true;
        }
        if (code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN
                && code != KeyEvent.KEYCODE_PAGE_UP && code != KeyEvent.KEYCODE_PAGE_DOWN) {
            return false;
        }
        if (!event.hasNoModifiers() || scroll == null) return false;
        View focused = activity.getCurrentFocus();
        if (focused instanceof EditText || (focused != null && focused.onCheckIsTextEditor())) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) return selection != null || range() > 0;
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        boolean up = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_PAGE_UP;
        if (selection != null) {
            selection.step(detents.steps(up ? -1 : 1, event.getEventTime(), sensitivity, reverse, true));
            return true;
        }
        boolean page = code == KeyEvent.KEYCODE_PAGE_UP || code == KeyEvent.KEYCODE_PAGE_DOWN;
        double step = page ? viewport() * 0.8 : pixelsPerTick;
        return move(up ? -step : step, event.getEventTime());
    }

    private int viewport() {
        return scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
    }

    private int range() {
        if (scroll == null || !scroll.isShown() || scroll.getChildCount() == 0 || viewport() <= 0) {
            return 0;
        }
        return Math.max(0, scroll.getChildAt(0).getHeight() - viewport());
    }

    private boolean move(double pixels, long time) {
        int limit = range();
        if (limit == 0) return false;
        motion.add(scroll.getScrollY(), limit, pixels, time);
        // Stop the automatic caption glide before it can invalidate the first rotary
        // frame. A fractional tick that has not moved a pixel should not stop following.
        if(motion.pending() && scroll instanceof ScrollTarget)((ScrollTarget)scroll).onCrownStart();
        if (!animate) {
            drawFrame();
        } else if (!scheduled && motion.pending()) {
            scheduleFrame();
        }
        // Consume even at a boundary. Default dispatch could otherwise undo reverse mode.
        return true;
    }

    private void scheduleFrame() {
        scheduled = true;
        scroll.postOnAnimation(frame);
    }

    private void drawFrame() {
        scheduled = false;
        int limit = range();
        if (limit == 0) {
            motion.reset();
            return;
        }
        int y = motion.frame(scroll.getScrollY(), limit, SystemClock.uptimeMillis(), animate);
        scroll.scrollTo(scroll.getScrollX(), y);
        if (motion.pending()) scheduleFrame();
    }

    void stop() {
        if (selection != null) {
            selection.cancelTimer();
            detents = new ChatNavigation();
        }
        if (scheduled) scroll.removeCallbacks(frame);
        scheduled = false;
        motion.reset();
    }
}

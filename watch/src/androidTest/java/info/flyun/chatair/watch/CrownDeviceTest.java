package info.flyun.chatair.watch;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Run after installing debug and debugAndroidTest:
 * adb shell am instrument -w info.flyun.chatair.watch.test/info.flyun.chatair.watch.CrownDeviceTest
 * Dispatches synthetic events through MainActivity. No root, physical crown or network required.
 */
public final class CrownDeviceTest extends Instrumentation {
    private final Bundle results = new Bundle();
    private final CountDownLatch laidOut = new CountDownLatch(1);
    private final CountDownLatch burstDone = new CountDownLatch(1);
    private MainActivity activity;
    private String flow;
    private ScrollView scroll;
    private EditText editor;
    private int tick;
    private static final boolean ROTARY = Build.VERSION.SDK_INT >= 26;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        flow = args == null ? null : args.getString("flow");
        start();
    }

    @Override public void onStart() {
        int code = Activity.RESULT_CANCELED;
        try {
            if ("echoProbe".equals(flow)) {
                activity = (MainActivity) startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                waitForIdleSync();
                results.putString("stream", EchoProbe.run(activity));
                code = Activity.RESULT_OK;
                return;
            }
            if ("ink".equals(flow) || "inkFrames".equals(flow)) {
                new InkSurfaceTest(this).run(results, "inkFrames".equals(flow));
                code = Activity.RESULT_OK;
                return;
            }
            if ("launcher".equals(flow)) {
                ThemeLauncherTest.run(this, results);
                code = Activity.RESULT_OK;
                return;
            }
            if ("pump".equals(flow)) {
                ReplyPumpDeviceTest.run(this, results);
                code = Activity.RESULT_OK;
                return;
            }
            if ("store".equals(flow)) {
                ChatHistoryTest.run(getTargetContext(), results);
                code = Activity.RESULT_OK;
                return;
            }
            if ("emberQA".equals(flow) || "emberFrames".equals(flow)
                    || "callDesign".equals(flow) || "callScene".equals(flow) || "callLive".equals(flow) || "contextPin".equals(flow) || "orbQA".equals(flow) || "corners".equals(flow) || "lens".equals(flow) || "orbitFrames".equals(flow) || "gallery".equals(flow) || "captions".equals(flow)
                    || "looks".equals(flow) || "burst".equals(flow) || "voiceSync".equals(flow) || "voices".equals(flow) || "features".equals(flow) || "live".equals(flow) ||"liveDemo".equals(flow)||"loudness".equals(flow)||"volume".equals(flow)||"barge".equals(flow)
                    || "yes".equals(flow) || "history".equals(flow) || "editor".equals(flow)
                    || "sessions".equals(flow) || "sessionModel".equals(flow) || "examples".equals(flow) || "motion".equals(flow)
                    || "wave".equals(flow) || "reasoning".equals(flow) || "demo".equals(flow)) {
                new WatchFlowTest(this, results).run(flow);
                code = Activity.RESULT_OK;
                return;
            }
            Intent intent = new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = (MainActivity) startActivitySync(intent);
            onUi(this::mount);
            check(laidOut.await(5, TimeUnit.SECONDS), "screen layout timeout");
            onUi(this::testImmediate);
            onUi(this::startBurst);
            check(burstDone.await(5, TimeUnit.SECONDS), "animated burst timeout");
            onUi(this::checkBurst);
            SystemClock.sleep(180);
            onUi(() -> check(scroll.getScrollY() == 0, "stop left callbacks running"));
            results.putString("stream", "\nPASS simulated crown " + results);
            code = Activity.RESULT_OK;
        } catch (Throwable error) {
            results.putString("stream", "\nFAIL " + results + "\n" + Log.getStackTraceString(error));
        } finally {
            if (activity != null) runOnMainSync(activity::finish);
            finish(code, results);
        }
    }

    private void mount() {
        scroll = new ScrollView(activity);
        scroll.setPadding(0, 5, 0, 7);
        LinearLayout content = new LinearLayout(activity);
        // ScrollView measures its child with an unspecified height, ignoring a fixed height.
        content.setMinimumHeight(activity.getResources().getDisplayMetrics().heightPixels * 16);
        editor = new EditText(activity);
        editor.setFocusable(false);
        editor.setShowSoftInputOnFocus(false);
        content.addView(editor, -1, -2);
        scroll.addView(content, -1, -2);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> laidOut.countDown());
        activity.setContentView(scroll);
        activity.crown.bind(scroll);
    }

    private void testImmediate() {
        check(scroll.getHeight() > 0, "fixture not laid out");
        results.putString("axis", ROTARY ? "AXIS_SCROLL" : "AXIS_VSCROLL");
        activity.crown.configure(false, 1, false);
        scroll.scrollTo(0, 0);
        turn(ROTARY, -1, SystemClock.uptimeMillis());
        tick = scroll.getScrollY();
        check(tick > 0, "single tick did not move down");
        results.putInt("tickPx", tick);
        turn(false, 1, SystemClock.uptimeMillis());
        check(scroll.getScrollY() == 0, "wheel did not move back to top");
        turn(ROTARY, -100000, SystemClock.uptimeMillis());
        int bottom = scroll.getChildAt(0).getHeight() - scroll.getHeight()
                + scroll.getPaddingTop() + scroll.getPaddingBottom();
        check(scroll.getScrollY() == bottom, "padding or bottom clamp");
        results.putInt("bottomPx", bottom);
        activity.crown.configure(true, 1, false);
        turn(ROTARY, -1, SystemClock.uptimeMillis());
        check(Math.abs(bottom - scroll.getScrollY() - tick) <= 1, "reverse mode");

        activity.crown.configure(false, 1, false);
        scroll.scrollTo(0, 0);
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        check(scroll.getScrollY() == tick, "DPAD down");
        press(KeyEvent.KEYCODE_DPAD_UP);
        check(scroll.getScrollY() == 0, "DPAD up");
        press(KeyEvent.KEYCODE_PAGE_DOWN);
        int page = scroll.getScrollY();
        check(page > 0, "page down");
        results.putInt("pagePx", page);
        press(KeyEvent.KEYCODE_PAGE_UP);
        check(scroll.getScrollY() == 0, "page up");
        editor.setFocusableInTouchMode(true);
        check(editor.requestFocus(), "editor focus");
        check(!activity.crown.key(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)),
                "editor arrow intercepted");
        check(!activity.crown.key(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)),
                "volume intercepted");
    }

    private void startBurst() {
        activity.crown.configure(false, 1, true);
        scroll.scrollTo(0, 0);
        scroll.setOnScrollChangeListener((v, x, y, previousX, previousY) -> {
            if (Math.abs(y - tick * 4.5) <= 3) burstDone.countDown();
        });
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < 3; i++) turn(ROTARY, -1, now);
        check(scroll.getScrollY() == 0, "animation jumped inside dispatch");
    }

    private void checkBurst() {
        scroll.setOnScrollChangeListener(null);
        int y = scroll.getScrollY();
        results.putInt("burst3Px", y);
        check(Math.abs(y - tick * 4.5) <= 3, "three turns failed to accumulate or accelerate");
        scroll.scrollTo(0, 0);
        turn(ROTARY, -1, SystemClock.uptimeMillis());
        activity.crown.stop();
    }

    private void turn(boolean rotary, float amount, long now) {
        MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
        pointer.id = 0;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.setAxisValue(rotary ? MotionEvent.AXIS_SCROLL : MotionEvent.AXIS_VSCROLL, amount);
        MotionEvent event = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1,
                new MotionEvent.PointerProperties[]{pointer}, new MotionEvent.PointerCoords[]{coords},
                0, 0, 1, 1, 0, 0,
                rotary ? InputDevice.SOURCE_ROTARY_ENCODER : InputDevice.SOURCE_MOUSE, 0);
        try {
            check(activity.dispatchGenericMotionEvent(event), "motion not handled");
        } finally {
            event.recycle();
        }
    }

    private void press(int key) {
        check(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key)), "key down " + key);
        check(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key)), "key up " + key);
    }

    private void onUi(Runnable task) {
        // Report assertion failures in the instrumentation result, not as an app crash.
        Throwable[] failure = new Throwable[1];
        runOnMainSync(() -> {
            try {
                task.run();
            } catch (Throwable error) {
                failure[0] = error;
            }
        });
        if (failure[0] != null) throw new AssertionError(failure[0]);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}

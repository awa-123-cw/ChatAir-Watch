package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Run CrownDeviceTest with -e flow pump. No activity, service configuration or network. */
final class ReplyPumpDeviceTest {
    private static final int CHUNKS = 400;
    private static final int STEP_MS = 5;

    static void run(Instrumentation runner, Bundle results) throws InterruptedException {
        Handler main = new Handler(Looper.getMainLooper());
        Sample burst = new Sample(main, false);
        String sentence="海面慢慢平静下来，灯塔亮起。🌊 远处有一艘船，正向港口靠近。";
        runner.runOnMainSync(()->{
            burst.pump.thought(sentence);
            burst.pump.delta(sentence);
            burst.pump.done();
        });
        check(burst.done.await(4,TimeUnit.SECONDS),"burst never finished");
        check(burst.frames>=5 && burst.largestStep<=8 && burst.valid && burst.finals==1
                && sentence.equals(burst.body),"one-shot answer popped in, steps="+burst.frames+" max="+burst.largestStep);
        results.putInt("burstFrames",burst.frames);
        results.putInt("burstMaxStep",burst.largestStep);
        Sample normal = new Sample(main, false);
        Sample eco = new Sample(main, true);
        StringBuilder expected = new StringBuilder();
        long start = SystemClock.uptimeMillis();
        for (int i = 0; i < CHUNKS; i++) {
            // Use the same clock and fragments for both modes. Avoid cumulative sleep drift.
            sleepUntil(start + i * STEP_MS);
            String fragment = i % 2 == 0 ? "问" : Integer.toString(i % 100);
            expected.append(fragment);
            normal.pump.thought(fragment);
            normal.pump.delta(fragment);
            eco.pump.delta(fragment);
        }
        sleepUntil(start + CHUNKS * STEP_MS);
        normal.pump.done();
        eco.pump.done();
        results.putInt("chunks", CHUNKS);
        results.putInt("chars", expected.length());
        results.putLong("feedMs", SystemClock.uptimeMillis() - start);
        // The final tail deliberately takes several seconds to read at natural speed.
        check(normal.done.await(7, TimeUnit.SECONDS) && eco.done.await(7, TimeUnit.SECONDS),
                "timed out waiting for final callbacks");
        check(Math.max(normal.finishTime,eco.finishTime)-start<9000,"playout exceeded its catch-up budget");

        Sample stopNormal = new Sample(main, false);
        Sample stopEco = new Sample(main, true);
        stopNormal.pump.delta("a");
        stopEco.pump.delta("a");
        // Main-thread ordering guarantees an initial flush and cancellation of a queued update.
        runner.runOnMainSync(() -> {
            stopNormal.queueAndStop();
            stopEco.queueAndStop();
        });
        for (Sample sample : new Sample[]{stopNormal, stopEco}) {
            sample.pump.delta("late");
            sample.pump.done();
            sample.pump.error("late error");
        }
        // Exceed both modes' refresh periods, then synchronize with the main message queue.
        SystemClock.sleep(550);
        runner.runOnMainSync(() -> {});
        String body = expected.toString();
        normal.record(results, "normal", start, body);
        eco.record(results, "eco", start, body);
        check(eco.frames > 0 && eco.frames < normal.frames && normal.frames < CHUNKS,
                "expected lower intermediate refresh count in power-saving mode");
        stopNormal.checkStop(results, "normal");
        stopEco.checkStop(results, "eco");
        results.putString("stream", "\nPASS ReplyPump " + results);
    }

    private static final class Sample implements ReplyPump.Ui {
        final ReplyPump pump;
        final boolean expectNotes;
        final CountDownLatch done = new CountDownLatch(1);
        int frames, finals, largestStep;
        long finishTime;
        String body = "", stoppedText;
        boolean valid = true;

        Sample(Handler main, boolean eco) {
            expectNotes=!eco;
            pump = new ReplyPump(main, eco, this);
        }

        @Override public void update(String text, String thought, boolean finished, String failure) {
            valid &= Looper.myLooper() == Looper.getMainLooper() && failure == null
                    && finals == 0 && text.startsWith(body);
            largestStep=Math.max(largestStep,text.length()-body.length());
            valid &= text.isEmpty() || !Character.isHighSurrogate(text.charAt(text.length()-1));
            body = text;
            if (finished) {
                valid &= thought.equals(expectNotes?text:"");
                finals++;
                finishTime = SystemClock.uptimeMillis();
                done.countDown();
            } else {
                frames++;
            }
        }

        void record(Bundle results, String name, long start, String expected) {
            results.putInt(name + "Intermediate", frames);
            results.putInt(name + "Final", finals);
            results.putLong(name + "Ms", finishTime - start);
            results.putBoolean(name + "Exact", expected.equals(body));
            check(valid && finals == 1 && expected.equals(body), name + " incomplete or extra callback");
        }

        void queueAndStop() {
            pump.delta("b");
            stoppedText = pump.stop();
        }

        void checkStop(Bundle results, String name) {
            results.putInt(name + "AfterStop", frames + finals - 1);
            check(valid && frames == 1 && finals == 0 && "a".equals(body) && "ab".equals(stoppedText),
                    name + " cancellation failed");
        }
    }

    private static void sleepUntil(long deadline) {
        long ms = deadline - SystemClock.uptimeMillis();
        if (ms > 0) SystemClock.sleep(ms);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}

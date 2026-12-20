package info.flyun.chatair.watch;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CrownMotionTest {
    private final CrownMotion motion = new CrownMotion();

    @Test public void reverseAndSensitivityAreIndependent() {
        for (boolean reverse : new boolean[]{false, true}) {
            int[] expected = {55, 100, 160};
            for (int i = 0; i < expected.length; i++) {
                motion.configure(reverse, i);
                motion.add(500, 1000, 100, 100);
                assertEquals(500 + (reverse ? -1 : 1) * expected[i],
                        motion.frame(500, 1000, 100, false));
                assertFalse(motion.pending());
            }
        }
    }

    @Test public void fractionalTicksAccumulateEvenWhenAnimationIsOff() {
        int y = 0;
        for (int i = 0; i < 10; i++) {
            motion.add(y, 1000, 0.2, 200 * i);
            y = motion.frame(y, 1000, 200 * i, false);
        }
        assertEquals(2, y);
    }

    @Test public void burstBeforeFirstFrameAccumulatesAndAccelerates() {
        motion.add(0, 1000, 100, 1000);
        motion.add(0, 1000, 100, 1020);
        motion.add(0, 1000, 100, 1040);
        assertEquals(420, motion.frame(0, 1000, 1300, true));
        assertFalse(motion.pending());
    }

    @Test public void sustainedInputAdvancesMonotonicallyAndStops() {
        int y = 0;
        for (int i = 0; i < 12; i++) {
            motion.add(y, 1000, 10, 16 * i);
            int next = motion.frame(y, 1000, 16 * (i + 1), true);
            assertTrue(next > y);
            y = next;
        }
        assertTrue(motion.pending());
        assertEquals(189, motion.frame(y, 1000, 320, true));
        assertFalse(motion.pending());
    }

    @Test public void turnAroundStartsAtVisiblePositionWithoutBoost() {
        motion.add(500, 1000, 300, 100);
        int y = motion.frame(500, 1000, 116, true);
        assertTrue(y > 500 && y < 800);
        motion.add(y, 1000, -40, 120);
        assertEquals(y - 40, motion.frame(y, 1000, 300, true));
    }

    @Test public void noHiddenDistanceAccumulatesAtEitherEnd() {
        motion.add(20, 200, -500, 100);
        assertEquals(0, motion.frame(20, 200, 100, false));
        motion.add(0, 200, 10, 110);
        assertEquals(10, motion.frame(0, 200, 110, false));
        motion.add(10, 200, 500, 120);
        assertEquals(200, motion.frame(10, 200, 120, false));
        motion.add(200, 200, -10, 130);
        assertEquals(190, motion.frame(200, 200, 130, false));
    }

    @Test public void contentShrinkClampsPendingScroll() {
        motion.add(0, 1000, 600, 100);
        assertEquals(180, motion.frame(0, 180, 300, true));
        assertFalse(motion.pending());
    }

    @Test public void externalScrollWinsOverPendingFrames() {
        motion.add(0, 1000, 100, 100);
        assertEquals(700, motion.frame(700, 1000, 120, true));
        assertFalse(motion.pending());
        motion.add(700, 1000, 10, 121);
        assertEquals(710, motion.frame(700, 1000, 300, true));
    }

    @Test public void stopClearsMotionAndSpeed() {
        motion.add(200, 1000, 50, 100);
        motion.reset();
        assertFalse(motion.pending());
        assertEquals(200, motion.frame(200, 1000, 110, true));
        motion.add(200, 1000, 50, 120);
        assertEquals(250, motion.frame(200, 1000, 120, false));
    }
}

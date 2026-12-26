package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

/** Keep the connection and response motion bounded and visibly responsive across themes. */
public final class ThemeMotionTest {
    @Test public void eachThemeHasDistinctSurfaceColorAndMotionProfile() {
        assertEquals(4, ThemePalette.ALL.length);
        for (int i = 0; i < ThemePalette.ALL.length; i++) {
            ThemePalette theme = ThemePalette.ALL[i];
            assertEquals(i, theme.id);
            assertNotNull(theme.name);
            assertNotEquals(theme.background, theme.panel);
            assertTrue(theme.breathe > 0);
            assertTrue(theme.answerSqueeze > 0);
            assertTrue(theme.motionScale > 0);
            for (int j = i + 1; j < ThemePalette.ALL.length; j++) {
                assertNotEquals("theme background", theme.background, ThemePalette.ALL[j].background);
                assertNotEquals("theme accent", theme.accent, ThemePalette.ALL[j].accent);
                assertNotEquals("theme breath", theme.breathe, ThemePalette.ALL[j].breathe, .0001f);
                assertNotEquals("theme answer squeeze", theme.answerSqueeze,
                        ThemePalette.ALL[j].answerSqueeze, .0001f);
                assertNotEquals("theme motion scale", theme.motionScale,
                        ThemePalette.ALL[j].motionScale, .0001f);
            }
        }
        assertSame(ThemePalette.ALL[ThemePalette.CURRENT], ThemePalette.get(999));
    }

    @Test public void connectionExpandsMonotonicallyWithEaseOut() {
        assertEquals(.48f, OrbFlow.connectionScale(0), .0001f);
        assertTrue(OrbFlow.connectionScale(.5f) > .85f);
        for(int frame=1;frame<=100;frame++){
            float size=OrbFlow.connectionScale(frame/100f);
            assertTrue(size>=OrbFlow.connectionScale((frame-1)/100f));
            assertTrue(size<=1);
        }
        assertEquals(1f, OrbFlow.connectionScale(1f), .002f);
        assertEquals(.48f, OrbFlow.connectionScale(-1f), .0001f);
        assertEquals(1f, OrbFlow.connectionScale(2f), .002f);
    }

    @Test public void responseSqueezeIsBoundedAndThemeAdjustable() {
        assertEquals(1f, OrbFlow.responseScale(0, 1), .0001f);
        assertEquals(.89f, OrbFlow.responseScale(1, 1), .0001f);
        assertEquals(.78f, OrbFlow.responseScale(1, 2), .0001f);
        assertEquals(1f, OrbFlow.responseScale(-1, 1), .0001f);
        assertEquals(.89f, OrbFlow.responseScale(2, 1), .0001f);
    }
}

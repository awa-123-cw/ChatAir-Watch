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

    @Test public void eachThemeHasIndependentOptionsAndKeepsAReadableWaitingMark() {
        java.util.Set<String> keys=new java.util.HashSet<>(),names=new java.util.HashSet<>();
        for (ThemePalette t:ThemePalette.ALL) {
            CallDesign d=CallDesign.forTheme(t.id);
            assertEquals(t.id,d.theme);
            assertTrue(keys.add(d.lookKey) && keys.add(d.entryKey));
            assertEquals(4,d.looks.length);assertEquals(3,d.entries.length);
            assertEquals(d.looks.length,d.lookNotes.length);
            assertEquals(d.entries.length,d.entryNotes.length);
            for(String name:d.looks)assertTrue(names.add(name));
            for(String name:d.entries)assertTrue(names.add(name));
            assertEquals(0,d.look(Integer.MAX_VALUE));assertEquals(0,d.entry(-1));
            for(int j=0;j<3;j++)assertTrue(d.duration(j)>=400 && d.duration(j)<=1100);
            assertTrue(d.scale(0)>=.8f && d.scale(0)<1f);
            assertEquals(d.scale(0),d.scale(-1),0);
            for(int frame=1;frame<=100;frame++){
                float size=d.scale(frame/100f);
                assertTrue(size>=d.scale((frame-1)/100f) && size<=1);
            }
            assertEquals(1f,d.scale(1),.0001f);
            assertEquals(1f,d.scale(2),.0001f);
        }
    }

    @Test public void responseSqueezeIsBoundedAndThemeAdjustable() {
        assertEquals(1f, OrbFlow.responseScale(0, 1), .0001f);
        assertEquals(.89f, OrbFlow.responseScale(1, 1), .0001f);
        assertEquals(.78f, OrbFlow.responseScale(1, 2), .0001f);
        assertEquals(1f, OrbFlow.responseScale(-1, 1), .0001f);
        assertEquals(.89f, OrbFlow.responseScale(2, 1), .0001f);
    }
}

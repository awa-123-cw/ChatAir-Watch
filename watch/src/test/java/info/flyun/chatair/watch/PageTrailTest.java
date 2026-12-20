package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;
import static info.flyun.chatair.watch.PageTrail.*;

public class PageTrailTest {
    private final PageTrail trail = new PageTrail();
    private final String a = thread("a"), b = thread("b");

    @Test public void theSameTitleIsNotATransitionId() {
        assertNull(trail.navigate(HOME, CHATS, CHATS, 0));
        assertNull(trail.navigate(CHATS, a, a, 113));
        assertNull(trail.navigate(a, "manage/a", "more", 51));
        Step origin = trail.navigate("manage/a", CHATS, "pin", 12);
        assertEquals(a, origin.anchor);
        assertEquals(113, origin.y);
        assertEquals(CHATS, trail.navigate(CHATS, HOME, null, 0).anchor);
    }

    @Test public void canceledSwitchReturnsToTheSameReader() {
        trail.navigate(CHATS, a, a, 123);
        trail.navigate(a, SWITCH, "swap", 234);
        Step result = trail.navigate(SWITCH, a, null, 0);
        assertEquals("swap", result.anchor);
        assertEquals(234, result.y);
        assertEquals(123, trail.navigate(a, CHATS, null, 0).y);
    }

    @Test public void confirmingANewThreadReplacesTheAnchorAndTheOldBookmark() {
        trail.navigate(HOME, CHATS, CHATS, 0);
        trail.navigate(CHATS, a, a, 141);
        trail.navigate(a, SWITCH, "swap", 28);
        assertNull(trail.navigate(SWITCH, b, b, 0));
        Step result = trail.navigate(b, CHATS, null, 0);
        assertEquals(b, result.anchor);
        assertEquals(-1, result.y);
        assertEquals(CHATS, trail.navigate(CHATS, HOME, null, 0).anchor);
    }

    @Test public void settingsRefreshDoesNotReplaceTheCallingButton() {
        trail.navigate(HOME, "settings", "gear", 0);
        trail.navigate("settings", "about", "version", 293);
        assertNull(trail.navigate("about", "about", "toggle", 0));
        Step origin = trail.navigate("about", "settings", null, 0);
        assertEquals(293, origin.y);
        assertEquals("version", origin.anchor);
        assertEquals("gear", trail.navigate("settings", HOME, null, 0).anchor);
    }

    @Test public void followUpStartsAtTheBeginningOfANewAnswer() {
        trail.navigate(HOME, "editor", "ask", 0);
        trail.navigate("editor", "answer", "send", 0);
        trail.navigate("answer", "editor", "follow", 1024);
        assertNull(trail.navigate("editor", "answer", "send", 0));
        assertEquals("ask", trail.navigate("answer", HOME, null, 0).anchor);
    }

    @Test public void cancelingAFollowUpPreservesTheOldAnswer() {
        trail.navigate(HOME, "editor", "ask", 0);
        trail.navigate("editor", "answer", "send", 0);
        trail.navigate("answer", "editor", "follow", 1024);
        Step back = trail.navigate("editor", "answer", null, 0);
        assertEquals("follow", back.anchor);
        assertEquals(1024, back.y);
    }
}

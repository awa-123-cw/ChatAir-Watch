package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

/** Pure resolution of per-thread model overrides against global defaults. */
public final class ThreadModelTest {
    @Test public void oldThreadsInheritGlobalWhileOverridesStayIsolated() {
        ThreadModel first = ThreadModel.of("deepseek", "deepseek-v4.1-flash");
        ThreadModel second = ThreadModel.of("claude", "claude-haiku-5-5");
        ThreadModel legacy = ThreadModel.of("", "");
        assertTrue(first.inherited() == false);
        assertTrue(second.inherited() == false);
        assertTrue(legacy.inherited());

        assertEquals("deepseek", first.provider("openai"));
        assertEquals("deepseek-v4.1-flash", first.model("openai", "gpt-6-luna"));
        assertEquals("claude", second.provider("openai"));
        assertEquals("claude-haiku-5-5", second.model("openai", "gpt-6-luna"));
        // Resolving one thread never mutates the global defaults or another thread.
        assertEquals("openai", legacy.provider("openai"));
        assertEquals("gpt-6-luna", legacy.model("openai", "gpt-6-luna"));
        assertEquals("deepseek-v4.1-flash", first.model("openai", "gpt-6-luna"));
    }

    @Test public void selectedProviderUsesItsOwnBaseAndRequestedModel() {
        ThreadModel selection = ThreadModel.of("deepseek", "deepseek-v4.1-flash");
        String globalProvider = "openai";
        String provider = selection.provider(globalProvider);
        assertEquals("deepseek", provider);
        assertEquals(WatchApi.defaultBase("deepseek"), WatchApi.defaultBase(provider));
        assertEquals("deepseek-v4.1-flash", selection.model(globalProvider, "gpt-6-luna"));
        assertEquals("DeepSeek · deepseek-v4.1-flash",
                selection.label(globalProvider, "gpt-6-luna"));
        assertEquals("全局 · gpt-6-luna", ThreadModel.GLOBAL.label(globalProvider, "gpt-6-luna"));
    }

    @Test public void validationAndMatchingKeepStoredStateSafe() {
        assertEquals(ThreadModel.GLOBAL, ThreadModel.of(null, null));
        assertEquals(ThreadModel.GLOBAL, ThreadModel.of("openai", "  "));
        assertEquals(ThreadModel.GLOBAL, ThreadModel.of("unknown", "model"));
        assertEquals(ThreadModel.GLOBAL, ThreadModel.of("openai", "bad\nmodel"));
        ThreadModel choice = ThreadModel.of("gemini", "models/gemini-3.5-flash-lite");
        assertTrue(choice.matches("gemini", "models/gemini-3.5-flash-lite"));
        assertFalse(choice.matches("gemini", "gemini-2.5-pro"));
        assertFalse(choice.matches("", ""));
        assertTrue(ThreadModel.GLOBAL.matches("", ""));
        assertFalse(ThreadModel.GLOBAL.matches("deepseek", "deepseek-v4.1-flash"));
        assertEquals("DeepSeek", ThreadModel.providerName("deepseek"));
    }
}

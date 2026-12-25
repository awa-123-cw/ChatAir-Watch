package info.flyun.chatair.watch;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okio.BufferedSource;
import okio.Okio;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.TreeMap;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class WatchApiTest {
    private static final String KEY = "test-credential-123";
    private WatchApi api = new WatchApi();
    private final CountDownLatch finished = new CountDownLatch(1);
    private final CountDownLatch firstText = new CountDownLatch(1);
    private final AtomicInteger calls = new AtomicInteger();
    private final StringBuffer answer = new StringBuffer();
    private final StringBuffer notes = new StringBuffer();
    private String error;
    private ServerSocket server;
    private Thread worker;
    private volatile Exception serverError;
    private String root;
    private final TreeMap<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private String path;
    private JsonObject request;
    private boolean cancelOnFirst;

    private final WatchApi.Listener listener = new WatchApi.Listener() {
        @Override public void delta(String text) {
            answer.append(text);
            if (cancelOnFirst) api.cancel();
            firstText.countDown();
        }
        @Override public void thought(String text) { notes.append(text); }
        @Override public void done() { finished.countDown(); }
        @Override public void error(String message) {
            error = message;
            finished.countDown();
        }
    };

    @Before public void setUp() throws Exception {
        server = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"));
        root = "http://127.0.0.1:" + server.getLocalPort();
    }

    @After public void close() throws Exception {
        api.cancel();
        server.close();
        if (worker != null) worker.join(5000);
        if (serverError != null) throw serverError;
    }

    // The Android test compiler omits the JDK's optional HTTP server module.
    // Use real loopback HTTP, with the body delimited by closing the socket.
    private void serve(int code, String first, String last) {
        worker = new Thread(() -> {
            try {
                while (!server.isClosed()) {
                    try (Socket client = server.accept()) {
                        calls.incrementAndGet();
                        client.setSoTimeout(4000);
                        BufferedSource in = Okio.buffer(Okio.source(client));
                        path = in.readUtf8LineStrict().split(" ")[1];
                        String line;
                        while (!(line = in.readUtf8LineStrict()).isEmpty()) {
                            int colon = line.indexOf(':');
                            headers.put(line.substring(0, colon), line.substring(colon + 1).trim());
                        }
                        if (headers.containsKey("Content-Length")) {
                            long size = Long.parseLong(headers.get("Content-Length"));
                            request = JsonParser.parseString(in.readUtf8(size)).getAsJsonObject();
                        }
                        OutputStream out = client.getOutputStream();
                        String location = code == 302 ? "Location: " + root + "/other\r\n" : "";
                        String head = "HTTP/1.1 " + code + " Test\r\n" + location + "Connection: close\r\n\r\n";
                        out.write(head.getBytes(StandardCharsets.US_ASCII));
                        out.write(first.getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        if (last != null && firstText.await(3, TimeUnit.SECONDS)) {
                            out.write(last.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }
            } catch (Exception e) {
                if (!server.isClosed()) serverError = e;
            }
        }, "watch-api-test");
        worker.setDaemon(true);
        worker.start();
    }

    private void ask(String provider, String suffix, String model, String mode, boolean concise,
                     List<String> history) throws Exception {
        api.start(provider, root + suffix, KEY, model, mode, concise, history, "继续", listener);
        assertTrue("no completion callback", finished.await(5, TimeUnit.SECONDS));
        if (error != null) assertFalse(error.contains(KEY));
    }

    @Test public void incrementalOpenAiUsesVersionOnceAndKeepsCompleteRecentPairs() throws Exception {
        serve(200, "\uFEFF: heartbeat\r\n\r\ndata: {\"choices\":[{\"delta\":{\"content\":\"答\"}}]}\r\n\r\n",
                "data: {\"choices\":[{\"delta\":{\"content\":\"案\"},\"finish_reason\":\"stop\"}]}\n\n"
                        + "data: [DONE]\n\n");
        List<String> history = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            history.add("Q" + i);
            history.add("A" + i);
        }
        ask("openai", "/proxy/v1/", "", "化学", true, history);
        assertNull(error);
        assertEquals("答案", answer.toString());
        assertEquals("/proxy/v1/chat/completions", path);
        assertEquals("Bearer " + KEY, headers.get("Authorization"));
        assertTrue(request.has("max_completion_tokens"));
        assertEquals("max",request.get("reasoning_effort").getAsString());
        assertFalse(request.has("max_tokens"));
        JsonArray turns = request.getAsJsonArray("messages");
        String prompt = turns.get(0).getAsJsonObject().get("content").getAsString();
        assertTrue(prompt.contains("\\ce{"));
        assertTrue(prompt.contains("简答模式"));
        assertEquals(14, turns.size());
        assertEquals("Q4", turns.get(1).getAsJsonObject().get("content").getAsString());
        assertEquals("A9", turns.get(12).getAsJsonObject().get("content").getAsString());
        assertEquals("继续", turns.get(13).getAsJsonObject().get("content").getAsString());
    }

    @Test public void storyOverridesTeachingAndSendsSixteenCompletePairs() throws Exception {
        api=new WatchApi(new Reasoning("max",false),"沿着灯塔的线索续写");
        List<String> history=new ArrayList<>();
        for(int i=0;i<20;i++){history.add("Q"+i);history.add("A"+i);}
        serve(200,"{\"choices\":[{\"message\":{\"content\":\"好\"}}]}",null);
        ask("openai","/v1","chat","数学",true,history);
        JsonArray items=request.getAsJsonArray("messages");
        assertEquals(34,items.size());
        assertEquals("沿着灯塔的线索续写",items.get(0).getAsJsonObject().get("content").getAsString());
        assertEquals("Q4",items.get(1).getAsJsonObject().get("content").getAsString());
    }
    @Test public void geminiRoleInstruction() throws Exception {
        api=new WatchApi(new Reasoning("max",false),"角色");
        serve(200,"{\"candidates\":[]}",null);
        ask("gemini","/","gemini","化学",true,null);
        assertEquals("角色",request.getAsJsonObject("systemInstruction").getAsJsonArray("parts")
                .get(0).getAsJsonObject().get("text").getAsString());
    }
    @Test public void anthropicRoleInstruction() throws Exception {
        api=new WatchApi(new Reasoning("max",false),"角色");
        serve(200,"{\"content\":[]}",null);
        ask("claude","/","claude","物理",true,null);
        assertEquals("角色",request.get("system").getAsString());
    }
    @Test public void responsesRoleInstruction() throws Exception {
        api=new WatchApi(new Reasoning("max",false),"角色");
        serve(200,"{\"output\":[]}",null);
        ask("openai","/v1/responses","custom","数学",true,null);
        assertEquals("角色",request.get("instructions").getAsString());
    }

    @Test public void customServerReturningOrdinaryJsonKeepsLegacyFields() throws Exception {
        serve(200, " \n{\"choices\":[{\"message\":{\"content\":[{\"text\":\"1\"},{\"text\":\"2\"}]}}]}", null);
        ask("openai", "/v1/chat/completions/", "custom-model", "翻译", false, null);
        assertNull(error);
        assertEquals("12", answer.toString());
        assertEquals("/v1/chat/completions", path);
        assertEquals("custom-model", request.get("model").getAsString());
        assertTrue(request.has("max_tokens"));
        assertFalse(request.has("reasoning_effort"));
        assertFalse(request.has("max_completion_tokens"));
    }

    @Test public void geminiHeaderAndHistoryAndMultipleParts() throws Exception {
        serve(200, "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hidden\",\"thought\":true},\n"
                + "data: {\"text\":\"a\"},{\"text\":\"b\"}]},\"finishReason\":\"STOP\"}]}", null);
        ask("gemini", "/", "models/gemini-4-neon", "数学", false, Arrays.asList("题目", "解答"));
        assertNull(error);
        assertEquals("ab", answer.toString());
        assertEquals("/v1beta/models/gemini-4-neon:streamGenerateContent?alt=sse", path);
        assertEquals(KEY, headers.get("x-goog-api-key"));
        assertFalse(request.toString().contains(KEY));
        assertTrue(request.get("systemInstruction").toString().contains("定义域"));
        assertEquals("model", request.getAsJsonArray("contents").get(1).getAsJsonObject().get("role").getAsString());
    }

    @Test public void claudeKeepsTextAcrossBlocks() throws Exception {
        serve(200, "event: content_block_delta\ndata: {\"type\":\"content_block_delta\","
                + "\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"hidden\"}}\n\n"
                + "data: {\"type\":\"content_block_start\",\"content_block\":{\"type\":\"text\",\"text\":\"a\"}}\n\n"
                + "data: {\"type\":\"content_block_stop\"}\n\n"
                + "data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"b\"}}\n\n"
                + "data: {\"type\":\"message_stop\"}\n\n", null);
        ask("claude", "", "", "物理", false, Collections.emptyList());
        assertNull(error);
        assertEquals("ab", answer.toString());
        assertEquals("/v1/messages", path);
        assertEquals(KEY, headers.get("x-api-key"));
        assertEquals("2023-06-01", headers.get("anthropic-version"));
        assertTrue(request.get("system").getAsString().contains("量纲"));
    }

    @Test public void onlyReasoningIsNotAnEmptySuccessfulAnswer() throws Exception {
        serve(200, "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"hidden\"}}]}\n\ndata: [DONE]", null);
        ask("deepseek", "", "", "自由问答", true, null);
        assertEquals("", answer.toString());
        assertTrue(error.contains("思考"));
        assertEquals("enabled", request.getAsJsonObject("thinking").get("type").getAsString());
        assertEquals("max", request.get("reasoning_effort").getAsString());
        assertEquals("", notes.toString());
    }

    @Test public void redirectsNeverReplayTheCredential() throws Exception {
        serve(302, "Moved", null);
        ask("claude", "", "", "", false, null);
        assertTrue(error.contains("跳转"));
        assertEquals(1, calls.get());
    }

    @Test public void serviceErrorCannotEchoTheApiKey() throws Exception {
        serve(200, "data: {\"error\":{\"message\":\"" + KEY + "\"}}\n\n", null);
        ask("openai", "", "", "", false, null);
        assertNotNull(error);
        assertEquals("", answer.toString());
    }

    @Test public void cancellationSuppressesPendingOutputAndTerminalCallback() throws Exception {
        cancelOnFirst = true;
        serve(200, "data: {\"choices\":[{\"delta\":{\"content\":\"a\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"b\"}}]}\n\n", null);
        api.start("openai", root, KEY, "", "", false, null, "继续", listener);
        assertTrue(firstText.await(5, TimeUnit.SECONDS));
        assertFalse(finished.await(200, TimeUnit.MILLISECONDS));
        assertEquals("a", answer.toString());
    }

    @Test public void oversizedSseFrameFailsSafely() throws Exception {
        serve(200, "data: " + "x".repeat(70000), null);
        ask("deepseek", "", "", "", false, null);
        assertNotNull(error);
        assertEquals("", answer.toString());
    }

    @Test public void longOutputIsBoundedWithoutLeavingADanglingSurrogate() throws Exception {
        serve(200, "{\"choices\":[{\"message\":{\"content\":\"" + "x".repeat(8190) + "🧪tail\"}}]}", null);
        ask("openai", "", "", "", false, null);
        assertNull(error);
        assertEquals("x".repeat(8190) + "…", answer.toString());
    }

    @Test public void malformedClaudeBlockFailsWithoutCrashingDispatcher() throws Exception {
        serve(200, "data: {\"type\":\"content_block_delta\",\"delta\":null}\n\n", null);
        ask("claude", "", "", "", false, null);
        assertNotNull(error);
        assertEquals("", answer.toString());
    }

    @Test public void onlyLoopbackEndpointsAllowPlainHttp() throws Exception {
        api.start("openai", "http://example.invalid/v1/", KEY, "", "", false, null, "继续", listener);
        assertTrue(finished.await(100, TimeUnit.MILLISECONDS));
        assertNotNull(error);
        assertFalse(error.contains(KEY));
    }

    @Test public void reasoningDefaultsAndHighestSupportedLevels(){
        Reasoning defaults = new Reasoning(null,false);
        assertEquals("max",defaults.label());
        assertFalse(defaults.show);
        assertEquals("max",defaults.effort("openai","gpt-6-luna"));
        assertEquals("max",defaults.effort("openai","gpt-5.6-luna"));
        assertEquals("xhigh",defaults.effort("openai","gpt-5.5"));
        assertEquals("high",defaults.effort("openai","o3"));
        assertEquals("",defaults.effort("openai","gpt-4o"));
        assertEquals("max",defaults.effort("deepseek","deepseek-v4-pro"));
        assertEquals("HIGH",defaults.effort("gemini","models/gemini-3.5-flash-lite"));
        assertEquals("XHIGH",defaults.effort("gemini","gemini-4-neon"));
        assertEquals("max",defaults.effort("claude","claude-haiku-5-5"));
        assertEquals("",defaults.effort("claude","claude-haiku-4-5"));
        assertEquals("",new Reasoning("auto",true).effort("openai","gpt-6-luna"));
    }

    @Test public void officialSummarySwitchHonorsExplicitProxyRoutes(){
        api=new WatchApi(new Reasoning("max",true));
        assertEquals("/v1/responses",api.endpoint("openai","https://api.openai.com/","gpt-6-luna").encodedPath());
        assertEquals("/v1/chat/completions",api.endpoint("openai","https://api.openai.com/v1/chat/completions","gpt-6-luna").encodedPath());
        assertEquals("/proxy/v1/chat/completions",api.endpoint("openai",root+"/proxy","gpt-6-luna").encodedPath());
        assertEquals("/v1/chat/completions",api.endpoint("openai","https://api.openai.com/","gpt-4o").encodedPath());
    }

    @Test public void responsesSummaryAndAnswerDoNotRepeatAtCompletion() throws Exception {
        api=new WatchApi(new Reasoning("max",true));
        serve(200,"data: {\"type\":\"response.reasoning_summary_text.delta\",\"delta\":\"摘要\"}\n\n"
                +"data: {\"type\":\"response.output_text.delta\",\"delta\":\"结论\"}\n\n"
                +"data: {\"type\":\"response.completed\",\"response\":{\"output\":["
                +"{\"type\":\"reasoning\",\"summary\":[{\"text\":\"摘要\"}]},"
                +"{\"type\":\"message\",\"content\":[{\"text\":\"结论\"}]}]}}\n\n",null);
        ask("openai","/v1/responses/","gpt-6-luna","数学",true,Arrays.asList("前问","前答"));
        assertNull(error);
        assertEquals("/v1/responses",path);
        assertEquals("摘要",notes.toString());
        assertEquals("结论",answer.toString());
        assertEquals("auto",request.getAsJsonObject("reasoning").get("summary").getAsString());
        assertEquals("max",request.getAsJsonObject("reasoning").get("effort").getAsString());
        assertFalse(request.get("store").getAsBoolean());
        assertFalse(request.has("messages"));
        assertEquals(3,request.getAsJsonArray("input").size());
        assertTrue(request.has("max_output_tokens"));
    }

    @Test public void responsesNormalJsonIgnoresPrivateMetadata() throws Exception {
        api=new WatchApi(new Reasoning("low",true));
        serve(200,"{\"output\":[{\"type\":\"reasoning\",\"encrypted_content\":\"opaque\","
                +"\"summary\":[{\"type\":\"summary_text\",\"text\":\"简述\"}]},"
                +"{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"答\"}]}]}",null);
        ask("openai","/v1/responses","gpt-5.5","数学",false,null);
        assertNull(error);
        assertEquals("low",request.getAsJsonObject("reasoning").get("effort").getAsString());
        assertEquals("简述",notes.toString());
        assertEquals("答",answer.toString());
    }

    @Test public void deepSeekThoughtPrecedesAnswerEvenInBriefMode() throws Exception {
        api=new WatchApi(new Reasoning("max",true));
        serve(200,"data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"简述\"}}]}\n\n"
                +"data: {\"choices\":[{\"delta\":{\"content\":\"答\"},\"finish_reason\":\"stop\"}]}\n\n",null);
        ask("deepseek","","deepseek-v4-pro","数学",true,null);
        assertNull(error);
        assertEquals("max",request.get("reasoning_effort").getAsString());
        assertEquals("enabled",request.getAsJsonObject("thinking").get("type").getAsString());
        assertEquals("deepseek-v4-pro",request.get("model").getAsString());
        assertEquals("/v1/chat/completions",path);
        assertTrue(request.get("max_tokens").getAsInt()>8192);
        assertEquals("简述",notes.toString());
        assertEquals("答",answer.toString());
    }

    @Test public void claudeSkipsSignatureAndRedactedBlocks() throws Exception {
        api=new WatchApi(new Reasoning("max",true));
        serve(200,"data: {\"type\":\"content_block_start\",\"content_block\":{\"type\":\"thinking\",\"thinking\":\"简\"}}\n\n"
                +"data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"述\"}}\n\n"
                +"data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"signature_delta\",\"signature\":\"X\"}}\n\n"
                +"data: {\"type\":\"content_block_start\",\"content_block\":{\"type\":\"redacted_thinking\",\"data\":\"X\"}}\n\n"
                +"data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"答\"}}\n\n"
                +"data: {\"type\":\"message_stop\"}\n\n",null);
        ask("claude","","","物理",true,null);
        assertNull(error);
        assertEquals("max",request.getAsJsonObject("output_config").get("effort").getAsString());
        assertEquals("summarized",request.getAsJsonObject("thinking").get("display").getAsString());
        assertEquals("简述",notes.toString());
        assertEquals("答",answer.toString());
    }

    @Test public void geminiThinkingIsSeparateAndOptional() throws Exception {
        api=new WatchApi(new Reasoning("max",true));
        serve(200,"{\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"简述\"},"
                +"{\"thoughtSignature\":\"opaque\"},{\"text\":\"答\"}]}}]}",null);
        ask("gemini","","","物理",true,null);
        assertNull(error);
        JsonObject options=request.getAsJsonObject("generationConfig").getAsJsonObject("thinkingConfig");
        assertEquals("HIGH",options.get("thinkingLevel").getAsString());
        assertTrue(options.get("includeThoughts").getAsBoolean());
        assertEquals("简述",notes.toString());
        assertEquals("答",answer.toString());
    }

    @Test public void autoDoesNotForceEffortAndInlineThinkNeverLeaks() throws Exception {
        api=new WatchApi(new Reasoning("auto",false));
        StringBuilder frames=new StringBuilder();
        for(String part:Arrays.asList(" <t","hink",">跳过","</th","in","k>","答","案")){
            frames.append("data: {\"choices\":[{\"delta\":{\"content\":\"").append(part).append("\"}}]}\n\n");
        }
        serve(200,frames+"data: [DONE]\n\n",null);
        ask("openai","","gpt-6-luna","物理",true,null);
        assertNull(error);
        assertFalse(request.has("reasoning_effort"));
        assertEquals("",notes.toString());
        assertEquals("答案",answer.toString());
    }

    @Test public void displayedThoughtHasSeparateLimitAndDoesNotEatAnswer() throws Exception {
        api=new WatchApi(new Reasoning("high",true));
        serve(200,"{\"choices\":[{\"message\":{\"content\":\"<think>"+"a".repeat(4094)+"🧪x</think>答案\"}}]}",null);
        ask("openai","","custom","物理",true,null);
        assertNull(error);
        assertEquals("a".repeat(4094)+"…",notes.toString());
        assertEquals("答案",answer.toString());
    }

    @Test public void ordinaryIndentationAndLiteralTagsSurviveFragmentation() throws Exception {
        serve(200,"data: {\"choices\":[{\"delta\":{\"content\":\"    \"}}]}\n\n"
                +"data: {\"choices\":[{\"delta\":{\"content\":\"<title>示例</title>\"}}]}\n\n",null);
        ask("openai","","custom","翻译",false,null);
        assertNull(error);
        assertEquals("    <title>示例</title>",answer.toString());
    }

    @Test public void aLengthStopIsNotASuccessfulCompleteAnswer() throws Exception {
        serve(200,"{\"choices\":[{\"message\":{\"content\":\"部分\"},\"finish_reason\":\"length\"}]}",null);
        ask("openai","","gpt-6-luna","物理",true,null);
        assertTrue(error.contains("上限"));
        assertEquals("部分",answer.toString());
    }
}

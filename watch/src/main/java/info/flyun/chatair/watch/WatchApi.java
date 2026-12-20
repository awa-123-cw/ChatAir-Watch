package info.flyun.chatair.watch;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ConnectionPool;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSource;

/** One generation per instance. The transport and its small connection pool outlive activities. */
final class WatchApi {
    interface Listener {
        void delta(String text);
        default void thought(String text) {}
        void done();
        void error(String message);
    }

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectionPool(new ConnectionPool(2, 2, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .readTimeout(75, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build();
    private static final int MAX_EVENT = 64 * 1024;
    private static final int MAX_JSON = 256 * 1024;
    private static final int MAX_OUTPUT = 8192;
    private final Reasoning settings;
    WatchApi(){this(new Reasoning("max",false));}
    private final String custom;
    WatchApi(Reasoning settings){this(settings,"");}
    WatchApi(Reasoning settings,String prompt){this.settings=settings;custom=prompt;}
    private volatile boolean cancelled;
    private volatile Call call;

    static String defaultBase(String provider) {
        switch (provider) {
            case "asr": return "https://api.deepseek.com/v1";
            case "image": return "https://farmsharex.cn/v1";
            case "live": return "https://api.mosi.cn/v1";
            case "claude": return "https://api.anthropic.com/";
            case "gemini": return "https://generativelanguage.googleapis.com/";
            case "deepseek": return "https://api.deepseek.com/";
            default: return "https://api.openai.com/";
        }
    }

    static String defaultModel(String provider) {
        switch (provider) {
            case "image": return "gpt-image-2.6-sunburst";
            case "live": return "moss-live-1.1";
            case "asr": return "DeepSeek ASR";
            case "claude": return "claude-haiku-5-5";
            case "gemini": return "gemini-3.5-flash-lite";
            case "deepseek": return "deepseek-flash";
            default: return "gpt-6-luna";
        }
    }

    void cancel() {
        cancelled = true;
        Call active = call;
        if (active != null) active.cancel();
    }

    void start(String provider, String baseUrl, String apiKey, String model, String mode,
               boolean concise, List<String> history, String question, Listener cb) {
        if (cancelled) return;
        if (blank(question) || question.length() > 8192) {
            cb.error("请输入 1 至 8192 个字符。");
            return;
        }
        if (!"openai".equals(provider) && !"deepseek".equals(provider)
                && !"gemini".equals(provider) && !"claude".equals(provider)) {
            cb.error("请选择服务商。");
            return;
        }
        String name = blank(model) ? defaultModel(provider) : model.trim();
        String base = blank(baseUrl) ? defaultBase(provider) : baseUrl.trim();
        String key = blank(apiKey) ? "" : apiKey.trim();
        final Request request;
        try {
            HttpUrl url = endpoint(provider, base, name);
            boolean responses = "openai".equals(provider) && url.encodedPath().endsWith("/responses");
            JsonObject payload = payload(provider, name, mode, concise, history, question, responses);
            Request.Builder r = new Request.Builder().url(url)
                    .header("Accept", "text/event-stream, application/json")
                    .post(RequestBody.create(JSON, payload.toString()));
            if ("claude".equals(provider)) {
                r.header("anthropic-version", "2023-06-01").header("x-api-key", key);
            } else if ("gemini".equals(provider)) {
                r.header("x-goog-api-key", key);
            } else if (!key.isEmpty()) {
                r.header("Authorization", "Bearer " + key);
            }
            request = r.build();
        } catch (IllegalArgumentException ex) {
            cb.error("请检查服务地址、模型名称和密钥格式。");
            return;
        }
        call = CLIENT.newCall(request);
        if (cancelled) return;
        call.enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException ex) {
                if (cancelled) return;
                if (ex instanceof UnknownHostException) cb.error("无法连接服务，请检查网络和地址。");
                else if (ex instanceof SocketTimeoutException) cb.error("响应超时，请稍后重试。");
                else if (ex instanceof SSLException) cb.error("无法建立安全连接，请检查服务器证书。");
                else cb.error("网络连接中断，请重试。");
            }

            @Override public void onResponse(Call call, Response response) {
                try (Response ignored = response) {
                    if (cancelled) return;
                    if (!response.isSuccessful()) {
                        cb.error(httpError(response.code()));
                        return;
                    }
                    Reply reply = new Reply(cb);
                    read(response.body().source(), reply);
                    if (cancelled) return;
                    reply.flushPrefix();
                    if (cancelled) return;
                    if (reply.incomplete) cb.error("生成已达上限，可降低思考强度后重试。");
                    else if (reply.count > 0) cb.done();
                    else if (reply.thinking) cb.error("模型仅返回思考内容，请降低思考强度或更换模型。");
                    else cb.error("未收到答案，请检查模型或调整问题。");
                } catch (IOException ex) {
                    onFailure(call, ex);
                } catch (ProviderException ex) {
                    if (!cancelled) cb.error("服务返回错误，请检查密钥、额度和模型权限。");
                } catch (IllegalStateException | JsonParseException ex) {
                    // Never surface a server payload or exception that could echo a credential.
                    if (!cancelled) cb.error("响应格式异常，请检查服务商和模型。");
                }
            }
        });
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }

    static String httpError(int status) {
        if (status >= 300 && status < 400) return "服务地址发生跳转，请填写最终地址。";
        if (status == 401 || status == 403) return "请检查密钥和模型权限。";
        if (status == 429) return "请求频繁或额度不足，请稍后重试。";
        if (status >= 500) return "服务暂时不可用，请稍后重试。";
        return "请求失败（HTTP " + status + "），请检查地址和模型。";
    }

    HttpUrl endpoint(String provider, String base, String model) {
        HttpUrl url = HttpUrl.parse(base);
        if (url == null || (!url.isHttps() && !"localhost".equals(url.host()) && !"127.0.0.1".equals(url.host()))
                || !url.username().isEmpty() || !url.password().isEmpty()
                || url.query() != null || url.fragment() != null) {
            throw new IllegalArgumentException();
        }
        String path = url.encodedPath();
        while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
        HttpUrl.Builder builder = url.newBuilder();
        if ("gemini".equals(provider)) {
            if (!path.endsWith("/v1beta") && !path.endsWith("/v1")) path += "/v1beta";
            if (model.startsWith("models/")) model = model.substring(7);
            return builder.encodedPath(path + "/models/").addPathSegment(model + ":streamGenerateContent")
                    .addQueryParameter("alt", "sse").build();
        }
        String suffix = "claude".equals(provider) ? "/messages" : "/chat/completions";
        // Preserve custom Chat Completions routes. Official OpenAI summaries use Responses.
        if ("openai".equals(provider) && (path.endsWith("/responses") ||
                (settings.show && Reasoning.supportsSummary(model) && "api.openai.com".equals(url.host())
                        && !path.endsWith("/chat/completions")))) suffix="/responses";
        if (!path.endsWith(suffix)) {
            if (!path.endsWith("/v1")) path += "/v1";
            path += suffix;
        }
        return builder.encodedPath(path).build();
    }

    private static String prompt(String mode, boolean concise) {
        String instruction;
        switch (mode == null ? "" : mode) {
            case "数学": instruction = "给出结果和关键推导，检查定义域与解的有效性。"; break;
            case "物理": instruction = "列出依据、代入和结果，标明方向、单位并检查量纲。"; break;
            case "化学": instruction = "配平反应，标明条件，核对原子和电荷守恒。"; break;
            case "翻译": instruction = "只给译文，保留语气、数字和段落。未指定目标语时中英互译。"; break;
            case "润色": instruction = "只给润色后的正文，保留原意、事实和语言。"; break;
            case "摘要": instruction = "提炼核心结论和关键事实，不增加原文没有的信息。"; break;
            default: instruction = "直接回答问题，条件不足时指出缺少的信息。";
        }
        return "你是手表上的助手。结合已有对话回答追问。默认用中文，尊重指定的目标语言。"
                + instruction + "用短行和短段，避免表格。数学物理公式用 LaTeX，行内 $...$，独立公式 $$...$$。"
                + "化学式和方程用 mhchem，如 $\\ce{2H2 + O2 -> 2H2O}$。"
                + (concise ? "简答模式：结论优先，通常只写一至三句，保留必要单位和条件。翻译和润色仍要完整。"
                           : "先给结论，再按需说明步骤。翻译和润色按原文顺序。");
    }

    private static JsonObject message(String role, String text, boolean gemini) {
        JsonObject item = new JsonObject();
        if (role != null) item.addProperty("role", role);
        if (gemini) {
            JsonObject part = new JsonObject();
            part.addProperty("text", text);
            JsonArray parts = new JsonArray();
            parts.add(part);
            item.add("parts", parts);
        } else {
            item.addProperty("content", text);
        }
        return item;
    }

    private JsonObject payload(String provider, String model, String mode, boolean concise,
                                      List<String> history, String question, boolean responses) {
        JsonObject body = new JsonObject();
        JsonArray turns = new JsonArray();
        boolean gemini = "gemini".equals(provider);
        boolean claude = "claude".equals(provider);
        int budget = settings.budget(provider,model,concise);
        String system = custom.isEmpty() ? prompt(mode, concise) : custom;
        if (gemini) {
            JsonObject config = new JsonObject();
            config.addProperty("maxOutputTokens", budget);
            body.add("generationConfig", config);
            body.add("systemInstruction", message(null, system, true));
        } else {
            body.addProperty("model", model);
            body.addProperty("stream", true);
            if (responses) {
                body.addProperty("store",false);
                body.addProperty("instructions",system);
                body.addProperty("max_output_tokens",budget);
            } else {
                if (claude) body.addProperty("system", system);
                else turns.add(message("system", system, false));
                boolean newer="openai".equals(provider) && (Reasoning.openModel(model)
                        || model.startsWith("gpt-5") || model.startsWith("gpt-6"));
                body.addProperty(newer?"max_completion_tokens":"max_tokens",budget);
            }
        }
        settings.apply(body,provider,model,responses);

        // Preserve complete, recent pairs. Never send an orphaned assistant message.
        int end = history == null ? 0 : history.size();
        end -= end % 2;
        int start = end;
        int remaining = custom.isEmpty() ? 12000 : 24000;
        while (start >= 2 && end - start < (custom.isEmpty() ? 12 : 32)) {
            String user = history.get(start - 2);
            String reply = history.get(start - 1);
            if (user == null || reply == null || user.length() > remaining
                    || reply.length() > remaining - user.length() || blank(user) || blank(reply)) break;
            remaining -= user.length() + reply.length();
            start -= 2;
        }
        for (int i = start; i < end; i += 2) {
            turns.add(message("user", history.get(i), gemini));
            turns.add(message(gemini ? "model" : "assistant", history.get(i + 1), gemini));
        }
        turns.add(message("user", question, gemini));
        body.add(gemini ? "contents" : responses ? "input" : "messages", turns);
        return body;
    }

    /** Bound both individual SSE frames and a server ignoring stream=true. */
    private void read(BufferedSource source, Reply reply) throws IOException {
        if (source.rangeEquals(0, okio.ByteString.decodeHex("efbbbf"))) source.skip(3);
        int total = 0;
        while (!cancelled && source.request(1)) {
            byte b = source.getBuffer().getByte(0);
            if (b == '{' || b == '[') {
                if (source.request(MAX_JSON + 1L)) throw new IllegalStateException();
                reply.event(source.readUtf8());
                return;
            }
            if (b != ' ' && b != '\r' && b != '\n' && b != '\t') break;
            if (++total > MAX_EVENT) throw new IllegalStateException();
            source.skip(1);
        }
        StringBuilder data = new StringBuilder();
        while (!cancelled) {
            long end = source.indexOf((byte) '\n', 0, MAX_EVENT + 1L);
            boolean eof = end == -1;
            if (eof && source.getBuffer().size() > MAX_EVENT) throw new IllegalStateException();
            String line = eof ? source.readUtf8() : source.readUtf8LineStrict(MAX_EVENT);
            total += line.length() + 1;
            if (total > 2 * 1024 * 1024) throw new IllegalStateException();
            if (line.startsWith("event:") && line.substring(6).trim().equals("error")) {
                throw new ProviderException();
            }
            if (line.startsWith("data:")) {
                int offset = line.startsWith("data: ") ? 6 : 5;
                if (data.length() > 0) data.append('\n');
                data.append(line, offset, line.length());
                if (data.length() > MAX_EVENT) throw new IllegalStateException();
            }
            if ((line.isEmpty() || eof) && data.length() != 0) {
                if (reply.event(data.toString())) return;
                data.setLength(0);
            }
            if (eof) return;
        }
    }

    private static final class ProviderException extends RuntimeException {}

    private static JsonObject object(JsonObject obj, String key) {
        if (!obj.has(key)) throw new IllegalStateException();
        return obj.get(key).getAsJsonObject();
    }

    private static JsonArray array(JsonObject obj, String key) {
        return obj.get(key).getAsJsonArray();
    }

    private static String text(JsonObject obj, String key) {
        JsonElement value = obj.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private final class Reply {
        final Listener listener;
        int count;
        boolean thinking, incomplete;
        int thoughtCount;
        // An API may put a leading <think> block in content, even across SSE boundaries.
        private boolean prefix=true, inside;
        private String pending="";

        Reply(Listener listener) {
            this.listener = listener;
        }

        private void thought(String value) {
            if(cancelled || value.isEmpty())return;
            thinking=true;
            if(!settings.show || thoughtCount>=4096)return;
            if(value.length()>4096-thoughtCount){
                int end=4096-thoughtCount-1;
                if(end>0 && Character.isHighSurrogate(value.charAt(end-1)))end--;
                value=value.substring(0,end)+"…";
                thoughtCount=4096;
            }else thoughtCount+=value.length();
            listener.thought(value);
        }

        private void content(String value){
            if(value.isEmpty())return;
            if(!prefix && !inside){append(value);return;}
            String s=pending+value;
            pending="";
            while(!s.isEmpty()){
                if(inside){
                    int end=s.indexOf("</think>");
                    if(end<0){
                        int keep=Math.min(7,s.length());
                        while(keep>0 && !"</think>".regionMatches(0,s,s.length()-keep,keep))keep--;
                        thought(s.substring(0,s.length()-keep));
                        pending=s.substring(s.length()-keep);
                        return;
                    }
                    thought(s.substring(0,end));
                    inside=false;
                    s=s.substring(end+8);
                }else{
                    int start=0;
                    while(start<s.length() && Character.isWhitespace(s.charAt(start)))start++;
                    if(start==s.length()){
                        // Preserve indentation in ordinary formatted text, with a bounded lookahead.
                        pending=s.substring(0,Math.min(128,start));
                        return;
                    }
                    if(s.startsWith("<think>",start)){
                        inside=true;
                        s=s.substring(start+7);
                    }else if(s.length()-start<7 && "<think>".regionMatches(0,s,start,s.length()-start)){
                        pending=s.substring(Math.max(0,start-128));
                        return;
                    }else{
                        prefix=false;
                        append(s);
                        return;
                    }
                }
            }
        }

        private void flushPrefix(){
            if(!inside && !pending.trim().isEmpty())append(pending);
            pending="";
        }

        private void append(String text) {
            if (cancelled || text.isEmpty() || count >= MAX_OUTPUT) return;
            if (text.length() > MAX_OUTPUT - count) {
                int end = MAX_OUTPUT - count - 1;
                if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
                text = text.substring(0, end) + "…";
                count = MAX_OUTPUT;
            } else {
                count += text.length();
            }
            listener.delta(text);
        }

        private void blocks(JsonArray parts) {
            for (JsonElement element : parts) {
                if (!element.isJsonObject()) continue;
                JsonObject part = element.getAsJsonObject();
                String kind=text(part,"type");
                if ("true".equals(text(part, "thought")) || "summary_text".equals(kind)) {
                    thought(text(part,"text"));
                } else if ("thinking".equals(kind) || "reasoning".equals(kind)) {
                    thought(part.has("thinking")?text(part,"thinking"):text(part,"text"));
                } else if (!"redacted_thinking".equals(kind) && !"signature".equals(kind)) {
                    content(text(part, "text"));
                }
            }
        }

        boolean event(String data) {
            if ("[DONE]".equals(data.trim())) return true;
            JsonElement parsed = JsonParser.parseString(data);
            if (parsed.isJsonArray()) {
                for (JsonElement item : parsed.getAsJsonArray()) accept(item.getAsJsonObject());
                return true;
            }
            return accept(parsed.getAsJsonObject()) || count >= MAX_OUTPUT;
        }

        // A final Responses envelope repeats deltas already delivered. Only fill missing streams.
        private void response(JsonObject result){
            if("failed".equals(text(result,"status")))throw new ProviderException();
            incomplete |= "incomplete".equals(text(result,"status"));
            boolean needBody=count==0, needSummary=settings.show && thoughtCount==0;
            if(!result.has("output") || (!needSummary && !needBody))return;
            for(JsonElement item:array(result,"output")){
                JsonObject part=item.getAsJsonObject();
                if(needSummary && "reasoning".equals(text(part,"type")) && part.has("summary")){
                    for(JsonElement e:array(part,"summary"))thought(text(e.getAsJsonObject(),"text"));
                }
                if(needBody && "message".equals(text(part,"type")) && part.has("content"))
                    blocks(array(part,"content"));
            }
        }

        private boolean accept(JsonObject obj) {
            String type = text(obj, "type");
            if ((obj.has("error") && !obj.get("error").isJsonNull()) || "error".equals(type)) {
                throw new ProviderException();
            }
            if("response.failed".equals(type))throw new ProviderException();
            if("response.output_text.delta".equals(type) || "response.refusal.delta".equals(type)){
                content(text(obj,"delta"));
                return false;
            }
            if("response.reasoning_summary_text.delta".equals(type)){
                thought(text(obj,"delta"));
                return false;
            }
            if("response.completed".equals(type) || "response.incomplete".equals(type)){
                incomplete |= "response.incomplete".equals(type);
                if(obj.has("response"))response(object(obj,"response"));
                return true;
            }
            if(obj.has("output")){response(obj);return true;}
            if (obj.has("choices")) {
                JsonArray choices = array(obj, "choices");
                if (choices.size() == 0) return false;
                JsonObject choice = choices.get(0).getAsJsonObject();
                JsonElement message = choice.has("delta") ? choice.get("delta") : choice.get("message");
                if (message != null && message.isJsonObject()) {
                    JsonObject part = message.getAsJsonObject();
                    String note=text(part,"reasoning_content");
                    if(note.isEmpty())note=text(part,"reasoning");
                    if(note.isEmpty())note=text(part,"reasoning_summary");
                    thought(note);
                    JsonElement content = part.get("content");
                    if (content != null && content.isJsonArray()) blocks(content.getAsJsonArray());
                    else content(text(part, "content"));
                    append(text(part, "refusal"));
                }
                incomplete |= "length".equals(text(choice,"finish_reason"));
                return !text(choice, "finish_reason").isEmpty();
            }
            if (obj.has("candidates")) {
                JsonArray candidates = array(obj, "candidates");
                if (candidates.size() == 0) return false;
                JsonObject first = candidates.get(0).getAsJsonObject();
                if (first.has("content") && !first.get("content").isJsonNull()) {
                    JsonObject content = object(first, "content");
                    if (content.has("parts")) blocks(array(content, "parts"));
                }
                incomplete |= "MAX_TOKENS".equals(text(first,"finishReason"));
                return !text(first, "finishReason").isEmpty();
            }
            if ("content_block_delta".equals(type)) {
                JsonObject delta = object(obj, "delta");
                if("thinking_delta".equals(text(delta,"type")))thought(text(delta,"thinking"));
                else if("text_delta".equals(text(delta,"type")))content(text(delta,"text"));
            } else if ("content_block_start".equals(type)) {
                JsonObject block = object(obj, "content_block");
                if("thinking".equals(text(block,"type")))thought(text(block,"thinking"));
                else if("text".equals(text(block,"type")))content(text(block,"text"));
            } else if ("message_delta".equals(type) && obj.has("delta")) {
                incomplete |= "max_tokens".equals(text(object(obj,"delta"),"stop_reason"));
            } else if (obj.has("content")) {
                blocks(array(obj, "content"));
            }
            return "message_stop".equals(type);
        }
    }
}

package info.flyun.chatair.watch;

import com.google.gson.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import okio.BufferedSource;

/** One cancellable operation. Never follow redirects with authorization headers. */
final class ServiceApi {
    // Discovery is idempotent. A stale pooled connection may be replaced for GET only.
    private static final OkHttpClient DISCOVERY=WatchApi.CLIENT.newBuilder()
            .retryOnConnectionFailure(true).readTimeout(20,TimeUnit.SECONDS).callTimeout(30,TimeUnit.SECONDS).build();
    private volatile Call call;
    private volatile boolean cancelled;
    static final class Failure extends IOException {Failure(String why){super(why);}}
    void cancel(){cancelled=true;Call c=call;if(c!=null)c.cancel();}
    boolean cancelled(){return cancelled;}
    static HttpUrl endpoint(String base,String route){
        if(!WatchStore.validUrl(base))throw new IllegalArgumentException();
        HttpUrl url=HttpUrl.get(base);
        String path=url.encodedPath().replaceFirst("/+$","");
        return url.newBuilder().encodedPath(path+"/"+route).build();
    }
    static Request.Builder auth(HttpUrl url,String provider,String key){
        Request.Builder r=new Request.Builder().url(url);
        if("claude".equals(provider))r.header("anthropic-version","2023-06-01").header("x-api-key",key);
        else if("gemini".equals(provider))r.header("x-goog-api-key",key);
        else if(!key.isEmpty())r.header("Authorization","Bearer "+key);
        return r;
    }
    Response execute(Request r,boolean image) throws IOException{
        OkHttpClient client=image?WatchApi.CLIENT.newBuilder().callTimeout(10,TimeUnit.MINUTES)
                .readTimeout(9,TimeUnit.MINUTES).build():"GET".equals(r.method())?DISCOVERY:WatchApi.CLIENT;
        call=client.newCall(r);
        if(cancelled)throw new InterruptedIOException();
        Response out=call.execute();
        if(!out.isSuccessful()||out.body()==null){
            out.close();throw new Failure(WatchApi.httpError(out.code()));
        }
        return out;
    }
    JsonObject json(Request r) throws IOException{
        try(Response res=execute(r,false)){
            BufferedSource source=res.body().source();
            if(source.request(2*1024*1024+1))throw new Failure("响应过大，请检查接口");
            return JsonParser.parseString(source.readUtf8()).getAsJsonObject();
        }
    }
    static String text(JsonObject o,String key){
        JsonElement v=o==null?null:o.get(key);
        return v!=null && v.isJsonPrimitive()?v.getAsString():"";
    }
    static String error(Exception e){
        return e instanceof Failure?e.getMessage():e instanceof IOException?"连接失败，请检查网络和服务地址":"请检查密钥、服务配置或返回格式";
    }
    static HttpUrl modelsUrl(String provider,String base,String token){
        if(!WatchStore.validUrl(base))throw new IllegalArgumentException();
        HttpUrl url=HttpUrl.get(base);
        String path=url.encodedPath().replaceFirst("/+$","")
                .replaceFirst("/(chat/completions|responses|messages|models|images/generations)$","");
        boolean gemini="gemini".equals(provider),claude="claude".equals(provider);
        if(!path.endsWith("/v1") && !(gemini && path.endsWith("/v1beta")))
            path+=gemini?"/v1beta":"/v1";
        HttpUrl.Builder b=url.newBuilder().encodedPath(path+"/models");
        if(gemini)b.addQueryParameter("pageSize","100");
        if(claude)b.addQueryParameter("limit","100");
        if(!token.isEmpty())b.addQueryParameter(gemini?"pageToken":"after_id",token);
        return b.build();
    }
    static String collect(JsonObject doc,String provider,Set<String> ids){
        boolean gemini="gemini".equals(provider);
        JsonArray rows=doc.getAsJsonArray(gemini?"models":"data");
        if(rows==null)return "";
        for(JsonElement row:rows){
            if(!row.isJsonObject())continue;
            JsonObject m=row.getAsJsonObject();
            String id=text(m,gemini?"name":"id").trim();
            if(gemini){
                if(id.startsWith("models/"))id=id.substring(7);
                if(m.has("supportedGenerationMethods") && !m.getAsJsonArray("supportedGenerationMethods")
                        .contains(new JsonPrimitive("generateContent")))continue;
            }
            if(!id.isEmpty() && id.length()<=256 && id.indexOf('\n')<0)ids.add(id);
        }
        if(gemini)return text(doc,"nextPageToken");
        return "claude".equals(provider)&&"true".equals(text(doc,"has_more"))?text(doc,"last_id"):"";
    }
    List<String> models(String provider,String base,String key) throws IOException{
        Set<String> ids=new TreeSet<>(),tokens=new HashSet<>();
        String next="";
        do{
            if(!tokens.add(next)||tokens.size()>50)throw new Failure("分页异常，请手填模型");
            next=collect(json(auth(modelsUrl(provider,base,next),provider,key).build()),provider,ids);
        }while(!next.isEmpty());
        if(ids.isEmpty())throw new Failure("没有可选模型，仍可手动输入");
        return new ArrayList<>(ids);
    }
    static HttpUrl liveEndpoint(String base,String route){
        if(!WatchStore.validUrl(base))throw new IllegalArgumentException();
        HttpUrl url=HttpUrl.get(base);
        String path=url.encodedPath().replaceFirst("/+$","").replaceFirst("/(realtime|audio/voices)$","");
        if(path.isEmpty() && "api.mosi.cn".equals(url.host()))path="/v1";
        return url.newBuilder().encodedPath(path+"/"+route).build();
    }

    interface VoicePage {void accept(Map<String,String> rows);}
    Map<String,String> voices(String base,String key)throws IOException{
        Map<String,String> results=new LinkedHashMap<>();
        voices(base,key,results::putAll);
        return results;
    }
    void voices(String base,String key,VoicePage receive)throws IOException{
        HttpUrl root=liveEndpoint(base,"audio/voices");
        Set<String> cursors=new HashSet<>(),ids=new HashSet<>();
        String cursor="";
        int offset=0;
        for(int n=0;!cancelled;n++){
            if(n>=100)throw new Failure("音色分页超过上限");
            HttpUrl.Builder url=root.newBuilder().addQueryParameter("limit","150");
            if(!cursor.isEmpty())url.addQueryParameter("after",cursor);
            else if(offset>0)url.addQueryParameter("offset",String.valueOf(offset));
            JsonObject page=json(auth(url.build(),"live",key).build());
            JsonObject body=page.has("data") && page.get("data").isJsonObject()?page.getAsJsonObject("data"):page;
            JsonArray rows=null;
            for(String field:new String[]{"data","voices","items"}){
                if(body.has(field) && body.get(field).isJsonArray()){rows=body.getAsJsonArray(field);break;}
            }
            if(rows==null)throw new Failure("未找到音色列表，请检查接口");
            Map<String,String> added=new LinkedHashMap<>();
            int valid=0;
            for(JsonElement row:rows){
                if(!row.isJsonObject())continue;
                JsonObject item=row.getAsJsonObject();
                String id=text(item,"id").trim();
                if(id.isEmpty())id=text(item,"voice_id").trim();
                if(id.isEmpty() || id.length()>256 || id.indexOf('\n')>=0 || id.indexOf('\r')>=0)continue;
                valid++;
                if(!ids.add(id))continue;
                String name=text(item,"name").trim();
                if(name.isEmpty())name=text(item,"voice_name").trim();
                if(name.isEmpty())name="音色 · "+id.substring(Math.max(0,id.length()-6));
                added.put(id,name.substring(0,Math.min(96,name.length())).replace('\n',' ').replace('\r',' '));
            }
            if(valid==0 && rows.size()>0)throw new Failure("返回数据缺少有效音色 ID");
            if(cancelled)return;
            if(!added.isEmpty())receive.accept(added);
            JsonObject paging=body.has("has_more")||body.has("next_cursor")?body:page;
            String next=text(paging,"next_cursor");
            boolean more=paging.has("has_more")?"true".equalsIgnoreCase(text(paging,"has_more")):!next.isEmpty();
            if(!more)return;
            // Offset counts raw server rows, not distinct IDs. Do not loop if a relay ignores it.
            if(rows.size()==0 || next.length()>2048 || (!next.isEmpty() && !cursors.add(next)) ||
                    (offset>0 && cursor.isEmpty() && added.isEmpty()))throw new Failure("音色分页异常");
            offset+=rows.size();
            cursor=next;
        }
    }
    static byte[] wavHeader(int length){
        ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(length+36)
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short)1)
                .putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(length);
        return b.array();
    }
    String transcribe(String base,String key,byte[] wav,int count) throws IOException{
        System.arraycopy(wavHeader(count-44),0,wav,0,44);
        RequestBody body=new MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file","speech.wav",RequestBody.create(MediaType.parse("audio/wav"),wav,0,count)).build();
        String answer=text(json(auth(endpoint(base,"tools/asr"),"asr",key).post(body).build()),"text").trim();
        if(answer.isEmpty())throw new Failure("没听清，请重试或长按麦克风用系统听写");
        return answer;
    }
}

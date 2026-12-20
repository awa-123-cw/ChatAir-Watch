package info.flyun.chatair.watch;
import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import okhttp3.*;
import okio.Buffer;
public final class ServicesTest {
    private static final String ROOT="https://example.invalid/relay";
    @Test public void discoveryUsesChatRoot(){
        for(String end:new String[]{"","/v1/","/v1/chat/completions","/v1/responses","/v1/messages","/v1/models"})
            assertEquals(ROOT+"/v1/models",ServiceApi.modelsUrl("openai",ROOT+end,"").toString());
        assertEquals("https://api.deepseek.com/v1/models",ServiceApi.modelsUrl("deepseek",WatchApi.defaultBase("deepseek"),"").toString());
    }
    @Test public void neverForwardCredentialsToInsecureRoute(){
        for(String value:new String[]{"http://example.invalid","https://u:p@example.invalid","https://example.invalid?key=bad"}){
            assertThrows(IllegalArgumentException.class,()->ServiceApi.modelsUrl("openai",value,""));
            assertThrows(IllegalArgumentException.class,()->ServiceApi.endpoint(value,"tools/asr"));
        }
    }
    @Test public void geminiFiltersAndPaginates(){
        Set<String> ids=new TreeSet<>();
        JsonObject doc=JsonParser.parseString("{\"nextPageToken\":\"a&b\",\"models\":[{\"name\":\"models/chat\",\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/embed\",\"supportedGenerationMethods\":[\"embedContent\"]}]}").getAsJsonObject();
        String next=ServiceApi.collect(doc,"gemini",ids);
        assertEquals(Collections.singleton("chat"),ids);
        HttpUrl url=ServiceApi.modelsUrl("gemini",ROOT,next);
        assertEquals("/relay/v1beta/models",url.encodedPath());assertEquals("a&b",url.queryParameter("pageToken"));
        assertEquals("test",ServiceApi.auth(url,"gemini","test").build().header("x-goog-api-key"));
    }
    @Test public void claudeUsesCursorAndApiKey(){
        Set<String> ids=new TreeSet<>();
        JsonObject doc=JsonParser.parseString("{\"last_id\":\"a\",\"has_more\":true,\"data\":[{\"id\":\"a\"},{\"id\":\"a\"}]}").getAsJsonObject();
        String next=ServiceApi.collect(doc,"claude",ids);
        HttpUrl url=ServiceApi.modelsUrl("claude",ROOT,next);
        assertEquals(Collections.singleton("a"),ids);
        assertEquals("a",url.queryParameter("after_id"));
        assertEquals("test",ServiceApi.auth(url,"claude","test").build().header("x-api-key"));
    }
    @Test public void deepSeekWave(){
        ByteBuffer h=ByteBuffer.wrap(ServiceApi.wavHeader(64000)).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(64036,h.getInt(4));assertEquals(1,h.getShort(22));
        assertEquals(16,h.getShort(34));assertEquals(16000,h.getInt(24));assertEquals(64000,h.getInt(40));
        assertEquals("https://api.deepseek.com/v1/tools/asr",ServiceApi.endpoint(WatchApi.defaultBase("asr"),"tools/asr").toString());
    }
    @Test public void mossUsesHeaderAndBinaryPcm(){
        Request r=MossLive.request(WatchApi.defaultBase("live"),"test");
        assertEquals("https://api.mosi.cn/v1/realtime?model=moss-live-1.1",r.url().toString());
        assertEquals("Bearer test",r.header("Authorization"));
        JsonObject cfg=MossLive.configure();
        assertEquals("client",cfg.get("playback").getAsString());
        assertEquals("pcm16",cfg.getAsJsonObject("input_audio").get("format").getAsString());
        assertEquals(16000,cfg.getAsJsonObject("output_audio").get("sample_rate").getAsInt());
    }
    @Test public void imageSizesAndMaximums(){
        for(int i=0;i<Artwork.SIZES.length;i++){
            int prev=Integer.MAX_VALUE;
            String[] ratio=Artwork.RATIOS[i].split(":");
            for(String resolution:Artwork.SIZES[i]){
                String[] size=resolution.split("x");
                int w=Integer.parseInt(size[0]),h=Integer.parseInt(size[1]);
                assertEquals(w*Integer.parseInt(ratio[1]),h*Integer.parseInt(ratio[0]));
                assertTrue(w*h<prev && w%16==0 && h%16==0 && w*h<=7680000);prev=w*h;
                JsonObject p=Artwork.payload("test","p",resolution);
                assertEquals("max",p.get("quality").getAsString());assertEquals("high",p.get("complexity").getAsString());
                assertEquals(1,p.get("n").getAsInt());
            }
        }
    }
    @Test public void imageStreamDecodesWithoutTrailingMetadata()throws Exception{
        byte[] blob=new byte[131072];new Random(123).nextBytes(blob);
        String data=Base64.getEncoder().encodeToString(blob).replace("/","\\/");
        Buffer b=new Buffer().writeUtf8("{\"data\":[{\"b64_json\" : \""+data+"\",\"foo\":\"other\"}]}");
        try(InputStream stream=Artwork.encoded(b)){
            assertArrayEquals(blob,Base64.getDecoder().decode(stream.readAllBytes()));
        }
        assertThrows(IOException.class,()->Artwork.encoded(new Buffer().writeUtf8("{\"data\":[]}")));
    }
}

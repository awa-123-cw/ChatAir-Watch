package info.flyun.chatair.watch;

import com.google.gson.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MossVoicesTest {
    private static final class Pages implements AutoCloseable {
        final java.net.ServerSocket server;
        final List<String> requests=Collections.synchronizedList(new ArrayList<>());
        Pages(String... replies)throws Exception{
            server=new java.net.ServerSocket(0,4,java.net.InetAddress.getByName("127.0.0.1"));
            Thread fixture=new Thread(()->{
                while(!server.isClosed())try(java.net.Socket socket=server.accept()){
                    java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
                    requests.add(reader.readLine().split(" ")[1]);
                    boolean auth=false;
                    for(String h;(h=reader.readLine())!=null && !h.isEmpty();)
                        if(h.equalsIgnoreCase("Authorization: Bearer mock-only"))auth=true;
                    int i=requests.size()-1;
                    boolean ok=auth && i<replies.length && replies[i]!=null;
                    byte[] value=(ok?replies[i]:"error").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    String headers="HTTP/1.1 "+(ok?"200 OK":"503 Error")+"\r\nConnection: close\r\nContent-Length: "+value.length+"\r\n\r\n";
                    socket.getOutputStream().write(headers.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                    socket.getOutputStream().write(value);
                }catch(java.io.IOException closed){return;}
            });
            fixture.setDaemon(true);fixture.start();
        }
        String root(){return "http://127.0.0.1:"+server.getLocalPort()+"/v1";}
        Map<String,String> read()throws Exception{return new ServiceApi().voices(root(),"mock-only");}
        public void close()throws Exception{server.close();}
    }
    @Test public void missingCursorUsesRawRowOffsetIncludingDuplicates()throws Exception{
        try(Pages p=new Pages("{\"data\":[{\"id\":\"a\"},{\"id\":\"a\"},{\"id\":\"\"}],\"has_more\":true}",
                "{\"data\":[{\"id\":\"b\",\"name\":\"新音色\"}],\"has_more\":false}")){
            assertEquals("新音色",p.read().get("b"));
            assertTrue(p.requests.get(1).contains("offset=3"));
        }
    }
    @Test public void supportedRelayShapeKeepsNamesAndOpaqueIds()throws Exception{
        try(Pages p=new Pages("{\"data\":{\"voices\":[{\"voice_id\":\"my-id\",\"voice_name\":\"自建音色\"}]}}")){
            assertEquals(Collections.singletonMap("my-id","自建音色"),p.read());
        }
    }
    @Test public void nonemptyMalformedPageIsNeverReportedAsEmptyAccount()throws Exception{
        try(Pages p=new Pages("{\"data\":[{\"name\":\"missing\"}]}")){
            assertThrows(ServiceApi.Failure.class,p::read);
        }
    }
    @Test public void fullRealtimePathDoesNotNestTheVoiceDirectory()throws Exception{
        try(Pages p=new Pages("{\"data\":[]}")){
            assertTrue(new ServiceApi().voices(p.root()+"/realtime/","mock-only").isEmpty());
            assertTrue(p.requests.get(0).startsWith("/v1/audio/voices?"));
        }
        assertEquals("https://api.mosi.cn/v1/realtime?model=moss-live-1.1",
            MossLive.request("https://api.mosi.cn","mock").url().toString());
    }
    @Test public void repeatedCursorStopsWithoutRequestLoop()throws Exception{
        String page="{\"data\":[{\"id\":\"a\"}],\"has_more\":true,\"next_cursor\":\"x\"}";
        try(Pages p=new Pages(page,page)){
            assertThrows(ServiceApi.Failure.class,p::read);
            assertEquals(2,p.requests.size());
        }
    }
    @Test public void closingPickerStopsPaginationAfterCurrentPage()throws Exception{
        try(Pages p=new Pages("{\"data\":[{\"id\":\"a\"}],\"has_more\":true,\"next_cursor\":\"y\"}")){
            ServiceApi api=new ServiceApi();
            List<String> first=new ArrayList<>();
            api.voices(p.root(),"mock-only",page->{first.addAll(page.keySet());api.cancel();});
            assertEquals(Collections.singletonList("a"),first);
            assertEquals(1,p.requests.size());
        }
    }
    @Test public void aLaterServerFailureCannotDiscardDeliveredRows()throws Exception{
        try(Pages p=new Pages("{\"data\":[{\"id\":\"a\",\"name\":\"海港\"}],\"has_more\":true,\"next_cursor\":\"y\"}",null)){
            Map<String,String> first=new LinkedHashMap<>();
            assertThrows(ServiceApi.Failure.class,()->new ServiceApi().voices(p.root(),"mock-only",first::putAll));
            assertEquals(Collections.singletonMap("a","海港"),first);
        }
    }
    @Test public void voiceIdTravelsAsAnIndependentChangeEvent(){
        JsonObject msg=MossLive.voiceEvent("system_7");
        assertEquals("change_voice",msg.get("action").getAsString());
        assertEquals("system_7",msg.get("voice_name").getAsString());
        assertFalse(msg.has("session"));
    }
    @Test public void pagesUseAnOpaqueCursorAndIgnoreDuplicateOrEmptyIds() throws Exception {
        try(Pages p=new Pages("{\"data\":[{\"id\":\"v1\",\"name\":\"Ann\"}],\"has_more\":true,\"next_cursor\":\"a+b/=\"}",
                "{\"data\":[{\"id\":\"v1\"},{\"id\":\"\"},{\"id\":\"v2\",\"name\":\"\"}],\"has_more\":false}")){
            Map<String,String> voices=p.read();
            assertEquals(2,voices.size());assertEquals("Ann",voices.get("v1"));
            assertFalse(voices.get("v2").isEmpty());
            assertEquals("/v1/audio/voices?limit=150",p.requests.get(0));
            assertTrue(p.requests.get(1).contains("after=a%2Bb%2F%3D"));
        }
    }
}

package info.flyun.chatair.watch;

import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveProtocolTest implements MossLive.Listener {
    private final MossLive live=new MossLive(this,"","");
    private String last="",caption="",key="";
    private boolean correction;
    public void state(String state,String notice){last=state;}
    public void caption(boolean assistant,String id,String text,boolean revision){
        if(assistant){caption=text;key=id;correction=revision;}
    }
    public void ended(String reason){fail(reason);}
    public void voiceChanged(String id,boolean accepted){fail("unexpected voice event");}
    private void event(String name,String run,String field,String value){
        JsonObject msg=MossLive.event(name),data=new JsonObject();
        if(!run.isEmpty()){data.addProperty("run_id",run);data.addProperty("turn_id","t");}
        if(field!=null)data.addProperty(field,value);
        msg.add("data",data);live.onMessage(null,msg.toString());
    }
    private void event(String name,String run){event(name,run,null,null);}
    @Test public void earlyAnswerStillPublishesReadiness(){
        event("response.audio.started","a");
        last="";
        assertTrue(live.markSpeakerReady());
        assertEquals("正在回答",last);
        assertFalse(live.markSpeakerReady());
    }
    @Test public void earlyBackchannelStillPublishesReadiness(){
        event("response.audio.started","a","kind","backchannel");
        last="";
        assertTrue(live.markSpeakerReady());
        assertEquals("正在聆听",last);
    }
    @Test public void interruptionKeepsOnlyWhatWasActuallySpoken(){
        event("response.audio.started","a");
        event("output.transcript.updated","a","text","请往左看，有一艘船");
        event("response.audio.stop","a");
        event("response.interrupted","a","text","请往左看");
        event("output.transcript.done","a","text","旧文本");
        assertTrue(correction);assertEquals("请往左看",caption);assertEquals("a/t",key);
    }
    @Test public void waitingForStopDoesNotBrieflyUnmuteOldWords(){
        event("response.audio.started","a");event("input.speech.started","");
        assertTrue(live.ducking());event("input.speech.stopped","");assertTrue(live.ducking());
        event("response.audio.stop","a");assertFalse(live.ducking());assertEquals("正在思考",last);
        event("response.audio.started","b");live.drained("a");
        assertFalse(live.ducking());assertEquals("正在回答",last);
    }
    @Test public void shortBackchannelDoesNotTakeTheFloorFromTheUser(){
        event("input.speech.started","");event("response.audio.started","ack","kind","backchannel");
        assertEquals("你在说话",last);live.drained("ack");assertEquals("你在说话",last);
    }
    @Test public void abortedReplyCannotLeaveSpinnerRunning(){
        event("input.speech.stopped","");event("response.ended","a","status","aborted");
        assertEquals("正在聆听",last);
    }
    @Test public void completionFromOlderRunCannotStealActiveAnswer(){
        event("response.audio.started","a");event("response.audio.started","b");
        live.drained("a");event("response.audio.stop","a");assertEquals("正在回答",last);
        live.drained("b");assertEquals("正在聆听",last);
    }
    @Test public void noResponseReturnsToListeningOrToTheOngoingAnswer(){
        event("input.speech.started","");event("input.speech.stopped","");
        event("input.completed","","outcome","no_response");
        assertEquals("正在聆听",last);
        event("response.audio.started","a");event("input.speech.started","");
        event("input.speech.stopped","");event("input.completed","","outcome","no_response");
        assertEquals("正在回答",last);assertFalse(live.ducking());
    }
    @Test public void lateNoResponseForPreviousTurnCannotCancelNewQuestion(){
        event("input.speech.started","");event("input.speech.stopped","");
        event("input.transcript.done","","turn","2");
        JsonObject data=new JsonObject(),msg=MossLive.event("input.completed");
        data.addProperty("turn","1");data.addProperty("outcome","no_response");msg.add("data",data);
        live.onMessage(null,msg.toString());assertEquals("正在思考",last);
    }
}

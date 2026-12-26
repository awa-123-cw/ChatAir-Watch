package info.flyun.chatair.watch;

import com.google.gson.JsonObject;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

/** Regression coverage for continuous speech, delayed turns and transcript revisions. */
public final class LiveInputTest implements MossLive.Listener {
    private final MossLive live = new MossLive(this, "", "");
    private final Map<String, String> user = new LinkedHashMap<>();
    private final Map<String, Boolean> revised = new LinkedHashMap<>();
    private String state = "", currentInput = "", lastKey = "", lastText = "";
    private boolean lastRevision;

    @Override public void state(String value, String notice) { state = value; }
    @Override public void caption(boolean assistant, String id, String text, boolean revision) {
        if (assistant) return;
        user.put(id, text);
        revised.put(id, revision);
        lastKey = id;
        lastText = text;
        lastRevision = revision;
    }
    @Override public void ended(String reason) { fail(reason); }
    @Override public void voiceChanged(String id, boolean accepted) { fail("unexpected voice event"); }
    @Override public void inputTurn(String key) { currentInput = key; }

    private void event(String action, String... fields) {
        JsonObject msg = MossLive.event(action);
        if (fields.length > 0) {
            JsonObject data = new JsonObject();
            for (int i = 0; i + 1 < fields.length; i += 2) data.addProperty(fields[i], fields[i + 1]);
            msg.add("data", data);
        }
        live.onMessage(null, msg.toString());
    }

    @Test public void speakerTailCannotAnimateTheMicrophoneAfterAnInterruption() {
        byte[] speaker = {0, 0, 80, 20}; // 5200, full scale at the visual meter
        byte[] mic = {20, 5}; // 1300
        live.updateMeter(mic, 0, 2, true, 500);
        assertEquals(.25f, live.visualLevel(live.visual(), 510), .001f);
        event("response.audio.started", "run_id", "reply", "turn_id", "1");
        assertEquals(0, live.visualLevel(live.visual(), 520), 0);
        live.updateMeter(speaker, 2, 2, false, 525);
        assertEquals(1, live.visualLevel(live.visual(), 530), .001f);
        event("input.speech.started");
        live.updateMeter(speaker, 2, 2, false, 580);
        assertEquals(.25f, live.visualLevel(live.visual(), 590), .001f);
        assertEquals(0, live.visualLevel(live.visual(), 601), 0);
        live.updateMeter(mic, 0, 2, true, 605);
        event("input.speech.stopped");
        assertEquals(0, live.visualLevel(live.visual(), 610), 0);
        assertEquals(0, live.visualLevel(MossLive.MUTED, 610), 0);
    }

    @Test public void answerMotionTracksAppliedGainEvenForTheHighestSpeakerSteps() {
        event("response.audio.started", "run_id", "gain", "turn_id", "1");
        float previous=0;
        for(int step=8;step<=10;step++){
            byte[] block=new byte[640];
            for(int i=0;i<320;i++){
                int sample=(int)(500*Math.sin(i*Math.PI/16));
                block[2*i]=(byte)sample;
                block[2*i+1]=(byte)(sample>>8);
            }
            new LiveGain().apply(block,0,block.length,LiveGain.percent(step,true),true);
            live.updateMeter(block,0,block.length,false,1200);
            float level=live.visualLevel(live.visual(),1210);
            OrbFlow flow=new OrbFlow();
            for(int i=0;i<10;i++)flow.advance(.02f,1,level,live.visual());
            assertTrue(flow.energy>previous+.15f && flow.energy<=1);
            previous=flow.energy;
        }
    }

    @Test public void consecutiveInputsKeepSeparateLocalKeysAndRevisionsInPlace() {
        event("input.speech.started");
        event("input.transcript.updated", "text", "第一次");
        String first = lastKey;
        assertFalse(first.isEmpty());
        assertEquals(first, currentInput);
        event("input.transcript.revised", "text", "第一次修订");
        assertEquals(first, lastKey);
        assertEquals("第一次修订", user.get(first));
        assertTrue(revised.get(first));
        event("input.speech.stopped");

        event("input.speech.started");
        event("input.transcript.updated", "text", "第二次");
        String second = lastKey;
        assertFalse(second.isEmpty());
        assertNotEquals(first, second);
        assertEquals(second, currentInput);
        assertEquals("第一次修订", user.get(first));
        assertEquals("第二次", user.get(second));

        event("input.transcript.revised", "text", "第二次修订");
        assertEquals(second, lastKey);
        assertEquals("第二次修订", user.get(second));
        assertTrue(revised.get(second));
        assertEquals("第一次修订", user.get(first));
    }

    @Test public void oldTurnRevisionCannotOverwriteNewTurn() {
        event("input.speech.started");
        event("input.transcript.done", "turn", "1", "text", "旧问题");
        assertEquals("1", lastKey);
        event("input.speech.stopped");
        event("input.speech.started");
        event("input.transcript.updated", "turn", "2", "text", "新问题");
        String current = lastKey;
        assertEquals("2", current);
        assertEquals(current, currentInput);

        event("input.transcript.revised", "turn", "1", "text", "旧问题修订");
        assertEquals("1", lastKey);
        assertEquals("旧问题修订", user.get("1"));
        assertTrue(revised.get("1"));
        assertEquals("新问题", user.get("2"));
        assertEquals(current, currentInput);

        event("input.transcript.revised", "turn", "2", "text", "新问题修订");
        assertEquals("2", lastKey);
        assertEquals("新问题修订", user.get("2"));
        assertTrue(revised.get("2"));
    }

    @Test public void transcriptWithoutTurnIdUsesSafeOrderedLocalKeys() {
        event("input.speech.started");
        event("input.transcript.updated", "text", "a");
        String first = lastKey;
        assertTrue(first.startsWith("local-"));
        event("input.transcript.updated", "text", "ab");
        assertEquals(first, lastKey);
        event("input.speech.stopped");
        event("input.transcript.done", "text", "abc");
        assertEquals(first, lastKey);
        assertEquals("abc", user.get(first));

        event("input.speech.started");
        event("input.transcript.done", "text", "b");
        String second = lastKey;
        assertTrue(second.startsWith("local-"));
        assertNotEquals(first, second);
        assertEquals("abc", user.get(first));
        event("input.transcript.revised", "text", "b!");
        assertEquals(second, lastKey);
        assertEquals("b!", user.get(second));
        assertTrue(revised.get(second));
    }

    @Test public void delayedCompletionForOldTurnCannotCancelNewThinking() {
        event("input.speech.started");
        event("input.transcript.done", "turn", "1", "text", "第一问");
        event("input.speech.stopped");
        assertEquals("正在思考", state);

        event("input.speech.started");
        event("input.transcript.updated", "turn", "2", "text", "第二问");
        event("input.speech.stopped");
        assertEquals("正在思考", state);

        event("input.completed", "turn", "1", "outcome", "no_response");
        assertEquals("正在思考", state);
        assertEquals("2", currentInput);
        assertEquals("第二问", user.get("2"));

        event("input.completed", "turn", "2", "outcome", "no_response");
        assertEquals("正在聆听", state);
    }

    @Test public void revisionAsFirstEventAnnouncesCurrentKeyAndKeepsRevisionSemantics() {
        event("input.speech.started");
        event("input.transcript.revised", "turn", "5", "text", "首次就是修订");
        assertEquals("5", lastKey);
        assertEquals("5", currentInput);
        assertTrue(lastRevision);
        assertEquals("首次就是修订", lastText);
    }
}

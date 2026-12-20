package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class OrbFlowTest {
    private OrbFlow sample(int hz){
        OrbFlow flow=new OrbFlow();
        for(int i=0;i<hz*3;i++)flow.advance(1f/hz,1,i>=hz && i<hz*2?.8f:0);
        return flow;
    }
    @Test public void surfaceTracksTimeAcrossDisplayRates(){
        OrbFlow reference=sample(60);
        for(int hz:new int[]{30,50,90,120}){
            OrbFlow flow=sample(hz);
            assertEquals(reference.phase,flow.phase,.012f);
            assertEquals(reference.swell,flow.swell,.002f);
            assertEquals(reference.tide,flow.tide,.004f);
        }
    }
    @Test public void listeningContinuesAndPreviewAgrees(){
        OrbFlow flow=new OrbFlow(),preview=new OrbFlow();
        for(int n=1;n<=600;n++){
            float before=flow.phase;
            flow.advance(1f/60,1,0);preview.preview(n/60f);
            assertTrue(flow.phase>before && flow.phase-before<.02f);
            assertEquals(preview.phase,flow.phase,.003f);
        }
    }
    @Test public void speechEasesInAndDecaysWithoutSnappingTheShell(){
        OrbFlow flow=new OrbFlow();
        flow.advance(.016f,1,1.25f);
        assertTrue(flow.energy>.1f && flow.swell>0 && flow.swell<flow.energy);
        for(int i=0;i<90;i++)flow.advance(1f/60,1,1);
        assertTrue(flow.swell>.98f && flow.swell<=1);
        float phase=flow.phase;
        flow.advance(10,1,0);
        assertTrue(flow.phase-phase<.17f && flow.swell>flow.energy && flow.energy>.5f);
        for(int i=0;i<120;i++)flow.advance(1f/60,1,0);
        assertTrue(flow.swell<.001f);
    }
    @Test public void thinkingGathersThenSpeechRelaxesWithoutReset(){
        OrbFlow f=new OrbFlow();
        for(int i=0;i<30;i++)f.advance(1f/60,1,.75f,MossLive.USER);
        assertTrue(f.input>.9f && f.answer<.01f);
        for(int i=0;i<30;i++)f.advance(1f/60,1,0,MossLive.THINK);
        assertTrue(f.thinking>.9f && f.input<.1f);
        float before=f.phase;
        f.advance(1f/60,1,.25f,MossLive.ANSWER);
        assertTrue(f.thinking>.6f && f.answer>.05f && f.phase>before && f.phase-before<.06f);
        for(int i=0;i<30;i++)f.advance(1f/60,1,.5f,MossLive.ANSWER);
        assertTrue(f.answer>.9f && f.thinking<.1f);
    }
    @Test public void muteDoesNotGlowWithStaleMicSamples(){
        OrbFlow f=new OrbFlow();
        for(int i=0;i<100;i++)f.advance(1f/60,1,1,MossLive.MUTED);
        assertTrue(f.quiet>.95f && f.energy<.01f);
    }
}

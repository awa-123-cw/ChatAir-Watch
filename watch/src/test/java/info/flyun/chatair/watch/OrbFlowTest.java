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

    @Test public void theFirstSyllableLeadsTheNetworkAndTheShell(){
        OrbFlow f=new OrbFlow();
        for(int i=0;i<60;i++)f.advance(1f/60,1,.018f,MossLive.LISTEN);
        assertEquals(0,f.energy,.001f);
        assertEquals(0,f.input,.001f);
        for(int i=0;i<3;i++)f.advance(1f/60,1,.24f,MossLive.LISTEN);
        assertTrue(f.input>.45f && f.energy>.30f && f.swell<f.energy*.45f);
        for(int i=0;i<16;i++)f.advance(1f/60,1,.24f,MossLive.USER);
        assertTrue(f.input>.94f && f.energy>.45f);
        for(int i=0;i<10;i++)f.advance(1f/60,1,0,MossLive.USER);
        assertTrue(f.energy<.18f && f.swell>f.energy && f.input>.96f);
        for(int i=0;i<40;i++)f.advance(1f/60,1,.7f,MossLive.THINK);
        assertTrue(f.energy<.01f && f.thinking>.96f && f.input<.02f);
    }

    @Test public void turnTakingStaysContinuousAcrossDisplaysAndInterruption(){
        for(int hz:new int[]{30,60,90,120}){
            OrbFlow f=new OrbFlow();
            for(int state:new int[]{MossLive.LISTEN,MossLive.USER,MossLive.THINK,MossLive.ANSWER,
                    MossLive.USER,MossLive.MUTED,MossLive.LISTEN}){
                for(int i=0;i<hz;i++){
                    float phase=f.phase;
                    f.advance(1f/hz,1,state==MossLive.LISTEN?0:.55f,state);
                    assertTrue(f.phase>phase && f.phase-phase<.15f);
                    assertTrue(f.input+f.thinking+f.answer+f.quiet<=1.0001f);
                    assertTrue(f.energy>=0 && f.energy<=1 && f.swell>=0 && f.swell<=1);
                }
                if(state==MossLive.USER)assertTrue(f.input>.98f && f.answer<.01f);
                if(state==MossLive.MUTED)assertTrue(f.quiet>.98f && f.energy<.001f);
            }
        }
    }
    @Test public void previewShowsTwoVoicesWithAQuietThoughtBetweenThem(){
        OrbFlow f=new OrbFlow();
        f.advance(.06f,1,1,MossLive.MUTED);
        f.preview(.7f);
        assertTrue(f.input>.9f && f.energy>.35f && f.quiet==0);
        f.preview(1.65f);
        assertTrue(f.thinking>.9f && f.energy<.02f && f.answer==0);
        f.preview(2.6f);
        assertTrue(f.answer>.9f && f.energy>.3f && f.thinking==0);
        f.preview(4f);
        assertEquals(0,f.energy+f.swell+f.input+f.thinking+f.answer,.001f);
        f.preview(0);
        assertEquals(.37f,f.phase,.0001f);
    }
}

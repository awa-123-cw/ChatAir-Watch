package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveGainTest {
    private static byte[] tone(int v,int n){
        byte[] b=new byte[n*2];
        for(int i=0;i<b.length;i+=2){b[i]=(byte)v;b[i+1]=(byte)(v>>8);}
        return b;
    }
    private int at(byte[] b,int i){return (b[i*2]&255)|(b[i*2+1]<<8);}
    @Test public void unityIsTransparentAndBoostIsOnlyForTheSpeaker(){
        for(int v:new int[]{-32768,-24000,-12,0,4521,32767}){
            byte[] b=tone(v,4);
            new LiveGain().apply(b,0,b.length,100,true);assertEquals(v,at(b,1));
            new LiveGain().apply(b,0,b.length,180,false);assertEquals(v,at(b,1));
        }
        byte[] b=tone(5000,2);new LiveGain().apply(b,0,b.length,180,true);
        assertEquals(9000,at(b,0));
    }
    @Test public void louderPeaksNeverWrapAndRemainMonotonic(){
        int last=0;
        for(int v=0;v<32768;v+=97){
            byte[] b=tone(v,1),c=tone(-v,1);
            new LiveGain().apply(b,0,2,180,true);new LiveGain().apply(c,0,2,180,true);
            assertEquals(-at(b,0),at(c,0));assertTrue(at(b,0)>=last&&at(b,0)<32767);last=at(b,0);
        }
        assertTrue(last>30000);
    }
    @Test public void changesRampButHeadphonesLoseBoostImmediately(){
        LiveGain gain=new LiveGain();byte[] b=tone(10000,960);
        gain.apply(b,0,640,180,true);gain.apply(b,640,640,180,false);
        gain.apply(b,1280,640,0,false);
        assertEquals(18000,at(b,319));assertEquals(10000,at(b,320));
        assertTrue(at(b,640)>9000);assertEquals(0,at(b,959));
    }
    @Test public void softSpeechGetsMoreThanDoubleTheOldCeiling(){
        byte[] b=tone(1700,320);
        new LiveGain().apply(b,0,b.length,500,true);
        assertTrue(at(b,319)>=7000);
    }
    @Test public void aSustainedLoudVowelBacksOffWithoutTurningIntoASquareWave(){
        byte[] b=tone(20000,640);
        LiveGain g=new LiveGain();g.apply(b,0,640,500,true);g.apply(b,640,640,500,true);
        assertTrue(at(b,639)>=20000 && at(b,639)<=29000);
        byte[] quiet=tone(1700,320);
        g.apply(quiet,0,640,500,true);
        assertTrue("release should not pump",at(quiet,319)<5000);
    }
    @Test public void fullBoostCannotLeakPastASwitchToHeadphones(){
        byte[] b=tone(2800,960);LiveGain g=new LiveGain();
        g.apply(b,0,640,500,true);g.apply(b,640,640,500,false);g.apply(b,1280,640,0,false);
        assertEquals(14000,at(b,200));assertEquals(2800,at(b,320));assertEquals(0,at(b,959));
    }
    @Test public void muteAndQuietLevelsSurviveMigrationAndHeadsetLimits(){
        assertEquals(0,LiveGain.nearest(0,true));assertEquals(1,LiveGain.nearest(1,true));
        assertEquals(6,LiveGain.nearest(100,true));assertEquals(100,LiveGain.percent(10,false));
        assertTrue(LiveGain.percent(8,true)>225);assertTrue(LiveGain.percent(10,true)>500);
        for(int step=1;step<=10;step++){
            int pct=LiveGain.percent(step,true);
            assertEquals(step,LiveGain.nearest(pct,true));
            assertTrue(pct>=LiveGain.percent(step-1,true)*1.45f);
        }
    }
    @Test public void highestSettingRaisesQuietSpeechBeyondTheOldFivefoldCap(){
        int prior=0;
        for(int step=6;step<=10;step++){
            byte[] b=tone(950,320);new LiveGain().apply(b,0,b.length,LiveGain.percent(step,true),true);
            int sample=at(b,319);assertTrue(sample>prior);prior=sample;
        }
        assertTrue("double the previous quiet-speech maximum",prior>=9500);
    }
    @Test public void lastStepDoesNotTurnDownAnAlreadyStrongVowel(){
        for(int value:new int[]{1200,4100,8800,14500,16500,22000}){
            int last=0;
            for(int step=6;step<=10;step++){
                byte[] b=tone(value,320);
                new LiveGain().apply(b,0,640,LiveGain.percent(step,true),true);
                assertTrue("unexpected drop at "+value+" step "+step,at(b,319)>=last-2);
                last=at(b,319);
            }
        }
    }
    @Test public void upgradeRetainsMuteAndThePreviousStep(){
        int[] old={0,10,16,26,41,64,100,150,225,335,500};
        for(int i=0;i<old.length;i++)assertEquals(i,LiveGain.nearest(LiveGain.upgraded(old[i]),true));
    }
    @Test public void strongGainRecoversAfterLoudPeaksWithoutWrappingOrLeakingToHeadsets(){
        int top=LiveGain.percent(10,true);
        LiveGain gain=new LiveGain();
        for(int v:new int[]{500,32767,-32768,26000,-22000}){
            byte[] b=tone(v,320);gain.apply(b,0,640,top,true);
            for(int i=0;i<320;i++)assertTrue(Integer.signum(at(b,i))==Integer.signum(v));
        }
        int after=0;
        for(int n=0;n<25;n++){
            byte[] b=tone(1000,320);gain.apply(b,0,640,top,true);after=at(b,319);
        }
        assertTrue(after>9000);
        byte[] phones=tone(-1900,320);gain.apply(phones,0,640,top,false);
        assertArrayEquals(tone(-1900,320),phones);
    }
}

package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyPaceTest {
    @Test public void oneMoreCharacterShouldNotHalvePlaybackDuration(){
        int[] duration=new int[2];
        for(int i=0;i<2;i++){
            String s="风".repeat(150+i);
            ReplyPace pace=new ReplyPace(false);
            int at=0;
            while(at<s.length()){at=pace.step(s,at,true);duration[i]+=pace.delay;}
        }
        assertTrue(Math.abs(duration[1]-duration[0])<100);
    }
    @Test public void threeSpeedsKeepASentenceReadable(){
        int[] ms=new int[3];
        for(int i=0;i<3;i++){
            ReplyPace pace=new ReplyPace(false,i);
            String paragraph="海面上升起了薄雾。".repeat(26);
            int at=0;
            while(at<paragraph.length()){at=pace.step(paragraph,at,true);ms[i]+=pace.delay;}
        }
        assertTrue(ms[0]>ms[1] && ms[1]>ms[2]);
        assertTrue(ms[1]>=4200 && ms[1]<9000);
    }
    @Test public void heldBackTextCatchesUpWithoutDumpingAtCompletion() {
        for (int size:new int[]{40,600,8192}) {
            String s="海".repeat(size);
            ReplyPace pace=new ReplyPace(false);
            int offset=0,ms=0,frames=0;
            while(offset<size){
                int next=pace.step(s,offset,true);
                assertTrue(next>offset && next-offset<=64);
                if(frames==0)assertTrue(next<=2);
                frames++; offset=next;ms+=pace.delay;
                assertTrue(ms<15000);
            }
            assertTrue(frames>10 && ms>450);
        }
    }
    @Test public void punctuationHasBreathingRoomAndPowerSavingUsesFewerTicks(){
        ReplyPace normal=new ReplyPace(false), eco=new ReplyPace(true);
        normal.step("海风",0,false);int regular=normal.delay;
        normal.step("。海",0,false);assertTrue(normal.delay>regular);
        eco.step("海风",0,false);assertTrue(eco.delay>regular);
    }
    @Test public void clustersStayTogetherEvenAtTheHeadOfABurst(){
        for(String glyph:new String[]{"🌊","🧑🏽‍🚀","e\u0301","✈️","🇨🇳","\r\n"}){
            ReplyPace pace=new ReplyPace(false);
            assertEquals(glyph.length(),pace.step(glyph+"海风",0,true));
        }
        ReplyPace pace=new ReplyPace(false);
        assertEquals(0,pace.step("\ud83c",0,false));
        assertEquals(2,pace.step("🌊海",0,false));
    }
}

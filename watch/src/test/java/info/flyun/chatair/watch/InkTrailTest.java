package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class InkTrailTest {
    @Test public void onlyTheNewSuffixIsWetAndAnotherPacketKeepsPreviousBirthTimes(){
        InkTrail trail=new InkTrail(ThemePalette.PORCELAIN);
        String old="助手  老句子。";
        String first=old+"新字慢慢浮现";
        trail.append(first,old.length(),500);
        assertEquals(old.length(),trail.from[0]);
        assertEquals(6,trail.count);
        int second=trail.from[1];
        long next=trail.born[2];
        trail.append(first+"，灯亮了。",first.length(),535);
        assertEquals(old.length(),trail.from[0]);
        assertEquals(second,trail.from[1]);
        assertEquals(500,trail.born[0]);
        assertEquals(500+trail.step,trail.born[1]);
        assertEquals(next,trail.born[2]);
        assertEquals(0,trail.firstLive(500+trail.duration-1));
        assertEquals(1,trail.firstLive(500+trail.duration));
        assertEquals(trail.count,trail.firstLive(1300));
    }

    @Test public void aLongCaptionFinishesInBoundedTimeOnEveryTheme(){
        for(ThemePalette theme:ThemePalette.ALL){
            InkTrail trail=new InkTrail(theme.id);
            String line="长句。".repeat(2400);
            trail.append(line,0,0);
            assertTrue(trail.count>5 && trail.count<=11);
            assertEquals(line.length(),trail.end);
            for(int i=1;i<trail.count;i++){
                assertTrue(trail.from[i]>trail.from[i-1]);
                assertTrue(trail.born[i]>trail.born[i-1]);
            }
            assertTrue(trail.firstLive(100)<trail.count);
            assertEquals(trail.count,trail.firstLive(620));
        }
    }

    @Test public void densePacketsDoNotPostponeTheFirstHiddenGroupOrReviveDryInk(){
        for(ThemePalette theme:ThemePalette.ALL){
            InkTrail trail=new InkTrail(theme.id);
            StringBuilder text=new StringBuilder();
            int earliest=0;
            for(int now=0;now<1000;now++){
                int start=text.length();
                trail.append(text.append("海风"),start,now);
                assertTrue(trail.count<=InkTrail.LIMIT);
                assertTrue(trail.from[0]>=earliest);
                earliest=trail.from[0];
                assertTrue(trail.born[0]>now-trail.duration);
                assertTrue(trail.born[trail.count-1]<=now+11L*trail.step);
                if(now<=trail.step)assertEquals(trail.step,trail.born[1]);
            }
            int end=text.length();
            trail.append(text.append('雨'),end,2000);
            assertEquals(1,trail.count);
            assertEquals(end,trail.from[0]);
            assertEquals(2000,trail.born[0]);
        }
    }

    @Test public void combiningCharactersAndJoinedEmojiStayInOneStyleRun(){
        for(String cluster:new String[]{"🌊","🧑🏽‍🚀","e\u0301","✈️","🇨🇳","\r\n"}){
            for(int cut=0;cut<=cluster.length();cut++){
                InkTrail trail=new InkTrail(ThemePalette.CURRENT);
                if(cut>0)trail.append(cluster.substring(0,cut),0,0);
                trail.append(cluster+"风",cut,100);
                assertEquals(cluster+" cut "+cut,2,trail.count);
                assertEquals(0,trail.from[0]);
                assertEquals(cluster,cluster.length(),trail.from[1]);
            }
        }
        InkTrail flags=new InkTrail(ThemePalette.CURRENT);
        flags.append("🇨🇳",0,0);
        flags.append("🇨🇳🇯🇵",4,50);
        assertEquals(4,flags.from[1]);
    }

    @Test public void aPauseOrMultiplePacketCutsCannotSplitAGlyph(){
        String value="海🧑🏽‍🚀🇨🇳🇯🇵风";
        for(int interval:new int[]{0,40,350}){
            InkTrail trail=new InkTrail(ThemePalette.EMBER);
            for(int cut=1;cut<=value.length();cut++){
                String part=value.substring(0,cut);
                trail.append(part,cut-1,cut*interval);
                if(!Character.isHighSurrogate(part.charAt(cut-1))){
                    int p=0;
                    for(int i=0;i<trail.count;i++){
                        while(p<trail.from[i])p=ReplyPace.cluster(part,p,true);
                        assertEquals("interval "+interval+" cut "+cut,p,trail.from[i]);
                    }
                }
                if(trail.firstLive(cut*interval+interval)==trail.count)trail.clear();
            }
        }
        InkTrail next=new InkTrail(ThemePalette.CURRENT);
        next.append("🇨🇳🇯🇵风",4,500);
        assertEquals(4,next.from[0]);
    }

    @Test public void changingSelectableBufferKeepsItsAgeAndClearingEndsTheTurn(){
        InkTrail trail=new InkTrail(ThemePalette.EMBER);
        trail.append("灯塔",0,0);
        trail.append("灯塔",2,70);
        assertEquals(2,trail.count);
        assertEquals(0,trail.born[0]);
        trail.clear();
        assertEquals(0,trail.count);
        trail.append("新",0,85);
        assertEquals(1,trail.count);
        assertEquals(85,trail.born[0]);
    }
}

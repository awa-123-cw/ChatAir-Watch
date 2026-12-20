package info.flyun.chatair.watch;

import java.util.Arrays;

import org.junit.Test;
import static org.junit.Assert.*;

public class ChatNavigationTest {
    @Test public void aliasesAndUnicodeFitTheWatch() {
        assertEquals("两 行 问题", ChatNavigation.title("　两  行\n\t问题  "));
        assertEquals("",ChatNavigation.title(" \t　"));
        StringBuilder raw=new StringBuilder();
        for(int i=0;i<43;i++)raw.append("🎸");
        String title=ChatNavigation.title(raw.toString());
        assertEquals(40,title.codePointCount(0,title.length()));
        assertTrue(title.endsWith("🎸"));
    }
    @Test public void rotationAccumulatesSmallEventsAndReverses(){
        ChatNavigation nav=new ChatNavigation();
        assertEquals(0,nav.steps(.4,0,1,false,false));
        assertEquals(1,nav.steps(.6,10,1,false,false));
        assertEquals(0,nav.steps(.7,20,1,false,false));
        assertEquals(0,nav.steps(-.4,30,1,false,false));
        assertEquals(-1,nav.steps(-.6,40,1,false,false));
        assertEquals(-1,nav.steps(1,50,1,true,false));
        assertEquals(1,nav.steps(-1,60,2,true,true));
        assertEquals(0,nav.steps(Double.NaN,70,1,false,false));
    }
    @Test public void switcherRespectsBoundariesAndPaging(){
        assertEquals(0,ChatNavigation.move(0,20,-2));
        assertEquals(19,ChatNavigation.move(18,20,3));
        assertEquals(12,ChatNavigation.page(23,12));
        assertEquals(24,ChatNavigation.page(24,12));
        assertEquals(0,ChatNavigation.page(-1,12));
    }
    @Test public void gesturesExpireAndDoNotSkipOnOneTick(){
        ChatNavigation nav=new ChatNavigation();
        assertEquals(0,nav.steps(.75,0,1,false,false));
        assertEquals(0,nav.steps(.25,710,1,false,false));
        assertEquals(1,nav.steps(1,1600,2,false,false));
        assertEquals(-1,nav.steps(-1,1610,0,false,false));
        assertEquals(-3,nav.steps(-10000,1700,1,false,false));
    }
    @Test public void unclosedDelimitersCannotConsumeNextSpeaker(){
        WatchStore.Turn first=new WatchStore.Turn("物理","价格 $5","one");
        first.body="动能 $E_k=5$";
        WatchStore.Turn second=new WatchStore.Turn("物理","水是什么？","one");
        second.body="\\ce{H2O}";
        second.partial=true;
        FormulaText text=new FormulaText(Arrays.asList(first,second),7);
        assertEquals(2,text.formulaCount);
        assertTrue(text.plain().contains("价格 $5"));
        assertTrue(text.plain().contains("我 · 第 8 轮"));
        assertTrue(text.plain().contains("ChatAir · 部分回答"));
        assertTrue(text.plain().endsWith("H₂O"));
    }
}

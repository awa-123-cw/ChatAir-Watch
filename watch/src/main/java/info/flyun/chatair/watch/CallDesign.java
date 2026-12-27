package info.flyun.chatair.watch;

import android.content.SharedPreferences;

/** A pair of independently stored choices for one theme. Indices stay stable across translations. */
final class CallDesign {
    private static final CallDesign[] ALL={
        new CallDesign(ThemePalette.CURRENT,
                new String[]{"声律","旋轨","脉冲","静潮"},
                new String[]{"银环随声起伏","银环交错旋转","声波层层扩散","银线轻柔漂移"},
                new String[]{"归轨","锁弹","光切"},
                new String[]{"银环归位，声柱升起","收紧后弹开","银光扫过环面"},
                new int[]{720,630,790},.86f),
        new CallDesign(ThemePalette.PORCELAIN,
                new String[]{"舒瓣","墨染","轻旋","凝晶"},
                new String[]{"花瓣随声开合","深浅两层墨瓣","花冠迎风旋转","六棱冰晶闪烁"},
                new String[]{"花绽","散霜","染墨"},
                new String[]{"花瓣依次舒展","霜点向外飘散","墨色从花心晕开"},
                new int[]{920,860,980},.90f),
        new CallDesign(ThemePalette.ULTRAVIOLET,
                new String[]{"暴电","扫频","重轰","漫闪"},
                new String[]{"闪电随节拍跳动","电波向两侧发射","爆炸网点随声震动","双侧电弧交替亮起"},
                new String[]{"通电","拍台","炸频"},
                new String[]{"电火花点亮闪电","重墨贴纸弹落","横向电波炸开"},
                new int[]{550,490,620},.87f),
        new CallDesign(ThemePalette.EMBER,
                new String[]{"燃瞳","星蚀","触涌","熔息"},
                new String[]{"瞳孔随声收放","星盘与月牙逆转","铜爪随声探出回卷","炉甲随声开合透火"},
                new String[]{"睁瞳","咬合","熔启"},
                new String[]{"铜质眼睑缓缓开启","齿轮对转锁定","熔金引燃八瓣铜闸"},
                new int[]{940,850,1080},.91f)
    };
    final int theme;
    final String[] looks,lookNotes,entries,entryNotes;
    final String lookKey,entryKey;
    private final int[] durations;
    private final float waitingScale;

    private CallDesign(int id,String[] looks,String[] lookNotes,String[] entries,String[] entryNotes,
                       int[] durations,float waitingScale){
        theme=id;
        this.looks=looks;this.lookNotes=lookNotes;
        this.entries=entries;this.entryNotes=entryNotes;
        this.durations=durations;this.waitingScale=waitingScale;
        lookKey="call.look."+id;entryKey="call.entry."+id;
    }

    static CallDesign forTheme(int theme){return ALL[ThemePalette.get(theme).id];}
    static CallDesign active(){return forTheme(ThemePalette.active.id);}
    private static int valid(int index,int size){return index>=0 && index<size?index:0;}
    int look(int index){return valid(index,looks.length);}
    int entry(int index){return valid(index,entries.length);}
    // Seed from the old choices until the owner of this theme makes a selection.
    int look(SharedPreferences prefs){return look(prefs.getInt(lookKey,prefs.getInt("orbLook",0)));}
    int entry(SharedPreferences prefs){return entry(prefs.getInt(entryKey,prefs.getInt("orbit",0)));}
    String summary(SharedPreferences prefs){return looks[look(prefs)]+" · "+entries[entry(prefs)];}
    int duration(int entry){return durations[entry(entry)];}

    float scale(float progress){
        float p=Orbit.smooth(progress,0,.9f);
        return waitingScale+(1-waitingScale)*p;
    }
}

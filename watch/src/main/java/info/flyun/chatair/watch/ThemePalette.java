package info.flyun.chatair.watch;

/** Semantic color and motion tokens for complete watch-surface themes. */
final class ThemePalette {
    static final int CURRENT=0, PORCELAIN=1, ULTRAVIOLET=2, EMBER=3;
    static final String[] NAMES={"曜黑","初雪","荒原电台","熔金余烬"};
    static final ThemePalette[] ALL={
            new ThemePalette(CURRENT,0xff010205,0xfffafcff,0xffb2bac7,0xffffffff,0xffeeeeee,
                    0xff202020,0xff151515,0xff080808,0xff393939,0xff808080,0xff666666,
                    0xffff736e,0xff404040,0xffacacac,0xffffffff,0xff797979,0xff111111,
                    0xffffffff,0xffdddddd,0xff555555,0xff080808,0xfa000000,0x26ffffff,.12f,1f,1f),
            new ThemePalette(PORCELAIN,0xffeff4fa,0xff101924,0xff505e70,0xff070707,0xff282828,
                    0xffe9e9e9,0xffffffff,0xffffffff,0xffdedede,0xff8d8d8d,0xff616161,
                    0xffb02824,0xffbdbdbd,0xff434343,0xffffffff,0xff333333,0xff090909,
                    0xff767676,0xff303030,0xff181818,0xfff7f7f7,0xfaf7f7f7,0x26101010,.10f,.91f,1.06f),
            new ThemePalette(ULTRAVIOLET,0xff111417,0xfffff3d6,0xffdcc9ae,0xffffd236,0xffffe9c1,
                    0xff263035,0xff1d2326,0xff171711,0xff57351e,0xffffaa30,0xffeb6325,
                    0xffff7762,0xff654022,0xffff7724,0xfffff1bb,0xffffcb32,0xff211916,
                    0xfffff1a4,0xffffd022,0xffd14b17,0xff181611,0xfa151717,0x26ffe328,.18f,1.14f,.86f),
            new ThemePalette(EMBER,0xff110c0a,0xfffff3de,0xffcbb89d,0xfffaca7e,0xffffd49d,
                    0xff2a2018,0xff1d1712,0xff39200d,0xff422b19,0xffa37342,0xff79603e,
                    0xffff9b7d,0xff603a1b,0xffffa94e,0xfffff2d6,0xffe87039,0xff24150d,
                    0xffffcc76,0xffec863d,0xff703516,0xff19110c,0xf216100a,0x28ffb45f,.16f,.95f,1.08f)
    };
    static volatile ThemePalette active=ALL[CURRENT];

    final int id,background,ink,muted,accent,soft,panel,panel2,dark,selected,outline,track,rose;
    final int backdrop, waveA,waveLight,waveB,waveDark,orbLight,orbAccent,orbMid,orbDark,overlay,orbTint;
    final float breathe,answerSqueeze,motionScale;
    final String name;
    private ThemePalette(int id,int background,int ink,int muted,int accent,int soft,
                         int panel,int panel2,int dark,int selected,int outline,int track,int rose,
                         int backdrop,int waveA,int waveLight,int waveB,int waveDark,
                         int orbLight,int orbAccent,int orbMid,int orbDark,int overlay,int orbTint,
                         float breathe,float answerSqueeze,float motionScale){
        this.id=id;this.background=background;this.ink=ink;this.muted=muted;this.accent=accent;
        this.soft=soft;this.panel=panel;this.panel2=panel2;this.dark=dark;this.selected=selected;
        this.outline=outline;this.track=track;this.rose=rose;this.backdrop=backdrop;
        this.waveA=waveA;this.waveLight=waveLight;this.waveB=waveB;this.waveDark=waveDark;
        this.orbLight=orbLight;this.orbAccent=orbAccent;this.orbMid=orbMid;this.orbDark=orbDark;
        this.overlay=overlay;this.orbTint=orbTint;this.breathe=breathe;this.answerSqueeze=answerSqueeze;
        this.motionScale=motionScale;this.name=NAMES[id];
    }
    static ThemePalette get(int id){return ALL[id>=0&&id<ALL.length?id:CURRENT];}
}

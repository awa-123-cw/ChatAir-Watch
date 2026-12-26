package info.flyun.chatair.watch;

/** Semantic color and motion tokens for complete watch-surface themes. */
final class ThemePalette {
    static final int CURRENT=0, PORCELAIN=1, ULTRAVIOLET=2, EMBER=3;
    static final String[] NAMES={"深海流光","月白陶瓷","电光紫域","熔金余烬"};
    static final ThemePalette[] ALL={
            new ThemePalette(CURRENT,0xff07090e,0xfff6f8ff,0xffa5adbe,0xff6ceccb,0xffdce5f2,
                    0xff191e29,0xff121620,0xff08201c,0xff153632,0xff438994,0xff208390,
                    0xffffa4a5,0xff155164,0xff49c1da,0xffccfbff,0xff35bed1,0xff061b29,
                    0xff7ef1fa,0xff38cadf,0xff085068,0xff08121c,0xfa030c11,0x2677e7f3,.12f,1f,1f),
            new ThemePalette(PORCELAIN,0xffedf2f3,0xff12272e,0xff445c64,0xff006574,0xff355f67,
                    0xffdce7e9,0xfff8fbfb,0xffffffff,0xffc6e6e9,0xff38828b,0xff67a2a7,
                    0xffb94350,0xff94bfc3,0xff278f9b,0xfff5ffff,0xff147583,0xff123b49,
                    0xff3bb7c0,0xff167a86,0xff0b4b56,0xffedf2f3,0xf2eff8f9,0x26087f91,.10f,.91f,1.06f),
            new ThemePalette(ULTRAVIOLET,0xff0b0715,0xfff6f0ff,0xffb8a8cd,0xffff70df,0xffd2b9f1,
                    0xff21152d,0xff140e20,0xff2d0d3c,0xff331b42,0xff9b5bb8,0xff7a438e,
                    0xffff9bbd,0xff49205e,0xffa45cff,0xfff8e9ff,0xffe85cd2,0xff160c27,
                    0xffff8bdd,0xffa75cf5,0xff302057,0xff12081d,0xfa10091a,0x2aff70df,.18f,1.14f,.86f),
            new ThemePalette(EMBER,0xff120e0b,0xfffaf1e4,0xffc5ad91,0xffffb45f,0xffffd49d,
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

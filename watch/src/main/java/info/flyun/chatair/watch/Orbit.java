package info.flyun.chatair.watch;

/** Projection in units of the orb radius. The caller reuses one point for every strand. */
final class Orbit {
    static final int ARCS=0, RING=1, SPIRAL=2, DEFAULT=SPIRAL;
    static final String[] NAMES={"双弧合璧","环抱","螺旋星轨"};
    static final int ENTER=800, EXIT=620;
    static final float PI=(float)Math.PI;
    static int style(int selected){return selected>=0&&selected<NAMES.length?selected:DEFAULT;}
    static float smooth(float t,float a,float b){
        float v=Math.max(0,Math.min(1,(t-a)/(b-a)));return v*v*(3-2*v);
    }
    static float sin(float a){return (float)Math.sin(a);}
    static float cos(float a){return (float)Math.cos(a);}
    float x,y,z;
    float degrees(){return tilt*180/PI;}
    private int style;
    private float open,roll,spin,turn,tilt,cosTilt,sinTilt,depth;

    void set(int style,float t,float phase){
        this.style=style;
        open=smooth(t,.26f,.64f);
        roll=smooth(t,.27f,.855f);
        spin=smooth(t,.32f,.94f);
        turn=spin*2.72f+(.12f+.45f*sin(phase*.58f))*smooth(t,.68f,1);
        tilt=style==ARCS?-.86f*roll:style==RING?1.02f*roll:-1.28f*roll;
        cosTilt=cos(tilt);sinTilt=sin(tilt);
        depth=smooth(t,.40f,.76f);
    }

    /** u goes from -1 to 1 along the ribbon, k across its width. z>0 faces the viewer. */
    void at(float u,int strand,float k){
        float sign=strand==0?1:-1;
        float tx,ty;
        if(style==RING){
            // Bend a straight band through an arc of increasing angle. Its ends kiss at pi.
            float theta=PI*open;
            float scale=(1+open*open*open*(PI-1))/Math.max(.0001f,theta);
            tx=theta<.0001f?u:sin(u*theta)*scale;
            float bend=theta<.0001f?0:(cos(u*theta)-.5f*(1+cos(theta)))*scale;
            float angle=sign*(.14f+.62f*depth)+turn*.19f+k*.27f*depth;
            ty=bend*cos(angle);z=bend*sin(angle);
        }else{
            float latitude=u*PI*.5f;
            float chord=cos(latitude);
            tx=u+(sin(latitude)-u)*open;
            float angle=style==ARCS ? turn*.43f+depth*(k*.46f+u*.68f)
                    : (u*5.35f+.45f+k*.53f)*roll+turn-1.08f;
            float arc=sign*open*chord;
            ty=arc*cos(angle);
            z=arc*sin(angle);
        }
        x=tx*cosTilt-ty*sinTilt;
        y=tx*sinTilt+ty*cosTilt;
    }
}

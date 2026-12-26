package info.flyun.chatair.watch;

import android.graphics.*;
import static info.flyun.chatair.watch.Orbit.*;

/** Parametric voice marks in 100-unit radius coordinates. All paths, shaders and textures are reused. */
final class VoiceEmblem {
    static int entryMillis(){
        ThemePalette palette=ThemePalette.active;
        int base=palette.id==ThemePalette.ULTRAVIOLET?390:palette.id==ThemePalette.EMBER?610:520;
        return Math.round(base*palette.motionScale);
    }
    final int theme;
    private final int look,style;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path face=new Path(),accent=new Path(),details=new Path();
    private final Shader finish,core,gloss;
    private final int ink;
    private final Path motif=new Path(),line=new Path();
    private static final Path STAR=makeStar();
    private float opacity,touch;
    VoiceEmblem(WatchUi ui,int look,int style){
        ThemePalette palette=ThemePalette.active;
        this.look=look;this.style=style;theme=palette.id;ink=palette.accent;
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        switch(theme){
            case ThemePalette.CURRENT:
                finish=new SweepGradient(0,0,new int[]{0xff7691af,0xffe2f2ff,0xffffffff,0xff577595,
                        0xff21334b,0xffbdd9ff,0xffffffff,0xff617c9a,0xff7691af},
                        new float[]{0,.09f,.17f,.28f,.43f,.54f,.60f,.79f,1});
                core=new RadialGradient(0,0,109,new int[]{0x00172338,0x3f243955,0x715984bd,0x004875b7},
                        new float[]{0,.47f,.76f,1},Shader.TileMode.CLAMP);
                gloss=new RadialGradient(-24,-38,109,new int[]{0x434b6d94,0x101f385a,0x72203043,0x0674aaed},
                        new float[]{0,.51f,.92f,1},Shader.TileMode.CLAMP);
                break;
            case ThemePalette.PORCELAIN:
                // A cupped petal with a broad milky edge. Transform this same
                // outline ten times, retaining continuous curvature at the tip.
                face.moveTo(0,8);
                face.cubicTo(-18,-8,-31,-73,-9,-86);
                face.cubicTo(13,-98,31,-53,0,8);
                face.close();
                // A single hairline on the inside of the cupped edge.
                accent.moveTo(-2,-14);accent.cubicTo(-14,-39,-18,-68,-9,-79);
                // A faceted ice spear. The other looks use the softer petal.
                motif.moveTo(0,2);motif.lineTo(-19,-58);motif.lineTo(0,-93);
                motif.lineTo(19,-58);motif.close();
                finish=new LinearGradient(-23,-59,17,-48,new int[]{0xfffcffff,0xff9db6d1,0xff455c78,
                        0xff17283e,0xff90aecb},new float[]{0,.18f,.42f,.81f,1},Shader.TileMode.CLAMP);
                core=new RadialGradient(-5,-7,25,new int[]{0xffffffff,0xffe2eefc,0xff7085a4},
                        null,Shader.TileMode.CLAMP);
                gloss=new LinearGradient(0,-93,0,-4,new int[]{0xffedf8ff,0x008fb4e1,0x171d3654,
                        0xdcf9fdff},new float[]{0,.37f,.55f,1},Shader.TileMode.CLAMP);
                break;
            case ThemePalette.ULTRAVIOLET:
                finish=new LinearGradient(0,-77,20,72,new int[]{0xfffff4a5,0xffffe12c,0xffff8c16},null,Shader.TileMode.CLAMP);
                core=new LinearGradient(-32,-60,43,74,0xffff871b,0xffd43610,Shader.TileMode.CLAMP);
                gloss=new LinearGradient(-13,-24,9,20,new int[]{0x00fffddb,0xfffffff2,0x00ffffff},
                        null,Shader.TileMode.CLAMP);
                face.moveTo(6,-86);face.lineTo(51,-83);face.lineTo(12,-19);face.lineTo(53,-24);
                face.lineTo(-31,86);face.lineTo(-8,13);face.lineTo(-52,22);face.close();
                for(int i=0;i<24;i++){
                    float a=PI*i/12,r=i%2==0?91+6*sin(i*3.9f):55+10*cos(i*2);
                    if(i==0)accent.moveTo(r,0);else accent.lineTo(r*cos(a),r*sin(a));
                }
                accent.close();
                // Winged radio insignia behind the bolt.
                motif.moveTo(-103,-40);motif.lineTo(-46,-40);motif.lineTo(-25,-56);
                motif.lineTo(103,-56);motif.lineTo(86,-19);motif.lineTo(97,-19);
                motif.lineTo(68,27);motif.lineTo(38,27);motif.lineTo(25,43);
                motif.lineTo(-90,43);motif.lineTo(-72,8);motif.lineTo(-89,8);motif.close();
                for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++)if(i*i+j*j<22)
                    details.addCircle(i*11,j*11,2.3f+.35f*i,Path.Direction.CW);
                // Small inked discharge, kept clear of the main bolt's silhouette.
                line.moveTo(49,3);line.lineTo(68,-7);line.lineTo(64,4);
                line.lineTo(83,-6);line.lineTo(80,1);line.lineTo(103,-11);
                break;
            default:
                finish=new SweepGradient(0,0,new int[]{0xffb06d28,0xffffe6a6,0xff8e4418,0xffefac49,
                        0xfffff0b4,0xffac5315,0xfffdd08e,0xffb06d28},null);
                Bitmap iris=ui.illustration.iris;
                core=new BitmapShader(iris,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                Matrix map=new Matrix();
                map.setScale(100f/iris.getWidth(),100f/iris.getHeight());map.postTranslate(-50,-50);
                core.setLocalMatrix(map);
                gloss=new RadialGradient(0,0,104,new int[]{0x75ff7e21,0x92ff5214,0x38ff6900,0x00ff4e08},
                        new float[]{0,.46f,.72f,1},Shader.TileMode.CLAMP);
                motif.moveTo(0,-60);
                motif.cubicTo(-39,-65,-43,-99,-8,-95);
                motif.cubicTo(12,-92,4,-71,-9,-78);
                // Rays in two machined layers, rotating around the same axis.
                for(int i=0;i<24;i++){
                    float a=i*PI/12;
                    float r=i%2==0?97:84;
                    face.moveTo(59*cos(a-.105f),59*sin(a-.105f));
                    face.lineTo(r*cos(a),r*sin(a));
                    face.lineTo(59*cos(a+.105f),59*sin(a+.105f));face.close();
                    accent.moveTo(59*cos(a),59*sin(a));accent.lineTo(r*cos(a),r*sin(a));
                    accent.lineTo(59*cos(a+.105f),59*sin(a+.105f));accent.close();
                    details.moveTo(68*cos(a),68*sin(a));details.lineTo(81*cos(a),81*sin(a));
                }
        }
    }

    private Paint paint(int color,Shader shader,float stroke,int alpha){
        p.setShader(shader);p.setColor(color);p.setAlpha(Math.round(alpha*opacity));
        p.setStyle(stroke==0?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(stroke);return p;
    }
    private Paint fill(int color,float alpha){return paint(color,null,0,(int)alpha);}
    private Paint stroke(int color,float width,float alpha){return paint(color,null,width,(int)alpha);}
    private void arc(Canvas c,float radius,float from,float sweep,Paint pen){
        c.drawArc(-radius,-radius,radius,radius,from,sweep,false,pen);
    }
    private static Path makeStar(){
        Path s=new Path();
        s.moveTo(-10,0);s.lineTo(-2,-1.6f);s.lineTo(0,-13.6f);s.lineTo(2,-1.6f);
        s.lineTo(10,0);s.lineTo(2,1.6f);s.lineTo(0,13.6f);s.lineTo(-2,1.6f);s.close();
        return s;
    }
    private void star(Canvas c,float x,float y,float r,int color,float alpha){
        c.save();c.translate(x,y);c.scale(.1f*r,.1f*r);
        c.drawPath(STAR,fill(color,alpha));c.restore();
    }

    void draw(Canvas c,OrbFlow f,float reveal,float expansion,float press){
        draw(c,f,reveal,expansion,press,1);
    }
    void draw(Canvas c,OrbFlow f,float reveal,float expansion,float press,float visibility){
        // Only a home handoff folds the mark. Fading to a badge preserves its pose.
        opacity=visibility*reveal*(1-.38f*f.quiet);
        touch=press;
        int save=c.save();
        float open=smooth(expansion,0,1);
        switch(theme){
            case ThemePalette.CURRENT:silver(c,f,open,1-reveal);break;
            case ThemePalette.PORCELAIN:petals(c,f,open,1-reveal);break;
            case ThemePalette.ULTRAVIOLET:transmitter(c,f,open,1-reveal);break;
            default:orrery(c,f,open,1-reveal);
        }
        c.restoreToCount(save);
    }

    private void silver(Canvas c,OrbFlow f,float open,float fold){
        float t=f.phase,a=f.answer,level=f.energy,wait=1-open,burst=4*open*wait;
        float user=f.input*open,think=f.thinking*open;
        float hit=f.onset()*(user+a)+touch;
        // A pair of inclined silver bands cross a floating row of illuminated pins.
        if(style==1 && burst>0){
            float spring=sin(open*PI*2)*burst;
            c.scale(1-.13f*spring,1-.28f*spring);
        }
        c.drawCircle(0,0,109,paint(0,core,0,231));
        c.drawCircle(0,0,74+level*3+user*5,paint(0,gloss,0,230));
        c.save();
        float turn=style==0?-44*wait:style==2?46*burst:0;
        c.rotate((look==3?0:29*t)-105*fold+turn);
        for(int i=0;i<5;i++){
            float q=i*.84f+t*1.58f;
            float w=89-3*i+(6+6*f.swell)*sin(q),h=74+9*cos(q)-a*15;
            float angle=(i+1)*(31+fold*13),weight=12-i*2;
            if(look==1){
                angle=i*36+37*sin(t*.84f+i*.7f);
                w=92-2*i;h=33+12*sin(q)+level*16;weight=7-i*.85f;
            }else if(look==2){
                float beat=.5f+.5f*sin(3*t-i*.9f);
                w=h=89-i*10+beat*(5+8*level);weight=i%2==0?7:2;
            }else if(look==3){
                angle=13*sin(t+i*.3f);
                w=93-i*2;h=Math.max(7,44-7*i+(6+8*level)*sin(q));weight=5-i*.72f;
            }
            float side=i%2==0?1:-1;
            // Listen inward, answer outward. The glint overtakes the band on attacks.
            angle+=side*(think*14+user*(4+5*level)+hit*3);
            w*=1-.067f*think-.055f*user+.027f*hit;
            h*=1-.13f*think+user*(.04f+.06f*f.swell);
            float tilt=(i%2==0?1:-1)*(29+9*sin(t*1.6f+i*.2f));
            angle=tilt*wait+angle*open;
            w=w*open+(92-i*3)*wait;h=h*open+(54-i*3+6*cos(q))*wait;
            if(style==2)h*=1-.51f*burst;
            c.save();c.rotate(angle);
            c.drawOval(-w,-h,w,h,paint(0,finish,weight,i==0?252:172));
            c.drawOval(-w,-h,w,h,stroke(Color.WHITE,1.1f,164));
            if(i<2){
                float start=48*t+(i==0?0:180)+side*(27*user-36*a+11*hit);
                float light=i==0?1:wait+open*(user+a+think);
                if(light>.01f){
                    c.drawArc(-w,-h,w,h,start,19+20*level+12*hit,false,stroke(0xffd2ebff,4,190*light));
                    c.drawArc(-w,-h,w,h,start,7+11*hit,false,stroke(Color.WHITE,2.3f,255*light));
                }
            }
            c.restore();
        }
        c.restore();
        if(style==2 && burst>0){
            float x=(open-.5f)*159;
            c.drawOval(x-9*burst,-91,x+9*burst,91,stroke(0xffcae3ff,4,188*burst));
            c.drawLine(x,-78,x,78,stroke(Color.WHITE,2,255*burst));
        }
        for(int i=-2;i<=2;i++){
            int d=Math.abs(i);
            float rise=.5f+.5f*sin(t*4.2f-i*1.43f);
            float scan=.5f+.5f*sin(8*f.tide-1.21f*i);
            float lead=.5f+.5f*sin(5*t+(user-a)*d*1.65f);
            float edge=d*.5f;
            float delay=user*(1-edge)+a*edge;
            float voice=level+(f.swell-level)*delay*.76f;
            float h=3+(2-d)*(2.3f+4*voice)+rise*(2+4*voice)
                    +(user+a)*(3+voice*(7+7*lead))+a*(2+3*lead)+touch*7;
            float grow=style==0?smooth(open,d*.14f,.7f+d*.14f):open;
            if(look==2)h*=1.28f;
            if(look==3)h*=.53f;
            h=(h*(1-think)+.7f*scan*think)*grow+wait*rise*2;
            float x=i*(9+wait*3+user*2+think*1.7f),y=think*(3-7*scan);
            float r=2.4f+think*scan+user*.35f;
            c.drawRoundRect(x-r,y-h-r,x+r,y+h+r,r,r,fill(ink,245-wait*116*(1-rise)-think*128*(1-scan)));
        }
    }

    private void petals(Canvas c,OrbFlow f,float open,float fold){
        float t=f.phase,a=f.answer,level=f.energy,wait=1-open,burst=4*open*wait;
        float user=f.input*open,think=f.thinking*open;
        float heart=user*level+a*f.swell+touch;
        int n=look==3?6:10;
        c.rotate((look==2?46:12)*t+82*fold-41*wait+(style==1?45*burst:0)-7*user+8*think);
        for(int i=0;i<n;i++){
            float offset=i*2*PI/n,q=t*1.36f+offset;
            float glint=.5f+.5f*cos(5.4f*f.tide-offset);
            // Alternate cup and rim. The inner whorl lifts first as the voice returns.
            float lift=i%2==0?f.swell:level;
            float reach=85+8*cos(q)+4*lift*sin(3*q)-fold*25;
            float width=21+4*sin(q)+a*(4+4*lift);
            float tilt=8*sin(q)+a*(11+5*lift);
            if(look==1){
                if(i%2==1){reach*=.65f;tilt-=14;}
                width*=1.25f;
            }else if(look==2){
                width*=.7f;tilt=23+sin(q)*9+a*6;
            }else if(look==3){
                width=19+4*level;reach=88+3*sin(q)+lift*4;tilt=0;
            }
            reach*=1-think*(.17f-.08f*glint)+user*(i%2==0?.055f:-.095f)+a*lift*.055f;
            width*=1+.14f*user+.08f*think-.09f*touch;
            if(look!=3)tilt+=think*(17+4*glint)-user*(5+6*lift)+touch*8;
            float bloom=style==0?smooth(open,i*.038f,.65f+i*.038f):open;
            float bud=1-bloom;
            float length=(i%2==0?76:59)+4*sin(2*t+q);
            float twist=bud*(i%2==0?22:7)+tilt*bloom;
            c.save();c.rotate(360f*i/n+fold*8*i+twist);
            c.translate(-bud*4,-bud*6);
            c.scale((width*bloom+bud*25)/20,(length*bud+reach*bloom)/88);
            Path shape=look==3?motif:face;
            int base=Math.round((look==1 && i%2==1?250:218)*(1-think*.35f*(1-glint)));
            c.drawPath(shape,paint(0,finish,0,base));
            c.drawPath(shape,paint(0,gloss,0,170+(int)(60*sin(q))));
            if(look==1 || (style==2 && burst>0)){
                c.save();c.clipPath(shape);
                if(look==1)c.drawCircle(0,1,45+15*level,fill(0xff172538,92));
                if(style==2 && burst>0){
                    float edge=96*open;
                    c.drawCircle(0,1,edge,fill(0xff172538,164*burst));
                    c.drawCircle(0,1,edge,stroke(0xffe9faff,2,210*burst));
                }
                c.restore();
            }
            c.drawPath(shape,stroke(Color.WHITE,1.2f,165));
            if(look!=3){
                float edge=(user+a)*(.26f+.68f*lift)+think*glint+touch*.45f;
                if(edge>.015f)c.drawPath(accent,stroke(0xfff3fcff,1.5f,Math.min(222,205*edge)));
            }
            if(look==3 || bud>0){
                float shine=look==3?1:bud;
                c.drawLine(0,-8,0,-76,stroke(0xffeefaff,1.45f,167*shine));
                if(look==3){
                    c.drawLine(-16,-57,0,-40,stroke(0xffecfaff,2,205));
                    c.drawLine(16,-57,0,-40,stroke(0xffecfaff,2,205));
                    star(c,0,-82,6+4*sin(q),0xffeefbff,233);
                }
            }
            c.restore();
        }
        if(style==1 && burst>0)for(int i=0;i<12;i++){
            float q=i*PI/6+open*.43f,r=49+52*open+7*sin(7*i);
            star(c,r*cos(q),r*sin(q),3+i%3,0xff567089,220*burst);
        }
        float pearl=16+4*level+7*wait+4*user+3*heart+4*think;
        c.drawCircle(0,0,pearl,paint(0,core,0,255));
        c.drawCircle(0,0,5+5*a+heart*3,fill(ink,246*open*(1-think)));
        if(heart>.01f)c.drawCircle(-4,-3,1.8f,fill(Color.WHITE,Math.min(235,199*heart)));
        float starLight=wait+think;
        if(starLight>.001f){
            c.rotate(-18*t);
            star(c,0,0,12+2*sin(3*t),0xff2f4b6e,246*starLight);
            star(c,0,0,5,0xfff8ffff,250*starLight);
        }
    }

    private void bolt(Canvas c,float flash,float charge,float scan){
        c.save();c.translate(5,7);c.drawPath(face,stroke(0xff151416,12,255));c.restore();
        c.drawPath(face,stroke(0xff111110,11,255));c.drawPath(face,paint(0,finish,0,255));
        c.drawLine(6,-76,-38,7,stroke(0xfffff5da,3,245));
        if(flash<.32f || charge>.01f){
            c.save();c.clipPath(face);
            if(flash<.32f){
                c.save();c.translate(0,810*flash-129);
                c.drawRect(-60,-48,60,48,paint(0,gloss,0,Math.round(173*(1-charge))));c.restore();
            }
            if(charge>.01f){
                c.translate(0,134-268*scan);
                c.drawRect(-60,-48,60,48,paint(0,gloss,0,Math.round(245*charge)));
            }
            c.restore();
        }
    }

    private void transmitter(Canvas c,OrbFlow f,float open,float fold){
        float t=f.phase,a=f.answer,level=f.energy;
        float wait=1-open,burst=4*open*wait;
        float user=f.input*open,think=f.thinking*open;
        float hit=f.onset()*(user+a)+touch;
        float strike=style==1?burst:0,split=style==2?burst:0;
        c.rotate(-24*fold+3*sin(2*t)-18*strike);
        // Coil before the drop so the top of the bolt stays below the
        // subtitles, including the double burst of the heavy look.
        c.translate(0,(-11+11*sin(PI*open*3))*strike);
        c.scale(1+.04f*strike,1-.14f*strike);
        if(split>0){
            for(int i=0;i<7;i++){
                float x=(i%2==0?1:-1)*(57+46*open),y=19*(i-3);
                c.drawLine(x*.35f,y,x,y-5,stroke(0xff19140f,8,220*split));
                c.drawLine(x*.35f,y,x,y-5,stroke(0xfffff79c,3,235*split));
            }
        }
        c.save();
        float punch=(.92f+.062f*sin(t*3)+.12f*f.swell+.09f*a)*(.63f+.37f*open);
        if(look==1 || look==3)punch*=.78f;
        if(look==2){
            c.save();c.rotate(16);c.scale(1.12f,1.07f);
            c.drawPath(accent,stroke(0xff18130f,7,252));
            c.drawPath(accent,fill(0xffffbf14,255));
            c.scale(1.46f,1.46f);c.drawPath(details,fill(0xffab3913,209));c.restore();
            punch=.81f+.13f*f.swell+.06f*sin(t*5);
        }
        punch*=1-.16f*think-.085f*user;
        c.scale(punch+split*.28f+.09f*hit,punch-.2f*strike);
        c.rotate(16*a+9*sin(t)-44*wait-12*user+think*16);
        c.drawPath(accent,stroke(0xffffedbb,9,255));
        c.drawPath(accent,paint(0,core,0,255));
        c.drawPath(accent,stroke(0xff171511,5,255));
        c.drawPath(details,fill(0xff511a0a,201));
        c.restore();

        // The receiver opens on input. Sweep the two banks in opposite order
        // during tuning, then release them into the outgoing discharge.
        float tune=wait+think+user;
        if(tune>.01f){
            float alpha=opacity;opacity*=tune;
            c.save();c.scale(1-.29f*open+.24f*think+user*(.15f+.13f*level),
                    1-.38f*open+.12f*think+user*(.05f+.21f*f.swell));
            c.drawPath(motif,stroke(0xffffdf8b,10,254));
            c.drawPath(motif,fill(0xff19171a,255));
            c.drawPath(motif,stroke(0xff161215,5,255));
            for(int i=0;i<4;i++){
                float x=47+11*i;
                float step=sin(4*t-i*.86f);
                float scan=sin(9*f.tide-i*1.15f);
                float bars=smooth(4*level+.5f,i-.45f,i+.45f);
                float right=wait*smooth(step,-.48f,.24f)+user*bars+think*smooth(scan,-.4f,.7f);
                float left=wait*smooth(step,-.48f,.24f)+user*bars+think*smooth(-scan,-.4f,.7f);
                c.drawLine(x,-43,x-14,-18,stroke(0xffa43a1b,6,255));
                c.drawLine(-x,30,-x+14,5,stroke(0xffa43a1b,6,255));
                c.drawLine(x,-43,x-14,-18,stroke(0xfffff19a,6,255*right));
                c.drawLine(-x,30,-x+14,5,stroke(0xfffff19a,6,255*left));
            }
            c.drawLine(35,11,62,11,stroke(0xffff5a1c,7,255));
            c.drawLine(-67,-24,-43,-24,stroke(0xffff5a1c,7,255));
            c.restore();opacity=alpha;
        }
        if(look==1 && open>0){
            for(int i=0;i<3;i++){
                float r=68+15*i+3*sin(t*4-i)+a*level*6-user*6;
                float strength=open*(166+84*sin(4*t-i));
                for(int side=0;side<2;side++){
                    float angle=-26+side*180;
                    arc(c,r,angle,52,stroke(0xff19130e,12,255*open));
                    arc(c,r,angle,52,stroke(0xffffdd48,6,strength));
                }
            }
        }
        if(look==3 || (style==0 && burst>0)){
            float power=look==3?open:burst;
            float alpha=opacity;opacity*=power;
            for(int i=-1;i<=1;i+=2){
                float flash=.5f+.5f*i*sin(5*t);
                c.save();c.translate(i*(75+6*sin(5*t+i)),17*i);
                float size=.35f+.11f*flash+.045f*level;
                c.rotate(15*i);c.scale(size,size);
                c.drawPath(face,stroke(0xff16100c,16,255));
                c.drawPath(face,fill(0xffffa300,255));
                c.drawPath(face,fill(0xfffffcc0,255*flash));c.restore();
                star(c,62*i,-47*i,4+8*flash,0xfffff1bf,251);
            }
            opacity=alpha;
        }
        float spark=a*(.32f+.62f*level+.42f*hit)+touch*.76f;
        if(spark>.02f){
            // Two off-beat strokes emanate from the ink burst, not the entire dial.
            for(int side=-1;side<=1;side+=2){
                float kick=.5f+.5f*side*sin(t*5);
                c.save();c.rotate(side==1?0:180);
                c.translate(2+8*level,look==1?-42:look==3?36:-21);
                c.rotate(-8+12*kick);c.scale(.84f+.14f*level,1);
                float strength=Math.min(1,spark*(.56f+.67f*kick));
                c.drawPath(line,stroke(0xff17100e,9,255*strength));
                c.drawPath(line,stroke(0xfffff9ba,4.5f,255*strength));
                c.restore();
            }
        }
        c.translate(-32*fold,17*fold);
        float k=1-.14f*wait+.08f*burst-.095f*think-.046f*user+.045f*hit;
        c.rotate(user*(-5-3*level)+a*(3+4*hit));
        if(look==0){
            c.rotate(4*level*sin(6*t));k+=level*.035f;
        }
        c.scale(k,k);bolt(c,(t*.43f)%1,think,(f.tide*1.65f)%1);
        if(hit>.01f)c.drawPath(face,fill(0xfffffbd1,Math.min(160,124*hit)));
        if(split>0){
            for(int i=-1;i<=1;i+=2){
                float dx=i*(27+68*open);
                c.drawLine(dx,24*i,dx+42*i,24*i-5,stroke(0xff1e120b,9,226*split));
                c.drawLine(dx,24*i,dx+42*i,24*i-5,stroke(0xfffffdd3,4,255*split));
                c.drawLine(dx-36*i,-32*i,dx+14*i,-32*i-5,stroke(0xfffff3b6,5,243*split));
            }
        }
        if(style==0 && burst>0){
            c.drawPath(face,fill(0xfffff6bf,178*burst));
            star(c,27,-53,16*burst,Color.WHITE,245*burst);
            star(c,-17,34,10*burst,Color.WHITE,240*burst);
        }
    }

    private void orrery(Canvas c,OrbFlow f,float open,float fold){
        float t=f.phase,a=f.answer,level=f.energy,wait=1-open,burst=4*wait*open;
        float mesh=style==1?burst:0,heat=style==2?burst:0;
        float user=f.input*open,think=f.thinking*open;
        float hit=f.onset()*(user+a)+touch;
        // A gear advances one tooth with a short drive and a longer dwell.
        // Subtract the linear advance so crossing the tooth boundary is continuous.
        float tooth=(f.tide*2.12f)%1;
        float tick=think*8*(smooth(tooth,.02f,.42f)-tooth);
        c.drawCircle(0,0,104,paint(0,gloss,0,145+Math.round(66*level+39*a)));
        c.save();c.rotate(t*12-90*fold+68*mesh+tick+user*6-a*8);
        float reach=1+.039f*f.swell-.12f*wait-.075f*think;
        if(look==1 || look==2)reach-=.18f*open;
        c.scale(reach,reach);
        c.drawPath(face,paint(0,finish,0,254));
        c.drawPath(accent,fill(0xff4b1a08,104));
        c.rotate(7.5f-24*t-150*mesh-2*tick);
        c.drawPath(details,paint(0,finish,3.8f+3*wait+1.7f*a,218));
        if(hit>.02f)c.drawPath(details,stroke(0xffffefb2,2.8f,Math.min(250,216*hit)));
        c.restore();
        if(wait>0 || look==1){
            float metal=look==1?1:wait;
            c.save();c.rotate(-t*17+87*mesh);
            c.drawCircle(0,0,86,stroke(0xff391a0b,10,243*metal));
            c.drawCircle(0,0,86,paint(0,finish,6,(int)(252*metal)));
            for(int i=0;i<24;i++){
                c.rotate(15);
                c.drawLine(0,-88,0,-94,paint(0,finish,5,(int)(244*metal)));
                if(i%4==0)c.drawCircle(0,-86,2.6f,fill(0xffffedab,244*metal));
            }
            if(look==1){
                // Crescent eclipsing the counter-rotating calendar.
                arc(c,73,124,115,stroke(0xff341809,16,255));
                arc(c,73,130,103,paint(0,finish,11,250));
                star(c,72,0,11,0xffffe5a1,255);
                c.drawCircle(-68,0,7,fill(0xff2e140a,255));
                c.drawCircle(-68,0,5,fill(0xffff9b30,255));
            }
            c.restore();
        }
        if(look==2){
            for(int i=0;i<6;i++){
                c.save();c.rotate(i*60+t*6+6*sin(i*2+t)+think*9-a*7);
                float length=.93f+.06f*sin(t*2+i)+.07f*f.swell-.09f*think+.04f*a*level;
                c.scale(1,length);
                c.drawPath(motif,stroke(0xff2c1309,15,255));
                c.drawPath(motif,paint(0,finish,10,255));
                c.drawPath(motif,stroke(0xff823709,4,235));
                c.drawCircle(-9,-78,3,fill(0xffffdb82,248));
                c.restore();
            }
        }
        if(look==3 || heat>0){
            float fire=look==3?1:heat;
            c.save();c.rotate(t*16);
            for(int i=0;i<16;i++){
                c.rotate(22.5f);
                float l=81+12*sin(3*t+i*4)+level*9+4*a*f.swell-8*think;
                line.rewind();line.moveTo(-9,-55);
                line.quadTo(-18,-77,9,-l);line.quadTo(0,-74,9,-56);line.close();
                c.drawPath(line,fill(0xffed520e,237*fire));
                c.drawLine(-2,-62,1,-.86f*l,stroke(0xffffdf72,3.7f,255*fire));
            }
            c.restore();
        }
        c.drawCircle(0,0,58,paint(0,finish,4,245));
        float dial=3-128*mesh-tick*2+12*user-16*a+5*hit;
        for(int i=0;i<6;i++){
            float angle=60*i+dial;
            arc(c,51,angle,48,paint(0,finish,3,255));
            if(user+a+think>.01f){
                float wave=.5f+.5f*cos(f.tide*5-i*PI/3);
                float light=think*wave*wave+user*level+a*(.28f+.7f*level)*(.4f+.6f*wave);
                arc(c,54,angle,43,stroke(0xffffb239,3.8f,245*light));
                arc(c,54,angle+2,14,stroke(0xfffff1b3,2.5f,255*light));
            }
        }
        float focus=1+.043f*level+.13f*wait+.055f*user;
        c.scale(focus,focus);
        c.save();c.rotate(-9*user+14*a+think*(19+2*tick)+4*hit);
        c.drawCircle(0,0,46,paint(0,core,0,255));
        c.restore();
        c.drawCircle(0,0,45,stroke(0xff59200a,1.9f,212));
        // Hold eye contact during input. The pupil reacts before the outer dial.
        float gaze=(5*sin(t)+2*sin(2.4f*t))*(1-.88f*user-.56f*think);
        float y=2*cos(t*.76f)*(1-user)-think*3;
        float pupil=18+7*a-5*level+4*wait+1.5f*sin(2*t)-2*user-2*hit;
        float width=pupil*(1-.51f*think),height=pupil+5*think;
        c.drawOval(gaze-width,y-height,gaze+width,y+height,fill(0xff180b06,254));
        float dx=gaze*.4f;
        c.drawOval(dx-17,-18,dx-5,-10,fill(0xfffff7d8,198));
        c.drawCircle(dx-4,-16,2.1f,fill(0xfffff7d8,255));
        if(wait>0 || think>.02f || touch>.01f){
            // Copper shutters slide over the textured iris without squashing it.
            float lift=style==1?smooth(open,.21f,.93f):style==2?open*open:open;
            float slit=17+2*sin(t*2.4f);
            float gap=slit+(55-slit)*lift-lift*(24*think+touch*(38-22*think));
            c.save();
            line.rewind();line.addCircle(0,0,45,Path.Direction.CW);c.clipPath(line);
            c.rotate(-13*wait+22*mesh);
            for(int i=0;i<2;i++){
                c.rotate(180);
                line.rewind();line.moveTo(-51,-71);line.lineTo(-51,14-gap);
                line.quadTo(0,-gap-15,51,14-gap);line.lineTo(51,-71);line.close();
                c.drawPath(line,fill(0xff29160e,255));
                c.drawPath(line,paint(0,finish,6,255));
                c.drawPath(line,stroke(0xffffdd7e,1.6f,206));
                arc(c,gap+13,229,82,paint(0,finish,2,237));
                c.drawCircle(0,-gap-8,3,fill(0xffffb04d,243));
            }
            c.restore();
            if(heat>0)c.drawOval(-52,-4*heat,52,4*heat,fill(0xffffefa2,232*heat));
        }
    }

    /** Dedicated high-contrast marks for the space above the volume panel. */
    void badge(Canvas c,OrbFlow f,float reveal){
        opacity=reveal*(1-.38f*f.quiet);
        float t=f.phase,level=f.energy,think=f.thinking;
        int save=c.save();
        switch(theme){
            case ThemePalette.CURRENT:
                c.drawCircle(0,0,99,paint(0,core,0,230));
                c.drawCircle(0,0,78,paint(0,finish,15,255));
                arc(c,78,t*61,68,stroke(Color.WHITE,8,255));
                for(int i=-1;i<=1;i++){
                    float h=13+9*cos(t*4+i*2)+(i==0?12:0)+18*level+5*f.answer;
                    float y=-8*think*sin(8*f.tide-i*1.2f);
                    h*=1-.94f*think;
                    c.drawLine(i*23,y-h,i*23,y+h,stroke(ink,11,255));
                }
                break;
            case ThemePalette.PORCELAIN:
                c.rotate(17*t-8*f.input+10*f.answer);
                for(int i=0;i<5;i++){
                    c.rotate(72);c.save();
                    c.scale(1.54f+.27f*level,.96f+.07f*sin(i*2+t*2)+.09f*f.swell-.14f*think);
                    c.drawPath(face,paint(0,finish,0,254));c.drawPath(face,stroke(Color.WHITE,3,232));
                    c.restore();
                }
                c.drawCircle(0,0,17+5*level+3*think,fill(ink,253));
                star(c,0,0,13+5*level+3*think,Color.WHITE,245);
                break;
            case ThemePalette.ULTRAVIOLET:
                c.save();c.scale(.87f+.12f*level,.87f+.09f*f.swell);
                c.drawPath(motif,stroke(0xffffedb5,11,255));
                c.drawPath(motif,fill(0xff1c1616,255));
                for(int i=0;i<2;i++){
                    float x=67+16*i;
                    c.drawLine(x,-40,x-12,-14,stroke(0xffff8b21,9,255));
                    c.drawLine(-x,28,-x+12,2,stroke(0xffff8b21,9,255));
                }
                c.restore();
                c.rotate(-6*f.input+5*f.answer+6*level);
                c.scale(1,1-.14f*think+.045f*level);
                c.drawPath(face,stroke(0xff18120d,17,255));
                c.drawPath(face,paint(0,finish,0,255));
                star(c,23,-55,9+5*sin(4*t),Color.WHITE,252);
                break;
            default:
                c.drawCircle(0,0,87,fill(0xff291109,246));
                c.save();c.rotate(t*13);
                for(int i=0;i<12;i++){
                    c.rotate(30);c.drawLine(0,-70,0,-86,paint(0,finish,12,255));
                }
                c.drawCircle(0,0,67,paint(0,finish,11,255));c.restore();
                c.scale(1.23f,1.23f);
                c.drawCircle(0,0,46,paint(0,core,0,255));
                float pupil=22+5*f.answer-7*level-2*f.input;
                float width=pupil*(1-.54f*think);
                c.drawOval(-width,-pupil,width,pupil,fill(0xff130a05,255));
                c.drawCircle(-13,-14,6,fill(0xfffff7d8,252));
        }
        c.restoreToCount(save);
    }
}

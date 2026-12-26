package info.flyun.chatair.watch;

import android.graphics.*;
import static info.flyun.chatair.watch.Orbit.*;

/** Parametric voice marks in 100-unit radius coordinates. No bitmap or frame allocations. */
final class VoiceEmblem {
    static int entryMillis(){
        ThemePalette palette=ThemePalette.active;
        int base=palette.id==ThemePalette.ULTRAVIOLET?390:palette.id==ThemePalette.EMBER?610:520;
        return Math.round(base*palette.motionScale);
    }
    final int theme;
    private final int look,style;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt=new Path(),burst=new Path(),ray=new Path();
    private final Shader finish,core;
    private final int ink;
    private float opacity;
    VoiceEmblem(ThemePalette palette,int look,int style){
        this.look=look;this.style=style;theme=palette.id;ink=palette.accent;
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        switch(theme){
            case ThemePalette.CURRENT:
                finish=new SweepGradient(0,0,new int[]{0xffa7a7a7,0xffffffff,0xff484848,0xffeeeeee,0xff858585,0xffffffff,0xff282828,0xffa7a7a7},null);
                core=new RadialGradient(0,0,115,new int[]{0x00ffffff,0x06ffffff,0x42ffffff,0x00ffffff},new float[]{0,.4f,.73f,1},Shader.TileMode.CLAMP);break;
            case ThemePalette.PORCELAIN:
                finish=new LinearGradient(-34,-80,22,4,new int[]{0xff080808,0xff343434,0xffababab,0xff222222},null,Shader.TileMode.CLAMP);
                core=new RadialGradient(-4,-6,20,0xffffffff,0xffaaaaaa,Shader.TileMode.CLAMP);break;
            case ThemePalette.ULTRAVIOLET:
                finish=new LinearGradient(0,-77,20,72,new int[]{0xfffff1a5,0xffffda29,0xffffa428},null,Shader.TileMode.CLAMP);
                core=new LinearGradient(-32,-60,43,74,0xffffab1b,0xffd54117,Shader.TileMode.CLAMP);
                bolt.moveTo(6,-86);bolt.lineTo(51,-83);bolt.lineTo(12,-19);bolt.lineTo(53,-24);
                bolt.lineTo(-31,86);bolt.lineTo(-8,13);bolt.lineTo(-52,22);bolt.close();
                for(int i=0;i<24;i++){
                    float a=PI*i/12,r=i%2==0?91+6*sin(i*3.9f):55+10*cos(i*2);
                    if(i==0)burst.moveTo(r,0);else burst.lineTo(r*cos(a),r*sin(a));
                }
                burst.close();break;
            default:
                finish=new SweepGradient(0,0,new int[]{0xffcb8138,0xffffeac5,0xffaf6228,0xffffc064,0xff9e5223,0xffffd795,0xffcb8138},null);
                core=new RadialGradient(-12,-18,65,new int[]{0xfffff4c0,0xffffbf59,0xffec6e24,0xff752a0e},null,Shader.TileMode.CLAMP);
                ray.moveTo(-5,-59);ray.lineTo(0,-92);ray.lineTo(5,-59);ray.close();
        }
    }
    private Paint paint(int color,Shader shader,float stroke,int alpha){
        p.setShader(shader);p.setColor(color);p.setAlpha(Math.round(alpha*opacity));
        p.setStyle(stroke==0?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(stroke);return p;
    }
    void draw(Canvas c,OrbFlow f,float reveal,float expansion,float ripple){
        opacity=reveal*(1-.38f*f.quiet);
        float t=f.phase,a=f.answer,level=f.energy,fold=1-reveal;
        float open=sin(PI*expansion);
        int save=c.save();
        switch(theme){
            case ThemePalette.CURRENT:
                c.drawCircle(0,0,115,paint(0,core,0,235));
                c.rotate(33*t-105*fold);
                for(int i=0;i<5;i++){
                    float q=i*.84f+t*1.58f;
                    float w=89-3*i+(6+7*level)*sin(q),h=74+9*cos(q)-a*17;
                    c.rotate(31+fold*13);
                    c.drawOval(-w,-h,w,h,paint(0,finish,11-i*2,i==0?255:166));
                    c.drawOval(-w,-h,w,h,paint(Color.WHITE,null,1.1f,164));
                }
                for(int i=-2;i<=2;i++){
                    float h=3+(2-Math.abs(i))*(2+6*level)+a*(5+4*sin(t*5+i));
                    c.save();c.rotate(-33*t+105*fold-5*(31+fold*13));
                    c.drawLine(i*9,-h,i*9,h,paint(ink,null,4.5f,245));c.restore();
                }
                break;
            case ThemePalette.PORCELAIN:
                c.rotate(14*t+82*fold);
                for(int i=0;i<10;i++){
                    float q=t*1.36f+i*PI/5;
                    float reach=85+9*cos(q)+7*level*sin(3*q)-fold*25;
                    float width=21+5*sin(q)+a*9;
                    c.save();c.rotate(36*i+fold*8*i+9*sin(q)+a*14);
                    c.drawOval(-width,-reach,width,8,paint(0,finish,0,220));
                    c.drawOval(-width,-reach,width,8,paint(Color.WHITE,null,1.1f,180));c.restore();
                }
                c.drawCircle(0,0,18+5*level,paint(0,core,0,255));
                c.drawCircle(0,0,5+7*a,paint(ink,null,0,255));break;
            case ThemePalette.ULTRAVIOLET:
                c.rotate(-24*fold+3*sin(2*t));
                c.save();float punch=.92f+.075f*sin(t*3)+.14f*level+.12f*a;
                c.scale(punch,punch);c.rotate(16*a+9*sin(t));
                c.drawPath(burst,paint(0xffffe5af,null,7,255));c.drawPath(burst,paint(0,core,0,255));
                c.drawPath(burst,paint(0xff171511,null,3.5f,255));
                for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++)if(i*i+j*j<22)
                    c.drawCircle(i*11,j*11,1.75f+.26f*i,paint(0xff4e1e0e,null,0,170));
                c.restore();c.translate(-32*fold,17*fold);
                c.save();c.translate(5,6);c.drawPath(bolt,paint(0xff191411,null,10,255));c.restore();
                c.drawPath(bolt,paint(0xff111110,null,9,255));c.drawPath(bolt,paint(0,finish,0,255));
                c.drawLine(6,-76,-38,7,paint(0xfffff5da,null,3,245));break;
            default:
                c.rotate(t*14-90*fold);c.drawCircle(0,0,98,paint(0,finish,1.4f,210));
                for(int i=0;i<48;i++){
                    if(i%2==0){
                        c.save();float length=.94f+.065f*sin(t*2+i*PI/8)+level*.08f-a*.13f;
                        c.scale(1,length);c.drawPath(ray,paint(0,finish,0,245));c.restore();
                    }else c.drawLine(0,-69,0,-81,paint(0,finish,1.5f,200));
                    c.rotate(7.5f);
                }
                c.rotate(-32*t);c.drawCircle(0,0,57,paint(0,finish,4,250));
                for(int i=0;i<6;i++){c.drawArc(-49,-49,49,49,3,49,false,paint(0,finish,3,255));c.rotate(60);}
                c.drawCircle(0,0,41+4*level,paint(0,core,0,255));
                c.drawCircle(10+14*sin(t),-3,20+13*a,paint(0xff261509,null,0,242));break;
        }
        c.restoreToCount(save);
        if(look==LiveOrb.HALO || ripple>0)c.drawCircle(0,0,108+6*ripple,paint(ink,null,1.7f,172));
        if(look==LiveOrb.STARS){
            for(int i=0;i<14;i++){
                float q=t*.6f+PI*i/7,r=106+7*sin(q*3+t);
                c.drawCircle(r*cos(q),r*sin(q),1.8f+sin(q*4),paint(ink,null,0,207));
            }
        }
        if(look==LiveOrb.TIDE || open>.001f){
            int n=style==Orbit.RING?1:style==Orbit.ARCS?2:3;
            float strength=look==LiveOrb.TIDE?1:open;
            for(int i=0;i<n;i++){
                float r=100+i*4+5*sin(t+i);
                c.drawArc(-r,-r,r,r,360f*i/n+180*expansion+t*30,275f/n,false,paint(ink,null,2.4f,(int)(200*strength)));
            }
        }
    }
}

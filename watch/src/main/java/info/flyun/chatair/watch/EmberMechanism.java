package info.flyun.chatair.watch;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import static info.flyun.chatair.watch.Orbit.*;

/** Articulated brass fittings around the same 100-unit live iris as the other Ember looks. */
final class EmberMechanism {
    // Source rectangles are in twice-size atlas pixels. Local origins are the bearing centres.
    private static final Rect WELL=new Rect(0,0,400,400);
    private static final Rect ROOT=new Rect(404,0,572,148);
    private static final Rect TIP=new Rect(404,152,596,280);
    private static final Rect ARMOUR=new Rect(404,284,564,384);
    private static final RectF BED=new RectF(-100,-100,100,100);
    private static final RectF JOINT=new RectF(-24,-46,60,28);
    private static final RectF CLAW=new RectF(-20,-21,76,43);
    private static final RectF VALVE=new RectF(-40,-25,40,25);
    private final Bitmap atlas;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path blade=new Path(),seam=new Path();
    private final Shader brass=new LinearGradient(-12,-28,27,-18,
            new int[]{0xff180e09,0xff784321,0xffac723a,0xff513221,0xff19130f,0xff8d5427},
            new float[]{0,.18f,.30f,.47f,.74f,1},Shader.TileMode.CLAMP);
    private final Shader spark=new RadialGradient(0,0,1,
            new int[]{0xfffff4c5,0xffffac28,0x99ff4907,0x00ff3300},
            new float[]{0,.15f,.43f,1},Shader.TileMode.CLAMP);
    private float visibility;

    EmberMechanism(Bitmap atlas){
        this.atlas=atlas;
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    private Paint pen(int rgb,Shader texture,float width,float alpha){
        p.setShader(texture);
        p.setStyle(width==0?Paint.Style.FILL:Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(rgb);
        p.setAlpha(Math.round(255*visibility*Math.min(1,Math.max(0,alpha))));
        return p;
    }
    private void piece(Canvas c,Rect tile,RectF bounds){
        c.drawBitmap(atlas,tile,bounds,pen(0xffffffff,null,0,1));
    }
    private void glow(Canvas c,float x,float y,float radius,float power){
        if(power<.01f)return;
        int save=c.save();
        c.translate(x,y);c.scale(radius,radius);
        c.drawCircle(0,0,1,pen(0xffffffff,spark,0,power));
        c.restoreToCount(save);
    }

    void surround(Canvas c,int look,OrbFlow f,float open,float fold,float mesh,float hit,float opacity){
        visibility=opacity;
        int save=c.save();
        c.rotate(-70*fold+52*mesh);
        if(look==2)tentacles(c,f,open,hit);
        else bellows(c,f,open,hit);
        c.restoreToCount(save);
        // The bezel hides the inner ends of the arms as they coil behind the glass.
        c.drawCircle(0,0,59,pen(0xff1e100a,null,0,1));
        c.drawCircle(0,0,55,pen(0xff83421c,null,1.7f,.96f));
    }

    private void tentacles(Canvas c,OrbFlow f,float open,float hit){
        float user=f.input*open,think=f.thinking*open,voice=f.answer*open;
        float drive=hit*.6f+f.energy*.4f;
        // Three opposed pairs. The little hooks catch the echo behind the heavy arms.
        // Each forearm rotates around the bearing at (21,-28), never stretching the metal.
        c.rotate(-18+7*sin(f.tide)-8*user+14*voice+21*think);
        for(int i=0;i<6;i++){
            boolean small=i<3;
            float phase=f.phase*1.72f-i*2.0944f+(small?1.14f:0);
            float curl=.5f+.5f*sin(phase);
            float pull=.37f*user+.70f*drive+.26f*voice*cos(phase)-.65f*think;
            float reach=2+open*(2+4*curl+4*pull);
            int save=c.save();
            c.rotate(120*(i%3)+(small?-14:0)+4*cos(phase));
            c.translate(0,-49-reach);
            if(small)c.scale(-.71f,.77f);
            c.rotate(27-14*open+7*sin(phase)-8*pull);
            piece(c,ROOT,JOINT);
            c.translate(21,-28);
            c.rotate(19-7*open+12*sin(phase-.87f)+19*think-15*f.swell-11*voice);
            piece(c,TIP,CLAW);
            glow(c,0,0,9+3*drive,.18f+.65f*drive+.24f*voice);
            glow(c,36,26,8,(.14f+.55f*voice)*curl+.34f*hit);
            c.restoreToCount(save);
        }
    }

    private void bellows(Canvas c,OrbFlow f,float open,float hit){
        float think=f.thinking*open,reply=f.answer*open;
        float intake=f.input*open,breath=.5f+.5f*sin(f.tide*2.37f);
        float pressure=.48f*f.energy+.52f*f.swell;
        int save=c.save();
        // A turning crucible and eight sliding dampers. Closing them actually covers the hot metal.
        c.rotate(-f.phase*21-21*intake+12*reply);
        piece(c,WELL,BED);
        c.restoreToCount(save);
        c.rotate(22.5f+9*sin(f.tide*.87f)+9*intake-14*reply+9*think);
        for(int i=0;i<8;i++){
            float wave=.5f+.5f*cos(i*PI/4-f.phase*3);
            float stroke=open*(.18f+.20f*breath+.55f*pressure+.12f*hit
                    +.31f*reply*wave-.18f*think-.12f*intake);
            stroke=Math.max(0,Math.min(1,stroke));
            float r=70+16*stroke+(i%2==0?2:-2);
            glow(c,0,-66,20,.09f+.58f*stroke+.23f*hit);
            save=c.save();
            c.translate(0,-r);
            c.rotate((i%2==0?1:-1)*(5-12*stroke));
            piece(c,ARMOUR,VALVE);
            glow(c,0,-5,11,.18f+.68f*pressure+.36f*think*wave);
            c.restoreToCount(save);
            c.rotate(45);
        }
    }

    /** Wind the iris shut, run the ignition around the seal, then retract all eight leaves.
     * The gap and the spiral follow the raw animator clock, independent of the selected surround. */
    void ignite(Canvas c,float t,float phase,float opacity){
        if(t>=1)return;
        float charge=smooth(t,.02f,.34f);
        float release=smooth(t,.36f,.92f);
        float flash=smooth(t,.27f,.45f)*(1-smooth(t,.47f,.82f));
        float radius=(18+1.6f*sin(phase*2))*(1-charge)+2+47*release;
        visibility=opacity*(1-smooth(t,.84f,.96f));
        int save=c.save();
        c.rotate(15*charge-66*release+2*sin(phase));
        // The shared Bezier between neighbours keeps the aperture watertight at every angle.
        float x=-radius*.7071068f,y=x;
        float bend=18*(1-release);
        seam.rewind();
        seam.moveTo(0,-radius);
        seam.quadTo(-bend,-radius-(48-radius)*.52f,0,-49);
        blade.set(seam);
        blade.arcTo(-49,-49,49,49,-90,45,false);
        float mid=-radius-(48-radius)*.52f;
        blade.quadTo((-bend-mid)*.7071068f,(mid-bend)*.7071068f,-x,y);
        blade.lineTo(0,-radius);
        blade.close();
        for(int i=0;i<8;i++){
            c.drawPath(blade,pen(0xffffffff,brass,0,1));
            c.drawPath(blade,pen(0xff2c170d,null,1.55f,1));
            c.rotate(45);
        }
        float rim=1-smooth(release,.56f,.89f);
        c.drawCircle(0,0,42,pen(0xff21140e,null,4,rim));
        c.drawCircle(0,0,44,pen(0xffffcc79,null,1.1f,rim));
        c.drawCircle(0,0,39,pen(0xffefad5e,null,.9f,rim));
        for(int i=0;i<8;i++){
            float light=smooth(t,.025f+i*.037f,.11f+i*.037f)*(1-release);
            c.drawCircle(13,-36,3.2f,pen(0xff231408,null,0,rim));
            c.drawCircle(13,-36,2,pen(0xfff4c479,null,0,rim));
            c.drawCircle(13,-36,1,pen(0xff572411,null,0,rim));
            c.drawPath(seam,pen(0xffdda665,null,1.25f,.73f));
            if(light>.01f){
                c.drawPath(seam,pen(0xffe35b12,null,4,light*.65f));
                c.drawPath(seam,pen(0xffffe094,null,1.65f,light));
            }
            glow(c,0,-48,6+8*light,light);
            c.rotate(45);
        }
        c.drawCircle(0,0,radius,pen(0xfff6b054,null,2.2f,.95f));
        glow(c,0,0,34,flash);
        c.restoreToCount(save);
    }
}

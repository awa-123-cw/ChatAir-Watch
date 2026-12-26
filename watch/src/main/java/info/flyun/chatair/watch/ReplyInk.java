package info.flyun.chatair.watch;

import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.text.NoCopySpan;
import android.text.Spannable;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;
import android.view.View;
import android.widget.TextView;

/** Draw-only animation over the newest part of one assistant row. No layout or bitmap per frame. */
final class ReplyInk implements UpdateAppearance,NoCopySpan,Runnable,View.OnAttachStateChangeListener {
    private static final int FLAGS=Spannable.SPAN_EXCLUSIVE_EXCLUSIVE;
    private final MainActivity ui;
    final TextView view;
    private final int theme=ThemePalette.active.id;
    private final InkTrail trail=new InkTrail(theme);
    private final Drop[] drops=new Drop[InkTrail.LIMIT];
    private Spannable buffer;
    private int first,limit;
    private boolean posted;
    private long updated;
    private Shader[] plates;

    ReplyInk(MainActivity ui,TextView view){
        this.ui=ui;this.view=view;
    }

    private boolean enabled(){
        return ui.waveEnabled && view.isShown() && view.getWindowVisibility()==View.VISIBLE
                && !view.hasSelection() && theme==ThemePalette.active.id;
    }

    void append(int start){
        CharSequence value=view.getText();
        if(!enabled() || !(value instanceof Spannable) || start>value.length()){finish();return;}
        if(value==buffer && start==value.length())return;
        long now=SystemClock.uptimeMillis();
        if(start<value.length())updated=now;
        trail.append(value,start,now);
        if(trail.count==0){finish();return;}
        // Formatting and enabling native selection can replace the Spannable.
        // Move the original birth times to it, without replaying the prefix.
        if(buffer==null)view.addOnAttachStateChangeListener(this);
        else if(buffer!=value)unbind();
        buffer=(Spannable)value;
        for(int i=trail.count;i<limit;i++)buffer.removeSpan(drops[i]);
        first=0;limit=trail.count;
        for(int i=0;i<limit;i++){
            Drop drop=drops[i];
            if(drop==null)drops[i]=drop=new Drop();
            int from=trail.from[i],to=i+1<limit?trail.from[i+1]:trail.end;
            drop.weight=.87f+.04f*((from*5+value.charAt(from))&7);
            if(buffer.getSpanStart(drop)!=from || buffer.getSpanEnd(drop)!=to)
                buffer.setSpan(drop,from,to,FLAGS);
        }
        frame(now,true);
    }

    @Override public void run(){
        posted=false;
        frame(SystemClock.uptimeMillis(),true);
    }

    private void frame(long now,boolean play){
        if(buffer==null)return;
        int live=trail.firstLive(now);
        if(!enabled() || view.getText()!=buffer || live>=limit){finish();return;}
        while(first<live)buffer.removeSpan(drops[first++]);
        for(int i=first;i<limit;i++)drops[i].age=(now-trail.born[i])/(float)trail.duration;
        // A hardware TextView caches DynamicLayout blocks. An UpdateAppearance
        // notification dirties just the affected blocks even between two deltas.
        buffer.removeSpan(this);
        buffer.setSpan(this,trail.from[first],trail.end,FLAGS);
        if(play && !posted){posted=true;view.postOnAnimationDelayed(this,12);}
    }

    /** Freeze the actual row for a deterministic preview, measured from its last packet. */
    static void sample(TextView view,long elapsedMillis){
        if(!(view.getText() instanceof Spannable))return;
        Spannable text=(Spannable)view.getText();
        for(ReplyInk ink:text.getSpans(0,text.length(),ReplyInk.class)){
            view.removeCallbacks(ink);ink.posted=false;
            ink.frame(ink.updated+elapsedMillis,false);
        }
    }

    private void unbind(){
        for(int i=first;i<limit;i++)buffer.removeSpan(drops[i]);
        buffer.removeSpan(this);buffer=null;
        first=limit=0;
    }

    void finish(){
        if(posted){view.removeCallbacks(this);posted=false;}
        if(buffer!=null){unbind();view.removeOnAttachStateChangeListener(this);}
        trail.clear();
    }

    @Override public void onViewAttachedToWindow(View v){}
    @Override public void onViewDetachedFromWindow(View v){finish();}

    private static float ease(float t,float lo,float hi){
        float x=Math.max(0,Math.min(1,(t-lo)/(hi-lo)));
        return x*x*(3-2*x);
    }
    private static int blend(int a,int b,float k){
        int r=a>>16&255,g=a>>8&255,v=a&255;
        return 0xff000000 | Math.round(r+((b>>16&255)-r)*k)<<16
                | Math.round(g+((b>>8&255)-g)*k)<<8 | Math.round(v+((b&255)-v)*k);
    }
    private static int tint(int rgb,float opacity){
        return rgb&0xffffff | Math.round(opacity*255)<<24;
    }

    // The two illustrated call scenes have a dark legibility shadow. Restore it
    // gradually as the coloured plate registers or the metal cools.
    private void shadow(TextPaint p,float radius,float dx,float dy,int pigment,float opacity,float fade){
        if(view.getShadowRadius()>0){
            radius+=(view.getShadowRadius()-radius)*fade;
            dx+=(view.getShadowDx()-dx)*fade;
            dy+=(view.getShadowDy()-dy)*fade;
            pigment=blend(pigment,view.getShadowColor(),fade);
            opacity+=(view.getShadowColor()>>>24)/255f*fade;
        }
        p.setShadowLayer(radius,dx,dy,tint(pigment,opacity));
    }

    // Reusable print screens and narrow diagonal glints. All coordinates use
    // the TextView's paint so wrapping, font scale and the baseline stay native.
    private Shader plate(int base,float em,float cool,boolean comic){
        if(plates==null)plates=new Shader[8];
        int stage=Math.min(7,Math.round(cool*8));
        if(plates[stage]==null){
            float phase=stage/8f;
            int high=blend(comic?0xffffe032:0xffffef9e,base,phase);
            int low=blend(comic?0xffbd3d1e:0xffff7e24,base,phase);
            if(comic){
                plates[stage]=new LinearGradient(0,0,0,Math.max(3,em*.23f),
                        new int[]{high,high,low,tint(low,.26f+.74f*phase)},
                        new float[]{0,.52f,.66f,1},Shader.TileMode.REPEAT);
            }else{
                plates[stage]=new LinearGradient(0,0,em*.65f,em*.23f,
                        new int[]{low,high,0xfffffff3,high,low},
                        new float[]{0,.33f,.44f,.55f,1},Shader.TileMode.REPEAT);
            }
        }
        return plates[stage];
    }

    /** CharacterStyle leaves measuring, shaping, line breaks and selection to TextView. */
    private final class Drop extends CharacterStyle implements NoCopySpan {
        float age,weight;
        @Override public void updateDrawState(TextPaint p){
            float t=age;
            if(t<0){p.clearShadowLayer();p.setAlpha(0);return;}
            if(t>=.98f)return;
            int base=p.getColor(),alpha=p.getAlpha();
            float em=p.getTextSize(),wet=1-ease(t,.23f,.98f);
            if(theme==ThemePalette.ULTRAVIOLET){
                // A misregistered orange plate catches up with the yellow screen.
                float slip=1-ease(t,.08f,.72f),cool=ease(t,.18f,.78f);
                if(cool<1)p.setShader(plate(base,em,cool,true));
                p.setAlpha(Math.round(alpha*(.24f+.76f*ease(t,0,.38f))));
                if(slip>0)shadow(p,em*.034f,-em*.18f*slip,em*.04f*slip,0xffff5620,.92f*slip,1-slip);
                return;
            }
            boolean hot=theme==ThemePalette.EMBER,snow=theme==ThemePalette.PORCELAIN;
            float bloom=ease(t,0,.32f)*wet;
            float width=em*weight*(hot?.053f:.071f)*(.4f*wet+.6f*bloom);
            if(width>.08f){
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(width);
            }
            if(hot){
                float cool=ease(t,.12f,.76f);
                if(cool<1)p.setShader(plate(base,em,cool,false));
                p.setAlpha(Math.round(alpha*(.18f+.82f*ease(t,0,.35f))));
                shadow(p,em*(.11f*wet+.09f*bloom),0,em*.048f*wet,0xffff761e,.95f*wet,1-wet);
            }else{
                // A text shadow works on both HWUI and software canvases. Bleed
                // expands first, then the solid core overtakes the soft perimeter.
                int pigment=snow?0xff2b425d:0xffffeed1;
                p.setColor(blend(pigment,base,ease(t,.18f,.9f)));
                p.setAlpha(Math.round(alpha*(.07f+.93f*ease(t,0,.76f))));
                p.setShadowLayer(em*weight*(.12f*wet+.115f*bloom),0,0,
                        tint(pigment,(snow?.48f:.38f)*wet+.48f*bloom));
            }
        }
    }
}

package info.flyun.chatair.watch;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Single canvas from request to result. No timer survives the job or a hidden window. */
final class ArtFrame extends View {
    private final MainActivity ui;
    private final RectF area=new RectF();
    private final Path clip=new Path(),star=new Path();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix=new Matrix();
    private final Shader base=new LinearGradient(0,0,1,1,new int[]{
            0xff303136,0xff56575b,0xff38393e,0xff27292d},null,Shader.TileMode.CLAMP);
    private final Shader haze=new RadialGradient(0,0,1,0xabe2e3e6,0x00afb2b8,Shader.TileMode.CLAMP);
    private final Shader gloss=new LinearGradient(-1,0,1,-.24f,new int[]{
            0x00e5e5e7,0x14f6f7f8,0x5fffffff,0x14f6f7f8,0x00e5e5e7},null,Shader.TileMode.CLAMP);
    private final Runnable pulse=this::invalidate;
    private final Rect visible=new Rect();
    private float ratio;
    private Bitmap result;
    private boolean pending=true;
    private long reveal;
    ArtFrame(MainActivity ui,int w,int h){
        super(ui);this.ui=ui;ratio=w/(float)h;
        setContentDescription("画布，等待图像返回");
        star.moveTo(0,-1);
        star.cubicTo(.09f,-.2f,.25f,-.09f,1,0);
        star.cubicTo(.25f,.09f,.09f,.2f,0,1);
        star.cubicTo(-.09f,.2f,-.25f,.09f,-1,0);
        star.cubicTo(-.25f,-.09f,-.09f,-.2f,0,-1);
        star.close();
    }
    void sync(){removeCallbacks(pulse);invalidate();}
    void stop(){pending=false;reveal=0;removeCallbacks(pulse);invalidate();}
    void show(Bitmap bitmap,int w,int h){
        pending=false;
        ratio=w/(float)h;
        result=bitmap;reveal=ui.waveEnabled?SystemClock.uptimeMillis():0;
        setContentDescription("放大图片");
        requestLayout();sync();
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int maxW=MeasureSpec.getSize(widthSpec);
        int maxH=Math.min(ui.px(266),Math.max(ui.px(132),ui.getResources().getDisplayMetrics().heightPixels-ui.px(228)));
        int h=Math.max(1,Math.min(maxH,Math.round(maxW/ratio)));
        setMeasuredDimension(Math.max(1,Math.min(maxW,Math.round(h*ratio))),h);
    }
    @Override protected void onSizeChanged(int w,int h,int beforeW,int beforeH){
        area.set(0,0,w,h);
        clip.rewind();clip.addRoundRect(area,ui.px(22),ui.px(22),Path.Direction.CW);
        matrix.setScale(w,h);base.setLocalMatrix(matrix);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);sync();}
    @Override protected void onDetachedFromWindow(){removeCallbacks(pulse);super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        long now=SystemClock.uptimeMillis();
        boolean play=ui.waveEnabled && isShown() && hasWindowFocus() && getLocalVisibleRect(visible);
        float progress=result==null?0:!play||reveal==0?1:Orbit.smooth(now-reveal,0,480);
        int saved=c.save();c.clipPath(clip);
        if(progress<1){
            float t=play?(now%14400)/3600f:0;
            float w=getWidth(),h=getHeight();
            float breathe=.5f-.5f*Orbit.cos(Orbit.PI*2*t);
            p.setShader(base);p.setAlpha(255);c.drawRect(area,p);
            matrix.setScale(w*.77f,h*.76f);
            matrix.postTranslate(w*(.25f+.45f*breathe),h*(.38f+.27f*Orbit.sin(t*Orbit.PI)));
            haze.setLocalMatrix(matrix);p.setShader(haze);p.setAlpha((int)(73+113*breathe));
            c.drawRect(area,p);
            matrix.setScale(w*.53f,h);matrix.postTranslate(w*(-.84f+2.62f*(t%1)),0);
            gloss.setLocalMatrix(matrix);p.setShader(gloss);p.setAlpha(224);c.drawRect(area,p);
            p.setShader(null);p.setColor(0xfffcfdff);
            for(int i=0;i<17;i++){
                float u=(i*.618034f+.17f)%1,v=(i*.414214f+.29f)%1;
                float glow=Math.max(0,Orbit.sin(2*Orbit.PI*t*(i%3+1)+i*2.31f));
                float r=ui.px(i%5==0?7:3)*(.38f+.71f*glow);
                p.setAlpha((int)(38+206*glow*glow));
                c.save();c.translate(w*(.06f+.88f*u),h*(.07f+.86f*v)-r*.64f);
                c.scale(r,r);c.drawPath(star,p);c.restore();
            }
        }
        if(result!=null){
            p.setShader(null);p.setAlpha(Math.round(255*progress));
            c.drawBitmap(result,null,area,p);
        }
        c.restoreToCount(saved);
        removeCallbacks(pulse);
        if(play && (pending||progress<1))postOnAnimationDelayed(pulse,pending?34:0);
    }
}

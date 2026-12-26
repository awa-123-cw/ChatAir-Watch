package info.flyun.chatair.watch;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import static info.flyun.chatair.watch.WatchUi.*;

/** Refract only the shared artwork. Neither credentials nor messages enter a bitmap. */
final class Glass extends Drawable {
    private final WatchUi ui;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF box=new RectF(),frame=new RectF();
    private final Path shape=new Path();
    private final Matrix matrix=new Matrix();
    private final ThemePalette palette=ThemePalette.active;
    private final int tint;
    private Shader finish;
    private int finishWidth,finishHeight;
    private final float radius,edge;
    private final boolean lens,primary,hot;
    private int alpha=255;
    private final Shader lip,coat,caustic,shine;
    private Bitmap patch,composite;
    private Canvas optical;
    private final Paint image=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private boolean dirty=true;
    private boolean outlined,travelling;
    void travelling(boolean value){travelling=value;}
    void selectedCard(){outlined=true;dirty=true;invalidateSelf();}
    private float lastStrength;
    private float lastX=Float.NaN,lastY,lastW,lastH,lastRadius;
    private int lastSw,lastSh;
    private float fingerX=.34f,fingerY=.12f,pressure;
    private Glass neighbour;
    private float spill,spillX,spillY;

    private Glass(WatchUi ui,int tint,int radius){
        this.ui=ui;this.tint=tint;this.radius=ui.px(radius);
        edge=Math.max(1,ui.px(1.3f));
        primary=tint==ACCENT;
        hot=tint==ThemePalette.active.rose;
        lens=false;
        if(!lens){lip=coat=caustic=shine=null;return;}
        ThemePalette theme=ThemePalette.active;
        int[] tones=primary?new int[]{0xc7000000|(theme.accent&0x00ffffff),
                0xaa000000|(theme.waveA&0x00ffffff),0xa4000000|(theme.waveB&0x00ffffff),
                0xbb000000|(theme.waveLight&0x00ffffff)}:
                hot?new int[]{0xe6000000|(theme.rose&0x00ffffff),0xea000000|(theme.rose&0x00ffffff),
                        0xea000000|(theme.accent&0x00ffffff),0xe9000000|(theme.rose&0x00ffffff)}:
                tint==TRACK?new int[]{0xc2000000|(theme.track&0x00ffffff),0xbd000000|(theme.accent&0x00ffffff),
                        0xbf000000|(theme.waveA&0x00ffffff),0xb2000000|(theme.track&0x00ffffff)}:
                tint==SELECTED?new int[]{0x77000000|(theme.accent&0x00ffffff),
                        0x75000000|(theme.selected&0x00ffffff),0x89000000|(theme.accent&0x00ffffff),
                        0x53000000|(theme.waveB&0x00ffffff)}:
                new int[]{0x61000000|(theme.panel&0x00ffffff),0x6b000000|(theme.panel2&0x00ffffff),
                        0x86000000|(theme.background&0x00ffffff),0x56000000|(theme.panel&0x00ffffff)};
        coat=new LinearGradient(0,0,.09f,1,tones,new float[]{0,.26f,.76f,1},Shader.TileMode.CLAMP);
        lip=new SweepGradient(0,0,new int[]{0x46000000|(theme.waveA&0x00ffffff),0xd4ffffff,
                0x16000000|(theme.waveB&0x00ffffff),0x20000000|(theme.waveLight&0x00ffffff),
                0xf2ffffff,0x53000000|(theme.waveA&0x00ffffff),
                0x1a000000|(theme.waveB&0x00ffffff),0x46000000|(theme.waveA&0x00ffffff)},
                new float[]{0,.121f,.31f,.465f,.595f,.718f,.866f,1});
        caustic=new RadialGradient(0,0,1,new int[]{0x75ffffff,0x35000000|(theme.accent&0x00ffffff),
                0x00000000|(theme.accent&0x00ffffff)},null,Shader.TileMode.CLAMP);
        shine=new RadialGradient(0,0,1,0xafffffff,0x00000000|(theme.waveLight&0x00ffffff),Shader.TileMode.CLAMP);
    }
    static Drawable surface(WatchUi ui,int tint,int radius){
        return tint==0?ui.bg(0,radius):new Glass(ui,tint,radius);
    }
    boolean hasLens(){return lens;}
    // A new return target has already been laid out at pre-draw, but Drawable bounds
    // can still be empty until View.drawBackground runs. Measure the actual silhouette.
    float corner(int width,int height){
        float r=Math.min(radius,.5f*Math.min(width,height));
        if(width<=height || radius>=height*.48f)return r;
        switch(palette.id){
            case ThemePalette.ULTRAVIOLET:return Math.min(r,ui.px(4));
            case ThemePalette.EMBER:return Math.min(r,ui.px(17));
            case ThemePalette.PORCELAIN:case ThemePalette.CURRENT:return Math.min(height*.5f,ui.px(38));
            default:return r;
        }
    }
    float corner(){return corner(getBounds().width(),getBounds().height());}
    void contact(View b,float x,float y,float force,boolean done){
        pressure=force;fingerX=x;fingerY=y;
        lastX=Float.NaN;
        reflect(b);
        if(done)neighbour=null;
        invalidateSelf();
    }
    // Nearby controls catch the same moving light. Only the adjacent lens participates.
    void findNeighbour(View b){
        neighbour=null;
        if(!(b.getParent() instanceof android.widget.LinearLayout))return;
        android.widget.LinearLayout row=(android.widget.LinearLayout)b.getParent();
        if(row.getOrientation()!=android.widget.LinearLayout.HORIZONTAL)return;
        for(int i=0;i<row.getChildCount();i++){
            View v=row.getChildAt(i);
            if(v==b || !(v.getBackground() instanceof Glass))continue;
            Glass candidate=(Glass)v.getBackground();
            if(candidate.lens && Math.min(Math.abs(v.getLeft()-b.getRight()),Math.abs(v.getRight()-b.getLeft()))<ui.px(40)){
                neighbour=candidate;
                return;
            }
        }
    }
    private void reflect(View b){
        if(neighbour==null)return;
        if(!(neighbour.getCallback() instanceof View)){neighbour=null;return;}
        View v=(View)neighbour.getCallback();
        float dx=b.getX()+fingerX*b.getWidth()-v.getX();
        float d=Math.max(0,Math.max(-dx,dx-v.getWidth()));
        neighbour.spill=pressure*Math.max(0,1-d/ui.px(192));
        neighbour.spillX=Math.min(v.getWidth()+ui.px(12),Math.max(-ui.px(12),dx));
        neighbour.spillY=fingerY*v.getHeight();
        neighbour.dirty=true;neighbour.invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect r){
        patch=null;composite=null;optical=null;lastX=Float.NaN;
    }

    @Override public void draw(Canvas c){
        int w=getBounds().width(),h=getBounds().height();
        if(w<=0 || h<=0)return;
        frame.set(0,0,w,h);
        if(!lens || ui.reduced || !(getCallback() instanceof View)){
            flat(c,w,h,corner());return;
        }
        View node=(View)getCallback();
        View button=node;
        if(travelling)return;
        while(!(node instanceof PageMotion.Screen)){
            ViewParent parent=node.getParent();
            if(!(parent instanceof View)){flat(c,w,h,corner());return;}
            // Entrance transforms belong to the whole page or call bar. Sample the
            // resting artwork in their space so the last animation frame and the
            // next normal draw agree. A finger transform belongs to the lens itself.
            if(node==button && !node.getMatrix().isIdentity())node.getMatrix().mapRect(frame);
            frame.offset(node.getLeft()-((View)parent).getScrollX(),node.getTop()-((View)parent).getScrollY());
            node=(View)parent;
        }
        PageMotion.Screen screen=(PageMotion.Screen)node;
        if(screen.getWidth()<1 || screen.getHeight()<1)return;
        if(screen.primeUpperLenses && patch==null && frame.centerY()>Math.min(screen.getHeight()*.5f,ui.px(255))){
            button.postInvalidateOnAnimation();
            return;
        }
        render(c,w,h,corner(),screen.getWidth(),screen.getHeight(),screen.strength);
    }
    // A small shared specular highlight. Blur once on a software canvas, then
    // slide the cached mask under the rim without sampling private page content.
    private static final class Frost {
        static final Bitmap light=make();
        static Bitmap make(){
            Bitmap b=Bitmap.createBitmap(96,48,Bitmap.Config.ARGB_8888);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.WHITE);
            p.setMaskFilter(new BlurMaskFilter(9,BlurMaskFilter.Blur.NORMAL));
            new Canvas(b).drawOval(16,16,80,32,p);return b;
        }
    }
    private void flat(Canvas c,int w,int h,float r){
        boolean panel=tint==palette.panel || tint==palette.panel2 || tint==palette.selected;
        boolean comic=palette.id==ThemePalette.ULTRAVIOLET;
        boolean gold=palette.id==ThemePalette.EMBER;
        if((panel || primary) && (finish==null || w!=finishWidth || h!=finishHeight)){
            finishWidth=w;finishHeight=h;
            int shine=gold?palette.accent:Color.WHITE;
            float mix=gold?.12f:comic?0:primary?.04f:.09f;
            int start=(int)new android.animation.ArgbEvaluator().evaluate(mix,tint,shine);
            finish=new LinearGradient(0,0,gold?w:0,h,start,tint,Shader.TileMode.CLAMP);
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(tint);paint.setAlpha(alpha);
        paint.setShader(finish);
        if(comic && (panel || primary) && w>h){
            float d=Math.min(h*.20f,ui.px(13));
            shape.rewind();shape.moveTo(d,2);shape.lineTo(w-2,2);shape.lineTo(w-2,h-d);
            shape.lineTo(w-d,h-2);shape.lineTo(2,h-2);shape.lineTo(2,d);shape.close();
            c.drawPath(shape,paint);paint.setShader(null);paint.setColor(primary?palette.dark:palette.accent);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(edge*1.6f);paint.setAlpha(alpha*3/4);c.drawPath(shape,paint);
            paint.setStyle(Paint.Style.FILL);paint.setAlpha(alpha/2);
            for(int i=0;i<4;i++)for(int j=0;j<4-i;j++)c.drawCircle(w-7-i*5,7+j*5,1.6f-i*.28f,paint);
        }else{
            c.drawRoundRect(0,0,w,h,r,r,paint);paint.setShader(null);
            if(panel || primary){
                if(!comic && !gold && !ui.reduced && h>12){
                    int save=c.save();shape.rewind();shape.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);c.clipPath(shape);
                    float x=w*(.29f+(fingerX-.29f)*pressure),y=h*(.04f+fingerY*pressure*.6f);
                    box.set(x-w*.54f,y-h*.68f,x+w*.54f,y+h*.68f);
                    image.setAlpha((int)(alpha*(.23f+.4f*pressure)));c.drawBitmap(Frost.light,null,box,image);c.restoreToCount(save);
                }
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(edge);
                paint.setColor(gold?palette.accent:palette.ink);paint.setAlpha((int)(alpha*(gold?.45f:.14f)));
                c.drawRoundRect(1,1,w-1,h-1,r,r,paint);
                if(gold && w>h){
                    paint.setAlpha(alpha/3);paint.setStrokeWidth(1);
                    c.drawRoundRect(4,4,w-4,h-4,Math.max(0,r-3),Math.max(0,r-3),paint);
                    for(int i=0;i<5;i++)c.drawLine(w*.5f+(i-2)*6,4,w*.5f+(i-2)*6,i==2?10:7,paint);
                }
            }
        }
        if(pressure>0){paint.setStyle(Paint.Style.FILL);paint.setColor(palette.waveLight);paint.setAlpha((int)(pressure*alpha*.15f));c.drawRoundRect(0,0,w,h,r,r,paint);}
        if(outlined)border(c,w,h,r);
    }
    private void border(Canvas c,float w,float h,float r){
        float inset=ui.px(2)*.5f;
        paint.setShader(null);paint.setColor(OUTLINE);paint.setAlpha(alpha);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*inset);
        float corner=Math.max(0,r-inset);
        c.drawRoundRect(inset,inset,w-inset,h-inset,corner,corner,paint);
    }
    /** Reuse the source's painter and patch for the moving silhouette. No bitmap of the page. */
    void flight(Canvas c,Rect bounds,float r,int sw,int sh,float strength,float opacity){
        if(opacity<=0 || bounds.isEmpty())return;
        int saved=c.save();
        c.translate(bounds.left,bounds.top);
        int w=bounds.width(),h=bounds.height();

        frame.set(bounds);
        View owner=getCallback() instanceof View?(View)getCallback():null;
        if(lens && !ui.reduced && opacity==1 && owner!=null && w==owner.getWidth() && h==owner.getHeight()){
            // Both endpoints use exactly the resting sampling grid, even before first draw.
            render(c,w,h,r,sw,sh,strength);
        }else if(lens && !ui.reduced){
            // Composite only the travelling lens. A fullscreen software layer used to
            // clear and upload an entire phone display even after the lens had faded.
            GlassField.Surface s=ui.light.travel;
            ui.light.sample(s.patch,frame.left,frame.top,w,h,sw,sh,r,pressure,fingerX,fingerY);
            local.set(0,0,w,h);
            if(!c.isHardwareAccelerated()){
                if(opacity<1)c.saveLayerAlpha(0,0,w,h,Math.round(255*opacity));
                finishLens(c,w,h,r,strength,s.patch);
                c.restoreToCount(saved);
                return;
            }
            s.begin(w,h);
            finishLens(s.canvas,w,h,r,strength,s.patch);
            s.canvas.restore();
            image.setAlpha(Math.round(255*opacity));
            // Keep a single texture sampler for contact, expansion and the fade.
            c.clipRect(local);
            c.scale(w/(float)s.crop.width(),h/(float)s.crop.height());
            c.drawBitmap(s.pixels,0,0,image);
            image.setAlpha(255);
        }else {
            int original=alpha;alpha=Math.round(original*opacity);
            flat(c,w,h,r);alpha=original;
        }
        c.restoreToCount(saved);
    }
    private void render(Canvas target,float w,float h,float r,int sw,int sh,float strength){
        if(patch==null){
            // The source field is fixed resolution. On a tall phone, keep 1.5x
            // oversampling of its texels without oversampling the panel's pixels.
            int cols=Math.min(GlassOptics.MAX_W,Math.max(4,Math.round(w*Math.min(.78f,1.5f*GlassOptics.W/sw))));
            int rows=Math.min(GlassOptics.MAX_H,Math.max(4,Math.round(h*Math.min(.78f,1.5f*GlassOptics.H/sh))));
            patch=Bitmap.createBitmap(cols,rows,Bitmap.Config.ARGB_8888);
            patch.setDensity(Bitmap.DENSITY_NONE);
            composite=Bitmap.createBitmap(Math.min(360,(int)w),Math.min(156,(int)h),Bitmap.Config.ARGB_8888);
            composite.setDensity(Bitmap.DENSITY_NONE);optical=new Canvas(composite);
        }
        if(frame.left!=lastX || frame.top!=lastY || frame.width()!=lastW || frame.height()!=lastH ||
                sw!=lastSw || sh!=lastSh || lastRadius!=r){
            ui.light.sample(patch,frame.left,frame.top,frame.width(),frame.height(),sw,sh,r,pressure,fingerX,fingerY);
            dirty=true;
            lastX=frame.left;lastY=frame.top;lastW=frame.width();lastH=frame.height();lastSw=sw;lastSh=sh;lastRadius=r;
        }
        // Keep shader compilation and non-rectangular clipping off the render thread.
        // Opacity alone never re-rasterizes a lens or its decoration.
        local.set(0,0,w,h);
        if(dirty || strength!=lastStrength){
            dirty=false;lastStrength=strength;
            composite.eraseColor(Color.TRANSPARENT);
            optical.save();optical.scale(composite.getWidth()/w,composite.getHeight()/h);
            finishLens(optical,w,h,r,strength,patch);
            optical.restore();
        }
        target.drawBitmap(composite,null,local,image);
    }
    private void finishLens(Canvas c,float w,float h,float r,float strength,Bitmap sample){
        float inset=edge*.63f;
        box.set(inset,inset,w-inset,h-inset);
        shape.rewind();shape.addRoundRect(box,r,r,Path.Direction.CW);
        int saved=c.save();c.clipPath(shape);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        paint.setAlpha((int)(alpha*(.49f+.51f*strength)));
        c.drawBitmap(sample,null,local,paint);
        matrix.setScale(w,h);coat.setLocalMatrix(matrix);
        paint.setShader(coat);paint.setAlpha(alpha);c.drawRect(box,paint);
        float x=w*(.23f+(fingerX-.23f)*pressure),y=h*(-.52f+(fingerY+.52f)*pressure);
        float size=Math.min(w,h)*.87f;
        matrix.setScale(1.58f*size,size);matrix.postTranslate(x,y);shine.setLocalMatrix(matrix);
        paint.setShader(shine);paint.setAlpha((int)((.43f+pressure*(primary?.21f:-.08f))*alpha));
        c.drawRect(box,paint);
        if(spill>0){
            matrix.setScale(size,1.4f*size);matrix.postTranslate(spillX,spillY);shine.setLocalMatrix(matrix);
            paint.setAlpha((int)(alpha*spill*.37f));c.drawRect(box,paint);
        }
        matrix.setScale(1.08f*h,.39f*h);matrix.postTranslate(w*.79f-(x-.23f*w)*.49f,h*(1.28f-.12f*pressure));
        caustic.setLocalMatrix(matrix);
        paint.setShader(caustic);paint.setAlpha(alpha);c.drawRect(box,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge*7f);paint.setColor(ThemePalette.active.orbDark);paint.setAlpha((int)(alpha*(primary?.08f:.13f)));
        c.drawRoundRect(box,r,r,paint);
        paint.setStrokeWidth(edge*2.7f);paint.setColor(ThemePalette.active.waveLight);paint.setAlpha((int)(alpha*.14f));
        c.drawRoundRect(box,r,r,paint);c.restoreToCount(saved);
        matrix.setRotate(pressure*(fingerX-.5f)*54);matrix.postTranslate(w/2,h/2);lip.setLocalMatrix(matrix);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(edge);paint.setShader(lip);
        paint.setAlpha(alpha);c.drawRoundRect(box,r,r,paint);
        if(outlined)border(c,w,h,r);
    }
    private final RectF local=new RectF();
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),Math.round(corner()));}
    @Override public void setAlpha(int value){alpha=value;dirty=true;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){image.setColorFilter(filter);paint.setColorFilter(filter);dirty=true;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

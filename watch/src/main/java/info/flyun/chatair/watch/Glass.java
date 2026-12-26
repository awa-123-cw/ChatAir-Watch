package info.flyun.chatair.watch;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import static info.flyun.chatair.watch.WatchUi.*;

/** Refract only the shared artwork. Neither credentials nor messages enter a bitmap. */
final class Glass extends Drawable {
    private final WatchUi ui;
    private final GlassField field;
    private final Shader print;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF box=new RectF(),frame=new RectF();
    private final Path shape=new Path();
    private final Matrix matrix=new Matrix();
    private final ThemePalette palette=ThemePalette.active;
    private final int tint;
    private Shader finish;
    private int finishWidth,finishHeight;
    private final float radius,edge;
    private final boolean lens,primary;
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
        field=ui.light;
        print=ui.illustration==null?null:ui.illustration.ink;
        primary=tint==palette.accent;
        boolean home=ui.root!=null && PageTrail.HOME.equals(ui.root.route);
        lens=field!=null && (radius>=32 || primary || tint==palette.selected ||
                tint==palette.track || (home && tint==palette.panel));
        if(!lens){lip=coat=caustic=shine=null;return;}
        boolean snow=palette.id==ThemePalette.PORCELAIN;
        // Keep a denser central layer behind each label. The rolled shoulders
        // transmit more of the light field and its moving dispersion.
        int[] tones;
        if(primary){
            tones=snow?new int[]{0x62475b76,0xea203045,0xdf0d182a,0x452b4768}
                    :new int[]{0x90ffffff,0xd4f4f8ff,0xcdd6e3f4,0x5890adc7};
        }else if(tint!=palette.panel && tint!=palette.panel2 && tint!=palette.selected){
            int color=tint&0xffffff;
            tones=new int[]{0xbd000000|color,0xf2000000|color,0xf2000000|color,0xbe000000|color};
        }else if(tint==palette.selected){
            tones=snow?new int[]{0x75e8f4ff,0xd6bcd3ec,0xd0acbfd7,0x61f1f7ff}
                    :new int[]{0x99637890,0xd53c5068,0xd227354a,0x86445162};
        }else{
            tones=snow?new int[]{0x61ffffff,0xa2ffffff,0xb6ecf2fc,0x58cedef1}
                    :new int[]{0x655e6e83,0xaf313d4e,0xc217202e,0x64415268};
        }
        coat=new LinearGradient(0,0,0,1,tones,new float[]{0,.27f,.73f,1},Shader.TileMode.CLAMP);
        lip=new SweepGradient(0,0,new int[]{0x708399af,0xf5ffffff,0x3e7f98b7,0x82b9cbe4,
                0xffffffff,0x6bc5d9f8,0xe3faffff,0x708399af},
                new float[]{0,.094f,.28f,.45f,.575f,.716f,.882f,1});
        caustic=new RadialGradient(0,0,1,0xa9e6f4ff,0x00a3c6ff,Shader.TileMode.CLAMP);
        shine=new RadialGradient(0,0,1,0xd8ffffff,0x00e3edff,Shader.TileMode.CLAMP);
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
        if(travelling)return;
        if(!lens || ui.reduced || !(getCallback() instanceof View)){
            flat(c,w,h,corner());return;
        }
        View node=(View)getCallback();
        View button=node;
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
    /** One shared, translucent grain tile. No per-frame noise or blur pass. */
    private static final class Frost {
        static final Shader grain=make();
        private static Shader make(){
            Bitmap tile=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
            int[] dots=new int[96*96];
            java.util.Random random=new java.util.Random(23);
            for(int i=0;i<dots.length;i++){
                int v=random.nextInt(17)-8;
                dots[i]=(Math.abs(v)<<24)|(v>0?0xffffff:0);
            }
            tile.setPixels(dots,0,96,0,0,96,96);
            return new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
        }
    }
    private void material(int w,int h){
        if(finishWidth==w && finishHeight==h)return;
        finishWidth=w;finishHeight=h;
        if(finish==null)finish=createFinish();
        // Flight resizes the plate every frame. Reuse the gradient in unit space.
        matrix.setScale(w,h);
        finish.setLocalMatrix(matrix);
    }
    private Shader createFinish(){
        int[] colors;
        if(palette.id==ThemePalette.EMBER){
            colors=primary?new int[]{0xffffe5a3,0xffe19c49,0xffffd680,0xffc37b32}
                    :tint==palette.selected?new int[]{0xff935522,0xff643c19,0xff522b12,0xff78431c}
                    :new int[]{0xff54361f,0xff302015,0xff261911,0xff3c291b};
            return new LinearGradient(0,0,.83f,.48f,colors,new float[]{0,.36f,.76f,1},Shader.TileMode.CLAMP);
        }
        if(palette.id==ThemePalette.ULTRAVIOLET){
            colors=primary?new int[]{0xffffe95e,0xffffc22a,0xffff8f21}
                    :tint==palette.selected?new int[]{0xff80451d,0xff553019,0xff412412}
                    :new int[]{0xff37454a,0xff232b30,0xff181e21};
            return new LinearGradient(0,0,.45f,.86f,colors,null,Shader.TileMode.CLAMP);
        }
        int top=palette.id==ThemePalette.CURRENT?0xff29313d:0xfffdfefe;
        return new LinearGradient(0,0,0,1,top,tint,Shader.TileMode.CLAMP);
    }
    private void flat(Canvas c,int w,int h,float r){
        boolean comic=palette.id==ThemePalette.ULTRAVIOLET;
        boolean gold=palette.id==ThemePalette.EMBER;
        boolean panel=tint==palette.panel || tint==palette.panel2 || ((gold||comic) && tint==palette.selected);
        boolean textured=panel || ((gold||comic)&&primary);
        if(textured)material(w,h);
        paint.setStyle(Paint.Style.FILL);paint.setColor(tint);paint.setAlpha(alpha);
        paint.setShader(textured?finish:null);
        boolean cut=comic && (panel||primary) && w>h;
        if(cut){
            HomeArt.cutCorners(shape,w,h,Math.min(h*.20f,ui.px(13)));
            c.drawPath(shape,paint);
        }else c.drawRoundRect(0,0,w,h,r,r,paint);
        if(textured && (gold || comic)){
            paint.setShader(comic?print:Frost.grain);
            if(cut)c.drawPath(shape,paint);else c.drawRoundRect(0,0,w,h,r,r,paint);
        }
        paint.setShader(null);
        if(pressure>0){
            paint.setColor(palette.waveLight);paint.setAlpha((int)(pressure*alpha*.18f));
            if(cut)c.drawPath(shape,paint);else c.drawRoundRect(0,0,w,h,r,r,paint);
        }
        if(textured){
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(edge);
            paint.setColor(gold?0xffffc678:comic?((primary||tint==palette.selected)?0xffffe971:0xffd19a4e):palette.ink);
            paint.setAlpha((int)(alpha*(gold?(tint==palette.selected?.93f:.52f):comic?.76f:.09f)));
            if(cut)c.drawPath(shape,paint);else c.drawRoundRect(1,1,w-1,h-1,r,r,paint);
        }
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
            GlassField.Surface s=field.travel;
            s.prepare(w,h,sw,sh);
            field.sample(s.patch,s.patchBounds,frame.left,frame.top,w,h,sw,sh,r,pressure,fingerX,fingerY);
            local.set(0,0,w,h);
            if(!c.isHardwareAccelerated()){
                if(opacity<1)c.saveLayerAlpha(0,0,w,h,Math.round(255*opacity));
                finishLens(c,w,h,r,strength,s.patch,s.patchBounds);
                c.restoreToCount(saved);
                return;
            }
            s.begin(w,h);
            finishLens(s.canvas,w,h,r,strength,s.patch,s.patchBounds);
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
            int cols=GlassField.sampleColumns(w,sw);
            int rows=GlassField.sampleRows(h,sh);
            patch=Bitmap.createBitmap(cols,rows,Bitmap.Config.ARGB_8888);
            patch.setDensity(Bitmap.DENSITY_NONE);
            composite=Bitmap.createBitmap(Math.min(360,(int)w),Math.min(156,(int)h),Bitmap.Config.ARGB_8888);
            composite.setDensity(Bitmap.DENSITY_NONE);optical=new Canvas(composite);
        }
        if(frame.left!=lastX || frame.top!=lastY || frame.width()!=lastW || frame.height()!=lastH ||
                sw!=lastSw || sh!=lastSh || lastRadius!=r){
            field.sample(patch,null,frame.left,frame.top,frame.width(),frame.height(),sw,sh,r,pressure,fingerX,fingerY);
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
            finishLens(optical,w,h,r,strength,patch,null);
            optical.restore();
        }
        target.drawBitmap(composite,null,local,image);
    }
    private void finishLens(Canvas c,float w,float h,float r,float strength,Bitmap sample,Rect region){
        float inset=edge*.63f;
        box.set(inset,inset,w-inset,h-inset);
        shape.rewind();shape.addRoundRect(box,r,r,Path.Direction.CW);
        int saved=c.save();c.clipPath(shape);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        paint.setAlpha((int)(alpha*(.49f+.51f*strength)));
        c.drawBitmap(sample,region,local,paint);
        matrix.setScale(w,h);coat.setLocalMatrix(matrix);
        paint.setShader(coat);paint.setAlpha(alpha);c.drawRect(box,paint);
        paint.setShader(Frost.grain);paint.setAlpha(alpha);c.drawRect(box,paint);
        float x=w*(.23f+(fingerX-.23f)*pressure),y=h*(-.25f+(fingerY+.25f)*pressure);
        float size=Math.min(w,h)*.87f;
        matrix.setScale(1.65f*size,size*.64f);matrix.postTranslate(x,y);shine.setLocalMatrix(matrix);
        paint.setShader(shine);paint.setAlpha((int)((.35f+.23f*pressure)*alpha));
        c.drawRect(box,paint);
        if(spill>0){
            matrix.setScale(size,1.4f*size);matrix.postTranslate(spillX,spillY);shine.setLocalMatrix(matrix);
            paint.setAlpha((int)(alpha*spill*.37f));c.drawRect(box,paint);
        }
        matrix.setScale(1.08f*h,.39f*h);matrix.postTranslate(w*.79f-(x-.23f*w)*.49f,h*(1.16f-.1f*pressure));
        caustic.setLocalMatrix(matrix);
        paint.setShader(caustic);paint.setAlpha(alpha);c.drawRect(box,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge*5.6f);paint.setColor(0xff395679);paint.setAlpha((int)(alpha*.12f));
        c.drawRoundRect(box,r,r,paint);
        paint.setStrokeWidth(edge*2.3f);paint.setColor(Color.WHITE);paint.setAlpha((int)(alpha*.21f));
        c.drawRoundRect(box,r,r,paint);c.restoreToCount(saved);
        matrix.setRotate(pressure*(fingerX-.5f)*54);matrix.postTranslate(w/2,h/2);lip.setLocalMatrix(matrix);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(edge*1.1f);paint.setShader(lip);
        paint.setAlpha(alpha);c.drawRoundRect(box,r,r,paint);
        if(outlined)border(c,w,h,r);
    }
    private final RectF local=new RectF();
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),Math.round(corner()));}
    @Override public void setAlpha(int value){alpha=value;dirty=true;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){image.setColorFilter(filter);paint.setColorFilter(filter);dirty=true;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

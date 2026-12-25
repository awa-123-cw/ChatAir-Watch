package info.flyun.chatair.watch;

import android.graphics.*;

/** Screen-space, text-free scenery. A lens only sees this artwork, never a view snapshot. */
final class GlassField {
    private final ThemePalette theme;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect bounds=new Rect();
    private final Bitmap light=Bitmap.createBitmap(GlassOptics.W,GlassOptics.H,Bitmap.Config.ARGB_8888);
    private final int[] colors=new int[GlassOptics.W*GlassOptics.H];
    // All drawables run on the UI thread. Upload the finished crop before reusing this scratch space.
    private final int[] crop=new int[GlassOptics.MAX_W*GlassOptics.MAX_H];
    private final GlassOptics optics=new GlassOptics();
    // PageMotion guarantees one active transition. Reuse these two buffers across
    // routes, including reversals. Text and icons stay at native display resolution.
    final Surface travel=new Surface();
    static final class Surface {
        static final int MAX_WIDTH=416,MAX_HEIGHT=512;
        final Bitmap patch=Bitmap.createBitmap(GlassOptics.MAX_W,GlassOptics.MAX_H,Bitmap.Config.ARGB_8888);
        Bitmap pixels;
        Canvas canvas;
        final Rect crop=new Rect();
        Surface(){patch.setDensity(Bitmap.DENSITY_NONE);}
        void begin(int w,int h){
            // On a watch the overlay is itself the bounded surface. Only a larger
            // panel needs the separate texture below.
            if(canvas==null){
                pixels=Bitmap.createBitmap(MAX_WIDTH,MAX_HEIGHT,Bitmap.Config.ARGB_8888);
                pixels.setDensity(Bitmap.DENSITY_NONE);
                canvas=new Canvas(pixels);
            }
            crop.set(0,0,Math.min(w,pixels.getWidth()),Math.min(h,pixels.getHeight()));
            canvas.save();
            canvas.clipRect(crop);
            canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
            canvas.scale(crop.width()/(float)w,crop.height()/(float)h);
        }
    }

    GlassField(ThemePalette theme){
        this.theme=theme;
        Canvas c=new Canvas(light);
        c.drawColor(theme.background);
        pool(c,318,314,219,theme.backdrop);
        pool(c,48,395,177,theme.waveDark);
        pool(c,341,42,132,theme.panel);
        pool(c,-32,178,108,theme.waveB);
        // Long, tapered folds run across the silhouettes. Keep the space behind the wave quiet.
        fold(c, -44,314, 87,197, 168,532, 275,428, 356,350, 389,355, 432,368, 48, .62f,theme.accent);
        fold(c, -48,433, 123,523, 184,273, 316,295, 379,305, 401,372, 423,426, -43, .91f,theme.waveA);
        fold(c, -53,348, 84,430, 90,240, 224,290, 320,326, 308,483, 421,452, 34, .87f,theme.waveLight);
        fold(c, 182,-61, 307,-23, 308,99, 367,39, 383,18, 389,7, 413,0, 28, .36f,theme.waveB);
        fold(c, -83,220, -19,290, 20,156, 86,190, 118,206, 119,238, 142,239, -19, .16f,theme.soft);
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);paint.setShader(null);
        light.getPixels(colors,0,GlassOptics.W,0,0,GlassOptics.W,GlassOptics.H);
    }
    private void fold(Canvas c,float x,float y,float a,float b,float d,float e,float f,float g,
                      float i,float j,float k,float l,float m,float n,float width,float strength,int accent){
        Path p=new Path();
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(new LinearGradient(x,y,m,n,new int[]{0x00000000,accent,0x792cabc9,
                theme.waveLight,0x8023a5c7,0x00000000},new float[]{0,.22f,.43f,.68f,.85f,1},Shader.TileMode.CLAMP));
        // A soft foot, a narrow ridge and a fainter second caustic. Baked once per activity.
        for(int layer=28;layer>=0;layer--){
            float t=layer/28f,shift=t*width;
            p.rewind();p.moveTo(x,y-shift*.56f);
            p.cubicTo(a,b+shift*1.8f,d,e+shift*.84f,f,g+shift*.28f);
            p.cubicTo(i,j-shift*.15f,k,l-shift*1.4f,m,n+shift*.8f);
            paint.setStrokeWidth(layer==0?1.65f:layer==5?1.2f:3.8f+5*t);
            paint.setAlpha((int)(strength*(layer==0?191:layer==5?93:93/(1+89*t*t))));
            c.drawPath(p,paint);
        }
    }
    private void pool(Canvas c,float x,float y,float r,int color){
        paint.setShader(new RadialGradient(x,y,r,color,0,Shader.TileMode.CLAMP));
        c.drawCircle(x,y,r,paint);
    }
    void backdrop(Canvas c,int width,int height,float amount){
        if(amount<=0)return;
        bounds.set(0,0,width,height);
        paint.setAlpha(Math.round(189*amount));
        c.drawBitmap(light,null,bounds,paint);
        paint.setAlpha(255);
    }
    void sample(Bitmap output,float x,float y,float width,float height,int sw,int sh,float radius,
                float force,float fx,float fy){
        int w=output.getWidth(),h=output.getHeight();
        optics.project(colors,crop,w,h,x,y,width,height,sw,sh,radius,force,fx,fy);
        output.setPixels(crop,0,w,0,0,w,h);
    }
}

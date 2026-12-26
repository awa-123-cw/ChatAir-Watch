package info.flyun.chatair.watch;

import android.content.res.Resources;
import android.graphics.*;

/** Screen-space, text-free scenery. A lens only sees this artwork, never a view snapshot. */
final class GlassField {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect bounds=new Rect();
    private final Bitmap light;
    private final int[] colors=new int[GlassOptics.W*GlassOptics.H];
    // All drawables run on the UI thread. Upload the finished crop before reusing this scratch space.
    private final int[] crop=new int[GlassOptics.MAX_W*GlassOptics.MAX_H];
    private final GlassOptics optics=new GlassOptics();
    // PageMotion guarantees one active transition. Reuse these two buffers across
    // routes, including reversals. Text and icons stay at native display resolution.
    final Surface travel=new Surface();
    static final class Surface {
        static final int MAX_WIDTH=416,MAX_HEIGHT=512;
        // Keep one allocation through expansion, contraction and reversals. Only the
        // active grid in patchBounds is sampled, uploaded and drawn each frame.
        Bitmap patch;
        final Rect patchBounds=new Rect();
        Bitmap pixels;
        Canvas canvas;
        final Rect crop=new Rect();
        void prepare(int width,int height,int screenWidth,int screenHeight){
            int columns=sampleColumns(width,screenWidth);
            int rows=sampleRows(height,screenHeight);
            if(patch==null){
                patch=Bitmap.createBitmap(GlassOptics.MAX_W,GlassOptics.MAX_H,Bitmap.Config.ARGB_8888);
                patch.setDensity(Bitmap.DENSITY_NONE);
            }
            // Round up to the same grid used by the original per-size bitmaps.
            patchBounds.set(0,0,Math.min(GlassOptics.MAX_W,((columns+7)/8)*8),
                    Math.min(GlassOptics.MAX_H,((rows+3)/4)*4));
        }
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

    static int sampleColumns(float width,int screenWidth){
        return Math.min(GlassOptics.MAX_W,Math.max(4,Math.round(width*Math.min(.78f,
                1.5f*GlassOptics.W/Math.max(1,screenWidth)))));
    }
    static int sampleRows(float height,int screenHeight){
        return Math.min(GlassOptics.MAX_H,Math.max(4,Math.round(height*Math.min(.78f,
                1.5f*GlassOptics.H/Math.max(1,screenHeight)))));
    }

    GlassField(Resources resources, boolean snow){
        // The light map is sized to the sampling grid, independent of density.
        light=BitmapFactory.decodeResource(resources,snow?R.drawable.snow_light:R.drawable.obsidian_light);
        light.getPixels(colors,0,GlassOptics.W,0,0,GlassOptics.W,GlassOptics.H);
    }
    void backdrop(Canvas c,int width,int height,float amount){
        if(amount<=0)return;
        bounds.set(0,0,width,height);
        paint.setAlpha(Math.round(92*amount));
        c.drawBitmap(light,null,bounds,paint);
        paint.setAlpha(255);
    }
    void sample(Bitmap output,Rect region,float x,float y,float width,float height,int sw,int sh,float radius,
                float force,float fx,float fy){
        int w=region==null?output.getWidth():region.width();
        int h=region==null?output.getHeight():region.height();
        optics.project(colors,crop,w,h,x,y,width,height,sw,sh,radius,force,fx,fy);
        output.setPixels(crop,0,w,region==null?0:region.left,region==null?0:region.top,w,h);
    }
}

package info.flyun.chatair.watch;

import android.content.res.Resources;
import android.graphics.*;
import android.util.LruCache;

/** Two filtered texture draws. There is no full-screen bitmap, readback or CPU
 * texture upload per frame. Only the 2D projection of each vertex changes. */
final class OrbMaterial {
    private static final int[] FIELDS={R.drawable.orb_cloud,R.drawable.orb_tide,
            R.drawable.orb_dust,R.drawable.orb_lens};
    private static final LruCache<Long,Bitmap> CACHE=new LruCache<>(5);
    private static synchronized Bitmap read(Resources resources,int id,ThemePalette theme){
        long key=((long)id<<8)|theme.id;
        Bitmap bitmap=CACHE.get(key);
        if(bitmap==null){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inMutable=true;
            bitmap=BitmapFactory.decodeResource(resources,id,options);
            // Map the two material layers once per palette, retaining their transparent edges.
            int[] stops={theme.waveDark,theme.orbMid,theme.orbAccent,theme.orbLight,theme.waveLight};
            int[] ramp=new int[256];
            for(int i=0;i<256;i++){
                int k=i>>6, mix=i&63, a=stops[k], b=stops[k+1];
                for(int shift=0;shift<=16;shift+=8)
                    ramp[i]|=((((a>>shift)&255)*(63-mix)+((b>>shift)&255)*mix)/63)<<shift;
            }
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            int[] pixels=new int[w*h];
            bitmap.getPixels(pixels,0,w,0,0,w,h);
            for(int i=0;i<pixels.length;i++){
                int p=pixels[i], luma=(54*Color.red(p)+183*Color.green(p)+19*Color.blue(p))>>8;
                pixels[i]=(p&0xff000000)|ramp[luma];
            }
            bitmap.setPixels(pixels,0,w,0,0,w,h);
            bitmap.prepareToDraw();CACHE.put(key,bitmap);
        }
        return bitmap;
    }
    static void warm(Resources resources,int look){
        ThemePalette t=ThemePalette.active;
        read(resources,FIELDS[LiveOrb.look(look)],t);read(resources,R.drawable.orb_film,t);
    }
    private final Bitmap base,film;
    private final OrbMesh mesh=new OrbMesh();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final int[] color=new int[(OrbMesh.N+1)*(OrbMesh.N+1)];
    private final int look;
    OrbMaterial(Resources resources,int look){
        this.look=look;
        ThemePalette t=ThemePalette.active;
        base=read(resources,FIELDS[look],t);film=read(resources,R.drawable.orb_film,t);
    }
    void draw(Canvas c,OrbFlow f,float open,float opacity){
        layer(c,f,open,base,false,Math.round(255*opacity));
        int strength=Math.round(opacity*(look==LiveOrb.FLOW?180+52*f.energy:look==LiveOrb.TIDE?115:54));
        layer(c,f,open,film,true,strength);
    }
    private void layer(Canvas c,OrbFlow f,float open,Bitmap texture,boolean near,int alpha){
        if(alpha<=0)return;
        mesh.map(f,near,open,look);
        // Android's mesh renderer can ignore Paint alpha. Modulate at each vertex
        // so the first 4% of the cloud stays translucent even on a software canvas.
        if(alpha<255)java.util.Arrays.fill(color,(alpha<<24)|0xffffff);
        c.drawBitmapMesh(texture,OrbMesh.N,OrbMesh.N,mesh.vertices,0,alpha<255?color:null,0,paint);
    }
}

package info.flyun.chatair.watch;

import android.content.res.Resources;
import android.graphics.*;
import android.util.LruCache;

/** Two filtered texture draws. There is no full-screen bitmap, readback or CPU
 * texture upload per frame. Only the 2D projection of each vertex changes. */
final class OrbMaterial {
    private static final int[] FIELDS={R.drawable.orb_cloud,R.drawable.orb_tide,
            R.drawable.orb_dust,R.drawable.orb_lens};
    private static final LruCache<Integer,Bitmap> CACHE=new LruCache<>(3);
    private static synchronized Bitmap read(Resources resources,int id){
        Bitmap bitmap=CACHE.get(id);
        if(bitmap==null){
            bitmap=BitmapFactory.decodeResource(resources,id);
            bitmap.prepareToDraw();CACHE.put(id,bitmap);
        }
        return bitmap;
    }
    static void warm(Resources resources,int look){
        read(resources,FIELDS[LiveOrb.look(look)]);read(resources,R.drawable.orb_film);
    }
    private final Bitmap base,film;
    private final OrbMesh mesh=new OrbMesh();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final int[] color=new int[(OrbMesh.N+1)*(OrbMesh.N+1)];
    private final int look;
    OrbMaterial(Resources resources,int look){
        this.look=look;base=read(resources,FIELDS[look]);film=read(resources,R.drawable.orb_film);
        paint.setColorFilter(new android.graphics.PorterDuffColorFilter(ThemePalette.active.orbTint,
                android.graphics.PorterDuff.Mode.SRC_ATOP));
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

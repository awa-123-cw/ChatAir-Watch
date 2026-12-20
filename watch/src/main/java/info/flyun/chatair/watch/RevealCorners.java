package info.flyun.chatair.watch;

import android.graphics.*;

/** Antialiased complement of a round rect over the black stage. The same four
 * quadrants work at every radius without re-rasterizing paths for the whole page. */
final class RevealCorners {
    private static final int R=128;
    private final Bitmap[] masks=new Bitmap[4];
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect dst=new Rect();

    RevealCorners(){
        Paint punch=new Paint(Paint.ANTI_ALIAS_FLAG);
        punch.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        for(int i=0;i<4;i++){
            Bitmap mask=masks[i]=Bitmap.createBitmap(R,R,Bitmap.Config.ARGB_8888);
            mask.setDensity(Bitmap.DENSITY_NONE);
            mask.eraseColor(Color.BLACK);
            new Canvas(mask).drawCircle((i&1)==0?R:0,i<2?R:0,R,punch);
            mask.prepareToDraw();
        }
    }
    void draw(Canvas c,Rect rect,float radius){
        int r=Math.round(radius);
        if(r<1)return;
        for(int row=0;row<2;row++)for(int col=0;col<2;col++){
            int x=col==0?rect.left:rect.right-r;
            int y=row==0?rect.top:rect.bottom-r;
            dst.set(x,y,x+r,y+r);
            c.drawBitmap(masks[2*row+col],null,dst,paint);
        }
    }
}

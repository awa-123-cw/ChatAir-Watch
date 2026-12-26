package info.flyun.chatair.watch;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Extend the scrolling rows behind the stationary controls, without moving their hit targets. */
@android.annotation.SuppressLint("ViewConstructor") // Created only by WatchUi.page for a specific screen.
final class FrostedLayout extends LinearLayout {
    private final WatchUi ui;
    private final PageMotion.Screen screen;
    private final GlassField light;
    private final ThemePalette palette=ThemePalette.active;
    private final Paint filter=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect destination=new Rect();
    private final FrostBlur blur=new FrostBlur();
    private Bitmap strip;
    private Canvas sample;
    private int[] pixels;

    FrostedLayout(WatchUi ui,PageMotion.Screen screen){
        super(ui);
        this.ui=ui;
        this.screen=screen;
        light=ui.light;
        setOrientation(VERTICAL);
        // Only the drawing order changes. The transcript, bookmarks, keyboard resizing
        // and crown still use the exact original viewport.
        setChildrenDrawingOrderEnabled(true);
    }

    @Override protected int getChildDrawingOrder(int count,int position){
        int body=indexOfChild(screen.body);
        if(body<=0)return position;
        return position==0?body:position<=body?position-1:position;
    }

    @Override protected boolean drawChild(Canvas c,View child,long time){
        boolean more=super.drawChild(c,child,time);
        if(child==screen.body && child.getVisibility()==VISIBLE)frost(c,screen.body);
        return more;
    }

    private void frost(Canvas canvas,ScrollView body){
        int width=getWidth(),top=body.getTop(),offset=body.getScrollY();
        if(width<=0 || top<=0 || body.getChildCount()!=1 || screen.header.getHeight()==0)return;
        boolean secure=(ui.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0;
        int feather=Math.min(ui.px(19),body.getHeight());
        int height=top+feather+ui.px(15);
        int w=Math.min(128,Math.max(16,width/3)), h=Math.max(4,Math.round(height*w/(float)width));
        if(strip==null || strip.getWidth()!=w || strip.getHeight()!=h){
            strip=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            strip.setDensity(Bitmap.DENSITY_NONE);
            sample=new Canvas(strip);
            pixels=new int[w*h];
        }
        // Draw only the few rows intersecting this narrow strip. The title and back
        // button are siblings, so neither can be sampled or duplicated by the filter.
        sample.drawColor(palette.background);
        int saved=sample.save();
        sample.scale(w/(float)width,h/(float)height);
        light.backdrop(sample,width,getHeight(),screen.strength);
        ViewGroup list=(ViewGroup)body.getChildAt(0);
        sample.translate(0,top-offset);
        int start=offset-top, end=start+height;
        for(int i=0;i<list.getChildCount();i++){
            View row=list.getChildAt(i);
            if(row.getTop()>=end)break;
            if(row.getBottom()<=start || row.getVisibility()!=VISIBLE || row.getAlpha()<=0)continue;
            int state=sample.save();
            sample.translate(row.getX(),row.getY());
            sample.clipRect(0,0,row.getWidth(),row.getHeight());
            // On private forms only sample the empty field and button shapes. PageMotion removes
            // the whole list before FLAG_SECURE is cleared, including during interrupted exits.
            if(secure || row instanceof EditText){
                Drawable bg=row.getBackground();
                if(bg!=null)bg.draw(sample);
            }else if(row instanceof FormulaView){
                ((FormulaView)row).drawUnderGlass(sample);
            }else row.draw(sample);
            sample.restoreToCount(state);
        }
        sample.restoreToCount(saved);
        strip.getPixels(pixels,0,w,0,0,w,h);
        blur.filter(pixels,w,h,top*h/(float)height,feather*h/(float)height,
                palette.id==ThemePalette.PORCELAIN);
        strip.setPixels(pixels,0,w,0,0,w,h);
        destination.set(0,0,width,height);
        canvas.drawBitmap(strip,null,destination,filter);
    }
}

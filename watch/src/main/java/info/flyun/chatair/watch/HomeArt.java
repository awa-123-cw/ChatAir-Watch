package info.flyun.chatair.watch;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** The illustrations scroll with the home controls. The call mark stays a live View. */
final class HomeArt {
    private final Bitmap plate;
    final Bitmap iris;
    private Bitmap mechanism;
    Bitmap callPlate;
    private View pendingCall;
    final Shader ink;
    private final float scale;
    private final float dialY;

    HomeArt(WatchUi ui,int theme){
        boolean radio=theme==ThemePalette.ULTRAVIOLET;
        scale=ui.px(378)/378f;
        dialY=ui.px(6)+ui.px(62)+ui.px(152)*.5f;
        plate=BitmapFactory.decodeResource(ui.getResources(),
                radio?R.drawable.radio_horizon:R.drawable.ember_movement);
        iris=radio?null:BitmapFactory.decodeResource(ui.getResources(),R.drawable.ember_iris);
        ink=radio?new BitmapShader(BitmapFactory.decodeResource(ui.getResources(),
                R.drawable.radio_ink),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT):null;
    }

    // One atlas shared by the picker thumbnails, replay and live call.
    Bitmap mechanism(WatchUi ui){
        if(mechanism==null)mechanism=BitmapFactory.decodeResource(ui.getResources(),R.drawable.ember_mechanism);
        return mechanism;
    }

    // Load only on first use. A quick hang-up/reopen shares the same decode.
    // Keep it off the serial audio/key worker so a cold start can connect in parallel.
    void loadCall(WatchUi ui,View target){
        if(callPlate!=null)return;
        boolean started=pendingCall!=null;
        pendingCall=target;
        if(started)return;
        int id=ink!=null?R.drawable.radio_call:R.drawable.ember_call;
        int sample=ui.px(378)<=420?2:1;
        new Thread(()->{
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=sample;
            Bitmap plate=BitmapFactory.decodeResource(ui.getResources(),id,options);
            if(plate!=null)plate.prepareToDraw();
            ui.main.post(()->{
                callPlate=plate;
                pendingCall.invalidate();
                pendingCall=null;
            });
        },"CallArtwork").start();
    }

    Drawable radioCard(){return new Panel(true);}
    Drawable backdrop(){return new Panel(false);}

    private final class Panel extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF frame=new RectF();
        private final Path outline=new Path();
        private final boolean card;
        private final Shader sky;
        private int alpha=255;

        Panel(boolean card){
            this.card=card;
            sky=ink==null || card?null:new LinearGradient(0,0,0,496,
                    new int[]{0xff231c18,0xff473328,0xff281f19,0xff13171a,0xff17181b},
                    new float[]{0,.33f,.6f,.82f,1},Shader.TileMode.CLAMP);
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(11);
        }
        @Override protected void onBoundsChange(Rect r){
            frame.set(r);
            if(card){
                frame.inset(1,1);
                cutCorners(outline,r.width(),r.height(),scale*13);
            }else if(iris!=null){
                float width=378*scale;
                // Match the 6 unit inset, header and 152 unit-tall voice mark.
                float top=dialY-144*scale;
                frame.set(r.exactCenterX()-width/2,top,r.exactCenterX()+width/2,top+282*scale);
            }
        }
        @Override public void draw(Canvas canvas){
            paint.setAlpha(alpha);
            if(iris!=null){
                canvas.drawBitmap(plate,null,frame,paint);
            }else if(card){
                int save=canvas.save();
                canvas.clipPath(outline);
                canvas.drawBitmap(plate,null,frame,paint);
                canvas.restoreToCount(save);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(0xfff7bb43);paint.setAlpha(alpha);
                paint.setStrokeWidth(1.6f*scale);
                canvas.drawPath(outline,paint);
                paint.setStyle(Paint.Style.FILL);
            }else{
                int save=canvas.save();
                canvas.scale(frame.width()/378f,scale);
                paint.setShader(sky);
                canvas.drawRect(0,0,378,496,paint);
                paint.setShader(ink);
                canvas.drawRect(0,0,378,496,paint);
                paint.setShader(null);
                drawTuner(canvas);
                canvas.restoreToCount(save);
            }
        }

        // A single printed tuning scale at the foot of the set.
        private void drawTuner(Canvas c){
            paint.setStrokeWidth(1.2f);
            for(int i=0;i<=80;i++){
                float x=29+4*i;
                boolean major=i%16==0;
                paint.setColor(major?0xffe6d8bb:0xff9d9385);
                paint.setAlpha(major?alpha*4/5:alpha/2);
                c.drawLine(x,450,x,major?461:i%4==0?458:454,paint);
                if(major)c.drawText(FREQUENCIES[i/16],x,475,paint);
            }
            paint.setColor(0xffff5d25);paint.setAlpha(alpha);paint.setStrokeWidth(2.4f);
            c.drawLine(209,446,209,473,paint);
            c.drawRect(205,446,213,449,paint);
        }

        @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
        @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private static final String[] FREQUENCIES={"88","92","96","100","104","108"};
    static void cutCorners(Path shape,float w,float h,float d){
        shape.rewind();shape.moveTo(d,2);shape.lineTo(w-2,2);shape.lineTo(w-2,h-d);
        shape.lineTo(w-d,h-2);shape.lineTo(2,h-2);shape.lineTo(2,d);shape.close();
    }
}

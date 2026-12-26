package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.graphics.*;
import java.io.*;

/** Offline frame export for comparing the same phase and speed in each style. */
final class OrbitFrames {
    static void looks(Instrumentation test,MainActivity ui)throws Exception{
        File folder=new File(ui.getCacheDir(),"looks");
        if(!folder.mkdirs()&&!folder.isDirectory())throw new IOException();
        int side=300;
        Bitmap bmp=Bitmap.createBitmap(side*4,side,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);
        LiveOrb[] styles=new LiveOrb[4];
        test.runOnMainSync(()->{
            AirArt mark=new AirArt(ui);mark.layout(0,0,326,110);
            for(int i=0;i<4;i++){
                styles[i]=new LiveOrb(ui,mark,new RectF(0,95,300,205),CallDesign.active().entry(ui.db.prefs),true,i);
                styles[i].layout(0,0,side,side);
            }
        });
        int[] previous=new int[4];
        for(int n=0;n<=300;n++){
            float time=n/60f;
            test.runOnMainSync(()->{
                c.drawColor(0xff020d15);
                for(int i=0;i<4;i++){
                    c.save();c.translate(side*i,0);c.clipRect(0,0,side,side);
                    styles[i].sample(1,time);styles[i].draw(c);c.restore();
                }
            });
            if(n==0 || n==60){
                java.util.Set<Integer> seen=new java.util.HashSet<>();
                for(int i=0;i<4;i++){
                    int hash=1;
                    for(int y=90;y<210;y+=6)for(int x=90;x<210;x+=6)hash=31*hash+bmp.getPixel(side*i+x,y);
                    if(!seen.add(hash) || hash==previous[i])throw new AssertionError("identical orb or frozen motion");
                    previous[i]=hash;
                }
            }
            try(FileOutputStream out=new FileOutputStream(new File(folder,n+".png"))){
                bmp.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
    }
    static void capture(Instrumentation test,MainActivity ui)throws Exception{
        File folder=new File(ui.getCacheDir(),"orbit");
        if(!folder.mkdirs()&&!folder.isDirectory())throw new IOException();
        Bitmap bmp=Bitmap.createBitmap(3*326,236,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);
        LiveOrb[] styles=new LiveOrb[3];
        test.runOnMainSync(()->{
            AirArt mark=new AirArt(ui);
            mark.layout(0,0,326,110);
            for(int i=0;i<3;i++){
                styles[i]=new LiveOrb(ui,mark,new RectF(0,63,326,173),i,true);
                styles[i].layout(0,0,326,236);
            }
        });
        int[] observed=new int[1];
        test.runOnMainSync(()->{
            Bitmap layer=Bitmap.createBitmap(210,210,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(layer);canvas.translate(105,105);
            OrbMaterial material=new OrbMaterial(ui.getResources(),LiveOrb.FLOW);
            material.draw(canvas,new OrbFlow(),.1f,.04f);
            observed[0]=Color.alpha(layer.getPixel(105,105));
        });
        if(observed[0]>22 || observed[0]<5)throw new AssertionError("first cloud opacity jumped: "+observed[0]);
        int entrance=VoiceEmblem.entryMillis();
        int[] region=new int[220*220];
        // Run the same clock as the picker. A dark centre is intentional for a
        // hollow silver ring. Check the mark and its voice pins independently.
        for(int n=0;n<=240;n++){
            float ms=n*(1000f/60)-entrance-LiveOrb.PREVIEW_WAIT;
            test.runOnMainSync(()->{
                c.drawColor(Color.BLACK);
                for(int i=0;i<styles.length;i++){
                    c.save();c.translate(326*i,0);
                    styles[i].previewConnection(ms);
                    styles[i].draw(c);c.restore();
                }
            });
            java.util.Set<Integer> samples=new java.util.HashSet<>();
            for(int i=0;i<styles.length;i++){
                bmp.getPixels(region,0,220,326*i+53,8,220,220);
                int lit=0,shadow=0,centre=0;
                for(int j=0;j<region.length;j++){
                    int g=Color.green(region[j]),x=j%220-110,y=j/220-110;
                    if(g>106)lit++;
                    if(g<60 && x*x+y*y<6400)shadow++;
                    if(g>116 && Math.abs(x)<32 && Math.abs(y)<18)centre++;
                }
                if(lit<650 || shadow<1400 || (ms>=0 && centre<22))
                    throw new AssertionError("lost silhouette/contrast at "+n+" action "+i
                            +" bright="+lit+" shadow="+shadow+" centre="+centre);
                if(ms>235 && ms<375 && !samples.add(java.util.Arrays.hashCode(region)))
                    throw new AssertionError("identical connection animations at "+n+" action "+i);
            }
            try(FileOutputStream out=new FileOutputStream(new File(folder,n+".png"))){
                bmp.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
    }
}

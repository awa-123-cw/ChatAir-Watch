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
                styles[i]=new LiveOrb(ui,mark,new RectF(0,95,300,205),Orbit.SPIRAL,true,i);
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
        int firstLit=Integer.MAX_VALUE;
        for(int n=0;n<=240;n++){
            float time=n/60f;
            float t=Math.max(0,Math.min(1,(time-.50f)*1000/Orbit.ENTER));
            test.runOnMainSync(()->{
                long phase=ui.waveTime;
                ui.waveTime=2000+(int)(1000*Math.min(time,.5f));
                c.drawColor(Color.BLACK);
                for(int i=0;i<3;i++){
                    c.save();c.translate(326*i,0);
                    styles[i].sample(t,Math.max(0,time-.50f-Orbit.ENTER*.001f));
                    styles[i].draw(c);c.restore();
                }
                ui.waveTime=phase;
            });
            if(n==78){
                // The settled pearl needs a wide, soft luminous region inside the
                // silhouette, plus deep shadows. A thin bright outline is insufficient.
                int bright=0,shade=0;
                for(int y=-80;y<=80;y++)for(int x=-80;x<=80;x++)if(x*x+y*y<6400){
                    int rgb=bmp.getPixel(815+x,118+y);
                    if(Color.red(rgb)>152 && Color.green(rgb)>214)bright++;
                    if(Color.green(rgb)<103)shade++;
                }
                if(bright<1750 || shade<1600)throw new AssertionError("missing depth: "+bright+" light / "+shade+" dark");
            }
            if(t>=.42f && t<=.46f){
                // The default transformation should already have a broad luminous
                // interior halfway through the bend, away from the narrow spines.
                int lit=0;
                for(int y=84;y<152;y++)for(int x=129;x<197;x++){
                    if(Color.green(bmp.getPixel(652+x,y))>78)lit++;
                }
                firstLit=Math.min(firstLit,lit);
            }
            if(t>=.34f && t<=.72f){
                for(int i=0;i<3;i++){
                    int luminous=0;
                    for(int y=100;y<136;y++)for(int x=147;x<179;x++)
                        if(Color.green(bmp.getPixel(326*i+x,y))>=32)luminous++;
                    if(luminous<490)throw new AssertionError("hollow core at "+t+" style "+i+" pixels "+luminous);
                }
            }
            try(FileOutputStream out=new FileOutputStream(new File(folder,n+".png"))){
                bmp.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
        if(firstLit<3300 || firstLit==Integer.MAX_VALUE)throw new AssertionError("dark middle, area="+firstLit);
    }
}


package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.graphics.*;
import android.os.SystemClock;
import java.io.*;
import java.util.concurrent.FutureTask;

/** adb shell am instrument -w -e flow orbQA <app>.test/info.flyun.chatair.watch.CrownDeviceTest */
final class OrbConnectionTest {
    private final MainActivity ui;
    private final Instrumentation runner;
    private LiveOrb orb;
    private final Bitmap pixels=Bitmap.createBitmap(378,496,Bitmap.Config.ARGB_8888);
    private final File dir;
    private final StringBuilder report=new StringBuilder();
    OrbConnectionTest(Instrumentation runner,MainActivity ui){
        this.ui=ui;this.runner=runner;dir=new File(ui.getCacheDir(),"orbqa");
    }
    private void render(Runnable action) throws Exception {
        FutureTask<Void> task=new FutureTask<>(()->{
            action.run(); pixels.eraseColor(0); orb.draw(new Canvas(pixels));
        },null);
        runner.runOnMainSync(task);task.get();
    }
    private void create(ThemePalette t,boolean preview){
        ui.applyTheme(t);ui.waveEnabled=true;
        AirArt art=new AirArt(ui);art.layout(0,0,330,114);
        orb=new LiveOrb(ui,art,new RectF(24,88,354,202),Orbit.SPIRAL,preview,LiveOrb.FLOW);
        orb.layout(0,0,378,496);
    }
    private int capture(String name)throws IOException{
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){
            pixels.compress(Bitmap.CompressFormat.PNG,100,out);
        }
        // Include hollow rings and non-circular marks. Ignore the low-opacity bloom.
        int[] data=new int[378*496];pixels.getPixels(data,0,378,0,0,378,496);
        int left=378,top=496,right=-1,bottom=-1;
        for(int i=0;i<data.length;i++)if(Color.alpha(data[i])>128){
            int x=i%378,y=i/378;
            left=Math.min(left,x);right=Math.max(right,x);
            top=Math.min(top,y);bottom=Math.max(bottom,y);
        }
        int width=Math.max(right-left,bottom-top)+1;
        report.append(name).append('=').append(width).append(' ');
        if(pixels.getPixel(0,0)!=0 || pixels.getPixel(377,495)!=0)throw new AssertionError("opaque frame");
        return width;
    }
    private java.util.BitSet silhouette(){
        java.util.BitSet mask=new java.util.BitSet();
        for(int y=108;y<389;y+=2)for(int x=49;x<330;x+=2)
            if(Color.alpha(pixels.getPixel(x,y))>128)mask.set(y*378+x);
        if(mask.cardinality()<600)throw new AssertionError("empty mark "+report);
        return mask;
    }
    private static int difference(java.util.BitSet a,java.util.BitSet b){
        java.util.BitSet xor=(java.util.BitSet)a.clone();xor.xor(b);return xor.cardinality();
    }
    String run()throws Exception{
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("no frame directory");
        ThemePalette old=ThemePalette.active;boolean effects=ui.waveEnabled;
        try{
            render(()->create(ThemePalette.ALL[0],false));int first=capture("first");
            SystemClock.sleep(900);
            render(()->{});int waiting=capture("waiting");
            runner.runOnMainSync(orb::connected);
            SystemClock.sleep(175);render(()->{});int middle=capture("expanding");
            SystemClock.sleep(900);render(orb::connected);int full=capture("connected");
            render(()->orb.connecting(true));int retry=capture("retry");
            if(first<70||first>100||first!=waiting||first!=retry||middle<=first||middle>=full||full<155||full>205||first>full*.52f)
                throw new AssertionError(report.toString());
            java.util.BitSet[] live=new java.util.BitSet[4],preview=new java.util.BitSet[4];
            for(ThemePalette t:ThemePalette.ALL){
                int id=t.id;
                render(()->create(t,false));int compact=capture("compact"+id);
                render(()->{ui.waveEnabled=false;orb.connected();});int settled=capture("live"+id);
                if(settled<145||settled>205||compact<settled*.44f||compact>settled*.52f)
                    throw new AssertionError("reduced motion "+report);
                live[id]=silhouette();
                render(()->{create(t,true);orb.previewConnection(-480);});int small=capture("previewSmall"+id);
                render(()->orb.previewConnection(1200));int large=capture("preview"+id);
                if(small<85||small>large*.62f||large>277)throw new AssertionError("preview scale "+report);
                preview[id]=silhouette();
                render(()->orb.previewConnection(2100));capture("answer"+id);
                if(difference(preview[id],silhouette())<120)throw new AssertionError("no answer response "+id);
                for(int j=0;j<id;j++)if(difference(live[id],live[j])<400||difference(preview[id],preview[j])<400)
                    throw new AssertionError("similar silhouettes "+j+" and "+id+" "+report);
            }
            return "\nPASS orb pixels "+report;
        }finally{runner.runOnMainSync(()->{ui.applyTheme(old);ui.waveEnabled=effects;});}
    }
}

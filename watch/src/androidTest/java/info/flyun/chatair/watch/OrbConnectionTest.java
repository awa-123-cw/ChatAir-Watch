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
        int width=0;
        for(int x=0;x<378;x++)if(Color.alpha(pixels.getPixel(x,259))>128)width++;
        report.append(name).append('=').append(width).append(' ');
        if(pixels.getPixel(0,0)!=0 || pixels.getPixel(377,495)!=0)throw new AssertionError("opaque frame");
        return width;
    }
    private int[] mean(int y){
        int[] rgb=new int[3];
        for(int i=0;i<60;i++)for(int j=0;j<60;j++){
            int p=pixels.getPixel(159+i,y-30+j);
            rgb[0]+=Color.red(p);rgb[1]+=Color.green(p);rgb[2]+=Color.blue(p);
        }
        for(int c=0;c<3;c++)rgb[c]/=3600;
        return rgb;
    }
    private static int distance(int[] a,int[] b){
        return Math.abs(a[0]-b[0])+Math.abs(a[1]-b[1])+Math.abs(a[2]-b[2]);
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
            if(first<80||first>100||first!=waiting||first!=retry||middle<=first||middle>=full||full<180||full>195)
                throw new AssertionError(report.toString());
            int[][] live=new int[4][],preview=new int[4][];
            for(ThemePalette t:ThemePalette.ALL){
                int id=t.id;
                render(()->{create(t,false);ui.waveEnabled=false;orb.connected();});
                if(capture("live"+id)!=full)throw new AssertionError("reduced motion "+report);
                live[id]=mean(259);
                render(()->{create(t,true);orb.previewConnection(-480);});int small=capture("previewSmall"+id);
                render(()->orb.previewConnection(1200));int large=capture("preview"+id);
                if(small<100||small>large*.55f)throw new AssertionError("preview scale "+report);
                preview[id]=mean(248);
                report.append(java.util.Arrays.toString(live[id])).append(' ');
                for(int j=0;j<id;j++)if(distance(live[id],live[j])<24||distance(preview[id],preview[j])<24)
                    throw new AssertionError("similar orb interiors "+j+" and "+id+" "+report);
            }
            return "\nPASS orb pixels "+report;
        }finally{runner.runOnMainSync(()->{ui.applyTheme(old);ui.waveEnabled=effects;});}
    }
}

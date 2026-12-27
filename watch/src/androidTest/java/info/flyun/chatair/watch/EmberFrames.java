package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.FutureTask;

/** Offline checks of the outer mechanisms and the eight-blade connection, independent of the iris.
 * Use -e flow emberFrames to additionally export the picker at 30 fps on a clean emulator. */
final class EmberFrames {
    private final Instrumentation test;
    private final MainActivity ui;
    private final File dir;

    EmberFrames(Instrumentation test,MainActivity ui){
        this.test=test;
        this.ui=ui;
        dir=new File(ui.getCacheDir(),"ember");
    }
    private void draw(Runnable work)throws Exception{
        FutureTask<Void> task=new FutureTask<>(work,null);
        test.runOnMainSync(task);
        task.get();
    }
    private void write(Bitmap b,String name)throws Exception{
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){
            if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new AssertionError("PNG "+name);
        }
    }
    private int[] frame(VoiceEmblem e,OrbFlow f,float progress,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.translate(240,240);c.scale(2,2);
        draw(()->e.draw(c,f,1,progress,0));
        int[] data=new int[480*480];
        b.getPixels(data,0,480,0,0,480,480);
        if(name!=null)write(b,name);
        b.recycle();
        return data;
    }
    private static int changed(int[] a,int[] b,int min,int max){
        int n=0;
        for(int i=0;i<a.length;i++){
            int x=i%480-240,y=i/480-240,r2=x*x+y*y;
            if(r2<min*min*4 || r2>max*max*4)continue;
            if(Math.abs(Color.green(a[i])-Color.green(b[i]))>24
                    || Math.abs(Color.alpha(a[i])-Color.alpha(b[i]))>30)n++;
        }
        return n;
    }
    private void check()throws Exception{
        for(int look=0;look<4;look++){
            OrbFlow f=new OrbFlow();
            f.phase=1.51f;
            VoiceEmblem e=new VoiceEmblem(ui,look,2);
            int[] rest=frame(e,f,1,"rest"+look);
            int[] plain=frame(new VoiceEmblem(ui,look,0),f,1,null);
            if(!java.util.Arrays.equals(plain,rest))throw new AssertionError("shutter left on "+look);
            int[] pilot=frame(e,f,0,look==2?"pilot":null);
            int[] lock=frame(e,f,.34f,look==2?"lock":null);
            int[] release=frame(e,f,.62f,look==2?"release":null);
            if(changed(pilot,lock,2,42)<1800 || changed(lock,release,2,42)<2400
                    || changed(release,rest,2,42)<1400)throw new AssertionError("shutter stuck "+look);
            if(look<2)continue;
            f.input=1;f.energy=.91f;f.swell=.66f;
            int[] talk=frame(e,f,1,"input"+look);
            f.input=0;f.thinking=1;f.energy=f.swell=0;
            int[] think=frame(e,f,1,"think"+look);
            f.thinking=0;f.answer=1;f.energy=.91f;f.swell=.66f;
            int[] reply=frame(e,f,1,"reply"+look);
            if(changed(rest,talk,64,108)<4500 || changed(talk,reply,64,108)<4500
                    || changed(rest,think,64,108)<4500)throw new AssertionError("stationary mechanism "+look);
        }
    }
    private void movie(int look)throws Exception{
        AirArt art=new AirArt(ui);
        LiveOrb[] mark=new LiveOrb[1];
        draw(()->{
            art.layout(0,0,326,110);
            mark[0]=new LiveOrb(ui,art,new RectF(26,59,352,169),2,true,look);
            mark[0].layout(0,0,378,228);
        });
        Bitmap output=Bitmap.createBitmap(912,912,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(output);
        c.scale(4,4);c.translate(-75,0);
        for(int i=0;i<=162;i++){
            float ms=(i-9)*1000f/30;
            draw(()->{
                output.eraseColor(0);
                mark[0].previewConnection(ms);
                mark[0].draw(c);
            });
            write(output,look+"-"+i);
        }
        output.recycle();
    }
    String run(boolean capture)throws Exception{
        if(!(Build.MODEL.contains("sdk_") || Build.FINGERPRINT.contains("generic"))
                || !ui.db.prefs.getAll().isEmpty() || ui.db.chats.count()!=0)
            throw new AssertionError("use an isolated empty emulator package");
        if(!dir.isDirectory() && !dir.mkdirs())throw new AssertionError("no frame directory");
        ThemePalette original=ThemePalette.active;
        try{
            draw(()->{ui.applyTheme(ThemePalette.ALL[ThemePalette.EMBER]);ui.waveEnabled=true;});
            check();
            if(capture){
                for(ThemePalette theme:ThemePalette.ALL){
                    draw(()->{ui.applyTheme(theme);ui.home();ui.motion.finish();});
                    SystemClock.sleep(460);
                    Bitmap home=test.getUiAutomation().takeScreenshot();
                    write(home,"home"+theme.id);home.recycle();
                }
                movie(2);movie(3);
            }
            return "\nPASS Ember shutter phases, clean handoff, outer voice response"+(capture?", 326 frames":"");
        }finally{draw(()->{ui.applyTheme(original);ui.refreshEffects();});}
    }
}

package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Run with -e flow callScene on a blank emulator. No service or microphone needed. */
final class CallSceneTest {
    private final Instrumentation runner;
    private final MainActivity ui;

    CallSceneTest(Instrumentation runner,MainActivity ui){
        this.runner=runner;this.ui=ui;
    }

    String run() throws Exception {
        check(ui.db.prefs.getAll().isEmpty() && ui.db.chats.count()==0,"requires empty fixture profile");
        ThemePalette original=ThemePalette.active;
        try{
            for(ThemePalette theme:ThemePalette.ALL){
                runner.runOnMainSync(()->{ui.applyTheme(theme);ui.home();});
                Bitmap[] firstPlate=new Bitmap[1];
                // Reopen from the same home screen to catch stale overlays and listeners.
                for(int pass=0;pass<2;pass++){
                    await("open",()->{
                        if(!ui.art.isLaidOut() || !ui.art.isShown() || ui.motion.running())return false;
                        check(find(ui.root,CallBackdrop.class)==null,"backdrop on home");
                        check(ui.art.isEnabled() && ui.art.isClickable() && ui.art.performClick(),"home call button");
                        return true;
                    });
                    await("expanded call",()->{
                        View hang=find(ui.root,"挂断");
                        if(hang==null || !hang.isLaidOut() || hang.getAlpha()!=1)return false;
                        check(find(ui.root,"配置")!=null && !ui.art.isShown(),"expected unconfigured call");
                        if(ui.illustration!=null){
                            Bitmap plate=ui.illustration.callPlate;
                            if(plate==null)return false;
                            if(firstPlate[0]==null)firstPlate[0]=plate;
                            check(firstPlate[0]==plate,"decoded the same backdrop twice");
                        }
                        verifyLayers(theme);
                        check(hang.isShown() && hang.isEnabled() && hang.performClick(),"hang up");
                        return true;
                    });
                    await("restore home",()->ui.art.isShown() && ui.root.getChildCount()==1
                            && ui.root.getChildAt(0)==ui.layout && ui.layout.getForeground()==null
                            && ui.layout.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                            && ui.back==null && ui.effectsChanged==null && ui.root.light==1
                            && find(ui.root,LiveOrb.class)==null && find(ui.root,CallBackdrop.class)==null
                            && find(ui.root,"挂断")==null);
                }
            }
            return "\nPASS four call scenes, sound response, caption clearance, hangup and reuse";
        }finally{
            runner.runOnMainSync(()->{ui.calls.stop();ui.applyTheme(original);});
        }
    }

    private void verifyLayers(ThemePalette theme){
        View orb=find(ui.root,LiveOrb.class),scene=find(ui.root,CallBackdrop.class);
        check(orb!=null && orb.isShown() && orb.isClickable(),"missing interactive orb");
        ViewGroup overlay=(ViewGroup)orb.getParent();
        check(overlay.getParent()==ui.root,"orb outside call overlay");
        if(theme.id==ThemePalette.CURRENT || theme.id==ThemePalette.PORCELAIN){
            check(scene==null && overlay.indexOfChild(orb)==0,"unexpected extra background");
            return;
        }
        check(scene!=null && scene.getParent()==overlay && overlay.indexOfChild(scene)<overlay.indexOfChild(orb),
                "backdrop must be behind the orb");
        check(((LiveOrb)orb).backdrop==scene,"orb does not drive this backdrop");
        check(scene.isShown() && scene.getAlpha()==1 && !scene.isClickable() && !scene.isFocusable()
                && !scene.isLongClickable(),"backdrop visibility or interaction");
        int w=scene.getWidth(),h=scene.getHeight();
        check(w==overlay.getWidth() && h==overlay.getHeight(),"incomplete backdrop");
        Bitmap frame=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Bitmap loud=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try{
            // Draw only the backdrop so the orb and buttons cannot mask an empty scene.
            CallBackdrop background=(CallBackdrop)scene;
            OrbFlow signal=new OrbFlow();
            long tick=SystemClock.uptimeMillis()+50;
            background.update(signal,tick);
            scene.draw(new Canvas(frame));
            check(contrast(frame,0,h/3,w/5,2*h/3) && contrast(frame,4*w/5,h/3,w,2*h/3)
                    && contrast(frame,0,3*h/4,w,h),"flat side or bottom region");
            // Fix the animation phase, varying only the voice level.
            signal.energy=1;
            background.update(signal,tick+50);
            scene.draw(new Canvas(loud));
            int changed=0;
            for(int y=0;y<h;y+=2)for(int x=0;x<w;x+=2){
                if(frame.getPixel(x,y)==loud.getPixel(x,y))continue;
                check(y>=h*150/496,"voice lights flashing behind captions");
                changed++;
            }
            check(changed>30,"backdrop ignores sound");
        }finally{frame.recycle();loud.recycle();}
    }

    private static boolean contrast(Bitmap frame,int left,int top,int right,int bottom){
        int min=765,max=0;
        for(int y=top;y<bottom;y+=3)for(int x=left;x<right;x+=3){
            int c=frame.getPixel(x,y),light=Color.red(c)+Color.green(c)+Color.blue(c);
            min=Math.min(min,light);max=Math.max(max,light);
            if(max-min>120)return true;
        }
        return false;
    }

    private static View find(View view,Object key){
        if(key.equals(view.getClass()) || key.equals(view.getContentDescription()))return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View hit=find(group.getChildAt(i),key);
                if(hit!=null)return hit;
            }
        }
        return null;
    }

    private void await(String stage,Callable<Boolean> condition) throws Exception {
        long deadline=SystemClock.uptimeMillis()+5000;
        do{
            FutureTask<Boolean> task=new FutureTask<>(condition);
            runner.runOnMainSync(task);
            if(task.get())return;
            SystemClock.sleep(35);
        }while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError(ThemePalette.active.name+" timeout: "+stage);
    }

    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(ThemePalette.active.name+" "+message);
    }
}

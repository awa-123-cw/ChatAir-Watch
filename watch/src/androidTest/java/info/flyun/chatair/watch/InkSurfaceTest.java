package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Spanned;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Real hardware-rendered frames, isolated emulator only. No providers, persisted turns or microphone. */
final class InkSurfaceTest {
    private final Instrumentation runner;
    private MainActivity ui;
    private File folder;
    private TextView row;
    private LiveCaptions captions;
    private ReplyPreview preview;
    private int id;
    private boolean frames;
    private static final String OPEN="风停了，";
    private static final String LINE=OPEN+"海面亮起一盏小灯。";

    InkSurfaceTest(Instrumentation runner){this.runner=runner;}

    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private <T> T read(Callable<T> work)throws Exception{
        FutureTask<T> task=new FutureTask<>(work);
        runner.runOnMainSync(task);
        return task.get();
    }
    private void edit(Runnable action)throws Exception{
        read(()->{action.run();return true;});
    }
    private void paint()throws Exception{
        java.util.concurrent.CountDownLatch next=new java.util.concurrent.CountDownLatch(1);
        edit(()->{
            if(Build.VERSION.SDK_INT>=29 && ui.root.isHardwareAccelerated()){
                ui.root.getViewTreeObserver().registerFrameCommitCallback(next::countDown);
                ui.root.invalidate();
            }else ui.root.postOnAnimation(()->ui.root.postOnAnimation(next::countDown));
        });
        check(next.await(3,java.util.concurrent.TimeUnit.SECONDS),"render timeout");
        SystemClock.sleep(25);
    }
    private Bitmap grab(String tag)throws Exception{
        paint();
        Bitmap bmp=runner.getUiAutomation().takeScreenshot();
        check(bmp!=null,"display capture failed");
        if(Build.VERSION.SDK_INT>=26 && bmp.getConfig()==Bitmap.Config.HARDWARE)
            bmp=bmp.copy(Bitmap.Config.ARGB_8888,false);
        if(frames){
            File dst=new File(folder,id+"-"+tag+".png");
            try(FileOutputStream out=new FileOutputStream(dst)){bmp.compress(Bitmap.CompressFormat.PNG,100,out);}
        }
        return bmp;
    }
    private static int difference(Bitmap a,Bitmap b,int y0,int y1){
        int count=0;
        for(int y=y0;y<y1;y++)for(int x=0;x<a.getWidth();x++){
            int x0=a.getPixel(x,y),x1=b.getPixel(x,y);
            if(Math.abs((x0>>8&255)-(x1>>8&255))>8)count++;
        }
        return count;
    }
    private void click(String label){
        ArrayList<View> views=new ArrayList<>();
        ui.root.findViewsWithText(views,label,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        for(View v:views)if(label.contentEquals(v.getContentDescription()) && v.performClick()){
            ui.motion.finish();return;
        }
        throw new AssertionError("No action "+label);
    }
    private void picker()throws Exception{
        edit(()->click("视觉主题 "+ThemePalette.active.name));
        paint();
        edit(()->{
            java.util.HashSet<android.graphics.Typeface> titles=new java.util.HashSet<>();
            java.util.HashSet<android.graphics.Typeface> paragraphs=new java.util.HashSet<>();
            for(String name:ThemePalette.NAMES){
                ArrayList<View> labels=new ArrayList<>();
                ui.content.findViewsWithText(labels,name,View.FIND_VIEWS_WITH_TEXT);
                check(labels.size()==1,"theme title "+name);
                TextView title=(TextView)labels.get(0);
                TextView detail=(TextView)((ViewGroup)title.getParent()).getChildAt(1);
                check(title.getLineCount()==1 && detail.getLineCount()==1,"wrapped style sample "+name);
                titles.add(title.getTypeface());
                paragraphs.add(detail.getTypeface());
            }
            check(titles.size()==4 && paragraphs.size()==3,"picker should show each theme's own type");
        });
        if(frames && id==0)grab("picker").recycle();
        edit(()->click("返回"));
        paint();
    }
    private void settings()throws Exception{
        edit(()->{ui.applyTheme(ThemePalette.get(id));ui.home();ui.motion.finish();});
        paint();
        if(frames)grab("home").recycle();
        edit(()->click("设置"));
        paint();
        Bitmap initial=grab("settings");
        check(read(()->ui.root.title.getLayout().getEllipsisCount(0)==0),"title truncated "+id);
        check(read(()->(ui.layout instanceof FrostedLayout)==(id<2)),"glass theme scope");
        picker();
        if(id>=2)return;
        int top=read(()->ui.scroll.getTop());
        edit(()->ui.scroll.scrollTo(0,ui.px(168)));
        Bitmap behind=grab("frost");
        check(difference(initial,behind,0,top-4)>ui.px(500),"no rows under glass "+id);
        if(frames){
            for(int frame=0;frame<53;frame++){
                final int offset=frame;
                edit(()->ui.scroll.scrollTo(0,ui.px(251f*Orbit.smooth(offset,3,49))));
                grab("roll"+frame).recycle();
            }
        }
        edit(()->ui.scroll.scrollTo(0,0));
        Bitmap restored=grab("reset");
        check(difference(initial,restored,0,top-4)<70,"stale blur after returning to top");
        edit(()->click("语音与生图"));
        paint();
        edit(()->ui.scroll.scrollTo(0,ui.px(112)));
        Bitmap second=grab("services");
        check(difference(initial,second,0,top-4)>500,"nested header missing");
    }
    private boolean animated(TextView label){
        CharSequence value=label.getText();
        return value instanceof Spanned && ((Spanned)value).getSpans(0,value.length(),ReplyInk.class).length>0;
    }
    private void preview(boolean voice)throws Exception{
        if(voice){
            edit(()->{ui.home();ui.motion.finish();});
            paint();
            edit(()->{
                ui.calls.open();
                ViewGroup overlay=(ViewGroup)ui.root.getChildAt(ui.root.getChildCount()-1);
                captions=null;
                for(int i=0;i<overlay.getChildCount();i++){
                    View view=overlay.getChildAt(i);
                    if(view instanceof LiveCaptions)captions=(LiveCaptions)view;
                }
                check(captions!=null,"missing actual call captions");
            });
            SystemClock.sleep(VoiceEmblem.entryMillis()+100);
        }else{
            edit(()->{
                ui.room.fresh(MainActivity.FREE,ui::home,false);ui.motion.finish();
                ui.content.removeAllViews();
                ui.para("请用一句话描写夜晚。",ui.bodySize()-2,WatchUi.SOFT);
                ui.para("助手",20,WatchUi.ACCENT);
                row=ui.para("",ui.bodySize(),WatchUi.INK);
                preview=new ReplyPreview(ui,row);
            });
        }
        paint();
        edit(()->{
            if(voice){
                captions.snapshot(true,"a",OPEN,false);
                row=(TextView)((ViewGroup)captions.getChildAt(0)).getChildAt(0);
            }else preview.show(OPEN);
            ReplyInk.sample(row,720);
            if(voice)captions.snapshot(true,"a",LINE,false);else preview.show(LINE);
            check(animated(row),"no initial ink in "+id+" voice "+voice);
            ReplyInk.sample(row,0);
        });
        paint();
        String type=voice?"live":"chat";
        int[] pos=read(()->{
            int[] loc=new int[2];row.getLocationOnScreen(loc);
            return new int[]{loc[1],loc[1]+row.getHeight(),row.getLineCount()};
        });
        Bitmap before=grab(type+"-start");
        if(frames)for(int i=0;i<5;i++)frame(type,i);
        edit(()->ReplyInk.sample(row,166));
        Bitmap mid=grab(type+"-mid");
        if(frames)for(int i=5;i<=19;i++)frame(type,i);
        edit(()->ReplyInk.sample(row,720));
        Bitmap done=grab(type+"-done");
        int start=Math.max(0,pos[0]),end=Math.min(pos[1],done.getHeight());
        check(difference(before,mid,start,end)>45 && difference(mid,done,start,end)>45,
                "unchanged glyphs "+id+" "+type);
        edit(()->{
            check(row.getLineCount()==pos[2] && !animated(row),"layout changed or ink pending");
            check(row.getText().toString().endsWith(LINE),"missing characters");
            if(voice){
                captions.snapshot(true,"a","已修正",true);
                check(!animated(row) && row.getText().toString().endsWith("已修正"),"revision replayed");
                captions.snapshot(false,"u","轮到我说。",false);
                check(!animated((TextView)((ViewGroup)captions.getChildAt(0)).getChildAt(1)),"user text animated");
                ui.calls.stop();
            }else{
                ui.waveEnabled=false;
                preview.show(LINE+"下一句。");
                check(!animated(row),"effects off");
                preview.finish();ui.refreshEffects();
            }
        });
    }
    private void frame(String type,int index)throws Exception{
        edit(()->ReplyInk.sample(row,Math.round(index*1000f/30)));
        grab(type+index).recycle();
    }
    void run(Bundle results,boolean frames)throws Exception{
        check(Build.MODEL.contains("sdk_")||Build.FINGERPRINT.contains("generic"),"emulator only");
        this.frames=frames;
        ui=(MainActivity)runner.startActivitySync(new Intent(runner.getTargetContext(),MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            check(ui.db.prefs.getAll().isEmpty(),"isolated package required");
            folder=new File(ui.getCacheDir(),"ink");
            if(frames)check(folder.isDirectory() || folder.mkdir(),"frame directory");
            paint();
            for(id=0;id<4;id++){
                settings();preview(false);preview(true);
            }
            results.putString("stream","\nPASS frosted headers, typography, four chat and four voice ink sequences, corrections and reduced motion");
        }finally{runner.runOnMainSync(ui::finish);}
    }
}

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
        render(action,1);
    }
    private void render(Runnable action,float parentScale) throws Exception {
        FutureTask<Void> task=new FutureTask<>(()->{
            action.run();pixels.eraseColor(0);
            Canvas c=new Canvas(pixels);
            // Direct View.draw omits the transform normally applied by its parent.
            if(parentScale!=1)c.scale(parentScale,parentScale,orb.getWidth()*.5f,orb.getHeight()*.522f);
            orb.draw(c);
        },null);
        runner.runOnMainSync(task);task.get();
    }
    private void create(ThemePalette t,boolean preview){
        if(ThemePalette.active!=t)ui.applyTheme(t);
        ui.waveEnabled=true;
        create(preview,0,0,378,496);
    }
    private void create(boolean preview,int look,int entry,int width,int height){
        AirArt art=new AirArt(ui);art.layout(0,0,330,114);
        orb=new LiveOrb(ui,art,new RectF(24,88,354,202),entry,preview,look);
        orb.layout(0,0,width,height);
        if(preview)orb.sample(1,0);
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

    private int[] crop(int x,int y,int side,String name){
        int[] data=new int[side*side];
        pixels.getPixels(data,0,side,x-side/2,y-side/2,side,side);
        int visible=0;
        for(int pixel:data)if(Color.alpha(pixel)>128)visible++;
        if(visible<data.length/24)throw new AssertionError("empty or tiny "+name+" pixels="+visible);
        return data;
    }
    // Compare substantially changed pixels relative to the visible mark. Color
    // counts too: moving shutters and light sweeps can share an outer silhouette.
    private static void distinct(int[] a,int[] b,String name){
        int visible=0,changed=0;
        for(int i=0;i<a.length;i++){
            int p=a[i],q=b[i];
            if(Math.max(Color.alpha(p),Color.alpha(q))<=128)continue;
            visible++;
            if(Math.abs(Color.alpha(p)-Color.alpha(q))>32 || Math.abs(Color.red(p)-Color.red(q))>32
                    || Math.abs(Color.green(p)-Color.green(q))>32 || Math.abs(Color.blue(p)-Color.blue(q))>32)
                changed++;
        }
        if(changed*50<visible)throw new AssertionError("similar "+name+" "+changed+"/"+visible);
    }
    private int[] badge(ThemePalette theme)throws Exception{
        // The 378x496 call gives the volume panel its maximum 0.36 scale.
        float scale=.36f;
        int x=pixels.getWidth()/2,y=Math.round(pixels.getHeight()*.522f),side=86;
        render(()->{},scale);
        int[] simpleShrink=crop(x,y,side,theme.name+" scaled");
        render(()->{orb.setScaleX(scale);orb.setScaleY(scale);},scale);
        int[] small=crop(x,y,side,theme.name+" badge");
        distinct(small,simpleShrink,theme.name+" badge vs scaled full orb");
        capture("badge"+theme.id);
        return small;
    }
    // Bypass LiveOrb's breathing and response scale. Keep the same phase and
    // canvas transform so the emblem itself has to communicate each state.
    private int[] emblemFrame(VoiceEmblem emblem,OrbFlow f,float scale,boolean badge,String label){
        int side=Math.round(240*scale),center=side/2;
        pixels.eraseColor(0);
        Canvas c=new Canvas(pixels);
        c.translate(center,center);c.scale(scale,scale);
        if(badge)emblem.badge(c,f,1f);
        else emblem.draw(c,f,1f,1f,0f);
        return crop(center,center,side,label);
    }
    private void stateResponses(ThemePalette theme){
        String[] looks=CallDesign.forTheme(theme.id).looks;
        String[] states={"neutral","input","thinking","answer"};
        for(int look=0;look<looks.length;look++){
            VoiceEmblem emblem=new VoiceEmblem(ui,look,0);
            String label=theme.name+" "+looks[look]+" ";
            int[][] frames=new int[states.length][];
            for(int i=0;i<states.length;i++){
                OrbFlow f=new OrbFlow();
                f.phase=1.27f;f.tide=.83f;f.energy=.6f;f.swell=.48f;
                if(i==1)f.input=1;
                if(i==2)f.thinking=1;
                if(i==3)f.answer=1;
                frames[i]=emblemFrame(emblem,f,.6f,false,label+states[i]);
                for(int j=0;j<i;j++)distinct(frames[i],frames[j],label+states[i]+" vs "+states[j]);
            }
            // A fade alone must not fold or rotate the outgoing artwork.
            OrbFlow f=new OrbFlow();
            int[] full=emblemFrame(emblem,f,.6f,false,label+"full");
            pixels.eraseColor(0);
            Canvas c=new Canvas(pixels);
            c.translate(72,72);c.scale(.6f,.6f);
            emblem.draw(c,f,1,1,0,.5f);
            int[] faded=crop(72,72,144,label+"fade");
            for(int i=0;i<full.length;i++)if(Color.alpha(faded[i])>Color.alpha(full[i])+3)
                throw new AssertionError(label+"moved during badge fade");
        }
        VoiceEmblem emblem=new VoiceEmblem(ui,0,0);
        for(float scale:new float[]{.24f,.36f}){
            String label=theme.name+" badge "+scale+" ";
            OrbFlow f=new OrbFlow();
            int[] silent=emblemFrame(emblem,f,scale,true,label+"silent");
            f.energy=1;f.swell=.8f;
            int[] loud=emblemFrame(emblem,f,scale,true,label+"loud");
            f.energy=f.swell=0;f.quiet=1;
            int[] quiet=emblemFrame(emblem,f,scale,true,label+"quiet");
            distinct(loud,silent,label+"loud vs silent");
            distinct(quiet,silent,label+"quiet vs silent");
            distinct(quiet,loud,label+"quiet vs loud");
        }
    }
    private int combinations(ThemePalette theme)throws Exception{
        CallDesign d=CallDesign.forTheme(theme.id);
        int[][][] settled=new int[d.entries.length][d.looks.length][];
        int count=0;
        for(int look=0;look<d.looks.length;look++){
            int[][] middle=new int[d.entries.length][];
            for(int entry=0;entry<d.entries.length;entry++){
                int l=look,e=entry;
                String label=theme.name+" "+d.looks[l]+" "+d.entries[e];
                render(()->{
                    create(true,l,e,346,148);
                    if(orb.duration!=d.duration(e))throw new AssertionError("duration "+label);
                    orb.previewConnection(-480);
                });
                int[] wait=crop(173,74,148,label+" waiting");
                for(int tick=1;tick<=9+OrbFlow.PREVIEW_MS/100;tick++){
                    float ms=tick<10?orb.duration*tick*.1f:orb.duration+100*(tick-9);
                    render(()->orb.previewConnection(ms));
                    for(int x=0;x<346;x++){
                        if(Color.alpha(pixels.getPixel(x,0))>128 || Color.alpha(pixels.getPixel(x,147))>128)
                            throw new AssertionError("preview clips "+label+" at "+ms+"ms, x="+x);
                    }
                }
                // Hold phase and loudness constant. Different durations alone
                // must not make two otherwise identical actions pass this test.
                render(()->{orb.previewConnection(orb.duration*.42f);orb.sample(1,0);});
                middle[e]=crop(173,74,148,label+" entering");
                for(int j=0;j<e;j++)distinct(middle[e],middle[j],label+" vs "+d.entries[j]);
                render(()->{orb.previewConnection(orb.duration);orb.sample(1,0);});
                int[] full=settled[e][l]=crop(173,74,148,label+" connected");
                distinct(wait,full,label+" waiting vs connected");
                for(int j=0;j<l;j++)distinct(full,settled[e][j],label+" vs "+d.looks[j]);
                count++;
            }
        }
        return count;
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
            if(first<120||first>176||first!=waiting||first!=retry||middle<=first||middle>=full||full<155||full>205)
                throw new AssertionError(report.toString());
            java.util.BitSet[] live=new java.util.BitSet[4],preview=new java.util.BitSet[4];
            int[][] badges=new int[ThemePalette.ALL.length][];
            int tested=0;
            for(ThemePalette t:ThemePalette.ALL){
                int id=t.id;
                render(()->create(t,false));int compact=capture("compact"+id);
                render(()->{ui.waveEnabled=false;orb.connected();});int settled=capture("live"+id);
                if(settled<145||settled>205||compact<115||compact<settled*.66f||compact>settled*1.07f)
                    throw new AssertionError("reduced motion "+report);
                live[id]=silhouette();
                badges[id]=badge(t);
                for(int j=0;j<id;j++)distinct(badges[id],badges[j],"badges "+t.name+" / "+ThemePalette.ALL[j].name);
                render(()->{create(t,true);orb.previewConnection(-480);});int small=capture("previewSmall"+id);
                render(()->orb.previewConnection(1200));int large=capture("preview"+id);
                if(small<146||small<large*.62f||small>large*1.10f||large>277)throw new AssertionError("preview scale "+report);
                preview[id]=silhouette();
                render(()->orb.previewConnection(orb.duration+700));
                if(!"你在说话".equals(orb.previewStatus()))throw new AssertionError(t.name+" input");
                render(()->orb.previewConnection(orb.duration+1650));
                if(!"思考中".equals(orb.previewStatus()))throw new AssertionError(t.name+" thinking");
                render(()->orb.previewConnection(orb.duration+2600));capture("answer"+id);
                if(!"回答中".equals(orb.previewStatus()))throw new AssertionError(t.name+" answer");
                if(difference(preview[id],silhouette())<120)throw new AssertionError("no answer response "+id);
                for(int j=0;j<id;j++)if(difference(live[id],live[j])<400||difference(preview[id],preview[j])<400)
                    throw new AssertionError("similar silhouettes "+j+" and "+id+" "+report);
                stateResponses(t);
                tested+=combinations(t);
            }
            return "\nPASS "+tested+" look/entry combinations, "+badges.length+" badges, orb pixels "+report;
        }finally{runner.runOnMainSync(()->{ui.applyTheme(old);ui.waveEnabled=effects;});}
    }
}

package info.flyun.chatair.watch;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.text.style.StyleSpan;
import android.view.*;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


/** Independent watch UI. No foreground service, periodic timer or wake lock. */
public final class MainActivity extends WatchUi {
    static final String FREE="自由问答";
    static final String[] MODES={"数学","物理","化学","翻译","润色","摘要"};
    private static final String[] HINTS={"输入方程或题目","输入已知条件和问题","输入化学式或问题","粘贴或输入原文","输入需要润色的文字","输入待总结内容"};
    static final String[] SYMBOLS={"sum","atom","beaker","lang","edit","list"};
    private final ExecutorService keys=Executors.newSingleThreadExecutor();
    final ChatPages chats=new ChatPages(this);
    final Profiles profiles=new Profiles(this);
    final Conversation room=new Conversation(this);
    final ServicePages services=new ServicePages(this);
    final VoiceInput voice=new VoiceInput(this);
    final ImageStudio images=new ImageStudio(this);
    final CallPage calls=new CallPage(this);
    private Runnable afterSetup;
    static String hint(String mode){
        int i=Arrays.asList(MODES).indexOf(mode);
        return i<0?"在这里打字…":HINTS[i];
    }
    void background(Runnable task){if(!keys.isShutdown())keys.execute(task);}
    void setup(Runnable after){afterSetup=after;providers();}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        ThemeLauncher.sync(this);
        if(Build.VERSION.SDK_INT>=33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        home();
        if(state!=null)room.restoreState(state);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        room.saveState(state);
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        voice.result(code,result,data);
        images.result(code,result,data);
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        voice.permission(code,results);
    }

    void home(){
        page(null,null);
        afterSetup=null;
        int style=ThemePalette.active.id;
        boolean paper=style==ThemePalette.PORCELAIN, pulse=style==ThemePalette.ULTRAVIOLET;
        boolean dial=style==ThemePalette.EMBER;
        if(illustration!=null)content.setBackground(illustration.backdrop());
        LinearLayout head=row();
        gap(head,7);
        if(pulse){head.addView(icon("logo",ACCENT),box(28,28));gap(head,9);}
        TextView brand=label("ChatAir",dial?28:32,INK,true);
        if(pulse)brand.getPaint().setTextSkewX(-.13f);
        brand.setLetterSpacing(dial?.065f:pulse?.025f:paper?.004f:-.022f);
        head.addView(brand,weight(MATCH));
        TextClock clock=new TextClock(this);
        clock.setFormat12Hour("h:mm a");clock.setFormat24Hour("HH:mm");
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(22));
        WatchType.style(clock,false);
        clock.setFontFeatureSettings("tnum");
        clock.setIncludeFontPadding(false);
        clock.setTextColor(MUTED);head.addView(clock);
        head.addView(iconButton("设置","gear",SOFT,0,this::settings),box(61,61));
        content.addView(head,box(MATCH,62));
        art=new AirArt(this);
        art.setContentDescription("实时通话");
        art.setOnClickListener(v->calls.open());
        scroll.setOnScrollChangeListener((view,x,y,lastX,lastY)->{
            if(view==scroll && art!=null)art.sync();
        });
        LinearLayout hero=col();hero.setGravity(Gravity.CENTER);
        hero.setOnClickListener(v->calls.open());
        TextView call=label("实时通话",paper?31:25,INK,true);
        if(pulse)call.setLetterSpacing(.09f);
        LinearLayout caption=row();caption.setGravity(Gravity.CENTER);
        caption.addView(call);gap(caption,7);caption.addView(icon("next",ACCENT),box(22,22));
        if(paper){
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.addView(art,weight(174));hero.addView(caption,box(172,68));
        } else {
            hero.addView(art,box(MATCH,pulse?137:152));hero.addView(caption,box(MATCH,45));
        }
        View type=button("打字提问","keys",pulse?INK:DARK,pulse?PANEL:ACCENT,()->newQuestion(FREE,true,this::home));
        View mic=iconButton("语音输入","voice",pulse?DARK:ACCENT,pulse?ACCENT:SELECTED,()->{
            newQuestion(FREE,false,this::home);room.listen();
        });
        View chatsButton=button("会话","chats",SOFT,PANEL,chats::list);
        PageMotion.mark(chatsButton,PageTrail.CHATS);
        View toolsButton=button("工具箱","tools",SOFT,PANEL,this::tools);
        if(pulse){
            LinearLayout deck=row();hero.setBackground(illustration.radioCard());
            deck.addView(hero,weight(204));gap(deck,12);
            LinearLayout rail=col();rail.addView(mic,box(MATCH,92));rail.addView(new Space(this),box(1,12));
            rail.addView(chatsButton,box(MATCH,100));deck.addView(rail,box(114,204));
            content.addView(deck,box(MATCH,204));space(13);
            pair(type,toolsButton,86);
        } else {
            content.addView(hero,box(MATCH,paper?178:197));space(12);
            LinearLayout first=row();
            if(dial){first.addView(mic,box(72,72));gap(first,12);}
            first.addView(type,weight(72));
            if(!dial){gap(first,12);first.addView(mic,box(72,72));}
            if(paper)pair(chatsButton,toolsButton,66);
            content.addView(first,box(MATCH,72));
            if(!paper){
                space(12);
                LinearLayout lower=row();lower.addView(toolsButton,weight(64));gap(lower,12);
                lower.addView(chatsButton,weight(64));content.addView(lower,box(MATCH,64));
            }
        }
        LinearLayout status=row();status.setGravity(Gravity.CENTER);
        TextView mode=label(concise()?"腕上简答":"详细回答",22,ACCENT,true);
        status.addView(mode);gap(status,15);
        View dot=new View(this);dot.setBackground(bg(MUTED,4));status.addView(dot,box(5,5));gap(status,15);
        TextView model=label(db.enabled("configured",false)?db.model(db.provider()):"未配置",21,MUTED,false);
        model.setMaxWidth(px(179));model.setSingleLine();model.setEllipsize(TextUtils.TruncateAt.END);
        status.addView(model);
        click(status,"切换回答模式",0,12,()->{
            toggle("brief",true);
            mode.setText(concise()?"腕上简答":"详细回答");
            if(animate()){
                art.pulse(.35f,.5f);
                mode.setTranslationY(px(6));mode.setAlpha(.5f);
                mode.animate().translationY(0).alpha(1).setDuration(175).start();
            }
        });
        content.addView(status,box(MATCH,53));
        if(room.hasDraft())item("继续草稿",null,ACCENT,()->room.resumeDraft(this::home));
    }

    private boolean concise(){return db.enabled("brief",true);}
    private void toggle(String name,boolean def){db.prefs.edit().putBoolean(name,!db.enabled(name,def)).apply();}
    private void newQuestion(String mode,boolean type,Runnable previous) {
        room.fresh(mode,previous,type);
    }
    void startChat(){newQuestion(FREE,true,chats::list);}
    void leaveChats(){home();}
    void forget(String thread){room.forget(thread);profiles.forget(thread);}
    void tools(){
        page("工具箱","快捷工具箱","tools",SOFT,this::home);
        full("AI 生图","image",ACCENT,SELECTED,images::open);
        for(int i=0;i<MODES.length;i+=2)pair(tool(i),tool(i+1),78);
        space(6);
        full("公式样例","beaker",ACCENT,PANEL2,this::examples);
    }
    private View tool(int i){
        return button(MODES[i],SYMBOLS[i],SOFT,PANEL,()->newQuestion(MODES[i],true,this::tools));
    }
    private void examples(){
        page("公式样例","公式样例","beaker",ACCENT,this::tools);
        para("离线预览 · 长公式可横滑",21,MUTED);space(9);
        math("**数学 · 求根公式**\n$$x=\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}$$\n"
                +"**物理 · 动能**\n$$E_k=\\frac{1}{2}mv^2$$\n"
                +"**化学 · 水的生成**\n$$\\ce{2H2 + O2 -> 2H2O}$$\n"
                +"**离子与电荷**\n$$\\ce{Ag+ + Cl- -> AgCl v}$$");
        space(18);full("提问","keys",DARK,ACCENT,()->newQuestion(FREE,true,this::examples));
    }

    int bodySize(){return db.enabled("larger",false)?33:26;}
    private void math(String body){
        motion.releasePreviousFormula();
        formula=new FormulaView(this,body,sp(bodySize()));
        content.addView(formula,box(MATCH,WRAP));
    }
    private static final Pattern EMPHASIS=Pattern.compile("\\*\\*([^*\\n]+)\\*\\*");
    static CharSequence readable(String body) {
        Matcher m=EMPHASIS.matcher(body);
        SpannableStringBuilder text=new SpannableStringBuilder();
        int start=0;
        while(m.find()){
            text.append(body,start,m.start());
            text.append(m.group(1),new StyleSpan(Typeface.BOLD),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start=m.end();
        }
        return text.append(body,start,body.length());
    }
    private void providers(){
        page("服务与模型","服务与模型","gear",SOFT,()->{
            Runnable next=afterSetup;afterSetup=null;
            if(next!=null)next.run();else settings();
        });
        if(afterSetup!=null)para("首次使用请设置接口。保存后返回草稿。",24,MUTED);
        for(int i=0;i<WatchStore.PROVIDERS.length;i++) {
            final String p=WatchStore.PROVIDERS[i];
            item(WatchStore.TITLES[i],db.enabled("configured",false)&&db.provider().equals(p)?"当前":null,ACCENT,()->provider(p));
        }
    }
    private void provider(String p){
        services.form(p,this::providers,()->{
            Runnable next=afterSetup;afterSetup=null;
            if(next!=null)next.run();else home();
        });
    }
    private void roles(){
        profiles.choose(Profiles.DEFAULT,profiles.selected(Profiles.DEFAULT),this::settings,id->{
            profiles.assign(Profiles.DEFAULT,id);settings();
        });
    }
    private void settings(){
        page("设置","设置","gear",SOFT,this::home);
        item("表冠设置",null,ACCENT,this::crownSettings);
        item("服务与模型",db.enabled("configured",false)?db.provider():"未配置",SOFT,this::providers);
        item("视觉主题",ThemePalette.active.name,ACCENT,this::themes);
        String preset=profiles.selected(Profiles.DEFAULT);
        item("角色与提示词",preset.isEmpty()?null:profiles.name(preset),SOFT,this::roles);
        item("语音与生图",null,SOFT,()->services.menu(this::settings));
        item("通话动效",CallDesign.active().summary(db.prefs),ACCENT,
                ()->new OrbitPicker(this).open(this::settings));
        item("模型思考",db.reasoning().label(),ACCENT,this::reasoning);
        item("回答节奏",ReplyPace.LABELS[db.replySpeed()],ACCENT,this::replySpeed);
        option("腕上简答","brief",true);
        option("省电模式","eco",false);
        option("界面动效","motion",true);
        option("大字回答","larger",false);
        para("省电时关闭过渡和滚动动画，降低流式更新频率。系统省电模式优先。",22,MUTED);
        full("关于 ChatAir Watch",null,MUTED,PANEL2,this::about);
    }
    private void themes(){
        page("视觉主题","视觉主题","logo",ACCENT,this::settings);
        for(ThemePalette theme:ThemePalette.ALL){
            boolean selected=ThemePalette.active.id==theme.id;
            LinearLayout sample=row();sample.setPadding(px(17),0,px(18),0);
            ImageView launcher=new ImageView(this);
            launcher.setImageResource(ThemeLauncher.icon(theme.id));
            sample.addView(launcher,box(53,53));gap(sample,13);
            LinearLayout copy=col();copy.setGravity(Gravity.CENTER_VERTICAL);
            TextView sampleName=label(theme.name,25,theme.ink,true);
            WatchType.style(sampleName,theme.id,true);
            copy.addView(sampleName);
            String detail=new String[]{"银环 · 黑玻璃","墨瓣 · 白玻璃","闪电 · 套色漫画","日轮 · 机械黄铜"}[theme.id];
            TextView sampleBody=label(detail,19,theme.muted,false);
            WatchType.style(sampleBody,theme.id,false);
            copy.addView(sampleBody);
            sample.addView(copy,weight(MATCH));
            if(selected)sample.addView(label("已选",20,theme.accent,true));
            click(sample,theme.name+(selected?" 已选":""),theme.panel,24,()->{
                if(selected)return;
                db.prefs.edit().putInt("theme",theme.id).apply();
                ThemeLauncher.sync(this);
                applyTheme(theme);refreshEffects();settings();
                notice("已切换到"+theme.name);
            });
            content.addView(sample,box(MATCH,87));space(10);
        }
    }
    private void replySpeed(){
        page("回答节奏","回答节奏","edit",ACCENT,this::settings);
        TextView sample=para("",25,INK);
        sample.setGravity(Gravity.TOP);sample.setMinHeight(px(145));
        TextView[] options=new TextView[ReplyPace.LABELS.length];
        class Demo implements Runnable{
            private ReplyPump pump;
            private ReplyPreview preview;
            void stop(){
                if(pump!=null)pump.stop();
                if(preview!=null)preview.finish();
                preview=null;pump=null;
            }
            public void run(){
                stop();int speed=db.replySpeed();
                for(int i=0;i<options.length;i++){
                    options[i].setSelected(i==speed);
                    options[i].setBackground(Glass.surface(MainActivity.this,i==speed?SELECTED:PANEL,30));
                    options[i].setTextColor(i==speed?ACCENT:INK);
                }
                String line="灯塔亮了。海风吹散了雾，第一艘船正慢慢靠岸。";
                sample.setText("");
                ReplyPreview active=preview=new ReplyPreview(MainActivity.this,sample);
                pump=new ReplyPump(main,eco(),speed,(body,notes,end,error)->active.show(body));
                pump.delta(line);pump.done();
            }
        }
        Demo demo=new Demo();LinearLayout row=row();
        for(int i=0;i<options.length;i++){
            int index=i;
            TextView b=options[i]=label(ReplyPace.LABELS[i],22,INK,true);
            b.setGravity(Gravity.CENTER);
            click(b,"节奏 "+ReplyPace.LABELS[i],PANEL,30,()->{
                db.prefs.edit().putInt("replySpeed",index).apply();demo.run();
            });
            if(i>0)gap(row,10);row.addView(b,weight(66));
        }
        content.addView(row,box(MATCH,66));space(10);
        para("点选即可预览并保存。收到完整回答后，点输入框右侧的下箭头可直接读全文。",21,MUTED);
        sample.setOnClickListener(v->demo.run());
        onLeave=demo::stop;
        View owner=root;motion.afterTitle(()->{if(root==owner)demo.run();});
    }
    private void reasoning(){
        page("模型思考","模型思考","logo",ACCENT,this::settings);
        TextView title=label("思考强度",24,INK,true);
        title.setPadding(px(8),0,0,0);
        content.addView(title,box(MATCH,44));
        space(10);
        FrameLayout choices=new FrameLayout(this);
        choices.setBackground(bg(PANEL,38));
        int padding=px(5);
        choices.setPadding(padding,padding,padding,padding);
        View pill=new View(this);
        pill.setBackground(bg(ACCENT,32));
        choices.addView(pill,new FrameLayout.LayoutParams(1,MATCH));
        LinearLayout tabs=row();
        TextView[] labels=new TextView[Reasoning.LEVELS.length];
        choices.addView(tabs,new FrameLayout.LayoutParams(MATCH,MATCH));
        content.addView(choices,box(MATCH,77));
        space(10);
        TextView hint=para("",21,MUTED);
        String provider=db.provider(),model=db.model(provider);
        Runnable select=()->{
            Reasoning active=db.reasoning();
            hint.setText(active.note(provider,model));
            for(int i=0;i<labels.length;i++){
                TextView tab=labels[i];
                boolean selected=Reasoning.LEVELS[i].equals(active.level);
                tab.setSelected(selected);
                tab.setTextColor(selected?DARK:SOFT);
                if(selected && tab.getWidth()>0){
                    if(pill.getLayoutParams().width!=tab.getWidth()){
                        pill.getLayoutParams().width=tab.getWidth();
                        pill.requestLayout();
                    }
                    pill.animate().cancel();
                    if(animate() && choices.isLaidOut() && pill.getWidth()>1)
                        pill.animate().translationX(tab.getLeft()).setDuration(215)
                                .setInterpolator(new android.view.animation.PathInterpolator(.22f,0,.2f,1)).start();
                    else pill.setTranslationX(tab.getLeft());
                }
            }
        };
        for(int i=0;i<labels.length;i++){
            String level=Reasoning.LEVELS[i];
            TextView tab=label(Reasoning.LABELS[i],23,SOFT,true);
            labels[i]=tab;
            tab.setGravity(Gravity.CENTER);
            tabs.addView(tab,weight(MATCH));
            tab.setContentDescription("思考强度 "+Reasoning.LABELS[i]);
            tab.setOnClickListener(v->{
                if(v.isSelected())return;
                db.prefs.edit().putString("effort",level).apply();
                select.run();
            });
        }
        tabs.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->select.run());
        select.run();
        space(10);
        option("显示思考内容","showThoughts",false);
        para("仅显示服务返回的内容或摘要\n只在本次回答可见。",22,MUTED);
    }

    private void option(String title,String pref,boolean def){
        LinearLayout line=row();line.setPadding(px(21),0,px(19),0);
        line.addView(label(title,24,INK,false),weight(MATCH));
        FrameLayout track=new FrameLayout(this);
        View thumb=new View(this);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(px(24),px(24));
        lp.gravity=Gravity.CENTER_VERTICAL;lp.leftMargin=px(4);
        track.addView(thumb,lp);
        line.addView(track,box(56,32));
        boolean enabled=db.enabled(pref,def);
        track.setBackground(bg(enabled?ACCENT:ThemePalette.active.background,18));
        thumb.setBackground(bg(enabled?DARK:SOFT,20));
        thumb.setTranslationX(enabled?px(24):0);
        click(line,title+(enabled?" 开启":" 关闭"),PANEL,28,()->{
            toggle(pref,def);
            boolean on=db.enabled(pref,def);
            float end=on?px(24):0;
            line.setContentDescription(title+(on?" 开启":" 关闭"));
            track.setBackground(bg(on?ACCENT:ThemePalette.active.background,18));
            thumb.setBackground(bg(on?DARK:SOFT,20));
            thumb.animate().cancel();
            if(animate())thumb.animate().translationX(end).setDuration(165).start();
            else thumb.setTranslationX(end);
            refreshEffects();
        });
        content.addView(line,box(MATCH,74));space(9);
    }
    void restore(int y){
        // Formula typesetting can increase the content height after the first layout.
        ScrollView target=scroll;
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            private int lastY;
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                if(target.getScrollY()==lastY){
                    target.scrollTo(0,y);
                    lastY=target.getScrollY();
                    if(lastY<y && formula!=null)return;
                }
                v.removeOnLayoutChangeListener(this);
            }
        });
    }

    private void crownSettings(){
        page("表冠设置","表冠设置","gear",ACCENT,this::settings);
        item("表冠测试",null,ACCENT,this::crownProbe);
        crownOption("滚动方向",ACCENT,new String[]{"标准","反向"},true);
        crownOption("灵敏度",SOFT,new String[]{"低","中","高"},false);
        para("快速旋转会加速，触摸屏幕即可停下。",23,MUTED);
    }
    private void crownOption(String title,int color,String[] choices,boolean direction){
        int start=direction?(db.enabled("reverse",false)?1:0):db.prefs.getInt("speed",1);
        LinearLayout line=row();line.setPadding(px(21),0,px(15),0);
        line.addView(label(title,24,INK,false),weight(MATCH));
        TextView value=label(choices[start],21,color,true);
        line.addView(value);gap(line,8);line.addView(icon("next",MUTED),box(24,24));
        click(line,title+" "+choices[start],PANEL,28,()->{
            int index;
            if(direction){
                toggle("reverse",false);index=db.enabled("reverse",false)?1:0;
            }else{
                index=(db.prefs.getInt("speed",1)+1)%choices.length;
                db.prefs.edit().putInt("speed",index).apply();
            }
            configureCrown();
            value.setText(choices[index]);
            line.setContentDescription(title+" "+choices[index]);
            if(animate()){
                value.setTranslationY(px(8));value.setAlpha(.4f);
                value.animate().translationY(0).alpha(1).setDuration(165).start();
            }
        });
        content.addView(line,box(MATCH,82));space(18);
    }
    private void crownProbe(){
        page("表冠测试","表冠测试","logo",ACCENT,this::crownSettings);
        probe=label("等待旋转",26,ACCENT,true);probe.setGravity(Gravity.CENTER);
        probe.setBackground(bg(PANEL2,24));
        LayoutParams probeBox=box(MATCH,62);probeBox.setMargins(px(22),0,px(22),px(9));
        layout.addView(probe,1,probeBox);
        root.accessory=probe;
        para("转动表冠，上方应显示收到的事件与次数。手指滑动不计数。",25,MUTED);
        for(int i=1;i<=9;i++){
            int color=i%2==0?SOFT:ACCENT;
            TextView line=label("  0"+i+"    ━━━━━━━",29,color,true);
            line.setBackground(bg(PANEL,27));content.addView(line,box(MATCH,93));space(13);
        }
        para("已到底部，试着反向旋转。",25,INK);
        full("返回表冠设置","gear",ACCENT,PANEL,this::crownSettings);
    }
    private void about(){
        page("关于",this::settings);
        para("ChatAir Watch "+BuildConfig.VERSION_NAME,25,ACCENT);
        para("问答与提示词保存在本机。听写按设置使用系统或 DeepSeek。通话中上传语音至 MOSS，挂断或切到后台即停。图片由所选生图服务生成。",24,INK);
        para("项目基于 flyun/chatAir。使用 OkHttp、Okio、Gson、KaTeX 和 mhchem。",22,MUTED);
        full("开源许可",null,SOFT,PANEL,this::licenses);
    }
    private void licenses(){
        page("开源许可",this::about);
        for(String path:new String[]{"NOTICE.txt","Qyin24-MIT.txt","math/THIRD_PARTY.txt","math/LICENSE.katex.txt","math/NOTICE.mhchem.txt","math/LICENSE.apache-2.0.txt"}){
            try(java.io.InputStream in=getAssets().open(path);
                java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8))){
                StringBuilder b=new StringBuilder();
                String line;
                while((line=reader.readLine())!=null)b.append(line).append('\n');
                para(b.toString(),22,MUTED);
            } catch(java.io.IOException ignored){}
        }
    }
    @Override protected void onStop(){
        calls.stop();voice.cancel();room.stop();
        super.onStop();
    }
    @Override protected void onDestroy(){
        if(onLeave!=null){onLeave.run();onLeave=null;}
        calls.stop();voice.cancel();room.stop();
        ChatHistory.IO.execute(()->{db.chats.close();keys.shutdown();});
        super.onDestroy();
    }
}

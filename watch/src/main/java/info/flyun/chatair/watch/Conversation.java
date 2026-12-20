package info.flyun.chatair.watch;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import static info.flyun.chatair.watch.WatchUi.*;
import static info.flyun.chatair.watch.ChatHistory.*;
import static info.flyun.chatair.watch.WatchStore.Turn;

/** The transcript is the scroll target. The composer is its sibling, outside the ScrollView. */
final class Conversation {
    private final MainActivity ui;
    private final Map<String,String> drafts=new HashMap<>();
    private String thread,mode,role,title,newDraft="",newMode,newRole;
    private Runnable previous;
    private int total,offset,restoreCursor=-1;
    private List<Turn> rows;
    private View owner,send,cancel,voice,skip;
    private TextView live;
    private ReplyPreview preview;
    private boolean revealing;
    private android.animation.ValueAnimator lineScroll;
    EditText editor;
    private boolean follow,failed;
    private Turn active;
    private WatchApi api;
    private ReplyPump pump;
    private ThoughtCard notes;

    Conversation(MainActivity ui){this.ui=ui;}
    boolean hasDraft(){return !newDraft.isEmpty();}
    void forget(String id){
        if(id==null)drafts.clear();else drafts.remove(id);
        if(id==null || id.equals(thread)){thread=null;previous=null;}
    }
    private String draft(){return editor.getText().toString();}
    private String speaker(){
        String n=ui.profiles.name(role);
        return n.isEmpty()?"ChatAir":n;
    }
    private void remember(){
        if(editor==null)return;
        if(thread!=null){
            if(draft().isEmpty())drafts.remove(thread);else drafts.put(thread,draft());
            ui.chats.mark(thread,offset);
        }else{
            newDraft=draft();newMode=mode;newRole=role;
        }
    }
    void saveState(Bundle b){
        if(editor==null)return;
        b.putString("draft",draft());
        b.putString("mode",mode);b.putString("profile",role);
        b.putString("parent",thread);b.putInt("cursor",editor.getSelectionStart());
        b.putBoolean("voice",ui.voice.pending);
    }
    void restoreState(Bundle b){
        if(!b.containsKey("draft"))return;
        String id=b.getString("parent");
        ui.voice.pending=b.getBoolean("voice");
        restoreCursor=ui.voice.cursor=b.getInt("cursor");
        if(id==null){
            newDraft=b.getString("draft","");newMode=b.getString("mode",MainActivity.FREE);
            newRole=b.getString("profile","");
            resumeDraft(ui::home);
        }else{
            drafts.put(id,b.getString("draft",""));
            ui.chats.open(id);
        }
    }
    void fresh(String mode,Runnable up,boolean type){
        newDraft="";
        newRole=MainActivity.FREE.equals(mode)?ui.profiles.selected(Profiles.DEFAULT):"";
        newMode=mode;
        show(null,mode,"",new ArrayList<>(),0,0,0,up,type);
    }
    void resumeDraft(Runnable up){show(null,newMode,"",new ArrayList<>(),0,0,0,up,false);}
    private void reopen(){
        if(thread==null)resumeDraft(previous);else ui.chats.open(thread);
    }
    private void roles(){
        if(api!=null){ui.notice("回答结束后可切换角色");return;}
        String id=thread;
        ui.profiles.choose("current",role,this::reopen,value->{
            if(id==null)newRole=value;
            else ui.profiles.assign(Profiles.thread(id),value);
            reopen();
        });
    }
    void show(String id,String mode,String name,List<Turn> history,int count,int offset,int y,Runnable up,boolean type){
        int i=Arrays.asList(MainActivity.MODES).indexOf(mode);
        String heading=id!=null?name:i<0?"输入问题":mode;
        LinearLayout top=ui.page(id==null?"editor":PageTrail.thread(id),heading,
                id==null?(i<0?"keys":MainActivity.SYMBOLS[i]):null,ACCENT,this::back);
        this.mode=mode;thread=id;title=heading;rows=history;total=count;this.offset=offset;
        previous=up;owner=ui.root;active=null;failed=false;
        role=id==null?newRole:ui.profiles.selected(Profiles.thread(id));
        if(ui.profiles.name(role).isEmpty())role="";
        follow=offset==0 && y<0;
        ui.fitChatTitle(title);
        ui.root.title.setOnClickListener(v->roles());
        ui.root.title.setContentDescription("当前角色 "+speaker());
        if(id==null){
            top.addView(ui.iconButton("角色与提示词","role",ACCENT,PANEL,this::roles),ui.box(62,62));
        }else{
            top.addView(ui.iconButton("切换会话","switch",SOFT,PANEL,()->{
                if(available())ui.chats.switchFrom(thread,offset);
            }),ui.box(58,58));
            ui.gap(top,9);
            top.addView(ui.iconButton("管理会话","more",INK,PANEL,()->{
                if(available())ui.chats.more(thread,offset);
            }),ui.box(58,58));
        }
        ui.content.setPadding(ui.px(23),ui.px(4),ui.px(23),ui.px(10));
        ui.scroll.setVerticalFadingEdgeEnabled(true);
        ui.scroll.setFadingEdgeLength(ui.px(15));
        ui.scroll.setOnScrollChangeListener((v,x,pos,oldX,oldY)->{
            if(owner!=ui.root)return;
            if(pos<oldY && (!atBottom() || lineScroll!=null)){
                follow=false;cancelScroll();
            }
            else if(atBottom() && offset==0)follow=true;
            updateSkip();
        });
        ui.content.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(owner!=ui.root || v!=ui.content)return;
            if(follow)followLine();else updateSkip();
        });
        ui.scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(v==ui.scroll && follow && owner==ui.root)bottom();
        });
        if(id==null){
            ui.space(16);
            String preview=ui.profiles.prompt(role);
            TextView empty=ui.para(preview.isEmpty()?(i<0?"从一句话开始":MainActivity.hint(mode)):preview,24,SOFT);
            empty.setMaxLines(3);empty.setEllipsize(TextUtils.TruncateAt.END);
            ui.space(12);
            ui.full(preview.isEmpty()?"选择角色或提示词":speaker(),"role",ACCENT,SELECTED,this::roles);
            if(i>=0 && i<3){
                LinearLayout bar=ui.row();
                for(String sym:i==2?new String[]{"→","⇌","₂","₃","⁺","⁻"}:new String[]{"²","√","π","×","÷","Δ"})
                    bar.addView(ui.button(sym,null,SOFT,PANEL2,()->insert(sym)),ui.weight(60));
                ui.content.addView(bar,ui.box(MATCH,60));
            }
        }else render();
        composer(i);
        if(restoreCursor>=0){
            editor.setSelection(Math.min(restoreCursor,editor.length()));
            restoreCursor=-1;
        }
        ui.voice.ready();
        if(y>0)ui.restore(y);
        ui.onLeave=()->{
            stop();cancelScroll();remember();ui.voice.cancel();
            owner=null;editor=null;active=null;live=null;notes=null;rows=null;
            send=cancel=voice=skip=null;
        };
        if(type)ui.keyboard(editor);
    }
    private boolean available(){
        if(api==null)return true;
        ui.notice("请先停止当前回答");return false;
    }
    private void back(){
        if(ui.voice.busy()){ui.voice.cancel();return;}
        if(api!=null){stop();return;}
        previous.run();
    }
    private boolean atBottom(){return ui.content.getHeight()-ui.scroll.getHeight()-ui.scroll.getScrollY()<=ui.px(12);}
    private void cancelScroll(){
        if(lineScroll!=null){lineScroll.cancel();lineScroll=null;}
    }
    private void followLine(){
        int start=ui.scroll.getScrollY(),end=ui.content.getHeight()-ui.scroll.getHeight();
        if(api==null || !ui.waveEnabled || end<=start || end-start>ui.px(106)){bottom();return;}
        cancelScroll();
        lineScroll=android.animation.ValueAnimator.ofInt(start,end);
        lineScroll.setDuration(112);
        lineScroll.setInterpolator(new android.view.animation.DecelerateInterpolator());
        lineScroll.addUpdateListener(a->{
            if(follow && owner==ui.root)ui.scroll.scrollTo(0,(int)a.getAnimatedValue());
        });
        lineScroll.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){if(a==lineScroll)lineScroll=null;}
        });
        lineScroll.start();
    }
    private void bottom(){
        cancelScroll();
        ui.scroll.scrollTo(0,Math.max(0,ui.content.getHeight()-ui.scroll.getHeight()));
        updateSkip();
    }
    private void updateSkip(){
        if(skip!=null)skip.setVisibility(!follow && offset==0 && !atBottom() && (thread!=null || api!=null)?View.VISIBLE:View.GONE);
    }
    private void composer(int index){
        LinearLayout bar=ui.row();
        bar.setPadding(ui.px(16),ui.px(6),ui.px(16),ui.px(13));
        voice=ui.iconButton("听写","voice",ACCENT,PANEL,this::listen);
        voice.setOnLongClickListener(v->{ui.voice.system();return true;});
        bar.addView(voice,ui.box(60,60));ui.gap(bar,9);
        editor=ui.input(index<0 && thread!=null?"写消息…":MainActivity.hint(mode),
                thread==null?newDraft:drafts.containsKey(thread)?drafts.get(thread):"",true,false);
        if(!role.isEmpty())editor.setHint("发给"+speaker()+"…");
        editor.setContentDescription("消息输入");
        editor.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ui.px(23));
        editor.setPadding(ui.px(17),ui.px(10),ui.px(17),ui.px(10));
        editor.setMinHeight(ui.px(62));editor.setMaxLines(2);
        editor.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        editor.setOnEditorActionListener((v,action,e)->{
            if(action==EditorInfo.IME_ACTION_SEND || (e!=null && e.getKeyCode()==KeyEvent.KEYCODE_ENTER
                    && e.isCtrlPressed() && e.getAction()==KeyEvent.ACTION_DOWN)){
                send();return true;
            }
            return false;
        });
        bar.addView(editor,ui.weight(WRAP));ui.gap(bar,9);
        send=ui.iconButton("发送","send",DARK,ACCENT,this::send);
        cancel=ui.iconButton("停止生成","stop",ACCENT,SELECTED,this::stop);
        bar.addView(send,ui.box(62,62));bar.addView(cancel,ui.box(62,62));
        cancel.setVisibility(View.GONE);
        ui.layout.addView(bar,ui.box(MATCH,WRAP));ui.root.footer=bar;
        ui.layout.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(v!=ui.layout || editor==null)return;
            boolean compact=b-t<ui.px(230);
            int pad=ui.px(compact?4:13);
            if(bar.getPaddingBottom()==pad)return;
            bar.setPadding(ui.px(16),ui.px(compact?2:6),ui.px(16),pad);
            editor.setMaxLines(compact?1:2);
            editor.setMinHeight(ui.px(compact?52:62));
            for(View control:new View[]{voice,send,cancel}){
                int edge=ui.px(compact?52:control==voice?60:62);
                control.getLayoutParams().width=edge;control.getLayoutParams().height=edge;
            }
            bar.post(bar::requestLayout);
        });
        skip=ui.iconButton("跳到最新","down",ACCENT,SELECTED,()->{follow=true;bottom();});
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(ui.px(49),ui.px(49),Gravity.BOTTOM|Gravity.END);
        lp.bottomMargin=ui.px(102);lp.rightMargin=ui.px(16);
        ui.root.addView(skip,lp);skip.setVisibility(View.GONE);
    }
    void insert(String text){
        if(editor==null)return;
        Editable value=editor.getText();
        int start=editor.getSelectionStart(),end=editor.getSelectionEnd();
        if(start<0||end<0){start=end=value.length();}
        value.replace(Math.min(start,end),Math.max(start,end),text);
    }
    void listen(){ui.voice.start();}
    private void bubble(String question){
        TextView q=ui.para(question,ui.bodySize()-2,INK);
        q.setBackground(ui.bg(SELECTED,23));
        q.setPadding(ui.px(17),ui.px(12),ui.px(17),ui.px(12));
        q.setTextIsSelectable(true);
        LinearLayout.LayoutParams lp=ui.box(WRAP,WRAP);
        lp.gravity=Gravity.END;lp.leftMargin=ui.px(28);lp.bottomMargin=ui.px(10);
        q.setLayoutParams(lp);
    }
    private void page(int distance){
        if(available())ui.chats.earlier(thread,distance);
    }
    private void clear(){
        if(ui.formula!=null){ui.formula.release();ui.formula=null;}
        ui.content.removeAllViews();
    }
    private void render(){
        clear();
        int first=total-offset-rows.size()+1;
        if(first>1)ui.full("更早记录",null,SOFT,PANEL2,()->page(offset+rows.size()));
        boolean math=false;
        for(Turn t:rows)if(FormulaText.containsMath(t.question)||FormulaText.containsMath(t.body)){math=true;break;}
        if(math){
            ui.motion.releasePreviousFormula();
            ui.formula=new FormulaView(ui,new FormulaText(rows,first),ui.sp(ui.bodySize()),true,null,editor!=null);
            ui.content.addView(ui.formula,ui.box(MATCH,WRAP));
        }else for(Turn t:rows){
            bubble(t.question);
            ui.para(t.speaker+(t.partial?" · 部分回答":""),20,ACCENT);
            TextView answer=ui.para("",ui.bodySize(),INK);
            answer.setText(MainActivity.readable(t.body));answer.setTextIsSelectable(true);
            ui.space(20);
        }
        if(offset>0){
            ui.full("较新记录",null,SOFT,PANEL2,()->page(Math.max(0,offset-CHAT_PAGE)));
            if(offset>CHAT_PAGE)ui.full("回到最新",null,ACCENT,PANEL2,()->page(0));
        }
    }

    void send(){
        if(editor==null || api!=null || ui.voice.busy())return;
        String question=draft().trim();
        if(question.isEmpty()){ui.notice("请先输入消息");ui.keyboard(editor);return;}
        ui.hideKeyboard();
        if(!ui.db.enabled("configured",false)){ui.setup(this::reopen);return;}
        if(offset>0){ui.chats.latest(thread,question);return;}
        String p=ui.db.provider(),base=ui.db.base(p),model=ui.db.model(p),prior=thread;
        String custom=ui.profiles.prompt(role);
        boolean brief=custom.isEmpty() && ui.db.enabled("brief",true);
        Turn turn=new Turn(mode,question,prior);
        turn.speaker=speaker();active=turn;
        Reasoning prefs=ui.db.reasoning();
        WatchApi client=new WatchApi(prefs,custom);
        api=client;
        editor.setText("");
        if(prior==null){clear();newDraft="";}
        else{
            drafts.remove(prior);
            if(rows.size()>=CHAT_PAGE || notes!=null || failed){
                while(rows.size()>=CHAT_PAGE)rows.remove(0);
                render();
            }
        }
        failed=false;follow=true;revealing=false;
        cancel.setContentDescription("停止生成");
        send.setVisibility(View.GONE);cancel.setVisibility(View.VISIBLE);
        bubble(question);
        if(ui.animate()){
            View message=ui.content.getChildAt(ui.content.getChildCount()-1);
            message.setAlpha(.55f);message.setTranslationY(ui.px(28));message.setTranslationX(ui.px(-11));
            message.setScaleX(.88f);message.setScaleY(.92f);
            message.animate().translationY(0).translationX(0).alpha(1).scaleX(1).scaleY(1)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(.85f)).setDuration(290).start();
        }
        ui.para(speaker(),20,ACCENT);
        notes=prefs.show?new ThoughtCard(ui,turn):null;
        live=ui.para("等待回复…",ui.bodySize(),MUTED);
        preview=new ReplyPreview(ui,live);
        if(ui.animate()){
            live.setAlpha(0);live.setTranslationY(ui.px(12));
            live.animate().translationY(0).alpha(1).setDuration(245).start();
        }
        ReplyPump listener=new ReplyPump(ui.main,ui.eco(),ui.db.replySpeed(),(body,thought,done,error)->{
            if(api!=client)return;
            turn.thought=thought;
            if(notes!=null)notes.update(thought,!done && body.isEmpty());
            if(done){finish(body,error);return;}
            if(!revealing && pump.canReveal()){
                revealing=true;
                cancel.setContentDescription("显示全文");
                LinearLayout button=(LinearLayout)cancel;
                button.removeAllViews();button.addView(ui.icon("down",ACCENT),ui.box(29,29));
            }
            if(!body.isEmpty()){
                preview.show(body);
            }else if(!thought.isEmpty() && !"正在组织回答…".contentEquals(live.getText()))live.setText("正在组织回答…");
        });
        pump=listener;
        IO.execute(()->{
            final List<String> history;
            try{history=ui.db.chats.context(prior,custom.isEmpty()?6:16);}
            catch(RuntimeException bad){listener.error("无法读取会话，请重试。");return;}
            if(prior!=null && history.isEmpty()){listener.error("原会话不存在");return;}
            ui.background(()->{
                try{client.start(p,base,ui.db.readKey(p,base),model,turn.mode,brief,history,question,listener);}
                catch(Exception bad){listener.error("密钥读取失败，请重新保存。");}
            });
        });
    }
    void stop(){
        if(api==null)return;
        String body,warning;
        synchronized(pump){
            warning=pump.receivedAll()?pump.failure():"已停止生成";
            body=pump.stop();active.thought=pump.thoughts();
        }
        api.cancel();
        if(notes!=null)notes.update(active.thought,false);
        finish(body,warning);
    }
    private void finish(String body,String warning){
        preview.finish();preview=null;
        if(revealing){
            LinearLayout button=(LinearLayout)cancel;
            button.removeAllViews();button.addView(ui.icon("stop",ACCENT),ui.box(29,29));
            cancel.setContentDescription("停止生成");
        }
        api=null;pump=null;
        send.setVisibility(View.VISIBLE);cancel.setVisibility(View.GONE);
        if(body.trim().isEmpty()){
            failed=true;
            if(editor.length()==0){editor.setText(active.question);editor.setSelection(editor.length());}
            live.setTextColor(ROSE);live.setText(warning==null?"未收到回答":warning);
            live.setOnClickListener(v->{editor.setText(active.question);editor.setSelection(editor.length());});
            return;
        }
        boolean first=thread==null;
        if(first){
            thread=active.thread;
            ui.profiles.assign(Profiles.thread(thread),role);
            title=ChatNavigation.title(active.question);
            ui.root.title.setText(role.isEmpty()?title:speaker());
            ui.fitChatTitle(title);
            ui.root.title.setContentDescription("当前角色 "+speaker());
            LinearLayout head=(LinearLayout)ui.root.header;
            head.addView(ui.iconButton("会话记录","chats",SOFT,PANEL,()->{
                if(available())ui.chats.open(thread);
            }),ui.box(58,58));
        }
        active.body=body;active.partial=warning!=null;
        ui.chats.save(active);total++;rows.add(active);
        live.animate().cancel();live.setAlpha(1);live.setTranslationY(0);
        boolean equation=FormulaText.containsMath(body),questionMath=FormulaText.containsMath(active.question);
        if((questionMath || equation) && notes!=null && !active.thought.isEmpty()){
            // The card belongs between the speaker and this answer. Keep the native
            // turn in place instead of appending the card after a transcript WebView.
            int anchor=ui.scroll.getScrollY();
            if(questionMath){
                clear();
                int firstTurn=total-rows.size()+1;
                if(firstTurn>1)ui.full("更早记录",null,SOFT,PANEL2,()->page(rows.size()));
                FormulaText prefix=new FormulaText(rows.subList(0,rows.size()-1),firstTurn,active.question);
                addTypeset(prefix);
                ui.para(active.speaker+(active.partial?" · 部分回答":""),20,ACCENT);
                notes=new ThoughtCard(ui,active);notes.update(active.thought,false);
            }else ui.content.removeView(live);
            if(equation)addTypeset(new FormulaText(body));
            else{
                live=ui.para("",ui.bodySize(),INK);
                live.setText(MainActivity.readable(body));live.setTextIsSelectable(true);
            }
            ui.space(20);
            if(!follow)ui.restore(anchor);
        }else if(equation || questionMath){
            boolean pinned=follow;
            int y=ui.scroll.getScrollY();
            render();
            if(!pinned)ui.restore(y);
        }else{
            live.setTextColor(INK);live.setText(MainActivity.readable(body));live.setTextIsSelectable(true);
            ui.space(20);
        }
        if(warning!=null)ui.para(warning,21,ROSE);
        editor.setHint(!role.isEmpty()?"发给"+speaker()+"…":MainActivity.FREE.equals(mode)?"写消息…":MainActivity.hint(mode));
    }

    private void addTypeset(FormulaText text){
        ui.motion.releasePreviousFormula();
        ui.formula=new FormulaView(ui,text,ui.sp(ui.bodySize()),true,ui.formula,true);
        ui.content.addView(ui.formula,ui.box(MATCH,WRAP));
    }
}

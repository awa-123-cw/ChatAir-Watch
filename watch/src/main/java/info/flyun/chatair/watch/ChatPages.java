package info.flyun.chatair.watch;

import android.graphics.Canvas;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static info.flyun.chatair.watch.WatchUi.*;
import static info.flyun.chatair.watch.ChatHistory.*;
import static info.flyun.chatair.watch.WatchStore.Turn;

/** Conversation navigation. Only a bounded page of turns and a single formula view are mounted. */
final class ChatPages {
    public interface LongResult { void accept(long value); }

    private final MainActivity ui;
    private final Map<String,Bookmark> marks = new HashMap<>();
    private String selected;
    private int request;
    private boolean saving;
    private static final int CARD=116, GAP=18;
    /** Secondary labels remain on the source card as its title moves into the header. */
    static final class Card extends LinearLayout {
        View meta,more;
        public Card(android.content.Context context){super(context);setGravity(Gravity.CENTER_VERTICAL);}
        void details(Canvas c,float alpha){
            if(alpha<=0)return;
            int saved=c.saveLayerAlpha(0,0,getWidth(),getHeight(),Math.round(alpha*255));
            c.save();
            View info=(View)meta.getParent();
            c.translate(info.getLeft()+meta.getLeft(),info.getTop()+meta.getTop());
            meta.draw(c);
            c.restore();
            c.translate(more.getLeft(),more.getTop());
            more.draw(c);
            c.restoreToCount(saved);
        }
    }
    private int listStart=-1, listY, lastOffset;
    private String listOrigin;

    ChatPages(MainActivity activity) {
        ui=activity;
    }

    private ChatHistory store(){ return ui.db.chats; }
    private interface Read<T> { T get(); }
    private interface Show<T> { void accept(T value); }

    private <T> void query(Read<T> work, Show<T> show) {
        View owner=ui.layout;
        int id=++request;
        IO.execute(()->{
            try{
                T value=work.get();
                ui.main.post(()->{
                    if(owner==ui.layout && id==request && !ui.isDestroyed())show.accept(value);
                });
            }catch(RuntimeException error){
                ui.main.post(()->{
                    if(owner==ui.layout && id==request && !ui.isDestroyed())
                        ui.notice("无法读取会话，请检查存储空间。");
                });
            }
        });
    }

    void save(Turn turn){save(turn,null);}
    void save(Turn turn,Runnable done){
        listOrigin=null;
        marks.remove(turn.thread);
        selected=turn.thread;
        IO.execute(()->{
            try{
                store().save(turn);
                if(done!=null)ui.main.post(()->{if(!ui.isDestroyed())done.run();});
            }
            catch(RuntimeException error){
                ui.main.post(()->{if(!ui.isDestroyed()){
                    ui.notice("回答未能保存，请检查存储空间。");
                    if(done!=null)done.run();
                }});
            }
        });
    }

    void replace(Turn turn){
        IO.execute(()->{
            try{store().replace(turn);}
            catch(RuntimeException error){ui.main.post(()->{if(!ui.isDestroyed())ui.notice("重新回答未能保存。");});}
        });
    }

    void resetContext(String thread,LongResult done){
        if(saving)return;
        long[] boundary={0};
        change(()->boundary[0]=store().resetContext(thread),()->done.accept(boundary[0]));
    }

    void undoResetContext(String thread,LongResult done){
        if(saving)return;
        long[] boundary={-1};
        change(()->boundary[0]=store().undoResetContext(thread),()->done.accept(boundary[0]));
    }

    private void change(Runnable action, Runnable done){
        if(saving)return;
        // Ignore duplicate taps and back events only while this single write commits.
        Runnable previous=ui.back;
        ui.back=()->{};
        saving=true;
        IO.execute(()->{
            try{
                action.run();
                ui.main.post(()->{
                    saving=false;
                    ui.back=previous;
                    if(!ui.isDestroyed())done.run();
                });
            }catch(RuntimeException error){
                ui.main.post(()->{
                    saving=false;
                    ui.back=previous;
                    if(!ui.isDestroyed())ui.notice("未能修改会话，请重试。");
                });
            }
        });
    }

    private void action(LinearLayout top,String title,String glyph,int fg,int bg,Runnable fn){
        ui.gap(top,10);
        top.addView(ui.iconButton(title,glyph,fg,bg,fn),ui.box(62,62));
    }

    private static final class Page {
        final int total,start;
        final List<Chat> items;
        Page(ChatHistory db, String selected, int offset){
            total=db.count();
            int pos=offset<0?db.indexOf(selected):offset;
            start=ChatNavigation.page(Math.min(total-1,pos),LIST_PAGE);
            items=db.list(start,LIST_PAGE);
        }
    }

    void list(){ list(-1); }

    private void list(int start){
        String focus=selected;
        query(()->new Page(store(),focus,start),result->renderList(result,focus));
    }

    private void renderList(Page page, String focus){
        if(PageTrail.CHATS.equals(ui.root.route))ui.motion.slide(page.start>listStart?1:-1);
        boolean restoreList=listStart==page.start && listOrigin!=null
                && (listOrigin.equals(focus) || ui.root.route.equals("manage/"+listOrigin)
                || PageTrail.SWITCH.equals(ui.root.route));
        listStart=page.start;
        LinearLayout top=ui.page(PageTrail.CHATS,"会话","chats",SOFT,ui::leaveChats);
        Runnable switchHere=()->{
            String first=page.items.get(0).thread;
            for(Chat item:page.items)if(item.thread.equals(focus)){first=focus;break;}
            rememberList(first);
            switcher(first,()->list(page.start));
        };
        if(page.total>1)action(top,"切换会话","switch",SOFT,PANEL,switchHere);
        action(top,"新建会话","plus",DARK,ACCENT,ui::startChat);
        if(page.total==0){
            ui.space(44);
            LinearLayout emblem=ui.row();
            emblem.setGravity(Gravity.CENTER);
            emblem.addView(ui.icon("chats",SOFT),ui.box(58,58));
            ui.content.addView(emblem,ui.box(MATCH,68));
            ui.para("还没有会话",27,INK).setGravity(Gravity.CENTER);
            ui.para("收到回答后自动保存",22,MUTED).setGravity(Gravity.CENTER);
            ui.space(18);
            ui.full("新建会话","plus",DARK,ACCENT,ui::startChat);
            return;
        }
        if(page.start>0)ui.full("上一页",null,SOFT,PANEL2,()->list(page.start-LIST_PAGE));
        for(Chat chat:page.items) {
            Card card=new Card(ui);
            card.setPadding(ui.px(21),0,ui.px(4),0);
            boolean current=chat.thread.equals(focus);
            LinearLayout info=ui.col();
            info.setGravity(Gravity.CENTER_VERTICAL);
            ThreadModel choice=ThreadModel.of(chat.modelProvider,chat.modelName);
            TextView name=ui.label(chat.title,25,INK,true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            TextView modelTag=ui.label(choice.inherited()
                            ?ThreadModel.tagModel(ui.db.model(ui.db.provider()))
                            :ThreadModel.tagModel(choice.model),
                    18,choice.inherited()?MUTED:ACCENT,false);
            modelTag.setSingleLine();
            modelTag.setMaxWidth(ui.px(118));
            modelTag.setEllipsize(TextUtils.TruncateAt.END);
            modelTag.setContentDescription("本会话模型 "+choice.label(ui.db.provider(),ui.db.model(ui.db.provider())));
            LinearLayout titleRow=ui.row();
            titleRow.addView(name,ui.weight(40));
            ui.gap(titleRow,6);
            titleRow.addView(modelTag);
            info.addView(titleRow,ui.box(MATCH,40));
            info.addView(new android.widget.Space(ui),ui.box(1,5));
            LinearLayout meta=ui.row();
            if(chat.pinned){
                meta.addView(ui.icon("pin",ACCENT),ui.box(20,20));ui.gap(meta,8);
            }
            meta.addView(ui.label(chat.mode,20,SOFT,true));
            ui.gap(meta,14);
            meta.addView(ui.label(chat.turns+" 轮"+(chat.partial?" · 部分":""),20,chat.partial?ACCENT:MUTED,false));
            info.addView(meta,ui.box(MATCH,32));
            card.addView(info,ui.weight(MATCH));
            View more=ui.iconButton("管理 "+chat.title,"more",MUTED,0,()->{
                rememberList(chat.thread);manage(chat,()->list(listOrigin==null?-1:page.start));
            });
            PageMotion.mark(more,"manage/"+chat.thread);
            card.addView(more,ui.box(65,80));
            card.meta=meta;card.more=more;
            ui.click(card,chat.title,current?SELECTED:PANEL,29,()->{
                rememberList(chat.thread);open(chat.thread);
            });
            PageMotion.mark(card,PageTrail.thread(chat.thread));
            card.setOnLongClickListener(v->{more.performClick();return true;});
            if(current)((Glass)card.getBackground()).selectedCard();
            ui.content.addView(card,ui.box(MATCH,CARD));ui.space(GAP);
            if(current && !restoreList)ui.restore(Math.max(0,(page.start>0?ui.px(92):0)
                    +(page.items.indexOf(chat)-1)*(ui.px(CARD)+ui.px(GAP))));
        }
        if(restoreList)ui.restore(listY);
        if(page.start+page.items.size()<page.total)
            ui.full("下一页",null,SOFT,PANEL2,()->list(page.start+LIST_PAGE));
        if(page.total>1)ui.full("切换会话","switch",SOFT,PANEL2,switchHere);
        ui.full("清空全部会话",null,ROSE,PANEL2,()->confirmDelete(null,()->list(page.start)));
    }

    private void rememberList(String thread){
        listOrigin=thread;
        listY=ui.scroll.getScrollY();
    }

    private static final class Bookmark {
        final int offset,y;
        Bookmark(int offset,int y){ this.offset=offset;this.y=y; }
    }
    private static final class Transcript {
        final Chat chat;
        final List<Turn> turns;
        Transcript(ChatHistory store,String thread,int offset) {
            chat=store.chat(thread);
            turns=store.messages(thread,offset,CHAT_PAGE);
        }
    }

    void open(String thread){
        Bookmark mark=marks.get(thread);
        read(thread,mark==null?0:mark.offset,mark==null?-1:mark.y);
    }

    private void read(String thread,int offset,int y){
        query(()->new Transcript(store(),thread,offset), data->{
            if(data.chat==null){list();return;}
            selected=thread;
            render(data,offset,y);
        });
    }

    private void remember(String thread,int offset){
        marks.put(thread,new Bookmark(offset,offset==0 && !ui.scroll.canScrollVertically(1)?-1:ui.scroll.getScrollY()));
    }

    private void render(Transcript data,int offset,int y){
        Chat chat=data.chat;
        String thread=chat.thread;
        if(PageTrail.thread(thread).equals(ui.root.route) && lastOffset!=offset){
            ui.motion.slide(offset>lastOffset?-1:1);
        }
        lastOffset=offset;
        ui.room.show(thread,chat.mode,chat.title,data.turns,chat.turns,offset,y,this::list,false,
                ThreadModel.of(chat.modelProvider,chat.modelName),chat.contextStart,chat.contextUndo);
    }

    void earlier(String thread,int offset){ read(thread,offset,0); }
    void latest(String thread,String draft){
        query(()->new Transcript(store(),thread,0),data->{
            if(data.chat==null){list();return;}
            render(data,0,-1);
            ui.room.editor.setText(draft);
            ui.room.send();
        });
    }
    void setModel(String thread,ThreadModel model,Runnable done){
        if(ui.room.generating()){ui.notice("回答结束后可切换模型");return;}
        if(saving){ui.notice("正在保存，请稍候");return;}
        change(()->store().setModel(thread,model),()->{
            selected=thread;
            listOrigin=null;
            done.run();
        });
    }
    void more(String thread,int offset){
        remember(thread,offset);
        query(()->store().chat(thread),chat->{
            if(chat!=null)manage(chat,()->open(thread));
        });
    }
    void switchFrom(String thread,int offset){
        remember(thread,offset);
        switcher(thread,()->open(thread));
    }
    void mark(String thread,int offset){remember(thread,offset);}

    private void manage(Chat chat,Runnable up){
        ui.motion.slide(1);
        ui.page("manage/"+chat.thread,"管理会话","more",MUTED,()->{ui.motion.slide(-1);up.run();});
        TextView name=ui.para(chat.title,25,INK);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        ui.para(chat.mode+" · "+chat.turns+" 轮",21,SOFT);
        ThreadModel model=ThreadModel.of(chat.modelProvider,chat.modelName);
        ui.item("角色与提示词",null,ACCENT,()->{
            String scope=Profiles.thread(chat.thread);
            ui.profiles.choose(scope,ui.profiles.selected(scope),up,id->{
                ui.profiles.assign(scope,id);up.run();
            });
        });
        ui.item("本会话模型",model.label(ui.db.provider(),ui.db.model(ui.db.provider())),
                model.inherited()?SOFT:ACCENT,()->ui.room.modelsFromManage(()->more(chat.thread,lastOffset)));
        ui.item("重命名",null,SOFT,()->rename(chat,up));
        ui.item(chat.pinned?"取消置顶":"置顶",null,ACCENT,
                ()->change(()->store().pin(chat.thread,!chat.pinned),()->{selected=chat.thread;listOrigin=null;up.run();}));
        ui.item("新问题",null,SOFT,ui::startChat);
        ui.item("删除会话",null,ROSE,()->confirmDelete(chat,()->manage(chat,up)));
    }

    private void rename(Chat chat,Runnable up){
        LinearLayout top=ui.page("重命名","重命名","edit",SOFT,()->manage(chat,up));
        EditText name=ui.field("会话名称",chat.title,false,false);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ChatNavigation.MAX_TITLE*2)});
        name.selectAll();
        Runnable save=()->{
            String raw=name.getText().toString().trim();
            String normalized=ChatNavigation.title(raw);
            if(normalized.isEmpty()){ui.notice("请输入会话名称");return;}
            if(raw.codePointCount(0,raw.length())>ChatNavigation.MAX_TITLE){
                ui.notice("名称最多 40 个字符");return;
            }
            ui.hideKeyboard();
            change(()->store().rename(chat.thread,normalized),()->{selected=chat.thread;up.run();});
        };
        name.setOnEditorActionListener((v,id,e)->{
            if(id!=EditorInfo.IME_ACTION_DONE)return false;
            save.run();return true;
        });
        action(top,"保存","check",DARK,ACCENT,save);
        ui.para("最多 40 个字符",22,MUTED);ui.space(10);
        ui.full("保存","check",DARK,ACCENT,save);
        ui.keyboard(name);
    }

    private void confirmDelete(Chat chat,Runnable cancel){
        String label=chat==null?"清空全部会话":"删除会话";
        ui.page(label,label,"trash",ROSE,cancel);
        if(chat!=null)ui.para(chat.title,25,INK);
        ui.para(chat==null?"所有会话及置顶记录都将删除，无法恢复。":
                "将删除此会话的全部 "+chat.turns+" 轮问答，无法恢复。",23,MUTED);
        ui.space(21);
        ui.full("取消",null,DARK,ACCENT,cancel);
        ui.full("确认删除","trash",ROSE,PANEL,()->change(()->{
            if(chat==null)store().clear();else store().delete(chat.thread);
        },()->{
            listOrigin=null;
            if(chat==null){
                marks.clear();selected=null;ui.forget(null);
            }else{
                marks.remove(chat.thread);
                if(chat.thread.equals(selected))selected=null;
                ui.forget(chat.thread);
            }
            list();
        }));
    }

    private void switcher(String focus,Runnable up){
        query(()->store().indexOf(focus),index->new Switcher(up).show(index));
    }

    /** Rotate to preview names. Commit only after the user stops turning or taps Open. */
    private final class Switcher implements CrownController.Selection {
        private final Runnable previous;
        private final Runnable commit=this::confirm;
        private int position,count;
        private boolean armed;
        private List<Chat> window;
        private int windowStart;
        private Chat current;
        private TextView counter;
        private FrameLayout panel;
        private LinearLayout shown, spare;
        private View owner, progress, prev, next;
        private int displayed=-1;

        Switcher(Runnable previous){ this.previous=previous; }

        void show(int index){
            query(()->new Page(store(),null,index),page->{
                if(page.total==0){list();return;}
                count=page.total;
                position=ChatNavigation.move(index,count,0);
                windowStart=page.start;
                window=page.items;
                LinearLayout header=ui.page(PageTrail.SWITCH,"切换会话","switch",SOFT,previous);
                owner=ui.layout;
                counter=ui.label("",21,SOFT,true);counter.setSingleLine();
                counter.setPadding(0,0,ui.px(10),0);
                header.addView(counter);
                ui.space(10);
                panel=new FrameLayout(ui);
                shown=preview();spare=preview();
                panel.addView(shown);panel.addView(spare);
                ui.click(panel,"打开选中会话",PANEL,36,this::confirm);
                panel.setClipToOutline(true);
                ui.content.addView(panel,ui.box(MATCH,183));
                progress=new View(ui);
                progress.setBackground(ui.bg(ACCENT,3));
                progress.setPivotX(0);progress.setScaleX(0);
                FrameLayout.LayoutParams line=new FrameLayout.LayoutParams(ui.px(198),ui.px(4));
                line.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;line.bottomMargin=ui.px(21);
                panel.addView(progress,line);
                TextView hint=ui.label("转动表冠，停下后打开",22,MUTED,false);
                hint.setGravity(Gravity.CENTER);
                ui.content.addView(hint,ui.box(MATCH,85));
                ui.space(8);
                LinearLayout controls=ui.row();
                prev=ui.iconButton("上一个","back",SOFT,PANEL,()->browse(-1));
                next=ui.iconButton("下一个","next",SOFT,PANEL,()->browse(1));
                controls.addView(prev,ui.box(74,74));ui.gap(controls,15);
                controls.addView(ui.button("打开","chats",DARK,ACCENT,this::confirm),ui.weight(74));
                ui.gap(controls,15);controls.addView(next,ui.box(74,74));
                ui.content.addView(controls,ui.box(MATCH,74));
                ui.crown.select(this);
                display();
            });
        }

        private LinearLayout preview(){
            LinearLayout page=ui.col();
            page.setPadding(ui.px(19),0,ui.px(19),ui.px(4));
            page.setGravity(Gravity.CENTER);
            TextView title=ui.label("",27,INK,true);
            title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            title.setGravity(Gravity.CENTER);page.addView(title,ui.box(MATCH,WRAP));
            TextView subtitle=ui.label("",21,ACCENT,false);
            subtitle.setPadding(0,ui.px(12),0,0);
            subtitle.setGravity(Gravity.CENTER);page.addView(subtitle,ui.box(MATCH,WRAP));
            page.setVisibility(View.INVISIBLE);
            return page;
        }

        @Override public void step(int delta){
            boolean wasArmed=armed;
            cancelTimer();
            int next=ChatNavigation.move(position,count,delta);
            if(next!=position){
                position=next;
                armed=true;
                display();
            }else if(wasArmed){
                armed=true;
                if(current!=null)schedule();
            }
        }

        private void browse(int delta){
            cancelTimer();
            position=ChatNavigation.move(position,count,delta);
            display();
        }

        private void display(){
            counter.setText(ui.getString(R.string.session_position,position+1,count));
            int index=position-windowStart;
            if(index<0 || index>=window.size()){
                current=null;
                int start=ChatNavigation.page(position,LIST_PAGE);
                query(()->store().list(start,LIST_PAGE),items->{
                    if(ChatNavigation.page(position,LIST_PAGE)!=start || items.isEmpty())return;
                    window=items;windowStart=start;display();
                });
                return;
            }
            current=window.get(index);
            PageMotion.mark(panel,PageTrail.thread(current.thread));
            prev.setEnabled(position>0);prev.setAlpha(position>0?1:.4f);
            next.setEnabled(position<count-1);next.setAlpha(position<count-1?1:.4f);
            if(displayed!=position){
                LinearLayout old=shown;
                shown=spare;spare=old;
                old.animate().cancel();shown.animate().cancel();
                shown.setVisibility(View.VISIBLE);
                if(displayed!=-1 && ui.animate()){
                    int distance=ui.px(126)*Integer.signum(position-displayed);
                    android.view.animation.Interpolator ease=new android.view.animation.PathInterpolator(.25f,0,.19f,1);
                    old.setTranslationY(0);
                    old.animate().translationY(-distance).alpha(0).setDuration(225).setInterpolator(ease)
                            .withEndAction(()->old.setVisibility(View.INVISIBLE)).start();
                    shown.setTranslationY(distance);shown.setAlpha(0);
                    shown.animate().translationY(0).alpha(1).setDuration(225).setInterpolator(ease).start();
                }else{
                    old.setVisibility(View.INVISIBLE);
                    shown.setTranslationY(0);shown.setAlpha(1);
                }
                displayed=position;
            }
            TextView title=(TextView)shown.getChildAt(0),subtitle=(TextView)shown.getChildAt(1);
            title.setText(current.title);
            subtitle.setText(ui.getString(current.pinned?R.string.pinned_description:
                    R.string.session_description,current.mode,current.turns));
            subtitle.setTextColor(current.pinned?ACCENT:SOFT);
            if(armed)schedule();
        }

        private void schedule(){
            ui.main.postDelayed(commit,760);
            if(ui.animate())progress.animate().scaleX(1).setDuration(760)
                    .setInterpolator(new android.view.animation.LinearInterpolator()).start();
        }

        @Override public void confirm(){
            cancelTimer();
            if(current!=null && ui.layout==owner && !ui.isFinishing() && !ui.isDestroyed()){
                shown.animate().cancel();shown.setTranslationY(0);shown.setAlpha(1);
                spare.animate().cancel();spare.setVisibility(View.INVISIBLE);
                ui.motion.from(PageTrail.thread(current.thread));
                open(current.thread);
            }
        }

        @Override public void cancelTimer(){
            armed=false;
            ui.main.removeCallbacks(commit);
            progress.animate().cancel();progress.setScaleX(0);
        }
    }
}

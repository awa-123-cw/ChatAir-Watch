package info.flyun.chatair.watch;

import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import static info.flyun.chatair.watch.WatchUi.*;

final class ServicePages {
    private final MainActivity ui;
    static final ExecutorService NETWORK=Executors.newFixedThreadPool(2);
    private static final String[] AUX={"asr","live","image"};
    private static final String[] LABELS={"DeepSeek 听写","MOSS 通话","Farmsharex 生图"};
    ServicePages(MainActivity ui){this.ui=ui;}
    void menu(Runnable back){
        ui.page("语音与生图","语音与生图","voice",ACCENT,back);
        Runnable here=()->menu(back);
        for(int i=0;i<AUX.length;i++){
            String service=AUX[i];
            ui.item(LABELS[i],ui.db.hasKey(service)?"已配置":"未配置",ACCENT,()->form(service,here,here));
            if("live".equals(service)){
                ui.item("通话音色",ui.db.voiceName(),ACCENT,()->voices(here));
                ui.item("播放声道",ui.db.enabled("live.media",true)?"媒体":"通话",ACCENT,()->playback(here));
            }
        }
        String role=ui.profiles.selected(Profiles.LIVE);
        ui.item("通话角色",role.isEmpty()?"默认":ui.profiles.name(role),ACCENT,()->
            ui.profiles.choose(Profiles.LIVE,role,here,id->{ui.profiles.assign(Profiles.LIVE,id);here.run();}));
        ui.para("配置 DeepSeek 后，轻点麦克风听写，长按使用系统听写。通话和生图独立于聊天模型。",22,MUTED);
    }
    private void playback(Runnable back){
        ui.page("播放声道","播放声道","volume",ACCENT,back);
        for(boolean media:new boolean[]{true,false}){
            boolean selected=media==ui.db.enabled("live.media",true);
            ui.full(media?"媒体声道":"通话声道",selected?"check":null,
                    selected?DARK:INK,selected?ACCENT:PANEL,()->{
                ui.db.prefs.edit().putBoolean("live.media",media).apply();back.run();
            });
        }
        ui.para("手表外放默认走媒体音量。如遇回声或耳机路由异常，可改用通话声道。下次拨打生效。",21,SOFT);
    }
    void voices(Runnable back){
        ui.page("通话音色","通话音色","logo",ACCENT,back);
        LiveVoicePicker picker=new LiveVoicePicker(ui,ui.content,false,(id,name)->{
            ui.db.voice(id,name);back.run();
        });
        ui.onLeave=picker::close;
    }
    void form(String provider,Runnable back,Runnable saved){new Form(provider,back,saved);}
    private final class Form {
        final String provider;
        final boolean aux;
        final EditText url,key,model;
        final TextView status;
        final View owner;
        final Runnable done;
        final LinearLayout picker=ui.col();
        ServiceApi request;
        boolean saving;

        Form(String p,Runnable back,Runnable saved){
            provider=p;done=saved;
            int index=Arrays.asList(AUX).indexOf(p);
            aux=index>=0;
            String title=aux?LABELS[index]:WatchStore.TITLES[Arrays.asList(WatchStore.PROVIDERS).indexOf(p)];
            LinearLayout top=ui.page(title,back);
            owner=ui.root;
            ui.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            top.addView(ui.iconButton("保存设置","check",DARK,ACCENT,this::save),ui.box(60,60));
            ui.para("服务根地址",21,SOFT);
            url=ui.field("https://…",ui.db.base(p),false,false);
            ui.para("API 密钥",21,SOFT);
            key=ui.field(ui.db.hasKey(p)?"留空沿用已保存的密钥":"输入密钥","",false,true);
            if(!aux||p.equals("image")){
                ui.full("检测可用模型","list",ACCENT,SELECTED,this::discover);
                key.setOnEditorActionListener((v,id,event)->{
                    if(id!=EditorInfo.IME_ACTION_DONE)return false;
                    discover();return true;
                });
            }
            status=ui.para("修改地址会移除原密钥。",21,MUTED);
            ui.content.addView(picker,ui.box(MATCH,WRAP));
            if(!aux || p.equals("image")){
                ui.para("当前模型 · 也可手填",21,SOFT);
                model=ui.field("模型 ID",ui.db.model(p),false,false);
            }else{
                model=null;
                ui.para(p.equals("live")?"moss-live-1.1 · WebSocket":"16 kHz WAV · 最长 120 秒",21,SOFT);
            }
            ui.full(aux?"保存":"保存并启用","check",DARK,ACCENT,this::save);
            if(ui.db.hasKey(p))ui.full("移除已存密钥",null,ROSE,PANEL,()->{
                if(saving)return;
                reset();ui.db.removeKey(p);
                key.setHint("密钥已移除");key.setText("");
            });
            TextWatcher resetOnEdit=new Changes(){void update(){reset();status.setText("请核对地址后检测或保存。");}};
            key.addTextChangedListener(resetOnEdit);url.addTextChangedListener(resetOnEdit);
            ui.onLeave=()->{reset();key.setText("");};
            // Only query a previously saved destination. Unsaved changes require an explicit action.
            if(model!=null && ui.db.hasKey(provider)){
                discover();
            }
        }
        void reset(){
            if(request!=null)request.cancel();
            request=null;picker.removeAllViews();
        }
        String value(EditText v){return v.getText().toString().trim();}
        void discover(){
            // Opening a saved endpoint starts discovery automatically. An immediate
            // tap should join that request. Editing either field calls reset().
            if(saving || request!=null){ui.hideKeyboard();return;}
            String base=value(url),entered=value(key);
            if(!WatchStore.validUrl(base)){ui.notice("请填写 HTTPS 地址或回环地址");return;}
            ui.hideKeyboard();reset();
            status.setText("正在读取模型…");
            ServiceApi job=new ServiceApi();request=job;
            NETWORK.execute(()->{
                try{
                    String token=entered.isEmpty() && base.equals(ui.db.base(provider))?
                            ui.db.readKey(provider,base):entered;
                    List<String> ids=job.models(provider,base,token);
                    ui.main.post(()->{
                        if(owner!=ui.root || request!=job)return;
                        request=null;
                        status.setText(ui.getString(R.string.model_count,ids.size()));
                        EditText search=ui.input("搜索模型","",false,false);
                        picker.addView(search,ui.box(MATCH,64));
                        LinearLayout list=ui.col();picker.addView(list,ui.box(MATCH,WRAP));
                        search.addTextChangedListener(new Changes(){void update(){
                            String part=value(search).toLowerCase(Locale.ROOT);
                            List<String> subset=new ArrayList<>();
                            for(String id:ids)if(id.toLowerCase(Locale.ROOT).contains(part))subset.add(id);
                            display(list,subset,0);
                        }});
                        display(list,ids,0);
                        ui.scroll.post(()->{if(owner==ui.root)ui.scroll.scrollTo(0,status.getTop());});
                    });
                }catch(Exception bad){
                    ui.main.post(()->{
                        if(request!=job || owner!=ui.root)return;
                        request=null;
                        status.setText(ui.getString(R.string.model_failure,ServiceApi.error(bad)));
                    });
                }
            });
        }
        void display(LinearLayout list,List<String> ids,int page){
            list.removeAllViews();
            if(ids.isEmpty())list.addView(ui.label("没有匹配的模型",21,MUTED,false),ui.box(MATCH,56));
            for(int i=page;i<Math.min(page+12,ids.size());i++){
                String id=ids.get(i);
                TextView item=ui.label(id,21,id.equals(value(model))?ACCENT:INK,true);
                item.setPadding(ui.px(17),ui.px(14),ui.px(17),ui.px(14));
                item.setMinHeight(ui.px(65));
                ui.click(item,"选择 "+id,PANEL,24,()->{
                    ui.hideKeyboard();model.setText(id);model.setSelection(0);
                    reset();status.setText(ui.getString(R.string.selected_model,id));
                    ui.scroll.post(()->{if(owner==ui.root)ui.scroll.fullScroll(View.FOCUS_DOWN);});
                });
                LinearLayout.LayoutParams lp=ui.box(MATCH,WRAP);lp.topMargin=ui.px(10);
                list.addView(item,lp);
            }
            LinearLayout buttons=ui.row();
            for(int dir:new int[]{-1,1}){
                int start=page+dir*12;
                if(start>=0 && start<ids.size())buttons.addView(ui.button(dir>0?"下一页":"上一页",null,ACCENT,SELECTED,()->{
                    display(list,ids,start);ui.scroll.scrollTo(0,status.getTop());
                }),ui.weight(72));
            }
            if(buttons.getChildCount()>0)list.addView(buttons);
        }
        void save(){
            if(saving)return;
            String base=value(url),m=model==null?WatchApi.defaultModel(provider):value(model),token=value(key);
            if(!WatchStore.validUrl(base)){ui.notice("请填写 HTTPS 地址或回环地址");return;}
            if(m.isEmpty()){ui.notice("请先选择或填写模型");return;}
            if(aux && token.isEmpty() && (!ui.db.hasKey(provider)||!base.equals(ui.db.base(provider)))){
                ui.notice("请输入此服务的密钥");return;
            }
            reset();saving=true;ui.hideKeyboard();status.setText("正在保存…");
            ui.background(()->{
                try{
                    ui.db.configure(provider,base,m,token,false);
                    ui.main.post(()->{if(owner==ui.root&&!ui.isDestroyed())done.run();});
                }catch(Exception failure){
                    ui.main.post(()->{saving=false;if(owner==ui.root)ui.notice("保存失败，请检查密钥库");});
                }
            });
        }
    }
    private abstract static class Changes implements TextWatcher{
        abstract void update();
        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        public void onTextChanged(CharSequence s,int start,int before,int count){update();}
        public void afterTextChanged(Editable e){}
    }
}

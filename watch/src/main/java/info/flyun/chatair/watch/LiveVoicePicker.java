package info.flyun.chatair.watch;

import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static info.flyun.chatair.watch.WatchUi.*;

/** Shared by settings and calls. Reading the account never starts a microphone. */
final class LiveVoicePicker {
    interface Choice { void select(String id,String name); }
    private final MainActivity ui;
    private final Choice choice;
    private final boolean inCall;
    private final Map<String,String> presets=new LinkedHashMap<>(),genders=new HashMap<>();
    private final Map<String,String> local;
    private Map<String,String> account=Collections.emptyMap();
    private final LinearLayout tabs,tools,list;
    private final TextView status,hint;
    private final EditText search;
    private ServiceApi request;
    private boolean mine;
    private int limit=10;
    private String message="";

    LiveVoicePicker(MainActivity ui,LinearLayout parent,boolean inCall,Choice choice){
        this.ui=ui;this.choice=choice;this.inCall=inCall;
        local=ui.db.localVoices();
        mine=ui.db.hasKey("live") || !local.isEmpty();
        if(!inCall)presets.put("","服务默认");
        preset("40367e53-0491-4127-b2e2-4ec84fbbe247","爱弥斯","女声");
        preset("421796db-7126-4f87-86b0-10e6c6d3ea9d","解说视频","男声");
        preset("808fcfd1-0e81-48b9-9d89-39382f582271","宣传片音色","男声");
        preset("8d85572c-a662-4d4b-b73f-9c5e7332bfc0","正气女警官","女声");
        preset("b3adf22d-e173-4b3c-a2e4-d11e5e6699c9","冷静古风御姐","女声");
        preset("6c3152b1-1d4f-4e49-ade3-09f447712fec","暖暖","女声");
        preset("6cc93520-3207-4f7a-bca9-2d560b9c306b","沐沐","男声");
        tabs=ui.row();parent.addView(tabs,ui.box(MATCH,54));
        tools=ui.col();parent.addView(tools,ui.box(MATCH,WRAP));
        LinearLayout bar=ui.row();tools.addView(bar,ui.box(MATCH,62));
        status=ui.label("",20,SOFT,true);
        status.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(status,ui.weight(MATCH));
        if(ui.db.hasKey("live")){
            TextView refresh=ui.label("刷新",21,ACCENT,true);refresh.setGravity(Gravity.CENTER);
            ui.click(refresh,"刷新账号音色",PANEL,23,this::load);bar.addView(refresh,ui.box(74,47));
        }
        if(!inCall){
            ui.gap(bar,8);
            TextView add=ui.label("＋ ID",21,ACCENT,true);add.setGravity(Gravity.CENTER);
            ui.click(add,"添加音色 ID",PANEL,23,this::manual);bar.addView(add,ui.box(76,47));
        }
        search=ui.input("搜索名称或音色 ID","",false,false);
        search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,ui.px(20));
        search.setPadding(ui.px(16),0,ui.px(16),0);
        search.setMinHeight(ui.px(58));tools.addView(search,ui.box(MATCH,58));
        hint=ui.label("",18,MUTED,false);hint.setGravity(Gravity.CENTER);
        hint.setPadding(0,ui.px(6),0,ui.px(6));parent.addView(hint,ui.box(MATCH,WRAP));
        list=ui.col();parent.addView(list,ui.box(MATCH,WRAP));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){limit=10;render();}
        });
        show(mine);
        if(ui.db.hasKey("live"))load();
        else state("未配置 MOSS",ui.getString(R.string.moss_voice_setup));
    }
    private void preset(String id,String name,String gender){
        presets.put(id,name);genders.put(id,gender);
    }
    private void state(String label,String note){
        status.setText(label);message=note;
        if(mine)hint.setText(note);
    }
    private void show(boolean personal){
        mine=personal;limit=10;tabs.removeAllViews();
        for(boolean own:new boolean[]{true,false}){
            if(!own)ui.gap(tabs,10);
            View tab=ui.button(own?"我的音色":"预设音色",null,mine==own?DARK:SOFT,mine==own?ACCENT:PANEL,
                    ()->{ui.hideKeyboard();show(own);});
            tab.setSelected(mine==own);tabs.addView(tab,ui.weight(MATCH));
        }
        tools.setVisibility(mine?View.VISIBLE:View.GONE);
        hint.setText(mine?message:inCall?"下一轮回答生效":"拨打时使用所选音色");
        render();
    }
    void close(){if(request!=null)request.cancel();request=null;ui.hideKeyboard();}
    private void load(){
        if(request!=null)return;
        String base=ui.db.base("live");
        ServiceApi job=new ServiceApi();request=job;
        state("同步中…","正在读取账号音色");
        // Only main-thread callbacks mutate the fresh map. A failed first page
        // leaves the previous result available until a later retry succeeds.
        Map<String,String> received=new LinkedHashMap<>();
        ServicePages.NETWORK.execute(()->{
            try{
                String key=ui.db.readKey("live",base);
                if(key.isEmpty())throw new ServiceApi.Failure("请先保存 MOSS 密钥");
                job.voices(base,key,page->ui.main.post(()->{
                    if(job!=request || ui.isDestroyed())return;
                    received.putAll(page);account=received;
                    state("已读 "+account.size()+" 个","正在读取更多音色…");
                    if(mine)render();
                }));
                ui.main.post(()->{
                    if(job!=request || ui.isDestroyed())return;
                    request=null;
                    account=received;
                    state("账号 "+account.size()+" 个",account.isEmpty()?
                            "接口未返回音色"+(inCall?"":"，可按 ID 添加"):
                            inCall?"下一轮回答生效":"未列出的音色可按 ID 添加");
                    if(mine)render();
                });
            }catch(Exception bad){
                ui.main.post(()->{
                    if(job!=request || ui.isDestroyed())return;
                    request=null;
                    String label=account.isEmpty()?"同步失败":received.isEmpty()?
                            "上次结果 · "+account.size()+" 个":"部分同步 · "+account.size()+" 个";
                    state(label,ServiceApi.error(bad)+" 点刷新重试");
                });
            }
        });
    }
    private void manual(){
        Runnable back=ui.back;
        ui.page("添加音色 ID",()->ui.services.voices(back));
        ui.para("粘贴 MOSS 音色库中的音色 ID",20,SOFT);
        EditText id=ui.field("音色 ID","",false,false);
        EditText label=ui.field("名称（选填）","",false,false);
        ui.full("保存并选用","check",DARK,ACCENT,()->{
            String key=id.getText().toString().trim();
            if(!key.matches("[A-Za-z0-9_.:-]{1,128}")){ui.notice("请填写有效的音色 ID");return;}
            String name=label.getText().toString().trim();
            if(name.isEmpty())name=account.get(key);
            if(name==null)name=presets.get(key);
            if(name==null)name="音色 · "+key.substring(Math.max(0,key.length()-6));
            if(name.length()>48){ui.notice("名称请控制在 48 字内");return;}
            ui.db.localVoice(key,name);choice.select(key,name);
        });
        ui.para("只保存在本机，能否使用由通话服务确认。",19,MUTED);
    }
    private void forget(String id,String name){
        Runnable back=ui.back;
        ui.page("移除本地音色",()->ui.services.voices(back));
        ui.para("从手表移除「"+name+"」的手动记录？账号里的音色会保留。",22,SOFT);
        if(id.equals(ui.db.voiceId()))ui.para("当前选择将恢复为服务默认。",20,MUTED);
        ui.full("确认移除","trash",ROSE,PANEL,()->{ui.db.localVoice(id,null);ui.services.voices(back);});
    }
    private void render(){
        list.removeAllViews();
        Map<String,String> rows=presets;
        String match="";
        if(mine){
            rows=new LinkedHashMap<>(local);
            for(Map.Entry<String,String> e:account.entrySet())
                if(!local.containsKey(e.getKey()))rows.put(e.getKey(),e.getValue());
            String saved=ui.db.voiceId();
            if(!presets.containsKey(saved) && !saved.isEmpty() && !rows.containsKey(saved))
                rows.put(saved,ui.db.voiceName());
            match=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        }
        int count=0;
        for(Map.Entry<String,String> entry:rows.entrySet()){
            String id=entry.getKey(),name=entry.getValue();
            if(!match.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(match)
                    && !id.toLowerCase(Locale.ROOT).contains(match))continue;
            if(++count>limit){
                list.addView(ui.button("更多音色",null,ACCENT,PANEL,()->{limit+=10;render();}),ui.box(MATCH,64));
                break;
            }
            boolean selected=ui.db.voiceId().equals(id);
            LinearLayout line=ui.row(),row=ui.row();row.setPadding(ui.px(17),0,ui.px(16),0);
            LinearLayout text=ui.col();text.setGravity(Gravity.CENTER_VERTICAL);
            TextView title=ui.label(name,23,selected?ACCENT:INK,true);
            title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);text.addView(title);
            if(mine){
                String src=local.containsKey(id)?"手动":account.containsKey(id)?"账号":"已选";
                String tail=id.length()>12?"…"+id.substring(id.length()-10):id;
                text.addView(ui.label(src+"  "+tail,17,MUTED,false));
            }
            row.addView(text,ui.weight(MATCH));
            if(selected)row.addView(ui.icon("check",ACCENT),ui.box(26,26));
            else if(!mine && genders.containsKey(id))
                row.addView(ui.label(genders.get(id),20,MUTED,false),ui.box(WRAP,MATCH));
            ui.click(row,"选择音色 "+name,selected?SELECTED:PANEL,28,()->{ui.hideKeyboard();choice.select(id,name);});
            row.setSelected(selected);line.addView(row,ui.weight(MATCH));
            if(mine && !inCall && local.containsKey(id)){
                ui.gap(line,8);line.addView(ui.iconButton("移除 "+name,"trash",SOFT,PANEL,()->forget(id,name)),ui.box(54,54));
            }
            LinearLayout.LayoutParams lp=ui.box(MATCH,mine?73:66);lp.bottomMargin=ui.px(11);list.addView(line,lp);
        }
        if(count==0 && !match.isEmpty())list.addView(ui.label("没有匹配的音色",21,MUTED,false),ui.box(MATCH,55));
    }
}

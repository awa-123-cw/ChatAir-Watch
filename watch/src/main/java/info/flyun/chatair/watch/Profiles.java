package info.flyun.chatair.watch;

import android.content.SharedPreferences;
import android.text.InputFilter;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static info.flyun.chatair.watch.WatchUi.*;

/** Presets are referenced by stable ID. New threads inherit the default exactly once. */
final class Profiles {
    static final String DEFAULT="profile.default", LIVE="profile.live";
    static String thread(String id){return "profile.chat."+id;}
    private static final String NAME="role.name.", TEXT="role.prompt.";
    private final MainActivity ui;
    private SharedPreferences prefs(){return ui.db.prefs;}
    Profiles(MainActivity ui){this.ui=ui;}

    String selected(String scope){return prefs().getString(scope,"");}
    String name(String id){
        switch(id){
            case "story":return "叙事搭档";
            case "study":return "学习伙伴";
            default:return prefs().getString(NAME+id,"");
        }
    }
    String prompt(String id){
        switch(id){
            case "story":return "你是我的即兴角色扮演搭档。沿用我设定的角色、世界和叙事视角。用自然对白和简洁的动作细节推进剧情，记住人物关系与已发生的事。不要替我决定言行或跳出角色分析。每轮给我留出回应空间。";
            case "study":return "做我的学习伙伴。先弄清我卡在哪一步，用简短例子引导，按需解释推导，指出易错点，核对单位和条件。用中文短段，公式用 $...$ 或 $$...$$，化学用 mhchem 的 $\\ce{...}$。";
            default:return prefs().getString(TEXT+id,"");
        }
    }
    void assign(String scope,String id){prefs().edit().putString(scope,id).apply();}
    void forget(String thread){
        SharedPreferences.Editor change=prefs().edit();
        if(thread==null){
            for(String k:prefs().getAll().keySet())if(k.startsWith("profile.chat."))change.remove(k);
        }else change.remove(thread(thread));
        change.apply();
    }
    void choose(String scope,String id,Runnable back,Choice selected){
        LinearLayout header=ui.page("roles","角色与提示词","role",ACCENT,back);
        Runnable here=()->choose(scope,id,back,selected);
        Runnable add=()->edit(null,here,selected);
        header.addView(ui.iconButton("新建提示词","plus",DARK,ACCENT,add),ui.box(62,62));
        ui.para(DEFAULT.equals(scope)?"新会话默认使用":LIVE.equals(scope)?"下次语音通话使用":"仅切换当前会话",21,MUTED);
        if(name(id).isEmpty())option("","",here,selected);
        else option("",id,here,selected);
        ArrayList<String> ids=new ArrayList<>();
        for(String key:prefs().getAll().keySet())if(key.startsWith(NAME))ids.add(key.substring(NAME.length()));
        Collections.sort(ids,(a,b)->name(a).compareTo(name(b)));
        for(String custom:ids)option(custom,id,here,selected);
        option("story",id,here,selected);
        option("study",id,here,selected);
        ui.full("新建提示词","plus",ACCENT,PANEL,add);
        ui.para("自定义提示词会替换默认指令。编辑预设会同步到使用它的会话。",21,MUTED);
    }
    interface Choice {void apply(String id);}
    private void option(String id,String current,Runnable up,Choice selected){
        boolean on=id.equals(current);
        String label=id.isEmpty()?"默认助手":name(id);
        LinearLayout row=ui.row();
        View use=ui.button(label,on?"check":null,on?ACCENT:INK,on?SELECTED:PANEL,()->selected.apply(id));
        row.addView(use,ui.weight(72));
        if(!id.isEmpty()){
            ui.gap(row,10);
            row.addView(ui.iconButton("编辑 "+label,"edit",SOFT,PANEL,()->edit(id,up,selected)),ui.box(64,64));
        }
        ui.content.addView(row,ui.box(MATCH,72));ui.space(13);
    }
    private void edit(String id,Runnable up,Choice select){
        boolean custom=id!=null && prefs().contains(NAME+id);
        String title=custom?"编辑提示词":id==null?"新建提示词":"复制为新预设";
        LinearLayout top=ui.page("edit-role",title,"edit",SOFT,up);
        EditText name=ui.field("名称或角色名",id==null?"":name(id),false,false);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        EditText body=ui.field("角色设定、场景、语气和规则…",id==null?"":prompt(id),true,false);
        body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});
        Runnable save=()->{
            String n=name.getText().toString().trim(),p=body.getText().toString().trim();
            if(n.isEmpty()||p.isEmpty()){ui.notice("请填写名称和提示词");return;}
            String key=custom?id:UUID.randomUUID().toString();
            prefs().edit().putString(NAME+key,n).putString(TEXT+key,p).apply();
            select.apply(key);
        };
        top.addView(ui.iconButton("保存并使用","check",DARK,ACCENT,save),ui.box(62,62));
        ui.full("保存并使用","check",DARK,ACCENT,save);
        if(custom)ui.full("删除预设","trash",ROSE,PANEL,()->{
            ui.page("删除预设",up);
            ui.para("删除「"+name(id)+"」后，使用它的会话将恢复默认助手。聊天记录保留。",24,INK);
            ui.full("取消",null,SOFT,PANEL,up);
            ui.full("确认删除","trash",ROSE,PANEL,()->{
                SharedPreferences.Editor change=prefs().edit().remove(NAME+id).remove(TEXT+id);
                for(Map.Entry<String,?> e:prefs().getAll().entrySet()){
                    if(e.getKey().startsWith("profile.") && id.equals(e.getValue()))change.remove(e.getKey());
                }
                change.apply();
                up.run();
            });
        });
    }
}

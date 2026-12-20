package info.flyun.chatair.watch;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import static info.flyun.chatair.watch.WatchUi.*;

final class ImageStudio {
    private final MainActivity ui;
    private String draft="";
    private int ratio,size;
    private ServiceApi task;
    private TextView dimensions;
    private final View[] shapes=new View[Artwork.RATIOS.length],sizes=new View[3];
    private static final int EXPORT=89;
    ImageStudio(MainActivity ui){this.ui=ui;}
    void open(){
        LinearLayout top=ui.page("studio","AI 生图","image",ACCENT,ui::tools);
        Runnable setup=()->ui.services.form("image",this::open,this::open);
        top.addView(ui.iconButton("生图设置","gear",SOFT,PANEL,setup),ui.box(60,60));
        if(Artwork.file(ui).exists())ui.full("上次生成","image",ACCENT,SELECTED,this::view);
        EditText text=ui.field("描述要画的画面…",draft,true,false);
        text.setMinHeight(ui.px(101));text.setMaxLines(4);
        ui.onLeave=()->{
            draft=text.getText().toString();dimensions=null;
            java.util.Arrays.fill(shapes,null);java.util.Arrays.fill(sizes,null);
        };
        LinearLayout line=ui.row();
        for(int i=0;i<shapes.length;i++){
            int n=i;
            TextView b=ui.label(Artwork.RATIOS[i],20,INK,true);b.setGravity(Gravity.CENTER);
            shapes[i]=b;ui.click(b,Artwork.RATIOS[i],PANEL,22,()->{ratio=n;select();});
            if(i>0)ui.gap(line,4);line.addView(b,ui.weight(61));
        }
        ui.content.addView(line,ui.box(MATCH,61));ui.space(13);
        LinearLayout tiers=ui.row();
        String[] titles={"最高","高清","标准"};
        for(int i=0;i<3;i++){
            int n=i;
            View b=ui.button(titles[i],null,INK,PANEL,()->{size=n;select();});
            if(i>0)ui.gap(tiers,8);tiers.addView(b,ui.weight(60));sizes[i]=b;
        }
        ui.content.addView(tiers,ui.box(MATCH,60));
        dimensions=ui.para("",21,SOFT);dimensions.setGravity(Gravity.CENTER);
        select();
        if(ui.db.hasKey("image")){
            ui.full("生成一张","image",DARK,ACCENT,()->{
                String prompt=text.getText().toString().trim();
                if(prompt.isEmpty()){ui.keyboard(text);return;}
                generate(prompt,Artwork.SIZES[ratio][size]);
            });
        }else ui.full("配置生图服务","gear",DARK,ACCENT,setup);
        ui.para("Sunburst · 最高质量 · 高复杂度\n每次生成按服务商规则计费。仅保留最近一张原图。",20,MUTED);
    }
    private void select(){
        for(View[] group:new View[][]{shapes,sizes}){
            for(int i=0;i<group.length;i++){
                boolean selected=i==(group==shapes?ratio:size);
                View b=group[i];
                b.setSelected(selected);
                b.setBackground(Glass.surface(ui,selected?TRACK:PANEL,24));
            }
        }
        dimensions.setText(ui.getString(R.string.image_resolution,Artwork.SIZES[ratio][size].replace('x','×')));
    }
    private void generate(String prompt,String resolution){
        gallery(prompt,resolution);
    }
    private void view(){gallery(null,null);}
    private void gallery(String prompt,String resolution){
        boolean request=prompt!=null;
        ui.page("picture","我的画作","image",ACCENT,this::open);
        ServiceApi job=new ServiceApi();task=job;
        String[] pair=(request?resolution:"1x1").split("x");
        ArtFrame frame=new ArtFrame(ui,Integer.parseInt(pair[0]),Integer.parseInt(pair[1]));
        LinearLayout.LayoutParams place=ui.box(WRAP,WRAP);
        place.gravity=Gravity.CENTER_HORIZONTAL;
        ui.content.addView(frame,place);
        ui.effectsChanged=frame::sync;
        ui.scroll.setOnScrollChangeListener((v,x,y,ox,oy)->frame.sync());
        ui.onLeave=()->{
            frame.stop();job.cancel();task=null;
            ui.scroll.setOnScrollChangeListener((View.OnScrollChangeListener)null);
        };
        if(request){
            ui.space(14);
            ui.full("取消等待","cross",SOFT,PANEL,this::open);
            ui.para("取消后服务端可能仍会完成并计费。",20,MUTED);
        }
        ServicePages.NETWORK.execute(()->{
            try{
                if(request)Artwork.generate(ui,job,prompt,resolution);
                if(job.cancelled())return;
                File file=Artwork.file(ui);
                BitmapFactory.Options opt=Artwork.bounds(file);
                int w=opt.outWidth,h=opt.outHeight;
                String mime=opt.outMimeType;
                Bitmap bitmap=Artwork.preview(file,opt);
                ui.main.post(()->{
                    if(task!=job || ui.isDestroyed())return;
                    ui.content.removeViews(1,ui.content.getChildCount()-1);
                    frame.show(bitmap,w,h);
                    frame.setOnClickListener(v->new ArtViewer(ui,bitmap,w,h).open(frame));
                    ui.para(w+" × "+h,21,SOFT).setGravity(Gravity.CENTER);
                    ui.full("导出原图","image",ACCENT,PANEL,()->export(mime));
                    ui.para("点图全屏，双指或表冠缩放，双击切换倍率。",20,MUTED);
                    ui.full("再画一张","edit",SOFT,PANEL,this::open);
                    ui.full("删除图片","trash",ROSE,PANEL,()->{
                        ui.page("删除图片",this::view);
                        ui.para("删除本机保留的最后一张原图？",24,INK);
                        ui.full("确认删除","trash",ROSE,PANEL,()->{
                            if(!Artwork.file(ui).delete())ui.notice("删除失败");
                            open();
                        });
                    });
                });
            }catch(Exception failed){
                ui.main.post(()->{
                    if(task!=job || ui.isDestroyed())return;
                    frame.stop();ui.content.removeAllViews();
                    ui.para(request?ServiceApi.error(failed):"无法读取原图",23,ROSE);
                    ui.full("返回修改","edit",ACCENT,PANEL,this::open);
                });
            }
        });
    }
    private void export(String mime){
        String suffix="image/jpeg".equals(mime)?".jpg":"image/webp".equals(mime)?".webp":".png";
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_TITLE,"ChatAir-"+System.currentTimeMillis()+suffix);
        try{ui.startActivityForResult(intent,EXPORT);}
        catch(ActivityNotFoundException missing){ui.notice("系统未提供文件选择器，原图仍保存在应用内");}
    }
    void result(int code,int result,Intent data){
        if(code!=EXPORT||result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        ServicePages.NETWORK.execute(()->{
            try(InputStream in=new FileInputStream(Artwork.file(ui));
                OutputStream out=ui.getContentResolver().openOutputStream(data.getData())){
                if(out==null)throw new IOException();
                byte[] buf=new byte[16384];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
                out.flush();ui.main.post(()->ui.notice("原图已导出"));
            }catch(Exception failed){ui.main.post(()->ui.notice("导出失败，原图仍在应用内"));}
        });
    }
}

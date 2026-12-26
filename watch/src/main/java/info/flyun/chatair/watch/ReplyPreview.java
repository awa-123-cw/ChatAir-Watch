package info.flyun.chatair.watch;

import android.text.Editable;
import android.graphics.text.LineBreaker;
import android.text.TextUtils;
import android.widget.TextView;

/** Append ordinary deltas to a DynamicLayout. Only reparse when delimiters can change the preview. */
final class ReplyPreview {
    private final TextView view;
    private final ReplyInk ink;
    private FormulaText.Stream formulas=new FormulaText.Stream();
    private String raw="";
    private Editable buffer;
    private boolean markup,math;

    ReplyPreview(MainActivity ui,TextView view){
        this.view=view;ink=new ReplyInk(ui,view);
        if(android.os.Build.VERSION.SDK_INT>=29)view.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
    }
    void show(String body){
        if(raw.equals(body))return;
        boolean append=body.startsWith(raw);
        if(!append){
            finish();formulas=new FormulaText.Stream();markup=math=false;
        }
        int start=append?raw.length():0,check=Math.max(0,start-3);
        String tail=body.substring(check);
        markup|=tail.contains("**");
        math|=tail.indexOf('$')>=0 || tail.indexOf('\\')>=0;
        // Reuse the already formatted prefix between emphasis closures. Math needs
        // a new parse because a single character can complete an unfinished group.
        boolean reparse=math || (markup && tail.indexOf('*')>=0);
        int old=buffer==null?0:buffer.length();
        if(buffer==null || reparse){
            String text=math?formulas.preview(body):body;
            CharSequence display=markup?MainActivity.readable(text):text;
            int common=0,limit=Math.min(old,display.length());
            while(common<limit && buffer.charAt(common)==display.charAt(common))common++;
            // Closing emphasis or a formula may replace already-read characters.
            if(common<old){ink.finish();append=false;}
            if(buffer!=null && !markup){
                if(common<old || common<text.length())buffer.replace(common,old,text,common,text.length());
            }else{
                view.setTextColor(WatchUi.INK);
                view.setText(display,TextView.BufferType.EDITABLE);
                buffer=view.getEditableText();
            }
        }else buffer.append(body,start,body.length());
        raw=body;
        if(append)ink.append(old);
    }

    /** A terminal packet can contain new text. Keep its native selectable buffer intact. */
    void settle(){
        int from=buffer==null?0:buffer.length();
        if(from==0 || view.length()>=from && TextUtils.regionMatches(buffer,0,view.getText(),0,from))
            ink.append(from);
        else ink.finish();
        buffer=null;
    }
    void finish(){ink.finish();buffer=null;}
}

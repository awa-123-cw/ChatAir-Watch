package info.flyun.chatair.watch;

import android.text.Editable;
import android.graphics.text.LineBreaker;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.TextView;

/** Append ordinary deltas to a DynamicLayout. Only reparse when delimiters can change the preview. */
final class ReplyPreview {
    private final TextView view;
    private final MainActivity ui;
    private final ForegroundColorSpan fresh=new ForegroundColorSpan(ThemePalette.active.accent);
    private final ForegroundColorSpan settling=new ForegroundColorSpan(ThemePalette.active.soft);
    private final Runnable clearTint=this::clearTint;
    private final FormulaText.Stream formulas=new FormulaText.Stream();
    private String raw="";
    private Editable buffer;
    private boolean markup,math;

    ReplyPreview(MainActivity ui,TextView view){
        this.ui=ui;this.view=view;
        if(android.os.Build.VERSION.SDK_INT>=29)view.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE);
    }
    void show(String body){
        if(body==raw || body.length()==raw.length())return;
        int start=raw.length(),check=Math.max(0,start-3);
        String tail=body.substring(check);
        markup|=tail.contains("**");
        math|=tail.indexOf('$')>=0 || tail.indexOf('\\')>=0;
        // Reuse the already formatted prefix between emphasis closures. Math needs
        // a new parse because a single character can complete an unfinished group.
        boolean reparse=math || (markup && tail.indexOf('*')>=0);
        int old=buffer==null?0:buffer.length();
        int prev=buffer==null?-1:buffer.getSpanStart(fresh);
        clearTint();
        if(buffer==null || reparse){
            String text=math?formulas.preview(body):body;
            CharSequence display=markup?MainActivity.readable(text):text;
            if(buffer!=null && !markup){
                int common=0,limit=Math.min(old,text.length());
                while(common<limit && buffer.charAt(common)==text.charAt(common))common++;
                if(common<old || common<text.length())buffer.replace(common,old,text,common,text.length());
            }else{
                view.setTextColor(WatchUi.INK);
                view.setText(display,TextView.BufferType.EDITABLE);
                buffer=view.getEditableText();
            }
        }else buffer.append(body,start,body.length());
        raw=body;
        int end=buffer.length();
        if(ui.waveEnabled && end>old){
            if(prev>=0 && prev<old)buffer.setSpan(settling,prev,old,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(!Character.isLowSurrogate(buffer.charAt(old)))
                buffer.setSpan(fresh,old,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            view.postDelayed(clearTint,96);
        }
    }
    private void clearTint(){
        view.removeCallbacks(clearTint);
        if(buffer!=null){buffer.removeSpan(fresh);buffer.removeSpan(settling);}
    }
    void finish(){clearTint();buffer=null;}
}

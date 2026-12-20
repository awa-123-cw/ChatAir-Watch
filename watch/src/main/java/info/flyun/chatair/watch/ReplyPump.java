package info.flyun.chatair.watch;

import android.os.Handler;
import android.os.SystemClock;

/** Only one pending UI flush, including while an unusually fast endpoint is streaming. */
final class ReplyPump implements WatchApi.Listener {
    interface Ui {
        void update(String body, String thought, boolean finished, String failure);
    }
    private final Handler main;
    private final Ui ui;
    private final ReplyPace bodyPace, notePace;
    private final StringBuilder text=new StringBuilder();
    private final StringBuilder notes=new StringBuilder();
    private String cachedNotes="",cachedBody="";
    private final Runnable draw=this::drain;
    private long nextFrame;
    private boolean closed,queued;
    private String error;
    ReplyPump(Handler main,boolean savePower,Ui ui) {
        this(main,savePower,1,ui);
    }
    ReplyPump(Handler main,boolean savePower,int speed,Ui ui) {
        this.main=main; this.ui=ui;
        bodyPace=new ReplyPace(savePower,speed);
        notePace=new ReplyPace(savePower,speed);
    }
    @Override public synchronized void delta(String s) {
        if(closed || s.isEmpty()) return;
        text.append(s);
        queue();
    }
    @Override public synchronized void thought(String s){
        if(closed || s.isEmpty())return;
        notes.append(s);
        queue();
    }
    private void queue(){
        if(!queued) {
            queued=true;
            main.postAtTime(draw,Math.max(nextFrame,SystemClock.uptimeMillis()));
        }
    }
    @Override public void done(){end(null);}
    @Override public void error(String e){end(e);}
    private synchronized void end(String failure) {
        if(closed) return;
        closed=true;
        error=failure;
        // A terminal event closes the input, not the display queue.
        queue();
    }
    private void drain() {
        String snapshot, thought, failure;
        boolean finished;
        synchronized(this) {
            if(!queued) return;
            queued=false;
            int bodyEnd=bodyPace.step(text,cachedBody.length(),closed);
            int noteEnd=notePace.step(notes,cachedNotes.length(),closed);
            // A collapsed summary must never delay an already visible answer.
            if(closed && bodyEnd>0 && bodyEnd==text.length())noteEnd=notes.length();
            boolean changed=bodyEnd!=cachedBody.length() || noteEnd!=cachedNotes.length();
            if(!changed && !closed)return;
            if(bodyEnd!=cachedBody.length())cachedBody=text.substring(0,bodyEnd);
            if(noteEnd!=cachedNotes.length())cachedNotes=notes.substring(0,noteEnd);
            nextFrame=SystemClock.uptimeMillis()+(bodyEnd>0?bodyPace.delay:notePace.delay);
            snapshot=cachedBody;
            thought=cachedNotes;
            boolean remaining=bodyEnd<text.length() || noteEnd<notes.length();
            finished=closed && !remaining;
            failure=finished?error:null;
            if(remaining)queue();
        }
        ui.update(snapshot,thought,finished,failure);
    }
    /** Called on the main thread on stop, navigation or backgrounding. */
    synchronized boolean receivedAll(){return closed;}
    synchronized boolean canReveal(){return closed && text.length()-cachedBody.length()>8;}
    synchronized String failure(){return error;}
    synchronized String thoughts(){return notes.toString();}
    synchronized String stop() {
        closed=true;
        main.removeCallbacks(draw);
        queued=false;
        return text.toString();
    }
}

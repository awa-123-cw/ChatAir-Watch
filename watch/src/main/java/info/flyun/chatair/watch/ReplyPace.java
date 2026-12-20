package info.flyun.chatair.watch;

/** A bounded reading cadence independent of the size/frequency of network packets. */
final class ReplyPace {
    static final String[] LABELS={"舒缓","自然","轻快"};
    static int speed(int i){return i<0 || i>=LABELS.length?1:i;}
    private final boolean eco;
    private final int interval;
    private int ticks;
    private float cruise,credit;
    int delay;

    ReplyPace(boolean eco){this(eco,1);}
    ReplyPace(boolean eco,int speed){
        this.eco=eco;
        interval=speed(speed)==0?54:speed(speed)==2?24:36;
    }

    int step(CharSequence s,int from,boolean ended){
        int waiting=s.length()-from;
        delay=eco?96:interval;
        if(waiting<=0)return from;
        // Ramp up from a single glyph, even for a complete JSON response. Keep a
        // steady catch-up rate once the provider can no longer add to the queue.
        int base=eco?Math.round(96f/interval):1;
        float target=Math.max(base,waiting/(eco?74f:210f));
        if(ended){
            int budget=eco?Math.round(150f*interval/96f):150;
            if(cruise==0)cruise=Math.max(base,waiting/(float)budget);
            target=Math.max(target,cruise);
        }
        // Keep fractional progress, so crossing a packet-size threshold does not
        // abruptly double the number of characters in every subsequent frame.
        credit+=Math.min(Math.min(eco?64:24,target),1+ticks*(eco?4:1));
        int count=(int)credit;
        credit-=count;
        int to=from;
        for(int i=0;i<count && to<s.length();i++){
            int next=cluster(s,to,ended);
            if(next==to)break;
            int c=Character.codePointAt(s,to);
            to=next;
            if(!eco && waiting<260 && count<=4){
                if("。！？!?\n；".indexOf(c)>=0){delay+=58;break;}
                if("，、,：".indexOf(c)>=0){delay+=24;break;}
            }
        }
        if(to>from)ticks++;
        return to;
    }

    // Preserve surrogate pairs, accents, flags, skin tones and joined emoji. A
    // dangling high surrogate waits for the next delta without spinning a timer.
    private static int cluster(CharSequence s,int i,boolean ended){
        int first=Character.codePointAt(s,i);
        if(!ended && i+1==s.length() && Character.isHighSurrogate(s.charAt(i)))return i;
        int end=i+Character.charCount(first);
        boolean flag=regional(first),join=false;
        while(end<s.length()){
            int c=Character.codePointAt(s,end),type=Character.getType(c);
            if(!ended && end+1==s.length() && Character.isHighSurrogate(s.charAt(end)))break;
            if(!join && !(first=='\r' && c=='\n') && !(flag && regional(c)) && c!=0x200d
                    && type!=Character.NON_SPACING_MARK && type!=Character.COMBINING_SPACING_MARK
                    && type!=Character.ENCLOSING_MARK && !(c>=0x1f3fb && c<=0x1f3ff))break;
            flag=false;join=c==0x200d;
            end+=Character.charCount(c);
        }
        return end;
    }
    private static boolean regional(int cp){return cp>=0x1f1e6 && cp<=0x1f1ff;}
}

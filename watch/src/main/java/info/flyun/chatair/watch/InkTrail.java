package info.flyun.chatair.watch;

/** Short, bounded queue of glyph groups. Offsets are in the displayed text, after formatting. */
final class InkTrail {
    private static final int GROUPS=11;
    // At most 306 ms / 20 ms of already-started groups plus one incoming burst.
    static final int LIMIT=27;
    final int duration,step;
    final int[] from=new int[LIMIT];
    final long[] born=new long[LIMIT];
    int count,end;

    InkTrail(int theme){
        switch(theme){
            case ThemePalette.PORCELAIN: duration=276;step=28;break;
            case ThemePalette.ULTRAVIOLET: duration=188;step=20;break;
            case ThemePalette.EMBER: duration=306;step=26;break;
            default: duration=262;step=26;break;
        }
    }

    void clear(){count=end=0;}

    int firstLive(long now){
        int i=0;
        while(i<count && now-born[i]>=duration)i++;
        return i;
    }

    void append(CharSequence text,int start,long now){
        if(count!=0 && start!=end)clear();
        if(start>=text.length())return;
        int first=firstLive(now),launched=first;
        while(launched<count && born[launched]<=now)launched++;
        // New packets can regroup only the unseen tail. Preserve its next deadline,
        // even if packets arrive faster than the display refresh.
        int at=launched<count?from[launched]:continuation(text,start,launched);
        long next=launched<count?born[launched]:
                launched>first?Math.max(now,born[launched-1]+step):now;
        count=launched-first;
        if(first!=0){
            System.arraycopy(from,first,from,0,count);
            System.arraycopy(born,first,born,0,count);
        }
        end=text.length();
        int size=(end-at+GROUPS-1)/GROUPS;
        while(at<end){
            if(count>0 && at==end-1 && Character.isHighSurrogate(text.charAt(at)))break;
            from[count]=at;
            born[count++]=next;
            next+=step;
            int goal=Math.min(end,at+size);
            do at=ReplyPace.cluster(text,at,true);while(at<goal);
        }
    }

    // A following packet may complete the previous accent, surrogate pair or joined emoji.
    // Let it inherit the previous group's appearance instead of styling half a glyph.
    private int continuation(CharSequence text,int start,int launched){
        if(start==0)return 0;
        int before=launched>0?from[launched-1]:Character.offsetByCodePoints(text,start,-1);
        if(before>0 && text.charAt(before)=='\u200d')before=Character.offsetByCodePoints(text,before,-1);
        // Count regional indicators from the start of the run after an idle gap.
        while(launched==0 && before>0 && ReplyPace.regional(Character.codePointAt(text,before))
                && ReplyPace.regional(Character.codePointBefore(text,before)))before-=2;
        while(before<start)before=ReplyPace.cluster(text,before,true);
        return before;
    }
}

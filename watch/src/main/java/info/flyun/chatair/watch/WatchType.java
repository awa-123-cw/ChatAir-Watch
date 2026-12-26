package info.flyun.chatair.watch;

import android.graphics.Typeface;
import android.widget.TextView;

/** Native fallback remains available for emoji and characters outside the bundled cuts. */
final class WatchType {
    private static final String[] FACES={"obsidian","snow","radio","ember"};
    private static final Typeface[] loaded=new Typeface[FACES.length];

    private static Typeface face(TextView view,int id){
        if(loaded[id]==null){
            loaded[id]=Typeface.createFromAsset(view.getContext().getAssets(),"type/"+FACES[id]+".ttf");
        }
        return loaded[id];
    }

    static void style(TextView view,boolean prominent){
        style(view,ThemePalette.active.id,prominent);
    }

    static void style(TextView view,int id,boolean prominent){
        // Keep the condensed poster cut out of captions, paragraphs and text editors.
        boolean radio=id==ThemePalette.ULTRAVIOLET;
        int material=radio && !prominent?ThemePalette.CURRENT:id;
        view.setTypeface(face(view,material));
        view.getPaint().setFakeBoldText(prominent && !radio);
        float tracking;
        switch(id){
            case ThemePalette.PORCELAIN: tracking=prominent?.034f:.014f; break;
            case ThemePalette.ULTRAVIOLET: tracking=prominent?.045f:.007f; break;
            case ThemePalette.EMBER: tracking=prominent?.028f:.012f; break;
            default: tracking=prominent?-.012f:0;
        }
        view.setLetterSpacing(tracking);
    }

    static String readingFont(){
        int id=ThemePalette.active.id;
        return FACES[id==ThemePalette.ULTRAVIOLET?ThemePalette.CURRENT:id];
    }
}

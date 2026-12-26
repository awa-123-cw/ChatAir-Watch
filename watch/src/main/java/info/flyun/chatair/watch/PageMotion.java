package info.flyun.chatair.watch;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A live card opens into the next screen. Only the two endpoints exist during the transition. */
final class PageMotion {
    static final class Screen extends FrameLayout {
        final String route;
        ScrollView body;
        TextView title;
        View controls, icon, header, footer, accessory;
        FormulaView typeset;
        private final WatchUi owner;
        private final GlassField field;
        float light=1;
        // Prime the upper and lower lenses on separate frames while fully covered.
        boolean primeUpperLenses;
        final float strength;
        private final Rect visible=new Rect();

        Screen(WatchUi ui, String route) {
            super(ui);
            owner=ui;
            field=ui.light;
            this.route = route;
            strength=PageTrail.HOME.equals(route)?1:"工具箱".equals(route)||"studio".equals(route)
                    ||"picture".equals(route)||"通话动效".equals(route)?.72f:.32f;
            setBackgroundColor(ThemePalette.active.background);
            setWillNotDraw(false);
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            if(field!=null)field.backdrop(c,getWidth(),getHeight(),strength*light);
        }
        void refreshGlass(){
            invalidate();
            refresh(this);
        }
        void refreshVisibleGlass(){
            if(!owner.reduced && isAttachedToWindow())refresh(body);
        }
        private void refresh(View node){
            if(node==null || node.getVisibility()!=VISIBLE)return;
            Drawable material=node.getBackground();
            if(material instanceof Glass){
                if(((Glass)material).hasLens() && node.getLocalVisibleRect(visible))node.invalidate();
                return;
            }
            if(node instanceof ViewGroup){
                ViewGroup group=(ViewGroup)node;
                for(int i=0;i<group.getChildCount();i++)refresh(group.getChildAt(i));
            }
        }
    }

    private final WatchUi ui;
    private final FrameLayout stage;
    private final PageTrail trail = new PageTrail();
    private String trigger;
    private Transition transition;
    private int slide;

    PageMotion(WatchUi ui, FrameLayout stage) {
        this.ui = ui;
        this.stage = stage;
    }

    void from(String key) { trigger = key; }
    void slide(int direction) { slide = direction; }
    boolean running() { return transition != null; }
    void finish() { if (transition != null) transition.finish(); }
    void afterTitle(Runnable task) {
        if (transition == null) task.run();
        else transition.onTitleReady = task;
    }

    static void mark(View view, String key) { view.setTransitionName(key); }

    Screen open(String route, boolean secure) {
        finish();
        Screen old = ui.root;
        Screen next = new Screen(ui, route);
        String anchor = trigger;
        int direction = slide;
        trigger = null;
        slide = 0;
        PageTrail.Step back = old == null ? null :
                trail.navigate(old.route, route, anchor, old.body.getScrollY());
        // The list and transcript have their own ID-based bookmarks and pagination.
        if (back != null && back.y > 0 && !PageTrail.CHATS.equals(route) && !route.startsWith("thread/")) {
            next.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob) {
                    next.removeOnLayoutChangeListener(this);
                    next.body.scrollTo(0, back.y);
                }
            });
        }
        if (old != null) {
            old.typeset = ui.formula;
            ui.formula = null;
            old.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            // Credentials leave the view tree before FLAG_SECURE is cleared. Only the heading travels.
            if (secure) old.body.removeAllViews();
        }
        boolean animate = old != null && old.isLaidOut() && ui.animate()
                && (direction != 0 || !old.route.equals(route));
        boolean closing = back != null;
        if (animate) {
            old.getLayoutParams().height = old.getHeight();
            transition = new Transition(old, next, closing, closing ? back.anchor : anchor, direction);
            next.getViewTreeObserver().addOnPreDrawListener(transition);
        } else if (old != null) discard(old);
        stage.addView(next, closing ? 0 : -1, new FrameLayout.LayoutParams(-1, -1));
        return next;
    }

    void releasePreviousFormula() {
        if (transition != null) release(transition.old);
    }

    private void release(Screen screen) {
        if (screen.typeset != null) {
            screen.typeset.release();
            screen.typeset = null;
        }
    }

    private void discard(Screen screen) {
        release(screen);
        stage.removeView(screen);
    }

    private static View find(View v, String key) {
        if (key == null || v.getVisibility() != View.VISIBLE) return null;
        if (key.equals(v.getTransitionName())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup layout = (ViewGroup)v;
            for (int i = 0; i < layout.getChildCount(); i++) {
                View result = find(layout.getChildAt(i), key);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static <T extends View> T first(View v, Class<T> type) {
        if (v instanceof EditText || v.getVisibility() != View.VISIBLE) return null;
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) {
            ViewGroup layout = (ViewGroup)v;
            for (int i = 0; i < layout.getChildCount(); i++) {
                T child = first(layout.getChildAt(i), type);
                if (child != null) return child;
            }
        }
        return null;
    }

    private static float range(float x, float start, float end) {
        return Math.min(1, Math.max(0, (x-start)/(end-start)));
    }

    private final class Transition extends ViewOutlineProvider implements ViewTreeObserver.OnPreDrawListener {
        final Screen old, next, parent, child;
        final boolean closing;
        final int direction;
        final String key;
        final Rect start = new Rect(), bounds = new Rect();
        final ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        Glass material;
        float originRadius;
        Flight flight;
        float radius;
        boolean linked;
        boolean waiting = true;
        final ThemeMotion.Pose outgoingPose = new ThemeMotion.Pose();
        final ThemeMotion.Pose incomingPose = new ThemeMotion.Pose();
        final ThemeMotion.Pose enterPose = new ThemeMotion.Pose();
        Runnable onTitleReady;

        void titleReady() {
            if (onTitleReady != null) {
                Runnable task = onTitleReady;
                onTitleReady = null;
                task.run();
            }
        }

        Transition(Screen old, Screen next, boolean closing, String key, int direction) {
            this.old = old;
            this.next = next;
            this.closing = closing;
            this.key = key;
            this.direction = direction;
            parent = closing ? next : old;
            child = closing ? old : next;
        }

        @Override public boolean onPreDraw() {
            next.getViewTreeObserver().removeOnPreDrawListener(this);
            waiting = false;
            if (transition != this) return true;
            View source = find(parent, key);
            if (source == null) source = find(parent, child.route);
            if (direction == 0 && source != null && child.title != null
                    && source.getGlobalVisibleRect(start) && start.height() >= ui.px(24)) {
                // Start at the released shape, including any remaining squash or translation.
                if(source.getBackground() instanceof Glass)material=(Glass)source.getBackground();
                originRadius=material==null?Math.min(start.width(),start.height())*.5f:
                        material.corner(start.width(),start.height());
                int[] loc = new int[2];
                stage.getLocationInWindow(loc);
                start.offset(-loc[0], -loc[1]);
                linked = true;
                child.primeUpperLenses=!closing;
                flight = new Flight(source, child, loc, this);
                flight.layout(0, 0, stage.getWidth(), stage.getHeight());
                stage.getOverlay().add(flight);
                stage.getOverlay().add(flight.heading);
                child.setOutlineProvider(this);
                child.setClipToOutline(true);
            }
            animator.setDuration(Math.round((direction != 0 ? 275 : linked ? (closing ? 405 : 495) : 315)
                    *ThemePalette.active.motionScale));
            switch(ThemePalette.active.id){
                case ThemePalette.PORCELAIN:animator.setInterpolator(new PathInterpolator(.22f,.64f,.26f,1));break;
                case ThemePalette.ULTRAVIOLET:animator.setInterpolator(new PathInterpolator(.12f,.76f,.13f,1));break;
                case ThemePalette.EMBER:animator.setInterpolator(new PathInterpolator(.45f,.04f,.22f,1));break;
                default:animator.setInterpolator(new PathInterpolator(.24f,.07f,.16f,1));
            }
            animator.addUpdateListener(a -> draw(a.getAnimatedFraction()));
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) { finish(); }
            });
            animator.start();
            return true;
        }

        @Override public void getOutline(View view, Outline outline) {
            // Use the same silhouette for the live content and the moving glass rim.
            outline.setRoundRect(bounds,radius);
        }

        private void draw(float time) {
            if (time >= .79f) titleReady();
            if (transition != this) return;
            if (direction != 0) {
                // Only the reading surface moves during pagination. The two poses
                // share one theme curve so the outgoing and incoming pages meet cleanly.
                float width = stage.getWidth(), height = stage.getHeight();
                ThemeMotion.Pose outgoing = ThemeMotion.pageOut(
                        ThemePalette.active.id, time, direction, width, height, outgoingPose);
                ThemeMotion.Pose incoming = ThemeMotion.pageIn(
                        ThemePalette.active.id, time, direction, width, height, incomingPose);
                apply(old.body, outgoing);
                apply(next.body, incoming);
                return;
            }
            float p = closing ? 1-time : time;
            if (!linked) {
                ThemeMotion.Pose pose = ThemeMotion.enter(
                        ThemePalette.active.id, p, child.getWidth(), child.getHeight(), enterPose);
                child.setAlpha(pose.alpha);
                child.setTranslationX(pose.x);
                child.setTranslationY(pose.y);
                child.setRotation(pose.rotation);
                child.setScaleX(pose.scaleX);
                child.setScaleY(pose.scaleY);
                return;
            }
            float expand = range(p, 0, .94f);
            int w = child.getWidth(), h = child.getHeight();
            bounds.set(Math.round(start.left*(1-expand)), Math.round(start.top*(1-expand)),
                    Math.round(start.right+(w-start.right)*expand), Math.round(start.bottom+(h-start.bottom)*expand));
            // Keep a continuous rounded edge while the glass is visible. The last
            // few pixels flatten only as the child meets the edges of the screen.
            float shoulder=originRadius;
            if(material!=null && material.hasLens()){
                // Grow a small capsule with the live bounds. The first and last
                // frame must still share the exact radius of the source control.
                float room=.5f*Math.min(bounds.width(),bounds.height());
                float open=Math.min(room,Math.max(originRadius,ui.px(38)));
                shoulder+=(open-originRadius)*Orbit.smooth(expand,0,.12f);
            }
            radius=shoulder*(1-Orbit.smooth(expand,.34f,1));
            child.invalidateOutline();
            child.setClipBounds(bounds);
            // The travelling lens still samples the field above both screens. Give the
            // clipped page an opaque backing before its controls become readable so
            // labels on opposite sides of the lens never crossfade through one another.
            if(p>0)child.primeUpperLenses=false;
            child.setAlpha(Orbit.smooth(p,.025f,.28f));
            float reveal=Orbit.smooth(p,.34f,.81f);
            child.controls.setAlpha(reveal);
            float distance = Math.max(ui.px(48), start.exactCenterY()-child.header.getHeight()*.5f);
            float settle=(float)Math.sin(Math.PI*range(p,.61f,1));
            // Keep the leading row below the travelling title while the glass is still opening.
            int dy=Math.round(distance*(1-p)-ui.px(6)*settle);
            float arc=(float)Math.sin(Math.PI*p);
            switch(ThemePalette.active.id){
                case ThemePalette.PORCELAIN:dy+=Math.round(ui.px(22)*arc);break;
                case ThemePalette.ULTRAVIOLET:child.body.setTranslationX(arc*ui.px(36));dy-=Math.round(ui.px(18)*arc);break;
                case ThemePalette.EMBER:child.body.setRotation(-4*arc);break;
                default:child.body.setScaleX(1-.045f*arc);child.body.setScaleY(1+.025f*arc);
            }
            child.body.setTranslationY(dy);
            if(child.accessory!=null)child.accessory.setTranslationY(dy);
            if(child.footer!=null)child.footer.setTranslationY(Math.round(ui.px(23)*(1-reveal)));
            flight.progress(p);
        }

        private void apply(View view, ThemeMotion.Pose pose) {
            view.setTranslationX(pose.x);
            view.setTranslationY(pose.y);
            view.setScaleX(pose.scaleX);
            view.setScaleY(pose.scaleY);
            view.setRotation(pose.rotation);
            view.setAlpha(pose.alpha);
        }

        void finish() {
            if (transition != this) return;
            transition = null;
            if (waiting && next.getViewTreeObserver().isAlive())
                next.getViewTreeObserver().removeOnPreDrawListener(this);
            animator.cancel();
            if (flight != null) {
                flight.restore();
                stage.getOverlay().remove(flight.heading);
                stage.getOverlay().remove(flight);
                child.primeUpperLenses=false;
                child.controls.setAlpha(1);
                child.setClipToOutline(false);
                child.setClipBounds(null);
                child.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            }
            next.setAlpha(1); next.setScaleX(1); next.setScaleY(1); next.setRotation(0);
            next.setTranslationX(0);next.setTranslationY(0);
            if(next.accessory!=null)next.accessory.setTranslationY(0);
            if(next.footer!=null)next.footer.setTranslationY(0);
            next.body.setScaleX(1);next.body.setScaleY(1);next.body.setRotation(0);next.body.setTranslationX(0);next.body.setTranslationY(0); next.body.setAlpha(1);
            discard(old);
            titleReady();
        }
    }

    /** Shared surface and measured labels. No snapshots or editor text. */
    private final class Flight extends View {
        private final Pair text, glyph;
        private final View heading;
        private float progress;
        private final Transition route;
        private final View anchor;
        private final float originalAlpha;

        Flight(View source, Screen target, int[] origin,Transition route) {
            super(ui);
            this.route=route;anchor=source;originalAlpha=source.getAlpha();
            // Use a single upload only when the whole stage fits the optical buffer.
            if(stage.getWidth()<=GlassField.Surface.MAX_WIDTH && stage.getHeight()<=GlassField.Surface.MAX_HEIGHT)
                setLayerType(LAYER_TYPE_SOFTWARE,null);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            TextView name = first(source, TextView.class);
            View symbol = target.icon == null ? null : first(source, AirArt.Icon.class);
            // A trailing disclosure chevron is not the leading page glyph.
            if (name != null && symbol != null && symbol.getLeft() > name.getLeft()) symbol = null;
            text = new Pair(name, target.title, origin);
            glyph = new Pair(symbol, target.icon, origin);
            // Only rasterize the narrow heading strip. Rotating icons and changing
            // glyph scales otherwise compile many path variants on the first visit.
            heading=new View(ui){
                @Override protected void onDraw(Canvas canvas){
                    canvas.translate(0,-getTranslationY());
                    drawHeading(canvas);
                }
            };
            heading.setLayerType(LAYER_TYPE_SOFTWARE,null);
            heading.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            heading.layout(0,0,stage.getWidth(),ui.px(anchor instanceof ChatPages.Card?152:111));
            if(route.material!=null){route.material.travelling(true);anchor.setAlpha(0);}
        }

        void progress(float p) {
            progress=p;
            float base=text.from==null && glyph.from!=null?glyph.y(p):text.y(p);
            heading.setTranslationY(Math.round(base-ui.px(58)));
            heading.invalidate();
            invalidate();
        }
        void restore() {
            if(route.material!=null)route.material.travelling(false);
            text.restore();glyph.restore();anchor.setAlpha(originalAlpha);anchor.invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            if(route.material!=null){
                float strength=route.parent.strength+(route.child.strength-route.parent.strength)*progress;
                route.material.flight(canvas,route.bounds,route.radius,getWidth(),getHeight(),strength,
                        1-Orbit.smooth(progress,.12f,.65f));
            }
        }
        private void drawHeading(Canvas canvas){
            if(anchor instanceof ChatPages.Card && progress<.25f){
                int saved=canvas.save();
                canvas.translate(route.bounds.left,route.bounds.top);
                ((ChatPages.Card)anchor).details(canvas,1-Orbit.smooth(progress,.015f,.25f));
                canvas.restoreToCount(saved);
            }
            int save=canvas.save();
            // If the source was only a glyph, reveal the new title beside it while it travels.
            // Keeping it fixed at its destination would let the icon cross over the letters.
            if(text.from==null && glyph.from!=null && glyph.to!=null){
                canvas.translate(glyph.x(progress)-glyph.x1,glyph.y(progress)-glyph.y1);
            }
            text.draw(canvas, progress);
            canvas.restoreToCount(save);
            float lead=(float)Math.sin(Math.PI*progress)*.016f;
            // A destination-only icon belongs beside the moving label. In stage
            // coordinates it would otherwise be outside the narrow strip until late.
            if(glyph.from==null && glyph.to!=null && text.from!=null){
                canvas.translate(text.x(progress)-text.x1,text.y(progress)-text.y1);
            }
            glyph.draw(canvas, text.from==null?progress:progress+lead);
        }
    }

    private static final class Pair {
        private final View from, to;
        private final float x0, y0, x1, y1, ratio;
        private final boolean different;
        private final float bow, rise, prefix;
        Pair(View from, View to, int[] origin) {
            this.from = from; this.to = to;
            different = from instanceof TextView && to instanceof TextView
                    && !((TextView)from).getText().toString().contentEquals(((TextView)to).getText());
            float added=0;
            if(different){
                TextView heading=(TextView)to;
                String a=((TextView)from).getText().toString(),b=heading.getText().toString();
                if(!a.isEmpty() && b.endsWith(a) && heading.getLayout()!=null && heading.getLayout().getEllipsisCount(0)==0)
                    added=heading.getLayout().getPrimaryHorizontal(b.length()-a.length());
            }
            prefix=added;
            int[] point = new int[2];
            if (to != null) to.getLocationInWindow(point);
            x1 = point[0]-origin[0]+left(to);
            y1 = point[1]-origin[1]+baseline(to);
            if (from != null) from.getLocationInWindow(point);
            x0 = from == null ? x1 : point[0]-origin[0]+left(from);
            y0 = from == null ? y1 : point[1]-origin[1]+baseline(from);
            ratio = from == null || to == null ? 1 : Math.max(1, size(to))/Math.max(1, size(from));
            float unit = from instanceof AirArt.Icon && to instanceof AirArt.Icon ? size(to) : 0;
            // Curve outside the label and reverse along exactly the same arc on the way back.
            bow = Math.min(unit*.67f,Math.abs(y1-y0)*.085f);
            rise = Math.min(unit*.23f,Math.abs(x1-x0)*.058f)+bow*.18f;
            if (from != null) from.setAlpha(0);
            if (to != null) to.setAlpha(0);
        }
        private static float left(View v) {
            if (v instanceof TextView) {
                TextView t = (TextView)v;
                return t.getCompoundPaddingLeft() + (t.getLayout() == null ? 0 : t.getLayout().getLineLeft(0));
            }
            return v == null ? 0 : v.getWidth()*.5f;
        }
        private static float baseline(View v) {
            return v == null ? 0 : v instanceof TextView ? v.getBaseline() : v.getHeight()*.5f;
        }
        private static float size(View v) {
            return v instanceof TextView ? ((TextView)v).getTextSize() : v.getHeight();
        }
        void restore() {
            if (from != null) from.setAlpha(1);
            if (to != null) to.setAlpha(1);
        }
        float x(float p){return x0+(x1-x0)*p-bow*4*p*(1-p);}
        float y(float p){return y0+(y1-y0)*p-rise*4*p*(1-p);}
        void draw(Canvas canvas, float p) {
            float x = x(p), y = y(p);
            float arc = 4*p*(1-p);
            float mix = from == null ? range(p,.62f,.98f) : range(p,.39f,.79f);
            float scale = 1+(ratio-1)*p;
            if (from instanceof AirArt.Icon && to instanceof AirArt.Icon) {
                float zoom=scale*(1+.17f*arc);
                paintIcon(canvas,(AirArt.Icon)from,x,y,zoom,1-mix,p,arc);
                paintIcon(canvas,(AirArt.Icon)to,x,y,zoom/ratio,mix,p,arc);
            }else if(prefix>0){
                // E.g. 工具箱 → 快捷工具箱. Slide in the prefix without blinking the shared text.
                float added=prefix*scale/ratio;
                // Make room first, then fade in whole characters without slicing a glyph.
                float shift=added*(1-Orbit.smooth(p,.18f,.52f));
                float label=Orbit.smooth(p,.50f,.75f);
                paint(canvas,from,x+added-shift,y,scale,1-label);
                paint(canvas,to,x-shift,y,scale/ratio,label);
            }else if(different){
                paint(canvas, from, x, y, scale, 1-range(p,.30f,.57f));
                paint(canvas, to, x, y, scale/ratio, range(p,.47f,.74f));
            }else{
                paint(canvas, from, x, y, scale, 1-mix);
                paint(canvas, to, x, y, scale/ratio, mix);
            }
        }
        private static void paintIcon(Canvas c,AirArt.Icon icon,float x,float y,float scale,
                                      float alpha,float p,float arc) {
            if(alpha<=0)return;
            int saved=c.save();
            c.translate(x,y);
            c.rotate(icon.angle(p,arc));
            c.scale(scale,scale);
            c.translate(-left(icon),-baseline(icon));
            if(alpha<1)c.saveLayerAlpha(-5,-5,icon.getWidth()+5,icon.getHeight()+5,Math.round(255*alpha));
            icon.drawFlight(c,p,arc);
            c.restoreToCount(saved);
        }
        private static void paint(Canvas c, View view, float x, float y, float scale, float alpha) {
            if (view == null || alpha <= 0) return;
            int state = c.save();
            c.translate(x, y);
            c.scale(scale, scale);
            c.translate(-left(view), -baseline(view));
            if (alpha < 1) c.saveLayerAlpha(0,0,view.getWidth(),view.getHeight(),Math.round(255*alpha));
            view.draw(c);
            c.restoreToCount(state);
        }
    }
}

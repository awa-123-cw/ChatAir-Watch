package info.flyun.chatair.watch;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.json.JSONArray;
import java.io.ByteArrayInputStream;

/** Offline typesetter with a native readable fallback. The owner embeds it in a vertical ScrollView. */
public final class FormulaView extends FrameLayout {
    private static final String ROOT = "file:///android_asset/math/";
    private static final String PAGE = ROOT + "index.html";
    private final TextView fallback;
    private TextView pending;
    private WebView web;
    private final Runnable timeout = this::showFallback;
    private final Runnable pendingText = this::showPendingText;
    private boolean ready;
    private int revision;
    private FormulaView earlier;

    private void showPendingText() {
        if (pending != null) { pending.animate().cancel(); removeView(pending); pending = null; }
        if (!ready) fallback.setVisibility(VISIBLE);
    }

    public static boolean containsMath(String text) {
        return FormulaText.containsMath(text);
    }

    public FormulaView(Context context, String text, float textSp) {
        this(context, new FormulaText(text), textSp, text != null && text.length() <= 65536,null,false);
    }

    FormulaView(Context context, FormulaText parsed, float textSp, boolean typeset, FormulaView earlier,boolean replacingPreview) {
        super(context);
        this.earlier=earlier;
        fallback = new TextView(context);
        WatchType.style(fallback,false);
        fallback.setTextSize(textSp);
        fallback.setTextColor(WatchUi.INK);
        fallback.setLineSpacing(0, 1.17f);
        fallback.setText(parsed.plain());
        addView(fallback, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        if (parsed.formulaCount == 0 || parsed.formulaCount > 120 || !typeset) return;
        try {
            createWebView(context, parsed, textSp);
            // Reserve the space during the card transition. Slow renderers still get readable text.
            if (!replacingPreview && context instanceof WatchUi && ((WatchUi)context).animate()) {
                fallback.setVisibility(INVISIBLE);
                WatchUi ui = (WatchUi)context;
                pending = ui.label(getResources().getString(R.string.formula_pending),21,WatchUi.MUTED,false);
                pending.setPadding(0, ui.px(9), 0, 0);
                pending.setAlpha(0);
                addView(pending, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
                pending.animate().alpha(1).setStartDelay(300).setDuration(145).start();
                postDelayed(pendingText, 1250);
            }
        } catch (RuntimeException | LinkageError unavailable) {
            showFallback();
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private void createWebView(Context context, FormulaText parsed, float textSp) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSp, dm);
        int cssSize = Math.max(10, Math.round(px / dm.density));
        JSONArray parts = new JSONArray();
        for (FormulaText.Part part : parsed.parts) {
            parts.put(new JSONArray().put(part.kind).put(part.text));
        }
        // Only JSON literals enter the page. There is no JavaScript bridge.
        String json = parts.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        ThemePalette theme=ThemePalette.active;
        String colors=String.format(java.util.Locale.ROOT,
                "document.documentElement.style.cssText='--ink:#%06x;--accent:#%06x;--soft:#%06x;--outline:#%06x;--panel:#%06x';",
                theme.ink&0xffffff,theme.accent&0xffffff,theme.soft&0xffffff,
                theme.outline&0xffffff,theme.panel2&0xffffff);
        String call = colors + "document.documentElement.className='" + WatchType.readingFont()
                + "';window.typeset(" + json + "," + cssSize + ")";
        web = new WebView(context);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setAlpha(0f);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(OVER_SCROLL_NEVER);
        web.setFocusable(false);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false); // Bundled android_asset resources are always accessible.
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setJavaScriptEnabled(true);
        settings.setSupportZoom(false);
        settings.setTextZoom(100);
        web.setWebViewClient(Build.VERSION.SDK_INT >= 26
                ? new ModernClient(call) : new LocalClient(call));
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView view, String title) {
                if (view != web || title == null || !title.startsWith("math:")) return;
                int height;
                try {
                    height = Integer.parseInt(title.substring(5));
                } catch (NumberFormatException badTitle) {
                    return;
                }
                if (height <= 0 || height > 65536) {
                    showFallback();
                    return;
                }
                int pxHeight = Math.max(1, (int) Math.ceil(height * dm.density));
                android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
                if (lp.height != pxHeight) {
                    lp.height = pxHeight;
                    view.setLayoutParams(lp);
                }
                if (ready) return;
                int generation = ++revision;
                view.postVisualStateCallback(generation, new WebView.VisualStateCallback() {
                    @Override public void onComplete(long requestId) {
                        if (view != web || requestId != revision || ready) return;
                        ready = true;
                        removeCallbacks(timeout);
                        removeCallbacks(pendingText);
                        showPendingText();
                        if (context instanceof WatchUi && ((WatchUi)context).animate()) {
                            // Keep the readable preview until the same frame that
                            // reveals KaTeX. Both views use the same animation clock.
                            if(fallback.getVisibility()==VISIBLE){
                                fallback.animate().alpha(0).setDuration(125).withEndAction(()->{
                                    if(web==view)fallback.setVisibility(GONE);
                                }).start();
                            }else fallback.setVisibility(GONE);
                            view.animate().alpha(1f).setDuration(125).start();
                        }else{
                            fallback.setVisibility(GONE);view.setAlpha(1f);
                        }
                    }
                });
            }
        });
        int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        web.setOnTouchListener(new OnTouchListener() {
            private float x, y;
            @Override public boolean onTouch(android.view.View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x = event.getX();
                        y = event.getY();
                        requestDisallowInterceptTouchEvent(true);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = Math.abs(event.getX() - x);
                        float dy = Math.abs(event.getY() - y);
                        if (dy > slop && dy >= dx) requestDisallowInterceptTouchEvent(false);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        requestDisallowInterceptTouchEvent(false);
                        break;
                }
                return false;
            }
        });
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, Math.round(px * 2))));
        postDelayed(timeout, 8000);
        web.loadUrl(PAGE);
    }

    private class LocalClient extends WebViewClient {
        private final String call;

        LocalClient(String call) {
            this.call = call;
        }

        @Override public void onPageFinished(WebView view, String url) {
            if (view == web && PAGE.equals(url)) view.evaluateJavascript(call, null);
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return true;
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            if (url.matches("file:///android_asset/type/(obsidian|snow|ember)\\.ttf")) return null;
            if (url.startsWith(ROOT) && url.substring(ROOT.length()).matches(
                    "index\\.html|katex\\.min\\.js|mhchem\\.min\\.js|reader\\.js|katex\\.min\\.css|fonts/KaTeX_[A-Za-z-]+\\.woff2")) {
                return null;
            }
            return new WebResourceResponse("text/plain", "utf-8",
                    new ByteArrayInputStream(new byte[0]));
        }

    }

    @TargetApi(26)
    private final class ModernClient extends LocalClient {
        ModernClient(String call) { super(call); }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (view == web) showFallback();
            return true;
        }
    }

    private void showFallback() {
        fallback.animate().cancel();fallback.setAlpha(1);
        removeCallbacks(timeout);
        removeCallbacks(pendingText);
        showPendingText();
        WebView old = web;
        web = null;
        if (old != null) {
            old.animate().cancel();
            removeView(old);
            old.destroy();
        }
        fallback.setVisibility(VISIBLE);
    }

    // The native text is already laid out for the first paint, even on WebView devices.
    void drawUnderGlass(android.graphics.Canvas canvas) {
        if (fallback.getLayout() != null) fallback.draw(canvas);
    }

    public void release() {
        if(earlier!=null){earlier.release();earlier=null;}
        showFallback();
    }
}

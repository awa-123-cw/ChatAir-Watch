package info.flyun.chatair.watch;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
import static android.content.pm.PackageManager.DONT_KILL_APP;

/** Keep the one visible launcher alias in sync with the saved theme, including upgrades. */
public final class ThemeLauncher extends BroadcastReceiver {
    private static final String[] ALIASES = {
            ".LauncherObsidian", ".LauncherSnow", ".LauncherRadio", ".LauncherEmber"
    };
    static int icon(int id) {
        switch (id) {
            case ThemePalette.PORCELAIN: return R.mipmap.launcher_snow;
            case ThemePalette.ULTRAVIOLET: return R.mipmap.launcher_radio;
            case ThemePalette.EMBER: return R.mipmap.launcher_ember;
            default: return R.mipmap.launcher_obsidian;
        }
    }
    // Serialize package changes without holding the UI thread or keeping a worker alive at rest.
    private static final Executor WORKER = new ThreadPoolExecutor(0, 1, 5, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>());

    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            enqueue(context.getApplicationContext(), goAsync());
        }
    }

    static void sync(Context context) {
        enqueue(context.getApplicationContext(), null);
    }

    private static void enqueue(Context app, PendingResult broadcast) {
        WORKER.execute(() -> {
            try {
                // Read here so a queued launch or upgrade cannot undo a newer selection.
                int theme = app.getSharedPreferences("watch", Context.MODE_PRIVATE)
                        .getInt("theme", ThemePalette.CURRENT);
                apply(app, ThemePalette.get(theme).id);
            } catch (RuntimeException e) {
                // Some watch ROMs restrict component changes. Retry on the next launch.
                Log.w("ThemeLauncher", "Could not update the launcher icon", e);
            } finally {
                if (broadcast != null) broadcast.finish();
            }
        });
    }

    private static void apply(Context app, int selected) {
        PackageManager pm = app.getPackageManager();
        ComponentName[] names = new ComponentName[ALIASES.length];
        int[] states = new int[ALIASES.length];
        int count = 0;
        // Enable first on pre-33 devices. If enabling fails the old entry remains reachable.
        for (int offset = 0; offset < ALIASES.length; offset++) {
            int id = (selected + offset) % ALIASES.length;
            ComponentName alias = ComponentName.createRelative(app, ALIASES[id]);
            int state = pm.getComponentEnabledSetting(alias);
            boolean byDefault = id == ThemePalette.CURRENT;
            boolean enabled = state == COMPONENT_ENABLED_STATE_DEFAULT ? byDefault
                    : state == COMPONENT_ENABLED_STATE_ENABLED;
            if (enabled == (id == selected)) continue;
            names[count] = alias;
            states[count++] = (id == selected) == byDefault ? COMPONENT_ENABLED_STATE_DEFAULT
                    : id == selected ? COMPONENT_ENABLED_STATE_ENABLED : COMPONENT_ENABLED_STATE_DISABLED;
        }
        if (count == 0) return;
        if (Build.VERSION.SDK_INT >= 33) {
            ArrayList<PackageManager.ComponentEnabledSetting> changes = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                changes.add(new PackageManager.ComponentEnabledSetting(names[i], states[i], DONT_KILL_APP));
            }
            pm.setComponentEnabledSettings(changes);
        } else {
            for (int i = 0; i < count; i++) {
                pm.setComponentEnabledSetting(names[i], states[i], DONT_KILL_APP);
            }
        }
    }
}

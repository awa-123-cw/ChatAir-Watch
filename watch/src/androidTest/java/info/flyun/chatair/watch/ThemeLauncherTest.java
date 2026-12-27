package info.flyun.chatair.watch;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;

/** Instrumentation flow "launcher". Exercise the installed package, including QA suffixes. */
final class ThemeLauncherTest {
    private static final String[] NAMES = {"LauncherObsidian", "LauncherSnow", "LauncherRadio", "LauncherEmber"};
    private static final int[] ICONS = {R.mipmap.launcher_obsidian, R.mipmap.launcher_snow,
            R.mipmap.launcher_radio, R.mipmap.launcher_ember};

    static void run(Instrumentation runner, Bundle results) throws Exception {
        Context app = runner.getTargetContext();
        SharedPreferences prefs = app.getSharedPreferences("watch", Context.MODE_PRIVATE);
        boolean saved = prefs.contains("theme");
        boolean motionSaved = prefs.contains("motion"),motion=prefs.getBoolean("motion",true);
        int original = prefs.getInt("theme", ThemePalette.CURRENT);
        MainActivity activity = null;
        try {
            // Simulate replacement after an older installation with no theme, then a saved theme.
            prefs.edit().remove("theme").putBoolean("motion",false).commit();
            replaced(app, ThemePalette.CURRENT);
            prefs.edit().putInt("theme", ThemePalette.PORCELAIN).commit();
            replaced(app, ThemePalette.PORCELAIN);

            // An interrupted legacy switch can leave a second entry enabled.
            app.getPackageManager().setComponentEnabledSetting(
                    ComponentName.createRelative(app, ".LauncherRadio"),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            activity = launchFromIcon(runner,app);
            awaitEntry(app, ThemePalette.PORCELAIN);
            android.app.ActivityManager manager=app.getSystemService(android.app.ActivityManager.class);
            boolean stable=false;
            for(android.app.ActivityManager.AppTask task:manager.getAppTasks()){
                android.app.ActivityManager.RecentTaskInfo info=task.getTaskInfo();
                if (info.id==activity.getTaskId()) {
                    stable=new ComponentName(app,MainActivity.class).equals(info.baseIntent.getComponent());
                }
            }
            check(stable, "recents still points at a removable theme icon");
            click(runner, activity, "设置");
            for (int id : new int[]{2, 3, 0, 1}) {
                select(runner, activity, id);
                awaitEntry(app, id);
                // Pre-33 package changes can be batched. Observe the resulting window after delivery.
                if(id==ThemePalette.ULTRAVIOLET)SystemClock.sleep(1650);
                runner.waitForIdleSync();
                check(!activity.isFinishing() && !activity.isDestroyed(), "icon switch closed settings");
            }
            // Do not wait for package manager calls between these selections.
            for (int id : new int[]{2, 0, 1, 3}) select(runner, activity, id);
            awaitEntry(app, ThemePalette.EMBER);
            runner.runOnMainSync(activity::finish);
            long stop=SystemClock.uptimeMillis()+3000;
            while(!activity.isDestroyed() && SystemClock.uptimeMillis()<stop)SystemClock.sleep(16);
            check(activity.isDestroyed(),"previous activity still active");

            // Check that an explicit launch repairs an externally changed icon.
            prefs.edit().remove("theme").commit();
            activity = launch(runner);
            awaitEntry(app, ThemePalette.CURRENT);
            check(ThemePalette.active.id == ThemePalette.CURRENT, "theme not restored");
        } finally {
            if (activity != null) runner.runOnMainSync(activity::finish);
            if (saved) prefs.edit().putInt("theme", original).commit();
            else prefs.edit().remove("theme").commit();
            if(motionSaved)prefs.edit().putBoolean("motion",motion).commit();
            else prefs.edit().remove("motion").commit();
            ThemeLauncher.sync(app);
            awaitEntry(app, ThemePalette.get(original).id);
        }
        results.putString("stream", "\nPASS launcher aliases, four theme icons, upgrade, rapid switches and relaunch");
    }

    private static MainActivity launchFromIcon(Instrumentation runner, Context app) {
        Instrumentation.ActivityMonitor monitor=runner.addMonitor(MainActivity.class.getName(),null,false);
        try {
            app.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName.createRelative(app, ".LauncherSnow"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            MainActivity ui=(MainActivity)runner.waitForMonitorWithTimeout(monitor,5000);
            check(ui!=null,"no main screen after tapping the theme icon");
            runner.runOnMainSync(ui.motion::finish);
            return ui;
        } finally {
            runner.removeMonitor(monitor);
        }
    }

    private static MainActivity launch(Instrumentation runner) {
        Intent intent = new Intent(runner.getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity = (MainActivity) runner.startActivitySync(intent);
        runner.runOnMainSync(()->activity.motion.finish());
        return activity;
    }

    private static void replaced(Context app, int expected) {
        new ThemeLauncher().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        awaitEntry(app, expected);
    }

    private static void select(Instrumentation runner, MainActivity activity, int id) throws Exception {
        click(runner, activity, "视觉主题 " + ThemePalette.active.name);
        click(runner, activity, ThemePalette.get(id).name);
        check(ThemePalette.active.id == id && activity.db.prefs.getInt("theme", -1) == id,
                "theme selection failed for " + id);
    }

    private static void click(Instrumentation runner, MainActivity activity, String label) throws Exception {
        FutureTask<Boolean> clicked = new FutureTask<>(() -> {
            ArrayList<View> views = new ArrayList<>();
            activity.root.findViewsWithText(views, label, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            for (View v : views) {
                if (label.equals(v.getContentDescription())) return v.performClick();
            }
            return false;
        });
        runner.runOnMainSync(clicked);
        check(clicked.get(), "missing button " + label);
    }

    private static void awaitEntry(Context app, int theme) {
        String pkg = app.getPackageName();
        String expected = pkg + "." + NAMES[theme];
        PackageManager pm = app.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        long stop = SystemClock.uptimeMillis() + 5000;
        List<ResolveInfo> list;
        do {
            list = pm.queryIntentActivities(query, 0);
            if (list.size() == 1 && expected.equals(list.get(0).activityInfo.name)) {
                ActivityInfo alias = list.get(0).activityInfo;
                check(alias.exported && LauncherEntry.class.getName().equals(alias.targetActivity),
                        "invalid alias target " + expected);
                check(alias.icon == ICONS[theme] && alias.loadIcon(pm) != null,
                        "wrong icon for " + expected);
                Intent intent = pm.getLaunchIntentForPackage(pkg);
                check(intent != null && new ComponentName(pkg, expected).equals(intent.getComponent()),
                        "wrong launch intent for " + expected);
                return;
            }
            SystemClock.sleep(30);
        } while (SystemClock.uptimeMillis() < stop);
        throw new AssertionError("expected only " + expected + ", got " + list);
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}

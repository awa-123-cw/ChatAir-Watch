package info.flyun.chatair.watch;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Disabling a launcher alias can finish the Activity started through that alias, even with
 * DONT_KILL_APP. Finish this no-display entry immediately and keep the UI on a stable component. */
public final class LauncherEntry extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}

package io.github.assistantfreedom;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;

/** Registered ACTION_ASSIST entry point: validates the saved target before forwarding. */
public final class AssistActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        route();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        route();
    }

    private void route() {
        ComponentName component = ConfigStore.read(this).component();
        Intent target = RoutePolicy.targetIntent(this, component);
        if (target != null) {
            try { startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (RuntimeException ignored) { startActivity(new Intent(this, MainActivity.class)); }
        } else {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }
}

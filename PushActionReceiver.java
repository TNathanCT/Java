
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class PushActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String tag = intent.getStringExtra(PushActions.EXTRA_TAG);
        String ref = intent.getStringExtra(PushActions.EXTRA_REF);
        String action = intent.getStringExtra(PushActions.EXTRA_ACTION);

        Log.d(PushActions.TAG, "Button tapped: " + action + " for " + ref + " (not sent to the backend yet)");

        // Buttons don't remove their notification automatically, so we do it.
        PushActions.cancelNotification(context, tag);
    }
}

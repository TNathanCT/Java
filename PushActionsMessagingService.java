import android.util.Log;
import com.google.firebase.messaging.RemoteMessage;
import com.google.firebase.messaging.cpp.ListenerService;

import java.util.Map;

public class PushActionsMessagingService extends ListenerService {
    @Override
    public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message); // Pass it on to Firebase / Unity, exactly as before.

        Map<String, String> data = message.getData();
        Log.d(PushActions.TAG, "Push received. Has notification block: " + (message.getNotification() != null)
            + ", data: " + data);

        // Pushes WITH a notification block are shown by Android / Firebase itself.
        // Data-only pushes are never shown automatically, so we show them here.
        if (message.getNotification() == null && data != null && data.containsKey("title"))
            PushActions.showNotification(this, data);
    }
}

// PushActions.java
// Builds and shows a notification with buttons from a data-only push.
// Background button taps are sent to the backend by PushActionReceiver.

package com.playbrush.pushactions;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

public final class PushActions {
    static final String TAG = "PushActions";

    // Extras attached to every tap, so whoever handles the tap knows which notification and which button.
    static final String EXTRA_TAG = "push_tag";            // Identifies the notification on screen.
    static final String EXTRA_REF = "notification_ref";
    static final String EXTRA_ACTION = "push_action";      // Button ID. Missing = notification body tapped.
    static final String EXTRA_DEEP_LINK = "deep_link";
    //this is the equivalent of a const
    // Android 8+ needs every notification to belong to a "channel".
    static final String CHANNEL_ID = "push_actions";
    static final String CHANNEL_NAME = "Reminders";        // Shown in the phone's notification settings.
    static final int NOTIFICATION_ID = 7301;               // Notifications are told apart by their tag.

    private PushActions() {}

    /**
     * Builds and shows a notification from a data-only push.
     * Fields used: title, body, notification_ref, deep_link (optional) and actions, e.g.
     *   actions = [{"id":"done","label":"Yes, done","opens_app":false},
     *              {"id":"not_yet","label":"Not yet","opens_app":false}]
     */
    static void showNotification(Context context, Map<String, String> data) {
        String ref = data.get("notification_ref");
        String title = data.get("title");
        String body = data.get("body");
        String deepLink = data.get("deep_link");
        String tag = (ref != null && !ref.isEmpty()) ? ref : "push_" + System.currentTimeMillis();

        ensureChannel(context);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL_ID)
            : new Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH);

        builder.setSmallIcon(smallIcon(context))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)                                              // Disappears when tapped.
            .setContentIntent(openAppIntent(context, tag, ref, null, deepLink)); // Tapping it opens the app.

        addButtons(context, builder, data.get("actions"), tag, ref, deepLink);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null)
            return;
        if (!manager.areNotificationsEnabled()) {
            Log.w(TAG, "Notifications are turned off for this app (or permission not granted): nothing shown.");
            return;
        }
        manager.notify(tag, NOTIFICATION_ID, builder.build());
        Log.d(TAG, "Notification shown: " + tag);
    }

    /** Removes a notification from the notification shade. */
    public static void cancelNotification(Context context, String tag) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null && tag != null)
            manager.cancel(tag, NOTIFICATION_ID);
    }

    // Reads the "actions" field (a JSON list) and adds one button per entry, up to 3 (Android's limit).
    // Android 12+ rule: a button either opens the app directly, or runs in the background without
    // opening it. So that's decided here, when the notification is built, using "opens_app".
    private static void addButtons(Context context, Notification.Builder builder, String actionsJson,
                                   String tag, String ref, String deepLink) {
        if (actionsJson == null || actionsJson.isEmpty()) {
            Log.d(TAG, "No 'actions' field in the push: notification shown without buttons.");
            return;
        }

        try {
            JSONArray actions = new JSONArray(actionsJson);
            StringBuilder added = new StringBuilder();

            for (int i = 0; i < actions.length() && i < 3; i++) {
                JSONObject action = actions.getJSONObject(i);
                String id = action.optString("id", action.optString("action", ""));
                String label = action.optString("label", action.optString("title", id));// in this instance, the notification is built by the backend
                boolean opensApp = action.optBoolean("opens_app", false);
                if (id.isEmpty())
                    continue;

                PendingIntent onTap = opensApp
                    ? openAppIntent(context, tag, ref, id, deepLink)   // Opens the app straight away.
                    : backgroundIntent(context, tag, ref, id);         // Runs PushActionReceiver, app stays closed.
                builder.addAction(new Notification.Action.Builder((Icon) null, label, onTap).build());

                added.append(id).append(opensApp ? " (opens app), " : " (background), ");
            }

            Log.d(TAG, "Buttons added: " + added);
        } catch (Exception e) {
            Log.w(TAG, "Could not read 'actions' from the push, showing it without buttons: " + actionsJson, e);
        }
    }

    // Creates the channel the first time. IMPORTANCE_HIGH = pops up on screen, also while the app is open.
    private static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26)
            return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null)
            return;
        manager.createNotificationChannel(
            new NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH));
    }

    // Uses the same small icon as Firebase notifications if one is configured, otherwise the app icon.
    private static int smallIcon(Context context) {
        try {
            ApplicationInfo info = context.getPackageManager()
                .getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA);
            int icon = info.metaData != null
                ? info.metaData.getInt("com.google.firebase.messaging.default_notification_icon", 0)
                : 0;
            return icon != 0 ? icon : info.icon;
        } catch (Exception e) {
            return android.R.drawable.ic_dialog_info;
        }
    }

    // Opens the app (its normal launch screen), with the tap details attached as extras.
    private static PendingIntent openAppIntent(Context context, String tag, String ref, String action, String deepLink) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent == null)
            intent = new Intent();
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_TAG, tag);
        intent.putExtra(EXTRA_REF, ref);
        if (action != null)
            intent.putExtra(EXTRA_ACTION, action);
        if (deepLink != null)
            intent.putExtra(EXTRA_DEEP_LINK, deepLink);
        return PendingIntent.getActivity(context, requestCode(tag, action), intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // Runs PushActionReceiver in the background, without opening the app.
    private static PendingIntent backgroundIntent(Context context, String tag, String ref, String action) {
        Intent intent = new Intent(context, PushActionReceiver.class);
        intent.putExtra(EXTRA_TAG, tag);
        intent.putExtra(EXTRA_REF, ref);
        intent.putExtra(EXTRA_ACTION, action);
        return PendingIntent.getBroadcast(context, requestCode(tag, action), intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // Each button needs its own request code, or Android would reuse one button's details for another.
    private static int requestCode(String tag, String action) {
        return (tag + "|" + (action == null ? "" : action)).hashCode();
    }
}

package app.kosh.ledger;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Schedules payment reminder notifications. The web screens hand over the full list each time. */
public class Reminders {
    static final String CHANNEL = "payment_reminders";
    static final String PREFS = "reminders";

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Payment reminders", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Credit card bills, loan EMIs and other payments that are due or overdue");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static PendingIntent pending(Context c, String k, String title, String text, int flags) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.putExtra("title", title);
        i.putExtra("text", text);
        i.putExtra("code", k.hashCode());
        return PendingIntent.getBroadcast(c, k.hashCode(), i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context c, String json) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            String prev = sp.getString("items", "[]");
            JSONArray old = new JSONArray(prev);
            for (int n = 0; n < old.length(); n++) {
                JSONObject o = old.getJSONObject(n);
                PendingIntent p = pending(c, o.getString("k"), "", "", PendingIntent.FLAG_NO_CREATE);
                if (p != null) { am.cancel(p); p.cancel(); }
            }
        } catch (Exception ignored) { }
        try {
            JSONArray arr = new JSONArray(json);
            long now = System.currentTimeMillis();
            for (int n = 0; n < arr.length(); n++) {
                JSONObject o = arr.getJSONObject(n);
                long at = o.getLong("at");
                if (at <= now) continue;
                PendingIntent p = pending(c, o.getString("k"), o.getString("title"), o.getString("text"), PendingIntent.FLAG_UPDATE_CURRENT);
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            }
            sp.edit().putString("items", json).apply();
        } catch (Exception ignored) { }
    }

    static void reschedule(Context c) {
        String json = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", "[]");
        schedule(c, json);
    }
}

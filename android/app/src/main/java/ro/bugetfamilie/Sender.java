package ro.bugetfamilie;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Trimite SMS-urile si notificarile de plata in tabelul "inbox" din Supabase. */
public final class Sender {
    // Adresa proiectului si cheia publica (aceleasi ca in config.js al aplicatiei web).
    static final String URL_INBOX = "https://wrclvihctxtdbmjdeomo.supabase.co/rest/v1/inbox";
    static final String API_KEY = "sb_publishable_FcKu1BNWCjLNCZJ4NmnhHA_ukJMSmke";

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static String member(Context c) { return prefs(c).getString("member", ""); }
    static String secret(Context c) { return prefs(c).getString("secret", ""); }

    /** Pune mesajul in coada si incearca imediat trimiterea. */
    static void send(Context ctx, String app, String title, String text) {
        final Context c = ctx.getApplicationContext();
        try {
            JSONObject o = new JSONObject();
            o.put("app", app);
            o.put("title", title);
            o.put("text", text);
            o.put("member", member(c).isEmpty() ? "Comun" : member(c));
            o.put("secret", secret(c));
            synchronized (Sender.class) {
                JSONArray q = queue(c);
                q.put(o);
                saveQueue(c, q);
            }
        } catch (Exception ignored) { }
        flush(c);
    }

    /** Trimite tot ce a ramas in coada (si ce n-a mers fara internet). */
    static void flush(Context ctx) {
        final Context c = ctx.getApplicationContext();
        POOL.execute(() -> {
            while (true) {
                JSONObject next;
                synchronized (Sender.class) {
                    JSONArray q = queue(c);
                    if (q.length() == 0) return;
                    next = q.optJSONObject(0);
                }
                int code = post(next);
                if (code >= 200 && code < 300) {
                    synchronized (Sender.class) {
                        JSONArray q = queue(c);
                        JSONArray rest = new JSONArray();
                        for (int i = 1; i < q.length(); i++) rest.put(q.opt(i));
                        saveQueue(c, rest);
                    }
                    log(c, "trimis: " + next.optString("title") + " · " + cut(next.optString("text")));
                } else {
                    log(c, "eroare " + code + " (reîncerc la următorul mesaj)");
                    return;
                }
            }
        });
    }

    private static int post(JSONObject o) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(URL_INBOX).openConnection();
            h.setRequestMethod("POST");
            h.setConnectTimeout(15000);
            h.setReadTimeout(15000);
            h.setDoOutput(true);
            h.setRequestProperty("apikey", API_KEY);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("Prefer", "return=minimal");
            byte[] b = o.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = h.getOutputStream()) { os.write(b); }
            return h.getResponseCode();
        } catch (Exception e) {
            return -1;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    private static JSONArray queue(Context c) {
        try { return new JSONArray(prefs(c).getString("queue", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private static void saveQueue(Context c, JSONArray q) {
        prefs(c).edit().putString("queue", q.toString()).apply();
    }

    static int pending(Context c) { return queue(c).length(); }

    static void log(Context c, String line) {
        String t = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT).format(new Date());
        String old = prefs(c).getString("log", "");
        String[] lines = old.isEmpty() ? new String[0] : old.split("\n");
        StringBuilder sb = new StringBuilder(t + "  " + line);
        for (int i = 0; i < Math.min(lines.length, 14); i++) sb.append("\n").append(lines[i]);
        prefs(c).edit().putString("log", sb.toString()).apply();
    }

    private static String cut(String s) {
        s = s.replace('\n', ' ');
        return s.length() > 70 ? s.substring(0, 70) + "…" : s;
    }
}

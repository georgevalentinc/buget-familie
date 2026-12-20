package ro.bugetfamilie;

import android.app.Notification;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Asculta notificarile telefonului (ca MacroDroid) si trimite mai departe doar:
 *  - SMS-urile de la banca (BT, ING) care contin o suma in RON / LEI,
 *  - notificarile aplicatiilor bancare cu suma,
 *  - mailurile din Gmail cu facturi (Engie, PPC, Hidroelectrica, Orange, e-bloc...).
 * Restul notificarilor (WhatsApp, alte mesaje) sunt ignorate si nu pleaca nicaieri.
 */
public class PlatiListener extends NotificationListenerService {

    private static final Pattern MONEY = Pattern.compile("(\\d[\\d.,\\s]*\\s?(RON|LEI)\\b)|((RON|LEI)\\s?\\d)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BANK_WORDS = Pattern.compile("tranz|plat[aăi]|card|sum[aă]|comerciant|debit|credit|sold|disponibil|[iî]ncasare|transfer|achizi", Pattern.CASE_INSENSITIVE);
    private static final Pattern BILL_WORDS = Pattern.compile("engie|e\\.?on|ppc|enel|electrica|hidroelectrica|orange|e-?bloc|[iî]ntre[tț]inere|factur", Pattern.CASE_INSENSITIVE);

    private static final Pattern BANK_APPS = Pattern.compile("home.?bank|\\bING\\b|BT Pay|Banca Transilvania|Revolut|Raiffeisen|\\bBCR\\b|\\bCEC\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern SECRET_WORDS = Pattern.compile("\\bcod\\b|\\botp\\b|parol|3d ?secure|autentific|confirm[aă] (plata|tranzac)", Pattern.CASE_INSENSITIVE);

    // ultimele mesaje trimise, ca sa nu trimitem de doua ori aceeasi notificare actualizata
    private final Map<String, Long> recent = new LinkedHashMap<>();

    @Override
    public void onListenerConnected() {
        Sender.log(this, "ascult notificările");
        Sender.flush(this);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try { handle(sbn); } catch (Exception e) { Sender.log(this, "eroare: " + e.getClass().getSimpleName()); }
    }

    private void handle(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Bundle e = n.extras;
        if (e == null) return;

        String title = str(e.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(e.getCharSequence(Notification.EXTRA_TEXT));
        String big = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
        String body = big.length() > text.length() ? big : text;

        // aplicatiile de SMS pun mesajele intr-o lista (MessagingStyle): luam ultimul
        Parcelable[] msgs = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
            CharSequence last = ((Bundle) msgs[msgs.length - 1]).getCharSequence("text");
            if (last != null && last.length() > 0) body = last.toString();
        }
        if (body.isEmpty()) return;
        String all = title + " " + body;

        String p = pkg.toLowerCase();
        boolean sms = p.contains("messaging") || p.contains("mms") || p.contains("sms") || p.equals("com.android.messaging");
        String label = appLabel(pkg);
        boolean bank = p.contains("btrl") || p.contains("bancatransilvania") || p.startsWith("ro.ing") || p.contains(".ing.")
                || p.contains("revolut")
                || BANK_APPS.matcher(label).find();
        boolean mail = p.equals("com.google.android.gm") || p.contains("mail") || p.contains("outlook");

        if (SECRET_WORDS.matcher(all).find()) return; // coduri, parole, 3D Secure: nu pleaca nicaieri
        boolean money = MONEY.matcher(all).find();
        boolean wallet = p.contains("walletnfcrel") || p.contains("spay");
        if (sms) {
            if (!money || !BANK_WORDS.matcher(all).find()) return;
        } else if (bank) {
            // de la banca trimitem tot; aplicatia de buget ignora ce nu e plata
        } else if (mail) {
            if (!BILL_WORDS.matcher(all).find()) return;
        } else if (money && !wallet && BANK_WORDS.matcher(all).find()) {
            // alta aplicatie care pare bancara
        } else {
            if (money) Sender.log(this, "neluat: " + label + " (" + pkg + ")");
            return;
        }

        String key = pkg + "|" + body;
        long now = System.currentTimeMillis();
        synchronized (recent) {
            Iterator<Map.Entry<String, Long>> it = recent.entrySet().iterator();
            while (it.hasNext()) if (now - it.next().getValue() > 10 * 60 * 1000) it.remove();
            if (recent.containsKey(key)) return;
            recent.put(key, now);
        }
        Sender.send(this, label, title, body);
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (Exception e) {
            return pkg;
        }
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }
}

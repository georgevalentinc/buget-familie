package ro.bugetfamilie;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Setarile telefonului: cine esti, codul familiei, permisiuni, test. */
public class SetupActivity extends Activity {

    private static final int GREEN = Color.rgb(78, 125, 98);
    private static final int INK = Color.rgb(28, 31, 29);
    private static final int MUT = Color.rgb(114, 117, 111);
    private static final int BG = Color.rgb(242, 239, 233);

    private TextView status, log;
    private EditText member, secret;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        col.setPadding(p, dp(28), p, p);
        col.setBackgroundColor(BG);

        TextView h = text("Telefonul acesta", 28, INK, true);
        col.addView(h);
        col.addView(text("Trimite în aplicația de buget plățile cu cardul din SMS-urile de la bancă și facturile venite pe Gmail. Restul mesajelor nu pleacă nicăieri.", 15, MUT, false));

        status = text("", 15, INK, true);
        status.setPadding(dp(14), dp(12), dp(14), dp(12));
        status.setBackground(round(Color.WHITE, 16));
        LinearLayout.LayoutParams lp = full();
        lp.topMargin = dp(16);
        col.addView(status, lp);

        col.addView(label("Cine folosește telefonul"));
        member = input("George sau Soția", false);
        member.setText(Sender.member(this));
        col.addView(member, full());

        col.addView(label("Codul familiei"));
        secret = input("lipește codul primit", true);
        secret.setText(Sender.secret(this));
        col.addView(secret, full());

        LinearLayout row = new LinearLayout(this);
        row.addView(button("Lipește codul", false, v -> pasteCode()), weight());
        row.addView(button("Salvează", true, v -> save()), weight());
        col.addView(row, spaced());

        col.addView(button("1. Permite citirea notificărilor", true,
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))), spaced());
        col.addView(button("2. Nu opri aplicația în fundal (baterie)", false, v -> battery()), spaced());
        col.addView(button("3. Trimite un test", false, v -> test()), spaced());

        col.addView(label("Ultimele trimiteri"));
        log = text("", 13, MUT, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(dp(12), dp(10), dp(12), dp(10));
        log.setBackground(round(Color.WHITE, 14));
        col.addView(log, full());

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(col);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        try { NotificationListenerService.requestRebind(new ComponentName(this, PlatiListener.class)); } catch (Exception ignored) { }
        Sender.flush(this);
        refresh();
    }

    private void refresh() {
        boolean access = hasAccess();
        boolean ok = access && !Sender.member(this).isEmpty() && !Sender.secret(this).isEmpty();
        String s = ok ? "✓ Funcționează. Plățile pleacă singure în buget."
                : !access ? "Pasul 1: permite citirea notificărilor."
                : "Completează numele și codul familiei, apoi Salvează.";
        int q = Sender.pending(this);
        if (q > 0) s += "\n" + q + " în așteptare (fără internet)";
        status.setText(s);
        status.setTextColor(ok ? GREEN : Color.rgb(217, 120, 58));
        String l = Sender.prefs(this).getString("log", "");
        log.setText(l.isEmpty() ? "Nimic încă." : l);
        ui.removeCallbacksAndMessages(null);
        ui.postDelayed(this::refresh, 3000);
    }

    private boolean hasAccess() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(getPackageName());
    }

    private void save() {
        Sender.prefs(this).edit()
                .putString("member", member.getText().toString().trim())
                .putString("secret", secret.getText().toString().trim())
                .apply();
        Toast.makeText(this, "Salvat", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void pasteCode() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData d = cm != null ? cm.getPrimaryClip() : null;
        if (d != null && d.getItemCount() > 0 && d.getItemAt(0).getText() != null) {
            secret.setText(d.getItemAt(0).getText().toString().trim());
        }
    }

    private void battery() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
            Toast.makeText(this, "Deja e scoasă de la economisirea bateriei", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void test() {
        save();
        Sender.send(this, "Test", "Test Buget Plati", "Telefonul este legat de buget");
        Toast.makeText(this, "Test trimis. Uită-te în aplicație la Setări.", Toast.LENGTH_LONG).show();
    }

    // ---- mici ajutoare de interfata ----
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 13, MUT, false);
        t.setPadding(0, dp(16), 0, dp(6));
        return t;
    }

    private EditText input(String hint, boolean secretField) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setSingleLine(true);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setBackground(round(Color.WHITE, 14));
        if (secretField) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        return e;
    }

    private Button button(String s, boolean primary, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setTextSize(15);
        btn.setTextColor(primary ? Color.WHITE : INK);
        btn.setBackground(round(primary ? GREEN : Color.WHITE, 14));
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(dp(50));
        btn.setOnClickListener(l);
        return btn;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = full();
        lp.topMargin = dp(10);
        return lp;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}

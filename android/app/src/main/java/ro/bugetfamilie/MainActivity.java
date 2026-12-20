package ro.bugetfamilie;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Aplicatia de buget (site-ul de pe GitHub Pages) intr-o fereastra proprie, cu ascultatorul de plati in spate. */
public class MainActivity extends Activity {

    static final String SITE = "https://georgevalentinc.github.io/buget-familie/";
    private WebView web;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " BugetApp/1");
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.setBackgroundColor(getResources().getColor(R.color.bg, getTheme()));
        web.addJavascriptInterface(new Bridge(), "BugetApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(SITE)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });
        setContentView(web);
        if (b != null) web.restoreState(b); else web.loadUrl(SITE);

        // prima pornire: daca telefonul nu e inca legat, deschide setarile lui
        if (b == null && !Sender.prefs(this).getBoolean("setupShown", false) && !configured()) {
            Sender.prefs(this).edit().putBoolean("setupShown", true).apply();
            startActivity(new Intent(this, SetupActivity.class));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sender.flush(this);
        web.evaluateJavascript("window.onBugetApp&&window.onBugetApp()", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else moveTaskToBack(true);
    }

    boolean hasAccess() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(getPackageName());
    }

    boolean configured() {
        return hasAccess() && !Sender.member(this).isEmpty() && !Sender.secret(this).isEmpty();
    }

    /** Legatura cu pagina: Setari -> "Telefonul acesta". */
    class Bridge {
        @JavascriptInterface public void openSetup() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, SetupActivity.class)));
        }
        @JavascriptInterface public String status() {
            if (!hasAccess()) return "Nu are voie să citească notificările";
            if (Sender.member(MainActivity.this).isEmpty() || Sender.secret(MainActivity.this).isEmpty()) return "Lipsește numele sau codul familiei";
            int q = Sender.pending(MainActivity.this);
            return "✓ Trimite plățile singur · " + Sender.member(MainActivity.this) + (q > 0 ? " · " + q + " în așteptare" : "");
        }
        @JavascriptInterface public boolean ok() { return configured(); }
    }
}

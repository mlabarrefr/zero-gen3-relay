package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;

/**
 * Usage local : la même page que sur l'iPhone, affichée sur ce téléphone (http://127.0.0.1:8080,
 * sans code). Les liens externes (Google Maps, carte, OpenStreetMap…) s'ouvrent dans les
 * applications du téléphone.
 */
public class MotoActivity extends Activity {
  private WebView web;
  private FrameLayout root;
  private TextView gear;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    Ui.apply(this);
    startService(new Intent(this, RelayService.class));

    root = new FrameLayout(this);
    root.setBackgroundColor(Ui.BG);
    web = new WebView(this);
    web.setBackgroundColor(Ui.BG);
    WebSettings ws = web.getSettings();
    ws.setJavaScriptEnabled(true);
    ws.setDomStorageEnabled(true);
    ws.setUserAgentString(ws.getUserAgentString() + " ZeroGen3RelayApp");
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView v, String url) {
            if (url.startsWith("http://127.0.0.1")) {
              return false;
            }
            try {
              startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ignored) {
            }
            return true;
          }

          @Override
          public void onReceivedError(WebView v, int code, String desc, String url) {
            v.postDelayed(
                new Runnable() {
                  public void run() {
                    web.loadUrl(home());
                  }
                },
                1500); // serveur pas encore prêt
          }
        });
    root.addView(web, new FrameLayout.LayoutParams(-1, -1));

    // accès aux Réglages (préparation, journal, changement de mode)
    gear = Ui.text(this, "⚙", 22, false, Ui.MUT);
    gear.setGravity(Gravity.CENTER);
    gear.setBackground(Ui.round(this, Ui.CARD, 999, Ui.LINE));
    gear.setOnClickListener(
        new View.OnClickListener() {
          public void onClick(View v) {
            startActivity(new Intent(MotoActivity.this, MainActivity.class));
          }
        });
    FrameLayout.LayoutParams gp =
        new FrameLayout.LayoutParams(
            Ui.dp(this, 44), Ui.dp(this, 44), Gravity.BOTTOM | Gravity.END);
    gp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 16));
    root.addView(gear, gp);

    setContentView(root); // la page est chargée par onResume()
  }

  /** Langue, thème et unité de l'appli transmis à la page (réglés dans ⚙, pas dans la page). */
  private String home() {
    return "http://127.0.0.1:"
        + RelayService.PORT
        + "/?app=1&lang="
        + (I18n.en ? "en" : "fr")
        + "&theme="
        + (Ui.dark ? "dark" : "light")
        + "&unit="
        + (I18n.mph ? "mph" : "kmh")
        + "&size="
        + I18n.size(this)
        + "&tok="
        + RelayService.appToken(this); // jeton interne de l'écran moto
  }

  private String loaded = "";

  @Override
  protected void onResume() {
    super.onResume();
    if (AppLock.guard(this)) {
      return; // iPhone associé absent : code d'accès
    }
    Ui.apply(this); // retour des Réglages : réglages d'affichage peut-être changés
    String u = home();
    if (!u.equals(loaded)) {
      loaded = u;
      web.setBackgroundColor(Ui.BG);
      root.setBackgroundColor(Ui.BG);
      gear.setTextColor(Ui.MUT);
      gear.setBackground(Ui.round(this, Ui.CARD, 999, Ui.LINE));
      web.loadUrl(u);
    }
  }

  @Override
  public void onBackPressed() {
    if (web.canGoBack()) {
      web.goBack();
    } else {
      super.onBackPressed();
    }
  }
}

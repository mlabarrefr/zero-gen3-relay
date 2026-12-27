package com.zerogen3.relay.ui;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.WindowManager;
import com.zerogen3.relay.RelayService;

/**
 * Réveil complet du téléphone relais : allume l'écran, lève l'écran de verrouillage « glisser »
 * (impossible avec un code, limite d'Android), puis ouvre l'écran demandé (Google Maps) et se
 * ferme. Invisible.
 */
public class WakeActivity extends Activity {
  public static final String NEXT = "next";

  @SuppressWarnings("deprecation")
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow()
        .addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= 27) { // Android 8.1+ : équivalents des drapeaux ci-dessus
      try {
        Activity.class.getMethod("setShowWhenLocked", boolean.class).invoke(this, true);
      } catch (Exception ignored) {
      }
      try {
        Activity.class.getMethod("setTurnScreenOn", boolean.class).invoke(this, true);
      } catch (Exception ignored) {
      }
    }
    // demande explicite de lever le verrouillage
    try {
      KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
      Class<?> cb = Class.forName("android.app.KeyguardManager$KeyguardDismissCallback");
      KeyguardManager.class
          .getMethod("requestDismissKeyguard", Activity.class, cb)
          .invoke(km, this, null);
    } catch (Exception ignored) {
    }
    final Intent next = getIntent().getParcelableExtra(NEXT);
    new Handler()
        .postDelayed(
            new Runnable() {
              public void run() {
                if (next != null) {
                  try {
                    startActivity(next);
                  } catch (Exception e) {
                    RelayService s = RelayService.instance;
                    if (s != null) {
                      s.log(
                          I18n.t(
                                  "Réveil : écran demandé impossible à ouvrir (",
                                  "Wake-up: could not open the requested screen (")
                              + e.getMessage()
                              + ")");
                    }
                  }
                }
                finish();
                overridePendingTransition(0, 0);
              }
            },
            500);
  }
}

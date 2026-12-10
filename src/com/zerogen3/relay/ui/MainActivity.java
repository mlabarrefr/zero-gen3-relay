package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.Window;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.settings.SettingsScreen;

/**
 * Écran Réglages : état, adresse et code pour le téléphone client, affichage, installation guidée,
 * actions moto, journal. Utile surtout à l'installation et au dépannage.
 */
public class MainActivity extends Activity {
  static final long REFRESH_MS = 2000;
  static final long STARTING_MS = 1000;

  private final Handler handler = new Handler();
  private SettingsScreen screen;

  private final Runnable refresh =
      new Runnable() {
        @Override
        public void run() {
          handler.postDelayed(this, screen.refresh() ? REFRESH_MS : STARTING_MS);
        }
      };

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    Ui.apply(this);
    startService(new Intent(this, RelayService.class));
    boolean local = Checks.MODE_LOCAL.equals(Checks.mode(this));
    screen = new SettingsScreen(this, local, Checks.iphoneClient(this));
    setContentView(screen.view());
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (AppLock.guard(this)) {
      return; // iPhone associé absent : code d'accès
    }
    handler.post(refresh);
    RelayService s = RelayService.instance;
    if (s != null) {
      s.applyBrightness(); // autorisation peut-être accordée entre-temps
    }
  }

  @Override
  protected void onPause() {
    super.onPause();
    handler.removeCallbacks(refresh);
    AppLock.touch();
  }

  @Override
  protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    if (RestoreUi.onResult(this, req, res, data, null)) {
      return;
    }
    screen.onRadarsFile(req, res, data);
  }
}

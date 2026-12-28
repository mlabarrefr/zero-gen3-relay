package com.zerogen3.relay.ui;

import android.content.Intent;
import android.os.Bundle;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.settings.SettingsScreen;

/**
 * Écran Réglages : état, adresse et code pour le téléphone client, affichage, installation guidée,
 * actions moto, journal. Utile surtout à l'installation et au dépannage.
 */
public class MainActivity extends RelayActivity {
  static final long REFRESH_MS = 2000;
  static final long STARTING_MS = 1000;

  private SettingsScreen screen;

  @Override
  protected long tick() {
    if (screen != null && screen.outdated()) {
      recreate(); // langue choisie sur le téléphone associé (0.12.4)
      return 0;
    }
    return screen != null && screen.refresh() ? REFRESH_MS : STARTING_MS;
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    boolean local = Checks.MODE_LOCAL.equals(Checks.mode(this));
    screen = new SettingsScreen(this, local, Checks.iphoneClient(this));
    setContentView(screen.view());
  }

  @Override
  protected void shown() {
    RelayService s = RelayService.instance;
    if (s != null) {
      s.applyBrightness(); // autorisation peut-être accordée entre-temps
    }
  }

  @Override
  protected void onPause() {
    super.onPause();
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

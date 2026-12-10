package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;

/**
 * Point d'entrée : assistant au premier lancement, puis écran moto (usage local) ou Réglages
 * (relais).
 */
public class LauncherActivity extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    startService(new Intent(this, RelayService.class));
    String m = Checks.mode(this);
    Class<?> next =
        m.length() == 0
            ? WizardActivity.class
            : Checks.MODE_LOCAL.equals(m) ? MotoActivity.class : MainActivity.class;
    startActivity(new Intent(this, next));
    finish();
  }
}

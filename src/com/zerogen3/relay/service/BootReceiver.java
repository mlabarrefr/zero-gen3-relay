package com.zerogen3.relay.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.zerogen3.relay.RelayService;

/** Relance le relais au démarrage du téléphone, et après une mise à jour de l'appli (0.11.3). */
public class BootReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    if (i != null && Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
      c.startService(new Intent(c, RelayService.class));
      return;
    }
    if (i == null || !Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
      return; // seuls les événements système sont pris en compte
    }
    c.startService(
        new Intent(c, RelayService.class)
            .putExtra("boot", true)); // « boot » : Maps est ouvert 15 s après
  }
}

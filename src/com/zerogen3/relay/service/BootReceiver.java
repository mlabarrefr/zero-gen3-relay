package com.zerogen3.relay.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.zerogen3.relay.RelayService;

/** Relance le relais au démarrage du téléphone. */
public class BootReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    if (i == null || !Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
      return; // seul l'événement système est pris en compte
    }
    c.startService(
        new Intent(c, RelayService.class)
            .putExtra("boot", true)); // « boot » : Maps est ouvert 15 s après
  }
}

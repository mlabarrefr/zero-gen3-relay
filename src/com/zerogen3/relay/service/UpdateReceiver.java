package com.zerogen3.relay.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import com.zerogen3.relay.RelayService;

/**
 * Réponse du système à une installation (0.11.3) : ouvre l'écran de confirmation d'Android sur le
 * relais, ou transmet l'échec à AppUpdate.
 */
public class UpdateReceiver extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
    if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
      if (confirm != null) {
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(confirm); // permis en arrière-plan : « Afficher par-dessus » accordé
      }
      return;
    }
    RelayService svc = RelayService.instance;
    if (svc != null) {
      svc.update().systemSays(st, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    }
  }
}

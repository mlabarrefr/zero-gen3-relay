package com.zerogen3.relay.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.MainActivity;

/**
 * Notification permanente du service : liaison, batterie, guidage (jamais le code d'association).
 */
public final class Notifier {
  static final int ID = 1;

  private final Service service;
  private final BikeState st;

  /** Notification du service. */
  public Notifier(Service service, BikeState st) {
    this.service = service;
    this.st = st;
  }

  /** Passe le service au premier plan avec un premier texte. */
  public void start(String text) {
    service.startForeground(ID, build(text));
  }

  /** Met à jour le texte d'après l'état de la moto. */
  public void update() {
    String t;
    synchronized (st) {
      String head =
          st.bikeStuck
              ? I18n.t(
                  "Moto muette : couper puis remettre le contact",
                  "Bike silent: switch the ignition off and on")
              : I18n.link(st.link);
      t =
          head
              + (st.connected && st.soc >= 0 ? " · " + st.soc + " %" : "")
              + (st.navActive ? I18n.t(" · guidage", " · guidance") : "");
    }
    NotificationManager nm =
        (NotificationManager) service.getSystemService(Context.NOTIFICATION_SERVICE);
    nm.notify(ID, build(t));
  }

  @SuppressWarnings("deprecation")
  private Notification build(String text) {
    PendingIntent pi =
        PendingIntent.getActivity(service, 0, new Intent(service, MainActivity.class), 0);
    return new Notification.Builder(service)
        .setContentTitle("Zero Gen3 Relay")
        .setContentText(text)
        .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
        .setOngoing(true)
        .setContentIntent(pi)
        .build();
  }
}

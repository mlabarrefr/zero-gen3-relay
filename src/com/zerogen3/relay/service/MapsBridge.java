package com.zerogen3.relay.service;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import com.zerogen3.relay.MapsAccess;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Google Maps : lancement du guidage vers une destination (avec un renvoi si Maps ne répond pas),
 * suivi de ses notifications, arrêt par le bouton « Quitter », inspection des notifications Waze.
 */
public final class MapsBridge {
  /** Destination envoyée à Maps. */
  public static final int OK = 0;

  /** Autorisation « Afficher par-dessus les autres apps » manquante. */
  public static final int NO_OVERLAY = 1;

  /** Google Maps absent ou impossible à ouvrir. */
  public static final int NO_MAPS = 2;

  static final long RETRY_MS = 8000;
  static final long RESEND_MS = 4000;
  static final long STOP_POLL_MS = 500;
  static final int STOP_POLLS = 8;
  static final int WAZE_MAX = 200;

  private final Service service;
  private final BikeState st;
  private final Handler handler;
  private final Logger log;
  private final Guidance guidance;
  private final PhoneControl phone;
  private final History history;
  private volatile boolean notifLogged;
  private volatile boolean notifSeen;
  private volatile int seq;
  private String lastLine = "";
  private String lastWaze = "";

  /** Pont vers Google Maps. */
  public MapsBridge(
      Service service,
      BikeState st,
      Handler handler,
      Logger log,
      Guidance guidance,
      PhoneControl phone,
      History history) {
    this.service = service;
    this.st = st;
    this.handler = handler;
    this.log = log;
    this.guidance = guidance;
    this.phone = phone;
    this.history = history;
  }

  /** Pluie sur le trajet affichée par l'iPhone sous le tracé (activée par défaut). */
  public boolean routeRain() {
    return Checks.prefs(service).getBoolean("routeRain", true);
  }

  /** Éviter les péages. */
  public boolean avoidTolls() {
    return Checks.prefs(service).getBoolean("avoidTolls", true);
  }

  /** Éviter les autoroutes. */
  public boolean avoidHighways() {
    return Checks.prefs(service).getBoolean("avoidHighways", true);
  }

  /** Lance le guidage Maps vers lat, lon ; renvoie OK, NO_OVERLAY ou NO_MAPS. */
  public int navigate(double lat, double lon, String label) {
    if (Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(service)) {
      return NO_OVERLAY;
    }
    // Restrictions Google Maps (intent google.navigation, paramètre avoid) : t = péages, h =
    // autoroutes
    String avoid = (avoidTolls() ? "t" : "") + (avoidHighways() ? "h" : "");
    String uri =
        String.format(Locale.US, "google.navigation:q=%.6f,%.6f", lat, lon)
            + (avoid.isEmpty() ? "" : "&avoid=" + avoid);
    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
    i.setPackage(MapsAccess.MAPS);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    log.log(I18n.t("Guidage : demande reçue", "Guidance: request received"));
    if (!open(i)) {
      return NO_MAPS;
    }
    // nouveau guidage : on oublie le précédent pour que l'iPhone n'affiche que ce trajet
    synchronized (st) {
      st.navDestLabel = label;
    }
    guidance.drop();
    guidance.setDestination(lat, lon);
    log.log(
        I18n.t(
                "Guidage : Google Maps ouvert (destination non journalisée)",
                "Guidance: Google Maps opened (destination not logged)")
            + avoidText(avoid));
    notifLogged = false;
    notifSeen = false;
    lastLine = "";
    synchronized (st) {
      st.navWaiting = true;
      st.navRetried = false;
    }
    scheduleRetry(++seq, i);
    history.add(label, lat, lon);
    return OK;
  }

  private boolean open(Intent i) {
    if (service.getPackageManager().resolveActivity(i, 0) == null) {
      log.log(I18n.t("Guidage : Google Maps introuvable", "Guidance: Google Maps not found"));
      return false;
    }
    try {
      if (!phone.wakeThen(i, I18n.t("guidage demandé", "guidance requested"))) {
        service.startActivity(i);
      }
      return true;
    } catch (Exception e) {
      log.log(
          I18n.t(
                  "Guidage : Google Maps n'a pas pu être ouvert (",
                  "Guidance: could not open Google Maps (")
              + e.getMessage()
              + ")");
      return false;
    }
  }

  private String avoidText(String avoid) {
    if (avoid.isEmpty()) {
      return "";
    }
    String both = avoidTolls() && avoidHighways() ? ", " : "";
    return I18n.t(" (éviter : ", " (avoid: ")
        + (avoidTolls() ? I18n.t("péages", "tolls") : "")
        + both
        + (avoidHighways() ? I18n.t("autoroutes", "motorways") : "")
        + ")";
  }

  /** Maps fermé peut perdre l'ordre au démarrage : sans notification après 8 s, renvoi une fois. */
  private void scheduleRetry(final int mySeq, final Intent again) {
    handler.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            reopen(mySeq, again);
          }
        },
        RETRY_MS);
  }

  private void reopen(final int mySeq, final Intent again) {
    boolean waiting;
    synchronized (st) {
      waiting = st.navWaiting;
    }
    if (mySeq != seq || !waiting || notifSeen) {
      return;
    }
    // Maps a pu planter à l'ouverture : on le rouvre normalement, puis on renvoie la destination 4
    // s après
    synchronized (st) {
      st.navRetried = true;
    }
    Intent m = service.getPackageManager().getLaunchIntentForPackage(MapsAccess.MAPS);
    if (m != null) {
      m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      try {
        service.startActivity(m);
      } catch (Exception ignored) {
        // la destination est renvoyée quand même
      }
    }
    handler.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            resend(mySeq, again);
          }
        },
        RESEND_MS);
  }

  private void resend(int mySeq, Intent again) {
    if (mySeq != seq || notifSeen) {
      return;
    }
    log.log(
        I18n.t(
            "Guidage : aucune notification Maps après 8 s, Maps rouvert puis destination renvoyée",
            "Guidance: no Maps notification after 8 s, Maps reopened then destination sent again"));
    try {
      service.startActivity(again);
    } catch (Exception e) {
      log.log(
          I18n.t("Guidage : renvoi impossible (", "Guidance: could not send again (")
              + e.getMessage()
              + ")");
    }
  }

  /** Première notification Maps après un envoi : lue ou non, avec la raison. */
  public void noteNotif(boolean read, String cause) {
    notifSeen = true;
    if (notifLogged) {
      return;
    }
    boolean waiting;
    synchronized (st) {
      waiting = st.navWaiting;
    }
    if (!waiting) {
      return;
    }
    notifLogged = read; // tant qu'elle n'est pas lue : chaque raison différente au plus une fois
    String why = LogText.mapsReason(cause);
    String line =
        read
            ? I18n.t("Notification Maps reçue : lue", "Maps notification received: read") + why
            : I18n.t(
                    "Notification Maps reçue : non lue (", "Maps notification received: not read (")
                + why
                + ")";
    if (!line.equals(lastLine)) {
      log.log(line);
      lastLine = line;
    }
  }

  /**
   * Arrêt du guidage : coupe l'affichage sur la moto, appuie sur « Quitter la navigation » dans la
   * notification Maps, puis vérifie pendant 4 s que le guidage a disparu. Renvoie {résultat,
   * action}.
   */
  public String[] stop() {
    guidance.stop();
    log.log(
        I18n.t(
            "Arrêt du guidage demandé : affichage moto coupé",
            "Guidance stop requested: bike display off"));
    String act = MapsAccess.quitMaps();
    log.log(
        I18n.t(
                "Arrêt du guidage : bouton Quitter de Maps → ",
                "Stopping guidance: Maps Exit button → ")
            + act);
    boolean stopped = act.startsWith("clicked") ? waitStopped() : "no_notif".equals(act);
    guidance.drop();
    log.log(
        stopped
            ? I18n.t(
                "Arrêt du guidage : Maps ne guide plus",
                "Stopping guidance: Maps no longer guiding")
            : I18n.t(
                "Arrêt du guidage : Maps guide encore", "Stopping guidance: Maps still guiding"));
    return new String[] {stopped ? "stopped" : "display_only", act};
  }

  private static boolean waitStopped() {
    for (int k = 0; k < STOP_POLLS; k++) {
      try {
        Thread.sleep(STOP_POLL_MS);
      } catch (InterruptedException ignored) {
        // on vérifie quand même
      }
      if (!MapsAccess.mapsGuiding()) {
        return true;
      }
    }
    return false;
  }

  /** Maps guide (notification de guidage présente), même si le relais ne l'a pas encore lue. */
  public static boolean mapsGuiding() {
    return MapsAccess.mapsGuiding();
  }

  /** Diagnostic : contenu brut des notifications Maps copié dans le journal ; nombre de lignes. */
  public int captureNotifs() {
    List<String> raw = MapsAccess.capture();
    List<String> lines =
        raw == null
            ? Collections.singletonList(
                I18n.t(
                    "Accès aux notifications inactif : capture impossible",
                    "Notification access off: capture not possible"))
            : raw;
    log.log(I18n.t("Capture des notifications Maps :", "Maps notifications capture:"));
    for (String x : lines) {
      log.log(x);
    }
    return lines.size();
  }

  /** Inspection des notifications Waze : contenu brut dans le journal (sans doublons). */
  public void inspectWaze(StatusBarNotification sbn) {
    try {
      Bundle x = sbn.getNotification().extras;
      StringBuilder sb = new StringBuilder("WAZE id=" + sbn.getId());
      for (String k : x.keySet()) {
        Object v = x.get(k);
        if (v != null) {
          sb.append(" | ").append(k).append('=').append(wazeValue(v));
        }
      }
      Notification n = sbn.getNotification();
      sb.append(I18n.t(" | vue personnalisée=", " | custom view="))
          .append(n.contentView != null || n.bigContentView != null);
      String s = sb.toString();
      if (!s.equals(lastWaze)) {
        lastWaze = s;
        log.log(s);
      }
    } catch (Exception e) {
      log.log(I18n.t("WAZE illisible : ", "WAZE unreadable: ") + e);
    }
  }

  private static String wazeValue(Object v) {
    boolean plain = v instanceof CharSequence || v instanceof Number || v instanceof Boolean;
    String val = plain ? String.valueOf(v) : v.getClass().getSimpleName();
    return val.length() > WAZE_MAX ? val.substring(0, WAZE_MAX) + "…" : val;
  }
}

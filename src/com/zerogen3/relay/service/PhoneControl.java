package com.zerogen3.relay.service;

import android.app.KeyguardManager;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import com.zerogen3.relay.MapsAccess;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.LauncherActivity;
import com.zerogen3.relay.ui.WakeActivity;

/**
 * Téléphone relais : réveil complet (écran, verrouillage « glisser »), écran maintenu pendant le
 * guidage, luminosité minimale, ouverture de Google Maps au démarrage.
 */
public final class PhoneControl {
  static final long WAKE_MS = 10000;
  static final long MAPS_CHECK_MS = 5000;
  static final long FOREGROUND_WINDOW_MS = 15000;
  static final int MAPS_TRIES = 3;
  static final int DEFAULT_BRIGHT = 128;

  private final Service service;
  private final BikeState st;
  private final Handler handler;
  private final Logger log;
  private PowerManager.WakeLock screenLock;
  private boolean dimWarned;
  private boolean dimLogged;

  /** Pilotage du téléphone relais. */
  public PhoneControl(Service service, BikeState st, Handler handler, Logger log) {
    this.service = service;
    this.st = st;
    this.handler = handler;
    this.log = log;
  }

  private boolean local() {
    return Checks.MODE_LOCAL.equals(Checks.mode(service));
  }

  /**
   * Écran éteint ou verrouillé : l'allume, lève le verrouillage « glisser » puis ouvre next (peut
   * être null). Renvoie true si le réveil s'en charge.
   */
  @SuppressWarnings("deprecation")
  public boolean wakeThen(Intent next, String why) {
    if (local()) {
      return false;
    }
    PowerManager pm = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
    KeyguardManager km = (KeyguardManager) service.getSystemService(Context.KEYGUARD_SERVICE);
    boolean on = pm.isInteractive();
    boolean locked = km != null && km.isKeyguardLocked();
    if (on && !locked) {
      return false;
    }
    screenOn(pm);
    if (!startWake(next)) {
      return false;
    }
    log.log(
        I18n.t("Réveil du téléphone (", "Phone wake-up (")
            + why
            + I18n.t(") : écran ", "): screen ")
            + (on ? I18n.t("allumé", "on") : I18n.t("éteint", "off"))
            + (locked ? I18n.t(", verrouillé", ", locked") : "")
            + (Checks.lockSecure(service)
                ? I18n.t(
                    " — verrouillage par code : à retirer", " — locked with a code: to be removed")
                : ""));
    return true;
  }

  private void screenOn(PowerManager pm) {
    try {
      int flags =
          PowerManager.SCREEN_DIM_WAKE_LOCK
              | PowerManager.ACQUIRE_CAUSES_WAKEUP
              | PowerManager.ON_AFTER_RELEASE;
      pm.newWakeLock(flags, "zerorelay:wakeup").acquire(WAKE_MS);
    } catch (Exception e) {
      log.log(
          I18n.t(
                  "Réveil : allumage de l'écran impossible (",
                  "Wake-up: could not turn the screen on (")
              + e.getMessage()
              + ")");
    }
  }

  /**
   * Écran de réveil (lève le verrouillage « glisser ») puis next ; false s'il n'a pas pu s'ouvrir.
   */
  private boolean startWake(Intent next) {
    Intent w =
        new Intent(service, WakeActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    if (next != null) {
      w.putExtra(WakeActivity.NEXT, next);
    }
    try {
      service.startActivity(w);
      return true;
    } catch (Exception e) {
      log.log(I18n.t("Réveil : impossible (", "Wake-up: failed (") + e.getMessage() + ")");
      return false;
    }
  }

  /** Pendant le guidage, l'écran reste allumé (atténué) pour que Maps continue de guider. */
  @SuppressWarnings("deprecation")
  public void keepScreen(boolean wanted) {
    boolean on = wanted && !local();
    if (on) {
      if (screenLock == null) {
        PowerManager pm = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
        int flags = PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP;
        screenLock = pm.newWakeLock(flags, "zerorelay:nav");
        screenLock.setReferenceCounted(false);
      }
      if (!screenLock.isHeld()) {
        screenLock.acquire();
        log.log(I18n.t("Guidage : écran maintenu allumé", "Guidance: screen kept on"));
      }
    } else if (screenLock != null && screenLock.isHeld()) {
      screenLock.release();
      log.log(I18n.t("Guidage terminé : écran libéré", "Guidance over: screen released"));
    }
  }

  /** Libère l'écran à l'arrêt du service. */
  public void release() {
    if (screenLock != null && screenLock.isHeld()) {
      screenLock.release();
    }
  }

  /** Luminosité : au minimum si l'option est active (valeurs d'avant mémorisées), sinon remises. */
  public void applyBrightness() {
    boolean want = Checks.dimWanted(service);
    if (!Checks.writeSettingsOk(service)) {
      if (want && !dimWarned) {
        log.log(
            I18n.t(
                "Luminosité : autorisation « Modifier les paramètres système » manquante",
                "Brightness: “Modify system settings” permission missing"));
        dimWarned = true;
      }
      return;
    }
    try {
      if (want) {
        dim();
      } else if (Checks.prefs(service).getBoolean("dimSaved", false)) {
        restore();
      }
    } catch (Exception e) {
      log.log(
          I18n.t("Luminosité : réglage impossible (", "Brightness: could not be set (")
              + e.getMessage()
              + ")");
    }
  }

  private void dim() {
    ContentResolver cr = service.getContentResolver();
    SharedPreferences p = Checks.prefs(service);
    if (!p.getBoolean("dimSaved", false)) {
      p.edit()
          .putInt(
              "oldBright",
              Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, DEFAULT_BRIGHT))
          .putInt(
              "oldBrightMode",
              Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0))
          .putBoolean("dimSaved", true)
          .apply();
    }
    Settings.System.putInt(
        cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, 1);
    if (!dimLogged) {
      log.log(I18n.t("Luminosité : minimum", "Brightness: minimum"));
      dimLogged = true;
    }
  }

  private void restore() {
    ContentResolver cr = service.getContentResolver();
    SharedPreferences p = Checks.prefs(service);
    Settings.System.putInt(
        cr, Settings.System.SCREEN_BRIGHTNESS_MODE, p.getInt("oldBrightMode", 0));
    Settings.System.putInt(
        cr, Settings.System.SCREEN_BRIGHTNESS, p.getInt("oldBright", DEFAULT_BRIGHT));
    p.edit().putBoolean("dimSaved", false).apply();
    dimLogged = false;
    log.log(I18n.t("Luminosité : valeurs d'avant remises", "Brightness: previous values restored"));
  }

  /**
   * Démarrage du téléphone : ouvre Google Maps ; avec l'autorisation « Accès aux données
   * d'utilisation », vérifie 5 s après qu'il est au premier plan, sinon le rouvre (3 essais).
   * Revient ensuite à l'écran du relais, sauf si un guidage a été demandé entre-temps.
   */
  public void openMapsThenBack() {
    openMapsTry(1);
  }

  private void openMapsTry(final int n) {
    Intent m = service.getPackageManager().getLaunchIntentForPackage(MapsAccess.MAPS);
    if (m == null) {
      log.log(I18n.t("Démarrage : Google Maps introuvable", "Start-up: Google Maps not found"));
      return;
    }
    m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      if (!wakeThen(m, I18n.t("démarrage", "start-up"))) {
        service.startActivity(m);
      }
      log.log(
          I18n.t("Démarrage : Google Maps ouvert (", "Start-up: Google Maps opened (") + n + "/3)");
    } catch (Exception e) {
      log.log(
          I18n.t(
                  "Démarrage : Google Maps n'a pas pu être ouvert (",
                  "Start-up: could not open Google Maps (")
              + e.getMessage()
              + ")");
      return;
    }
    handler.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            checkMaps(n);
          }
        },
        MAPS_CHECK_MS);
  }

  private void checkMaps(int n) {
    boolean busy;
    synchronized (st) {
      busy = st.navActive || st.navWaiting;
    }
    if (busy) {
      return; // un guidage a été demandé entre-temps : on laisse Maps devant
    }
    if (Checks.usageOk(service)) {
      String fg = Checks.foregroundApp(service, FOREGROUND_WINDOW_MS);
      if (!MapsAccess.MAPS.equals(fg)) {
        retryMaps(n);
        return;
      }
      log.log(
          I18n.t(
              "Démarrage : Maps tient au premier plan", "Start-up: Maps stays in the foreground"));
    } else {
      log.log(
          I18n.t(
              "Démarrage : pas d'autorisation « Accès aux données d'utilisation », Maps non"
                  + " vérifié",
              "Start-up: no “Usage data access” permission, Maps not checked"));
    }
    backToRelay();
  }

  private void retryMaps(int n) {
    if (n < MAPS_TRIES) {
      log.log(
          I18n.t(
                  "Démarrage : Maps n'est plus au premier plan (plantage ?), nouvel essai (",
                  "Start-up: Maps left the foreground (crash?), trying again (")
              + (n + 1)
              + "/3)");
      openMapsTry(n + 1);
    } else {
      log.log(
          I18n.t(
              "Démarrage : Maps n'a pas tenu après 3 essais",
              "Start-up: Maps did not stay open after 3 tries"));
    }
  }

  private void backToRelay() {
    try {
      service.startActivity(
          new Intent(service, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      log.log(I18n.t("Démarrage : retour au relais", "Start-up: back to the relay"));
    } catch (Exception e) {
      log.log(
          I18n.t(
                  "Démarrage : retour au relais impossible (",
                  "Start-up: could not return to the relay (")
              + e.getMessage()
              + ")");
    }
  }
}

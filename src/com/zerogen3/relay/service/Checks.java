package com.zerogen3.relay.service;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import com.zerogen3.relay.NavListener;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;

/** Vérifications partagées par l'assistant de démarrage et l'écran Réglages. */
public final class Checks {
  private Checks() {}

  public static final String MODE_LOCAL = "local", MODE_RELAY = "relay";

  /** Adresse fixe conseillée sur le partage de connexion de l'iPhone (réseau 172.20.10.0/28). */
  public static final String STATIC_IP = "172.20.10.14";

  public static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("relay", Context.MODE_PRIVATE);
  }

  public static String mode(Context c) {
    return prefs(c).getString("mode", "");
  }

  public static void setMode(Context c, String m) {
    prefs(c).edit().putString("mode", m).apply();
  }

  /**
   * Option Android « Rester activé » (écran allumé tant que le téléphone est alimenté) : sans elle,
   * le guidage ne marche pas écran éteint.
   */
  public static boolean stayAwakeOk(Context c) {
    if (!stayAwakeNeeded()) {
      return true;
    }
    try {
      return android.provider.Settings.Global.getInt(
              c.getContentResolver(), android.provider.Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0)
          != 0;
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * Verrouillage par code, schéma ou empreinte : l'appli ne peut pas le lever au réveil (limite
   * d'Android).
   */
  public static boolean lockSecure(Context c) {
    android.app.KeyguardManager km =
        (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
    if (km == null) {
      return false;
    }
    return Build.VERSION.SDK_INT >= 23 ? km.isDeviceSecure() : km.isKeyguardSecure();
  }

  /**
   * Ouvre les options de développement ; si elles sont masquées, « À propos du téléphone » (7
   * appuis sur « Numéro de version »).
   */
  public static void openDevOptions(android.app.Activity a) {
    boolean dev = false;
    try {
      dev =
          android.provider.Settings.Global.getInt(
                  a.getContentResolver(),
                  android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                  0)
              != 0;
    } catch (Exception ignored) {
    }
    try {
      if (dev) {
        a.startActivity(
            new android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        return;
      }
    } catch (Exception ignored) {
    }
    android.widget.Toast.makeText(
            a,
            I18n.t(
                "Toucher 7 fois « Numéro de version » (souvent dans Infos sur le logiciel), puis"
                    + " revenir ici",
                "Tap “Build number” 7 times (often under Software information), then come back"
                    + " here"),
            android.widget.Toast.LENGTH_LONG)
        .show();
    a.startActivity(
        new android.content.Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS));
  }

  /**
   * Autorisation « Accès aux données d'utilisation » : savoir quelle appli est au premier plan
   * (vérifier que Maps a démarré).
   */
  public static boolean usageOk(Context c) {
    if (android.os.Build.VERSION.SDK_INT < 21) {
      return false;
    }
    try {
      android.app.AppOpsManager ao =
          (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
      return ao.checkOpNoThrow(
              android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
              android.os.Process.myUid(),
              c.getPackageName())
          == android.app.AppOpsManager.MODE_ALLOWED;
    } catch (Exception e) {
      return false;
    }
  }

  public static void openUsageSettings(android.app.Activity a) {
    try {
      a.startActivity(
          new android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS));
    } catch (Exception ignored) {
    }
  }

  /** Dernière appli passée au premier plan dans la fenêtre donnée (null si inconnue). */
  public static String foregroundApp(Context c, long windowMs) {
    if (android.os.Build.VERSION.SDK_INT < 22) {
      return null;
    }
    try {
      android.app.usage.UsageStatsManager um =
          (android.app.usage.UsageStatsManager) c.getSystemService("usagestats");
      long now = System.currentTimeMillis();
      android.app.usage.UsageEvents ev = um.queryEvents(now - windowMs, now);
      android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
      String last = null;
      while (ev.hasNextEvent()) {
        ev.getNextEvent(e);
        if (e.getEventType() == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
          last = e.getPackageName();
        }
      }
      return last;
    } catch (Exception e) {
      return null;
    }
  }

  /** Luminosité minimale voulue (réglage de l'appli, oui par défaut). */
  public static boolean dimWanted(Context c) {
    return prefs(c).getBoolean("dim", true);
  }

  public static void setDim(Context c, boolean v) {
    prefs(c).edit().putBoolean("dim", v).apply();
  }

  /**
   * Autorisation « Modifier les paramètres système » (nécessaire pour la luminosité à partir
   * d'Android 6).
   */
  public static boolean writeSettingsOk(Context c) {
    return android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.System.canWrite(c);
  }

  public static void openWriteSettings(android.app.Activity a) {
    if (android.os.Build.VERSION.SDK_INT >= 23) {
      a.startActivity(
          new android.content.Intent(
              android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
              android.net.Uri.parse("package:" + a.getPackageName())));
    }
  }

  /** Téléphone qui pilote le relais : iPhone (Safari) ou Android (Chrome). */
  public static final String CLIENT_IPHONE = "iphone", CLIENT_ANDROID = "android";

  public static String client(Context c) {
    return prefs(c).getString("client", CLIENT_IPHONE);
  }

  public static void setClient(Context c, String v) {
    prefs(c).edit().putString("client", v).apply();
  }

  public static boolean iphoneClient(Context c) {
    return CLIENT_IPHONE.equals(client(c));
  }

  public static boolean locationOk(Context c) {
    if (Build.VERSION.SDK_INT >= 23
        && c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
      return false;
    }
    LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
    if (lm == null) {
      return true;
    }
    return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
  }

  public static boolean notifOk(Context c) {
    String l = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
    return l != null && l.contains(new ComponentName(c, NavListener.class).flattenToString());
  }

  public static boolean overlayOk(Context c) {
    return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
  }

  public static boolean batteryOk(Context c) {
    return Build.VERSION.SDK_INT < 23
        || ((PowerManager) c.getSystemService(Context.POWER_SERVICE))
            .isIgnoringBatteryOptimizations(c.getPackageName());
  }

  public static boolean isXiaomi() {
    String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase();
    return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco");
  }

  /** Adresses IPv4 du téléphone (vide sans Wi-Fi). */
  static String ips() {
    RelayService s = RelayService.instance;
    if (s == null) {
      return "";
    }
    synchronized (s.state()) {
      return s.state().relayIps;
    }
  }

  public static boolean onIphoneHotspot() {
    for (String ip : ips().split(",\\s*")) {
      if (ip.startsWith("172.20.10.")) {
        return true;
      }
    }
    return false;
  }

  public static boolean hasStaticIp() {
    for (String ip : ips().split(",\\s*")) {
      if (ip.equals(STATIC_IP)) {
        return true;
      }
    }
    return false;
  }

  public static String firstIp() {
    for (String ip : ips().split(",\\s*")) {
      if (ip.length() > 0) {
        return ip;
      }
    }
    return "";
  }

  /** Étapes de préparation (mêmes que l'écran Réglages) : noms de celles qui manquent. */
  public static java.util.List<String> setupMissing(Context c) {
    java.util.List<String> m = new java.util.ArrayList<String>();
    boolean local = MODE_LOCAL.equals(mode(c));
    if (!locationOk(c)) {
      m.add(I18n.t("Localisation", "Location"));
    }
    if (!notifOk(c)) {
      m.add(I18n.t("Accès aux notifications", "Notification access"));
    }
    if (!overlayOk(c)) {
      m.add(I18n.t("Affichage par-dessus les apps", "Display over other apps"));
    }
    if (!batteryOk(c)) {
      m.add(I18n.t("Batterie non optimisée", "Battery not optimized"));
    }
    if (stayAwakeNeeded() && !stayAwakeOk(c)) {
      m.add(I18n.t("Écran toujours allumé", "Screen always on"));
    }
    if (!local && lockSecure(c)) {
      m.add(I18n.t("Aucun verrouillage d'écran", "No screen lock"));
    }
    if (!usageOk(c)) {
      m.add(I18n.t("Accès aux données d'utilisation", "Usage access"));
    }
    if (dimWanted(c) && !writeSettingsOk(c)) {
      m.add(I18n.t("Modifier les paramètres système", "Modify system settings"));
    }
    if (!local && firstIp().length() == 0) {
      m.add(I18n.t("Wi-Fi", "Wi-Fi"));
    }
    if (c.getSharedPreferences("relay", Context.MODE_PRIVATE).getInt("radarsCount", 0) <= 0) {
      m.add(
          I18n.t(
              "Données Radars France (jamais importées)",
              "France speed camera data (never imported)"));
    }
    return m;
  }

  public static final int SETUP_STEPS = 10;

  /**
   * Étape « Écran toujours allumé » : jusqu'à Android 13 seulement ; l'option « Rester activé »
   * n'existe plus sur le XCover 5 sous Android 14 (constaté le 16/12/2026, 0.11.1).
   */
  public static boolean stayAwakeNeeded() {
    return Build.VERSION.SDK_INT < 34;
  }

  /** Nombre d'étapes comptées dans l'installation sur ce téléphone. */
  public static int setupSteps() {
    return stayAwakeNeeded() ? SETUP_STEPS : SETUP_STEPS - 1;
  }
}

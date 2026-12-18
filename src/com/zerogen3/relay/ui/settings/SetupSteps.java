package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.SensorProbe;

/** Les 10 étapes d'installation de l'écran Réglages (mêmes que Checks.setupMissing). */
final class SetupSteps {
  private final Activity activity;
  private final boolean local;
  private final boolean iphone;

  private SetupSteps(Activity activity, boolean local, boolean iphone) {
    this.activity = activity;
    this.local = local;
    this.iphone = iphone;
  }

  static SetupStep[] all(Activity activity, boolean local, boolean iphone) {
    SetupSteps s = new SetupSteps(activity, local, iphone);
    java.util.List<SetupStep> l =
        new java.util.ArrayList<SetupStep>(
            java.util.Arrays.asList(
                s.location(), s.sensors(), s.notifications(), s.overlay(), s.battery()));
    if (Checks.stayAwakeNeeded()) {
      l.add(s.stayAwake()); // option absente sous Android 14 (0.11.1)
    }
    l.addAll(
        java.util.Arrays.asList(s.noLock(), s.usage(), s.writeSettings(), s.wifi(), s.radars()));
    return l.toArray(new SetupStep[0]);
  }

  private void open(String action) {
    activity.startActivity(new Intent(action));
  }

  private void openPackage(String action) {
    if (Build.VERSION.SDK_INT >= 23) {
      activity.startActivity(new Intent(action, Uri.parse("package:" + activity.getPackageName())));
    }
  }

  private SetupStep location() {
    return new SetupStep(
        t("Localisation", "Location"),
        t("Exigée par Android pour le Bluetooth", "Required by Android for Bluetooth")) {
      @Override
      boolean done() {
        return Checks.locationOk(activity);
      }

      @Override
      void fix() {
        if (Build.VERSION.SDK_INT >= 23
            && activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
          activity.requestPermissions(
              new String[] {
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
              },
              1);
        } else {
          open(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        }
      }
    };
  }

  private SetupStep notifications() {
    return new SetupStep(
        t("Accès aux notifications", "Notification access"),
        t("Pour lire le guidage Google Maps", "To read Google Maps guidance")) {
      @Override
      boolean done() {
        return Checks.notifOk(activity);
      }

      @Override
      void fix() {
        open("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
      }
    };
  }

  private SetupStep overlay() {
    return new SetupStep(
        t("Affichage par-dessus les apps", "Display over other apps"),
        local
            ? t(
                "Pour lancer Google Maps quand l'appli est en arrière-plan",
                "To start Google Maps while the app is in the background")
            : t(
                "Pour lancer Google Maps depuis le téléphone client",
                "To start Google Maps from the client phone")) {
      @Override
      boolean done() {
        return Checks.overlayOk(activity);
      }

      @Override
      void fix() {
        openPackage(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
      }
    };
  }

  private SetupStep battery() {
    return new SetupStep(
        t("Batterie non optimisée", "Battery not optimized"),
        t("Pour qu'Android ne coupe pas le relais", "So Android does not stop the relay")) {
      @Override
      boolean done() {
        return Checks.batteryOk(activity);
      }

      @Override
      void fix() {
        openPackage(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
      }
    };
  }

  private SetupStep stayAwake() {
    return new SetupStep(
        t("Écran toujours allumé", "Screen always on"),
        t(
            "Options de développement → « Rester activé » : sans lui, le guidage ne marche pas"
                + " écran éteint",
            "Developer options → “Stay awake”: without it, guidance does not work with the screen"
                + " off")) {
      @Override
      boolean done() {
        return Checks.stayAwakeOk(activity);
      }

      @Override
      void fix() {
        Checks.openDevOptions(activity);
      }
    };
  }

  private SetupStep noLock() {
    return new SetupStep(
        t("Aucun verrouillage d'écran", "No screen lock"),
        t(
            "Réglages → Écran de verrouillage → Aucun : avec un code, le relais ne peut pas"
                + " réveiller le téléphone pour le guidage",
            "Settings → Lock screen → None: with a PIN, the relay cannot wake the phone for"
                + " guidance")) {
      @Override
      boolean done() {
        return local || !Checks.lockSecure(activity);
      }

      @Override
      void fix() {
        try {
          open(Settings.ACTION_SECURITY_SETTINGS);
        } catch (Exception e) {
          open(Settings.ACTION_SETTINGS);
        }
      }
    };
  }

  private SetupStep usage() {
    return new SetupStep(
        t("Accès aux données d'utilisation (facultatif)", "Usage access (optional)"),
        t(
            "Pour vérifier que Google Maps a bien démarré au démarrage du téléphone (et le rouvrir"
                + " s'il plante)",
            "To check Google Maps started when the phone boots (and reopen it if it crashes)")) {
      @Override
      boolean optional() {
        return true; // hors du total depuis la 0.11.7
      }

      @Override
      boolean done() {
        return Checks.usageOk(activity);
      }

      @Override
      void fix() {
        Checks.openUsageSettings(activity);
      }
    };
  }

  private SetupStep writeSettings() {
    return new SetupStep(
        t("Modifier les paramètres système", "Modify system settings"),
        t("Pour mettre la luminosité au minimum", "To set the brightness to minimum")) {
      @Override
      boolean done() {
        return !Checks.dimWanted(activity) || Checks.writeSettingsOk(activity);
      }

      @Override
      void fix() {
        Checks.openWriteSettings(activity);
      }
    };
  }

  private SetupStep wifi() {
    return new SetupStep(
        iphone
            ? t("Wi-Fi de l'iPhone", "iPhone Wi-Fi")
            : t("Wi-Fi du téléphone client", "Client phone Wi-Fi"),
        iphone
            ? t("Partage de connexion de l'iPhone", "iPhone Personal Hotspot")
            : t("Point d'accès du téléphone client", "Client phone hotspot")) {
      @Override
      boolean done() {
        return local || Checks.firstIp().length() > 0;
      }

      @Override
      void fix() {
        open(Settings.ACTION_WIFI_SETTINGS);
      }
    };
  }

  /** Capteurs (0.10.3) : fréquence du GPS, de l'accéléromètre et du gyroscope ; refaisable. */
  private SetupStep sensors() {
    return new SetupStep(t("Capteurs", "Sensors"), SensorSteps.help()) {
      @Override
      boolean done() {
        return !SensorProbe.busy()
            && SensorProbe.last(activity).length() > 0
            && SensorProbe.gpsMaxS(activity) > 0; // plus long intervalle GPS mesuré (0.11.0)
      }

      @Override
      String detail() {
        return SensorSteps.detail(activity);
      }

      @Override
      String action() {
        return t("Mesurer", "Measure");
      }

      @Override
      void fix() {
        SensorSteps.run(activity);
      }
    };
  }

  private SetupStep radars() {
    return new SetupStep(
        t("Données Radars France", "France speed camera data"),
        t(
            "Pour les zones de danger : à récupérer (data.gouv.fr), puis à vérifier tous les 6"
                + " mois",
            "For danger zones: download them (data.gouv.fr), then check every 6 months")) {
      @Override
      boolean done() {
        RelayService s = RelayService.instance;
        return s != null && !"none".equals(s.radars().state());
      }

      @Override
      boolean warn() {
        RelayService s = RelayService.instance;
        return s != null && "old".equals(s.radars().state());
      }

      @Override
      String action() {
        return t("Récupérer", "Download");
      }

      @Override
      void fix() {
        RadarsCard.download(activity);
      }
    };
  }
}

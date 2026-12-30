package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.SensorProbe;
import com.zerogen3.relay.ui.LocationStep;

/** Les étapes d'installation de l'écran Réglages (mêmes que Checks.setupMissing). */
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
    l.addAll(java.util.Arrays.asList(s.noLock(), s.usage(), s.writeSettings(), s.wifi()));
    return l.toArray(new SetupStep[0]);
  }

  private void open(String action) {
    activity.startActivity(new Intent(action));
  }

  private void openPackage(String action) {
    activity.startActivity(new Intent(action, Uri.parse("package:" + activity.getPackageName())));
  }

  private SetupStep location() {
    return new SetupStep(t("locationLabel"), LocationStep.why()) {
      @Override
      boolean done() {
        return Checks.locationOk(activity);
      }

      @Override
      void fix() {
        LocationStep.fix(activity);
      }
    };
  }

  private SetupStep notifications() {
    return new SetupStep(t("notificationAccessLabel"), t("readGoogleMapsGuidance")) {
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
        t("displayOverOtherApps"), local ? t("startGoogleMapsWhile") : t("startGoogleMapsClient")) {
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
    return new SetupStep(t("batteryNotOptimized"), t("soAndroidDoesNotStop")) {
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
    return new SetupStep(t("screenAlways"), t("developerOptionsStayAwakeWithout")) {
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
    return new SetupStep(t("noScreenLock"), t("settingsLockScreenNone")) {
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
    return new SetupStep(t("usageAccessOptional"), t("checkGoogleMapsStarted")) {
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
    return new SetupStep(t("modifySystemSettings"), t("setBrightnessMinimum")) {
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
        iphone ? t("iphoneWiFi") : t("clientPhoneWiFi"),
        iphone ? t("iphonePersonalHotspotLabel") : t("clientPhoneHotspot")) {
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
    return new SetupStep(t("sensorsLabel"), SensorSteps.help()) {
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
        return t("measure");
      }

      @Override
      void fix() {
        SensorSteps.run(activity);
      }
    };
  }
}

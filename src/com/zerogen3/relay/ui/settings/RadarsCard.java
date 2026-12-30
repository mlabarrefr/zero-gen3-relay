package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.service.Http;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;
import java.io.InputStream;

/**
 * Zones de danger, mode autonome seulement : état des données Radars France, récupération et import
 * d'un fichier.
 */
final class RadarsCard extends Card {
  /** Demande du sélecteur de fichiers (import manuel). */
  static final int REQ_RADARS = 42;

  private final TextView radarsTxt;

  RadarsCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.withTip(a, Ui.label(a, t("dangerZonesTitle")), t("sourceFranceSpeedCamera")));
    radarsTxt = text("", 13, false, Ui.MUT);
    root.addView(radarsTxt);
    root.addView(buttons());
  }

  private LinearLayout buttons() {
    LinearLayout row = Ui.hbox(activity);
    row.addView(
        Ui.button(
            activity,
            t("downloadNow"),
            true,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                download(activity);
              }
            }),
        leftHalf());
    row.addView(
        Ui.button(
            activity,
            t("importFile"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                pick();
              }
            }),
        half());
    return row;
  }

  private void pick() {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*");
    try {
      activity.startActivityForResult(i, REQ_RADARS);
    } catch (Exception e) {
      banner(t("filePickerUnavailable"), Banner.ERR);
    }
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String rs = s.radars().state();
    SharedPreferences p = s.prefs();
    long rat = p.getLong("radarsCheckedAt", 0);
    radarsTxt.setText(
        "none".equals(rs)
            ? t("noDataImportedOptional")
            : t("lastCheck")
                + Dates.day(rat)
                + t("fileDated")
                + Dates.fromFr(p.getString("radarsFileDate", "?"))
                + " · "
                + p.getInt("radarsCount", 0)
                + " radars"
                + ("old".equals(rs) ? t("olderThan6Months") : ""));
    radarsTxt.setTextColor("old".equals(rs) ? Ui.ERR : Ui.MUT);
  }

  /** Récupération sur data.gouv.fr, résultat en bandeau. */
  static void download(final Activity a) {
    final RelayService s = RelayService.instance;
    if (s == null) {
      return;
    }
    Banner.show(a, t("downloading"), Banner.INFO);
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                show(a, s.radars().update().own());
              }
            })
        .start();
  }

  /** Fichier choisi dans le sélecteur : import (4 Mo au plus), résultat en bandeau. */
  static void importFile(final Activity a, final Uri uri) {
    final RelayService s = RelayService.instance;
    if (s == null) {
      return;
    }
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                String m;
                try {
                  InputStream in = a.getContentResolver().openInputStream(uri);
                  m = s.radars().importFile(Http.readAll(in, Http.HTTP_MAX)).own();
                } catch (Exception e) {
                  m = t("cannotRead") + e.getMessage();
                }
                show(a, m);
              }
            })
        .start();
  }

  private static void show(Activity a, String m) {
    Banner.show(a, m, Banner.toneOf(m));
  }
}

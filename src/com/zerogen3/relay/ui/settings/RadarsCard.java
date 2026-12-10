package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Http;
import com.zerogen3.relay.ui.Ui;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Zones de danger : état des données Radars France, récupération et import d'un fichier. */
final class RadarsCard extends Card {
  /** Demande du sélecteur de fichiers (import manuel). */
  static final int REQ_RADARS = 42;

  private final TextView radarsTxt;

  RadarsCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("ZONES DE DANGER", "DANGER ZONES")));
    root.addView(
        text(
            t(
                "Source : récupération des données Radars France (data.gouv.fr, Ministère de"
                    + " l'Intérieur)",
                "Source: France speed camera data (data.gouv.fr, French Ministry of the Interior)"),
            14,
            true,
            Ui.TXT));
    radarsTxt = text("", 13, false, Ui.MUT);
    root.addView(radarsTxt);
    root.addView(buttons());
    root.addView(
        text(
            t(
                "Tu restes responsable de la mise à jour : la ligne passe en rouge au-delà de 6"
                    + " mois. Les réglages des zones se font sur la page (Admin).",
                "Keeping the data up to date is your responsibility: the line turns red after 6"
                    + " months. Zone settings are on the page (Admin)."),
            12,
            false,
            Ui.MUT));
  }

  private LinearLayout buttons() {
    LinearLayout row = Ui.hbox(activity);
    row.addView(
        Ui.button(
            activity,
            t("Récupérer maintenant", "Download now"),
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
            t("Importer un fichier", "Import a file"),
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
      toast(t("Sélecteur de fichiers indisponible", "File picker unavailable"));
    }
  }

  @Override
  void update(RelayService s, Snapshot n) {
    String rs = s.radars().state();
    SharedPreferences p = s.prefs();
    long rat = p.getLong("radarsCheckedAt", 0);
    radarsTxt.setText(
        "none".equals(rs)
            ? t(
                "Jamais importées : zones radar inactives",
                "Never imported: speed camera zones inactive")
            : t("Dernière vérification : ", "Last check: ")
                + new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date(rat))
                + t(" · fichier du ", " · file dated ")
                + p.getString("radarsFileDate", "?")
                + " · "
                + p.getInt("radarsCount", 0)
                + " radars"
                + ("old".equals(rs)
                    ? t("\nPlus de 6 mois : à mettre à jour", "\nOlder than 6 months: update it")
                    : ""));
    radarsTxt.setTextColor("ok".equals(rs) ? Ui.MUT : Ui.ERR);
  }

  /** Récupération sur data.gouv.fr, résultat affiché en toast. */
  static void download(final Activity a) {
    final RelayService s = RelayService.instance;
    if (s == null) {
      return;
    }
    Toast.makeText(a, t("Récupération en cours…", "Downloading…"), Toast.LENGTH_SHORT).show();
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                show(a, s.radars().update());
              }
            })
        .start();
  }

  /** Fichier choisi dans le sélecteur : import (4 Mo au plus), résultat en toast. */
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
                  m = s.radars().importFile(Http.readAll(in, Http.HTTP_MAX));
                } catch (Exception e) {
                  m = t("Lecture impossible : ", "Cannot read: ") + tooBig(e);
                }
                show(a, m);
              }
            })
        .start();
  }

  private static String tooBig(Exception e) {
    return "trop gros".equals(e.getMessage())
        ? t("fichier trop gros", "file too large")
        : e.getMessage();
  }

  private static void show(final Activity a, final String m) {
    new Handler(Looper.getMainLooper())
        .post(
            new Runnable() {
              @Override
              public void run() {
                Toast.makeText(a, m, Toast.LENGTH_LONG).show();
              }
            });
  }
}

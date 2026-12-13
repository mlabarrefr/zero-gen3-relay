package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;

/** Journal (replié) : 15 dernières lignes, partage, copie. */
final class LogCard extends Card {
  static final int LINES = 15;

  private final LinearLayout box;
  private final TextView logView;
  private boolean open;

  LogCard(Activity a, LinearLayout col) {
    super(a, col);
    LinearLayout jh = Ui.hbox(a);
    jh.addView(text(t("Journal (dépannage)", "Log (troubleshooting)"), 16, true, Ui.TXT), half());
    final TextView chev = text("▸", 16, false, Ui.MUT);
    jh.addView(chev);
    jh.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            open = !open;
            box.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setText(open ? "▾" : "▸");
          }
        });
    root.addView(jh);
    box = Ui.vbox(a);
    box.setVisibility(View.GONE);
    box.addView(buttons());
    box.addView(
        text(
            t(
                "15 dernières lignes, la plus récente en haut. « Partager » envoie le journal"
                    + " complet (mail, messagerie…). Le journal reste en français.",
                "Last 15 lines, newest first. “Share” sends the full log (mail, messaging…). The"
                    + " log itself stays in French."),
            12,
            false,
            Ui.MUT));
    logView = text("", 11, false, Ui.MUT);
    logView.setTypeface(Typeface.MONOSPACE);
    logView.setTextIsSelectable(true);
    box.addView(logView);
    root.addView(box);
  }

  private LinearLayout buttons() {
    LinearLayout lb = Ui.hbox(activity);
    TextView share =
        Ui.button(
            activity,
            t("Partager", "Share"),
            true,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                share();
              }
            });
    TextView copy =
        Ui.button(
            activity,
            t("Copier", "Copy"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                copy();
              }
            });
    lb.addView(share, leftHalf());
    lb.addView(copy, half());
    return lb;
  }

  private void share() {
    RelayService s = service();
    if (s == null) {
      return;
    }
    Intent i = new Intent(Intent.ACTION_SEND);
    i.setType("text/plain");
    i.putExtra(Intent.EXTRA_SUBJECT, t("Journal Zero Gen3 Relay", "Zero Gen3 Relay log"));
    i.putExtra(Intent.EXTRA_TEXT, s.logText());
    activity.startActivity(Intent.createChooser(i, t("Partager le journal", "Share the log")));
  }

  private void copy() {
    RelayService s = service();
    if (s == null) {
      return;
    }
    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
    cm.setPrimaryClip(ClipData.newPlainText("Zero Gen3 Relay", s.logText()));
    banner(t("Journal copié", "Log copied"), Banner.OK);
  }

  @Override
  void update(RelayService s, Snapshot n) {
    if (!open) {
      return;
    }
    String[] ls = s.logText().split("\n");
    StringBuilder lt = new StringBuilder();
    for (int k = ls.length - 1, count = 0; k >= 0 && count < LINES; k--) {
      if (ls[k].length() > 0 && Character.isDigit(ls[k].charAt(0))) {
        lt.append(ls[k]).append('\n');
        count++;
      }
    }
    logView.setText(lt.toString());
  }
}

package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.Recovery;

/**
 * Écran de code d'accès à l'appli du relais (iPhone associé absent). S'ouvre tout seul si l'iPhone
 * se reconnecte.
 */
public class LockActivity extends Activity {
  static final String NEXT = "next";
  private final Handler h = new Handler();
  private EditText in;
  private TextView msg;
  private static int fails;

  /** Attente après 5 codes faux, doublée à chaque série (0.11.9) ; gardée si l'écran est recréé. */
  private static long blockedUntil;

  private static int series;

  private final Runnable watch =
      new Runnable() {
        public void run() {
          if (!AppLock.needed(LockActivity.this)) {
            open();
            return;
          } // iPhone revenu
          h.postDelayed(this, 2000);
        }
      };

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    Ui.apply(this);
    LinearLayout col = Ui.vbox(this);
    col.setBackgroundColor(Ui.BG);
    int p = Ui.dp(this, 24);
    col.setPadding(p, Ui.dp(this, 48), p, p);
    col.addView(Ui.text(this, I18n.t("Relais verrouillé", "Relay locked"), 22, true, Ui.TXT));
    col.addView(
        Ui.text(
            this,
            I18n.t(
                "Le téléphone associé n'est pas connecté. Saisir le code d'accès qu'il affiche"
                    + " (Réglages → Codes d'accès), ou votre code de secours. L'écran s'ouvre aussi"
                    + " tout seul dès qu'il se reconnecte.",
                "The paired phone is not connected. Enter the access code it shows"
                    + " (Settings → Access codes), or your recovery code. This screen also opens by"
                    + " itself as soon as it reconnects."),
            14,
            false,
            Ui.MUT));
    in = new EditText(this);
    in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    in.setTextSize(28);
    in.setTextColor(Ui.TXT);
    in.setGravity(Gravity.CENTER);
    in.setLetterSpacing(0.3f);
    in.setHint("••••••");
    in.setHintTextColor(Ui.MUT);
    in.setBackground(Ui.round(this, Ui.CARD, 14, Ui.LINE));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 64));
    lp.setMargins(0, Ui.dp(this, 20), 0, 0);
    col.addView(in, lp);
    col.addView(
        Ui.button(
            this,
            I18n.t("Ouvrir", "Open"),
            true,
            new View.OnClickListener() {
              public void onClick(View v) {
                tryCode();
              }
            }));
    msg = Ui.text(this, "", 14, true, Ui.ERR);
    col.addView(msg);
    col.addView(
        Ui.text(
            this,
            I18n.t(
                "Téléphone associé et code de secours perdus : Réglages Android → Applications"
                    + " → Zero Gen3 Relay → Stockage → Effacer les données, puis refaire la"
                    + " configuration.",
                "Paired phone and recovery code lost: Android Settings → Apps → Zero Gen3 Relay"
                    + " → Storage → Clear data, then set the relay up again."),
            12,
            false,
            Ui.MUT));
    setContentView(col);
  }

  private void tryCode() {
    long now = SystemClock.elapsedRealtime();
    if (now < blockedUntil) {
      msg.setText(
          I18n.t("Trop d'essais : attendre ", "Too many attempts: wait ")
              + ((blockedUntil - now + 999) / 1000)
              + " s");
      return;
    }
    String got = in.getText().toString().trim();
    String want = new Access(RelayService.prefsStore(this)).lockCode();
    boolean rescue = Recovery.check(RelayService.prefsStore(this), got);
    if (rescue || want != null && want.equals(got)) {
      fails = 0;
      series = 0;
      AppLock.unlock();
      logRescue(rescue);
      open();
      return;
    }
    in.setText("");
    if (++fails >= 5) {
      long wait = 30000L << Math.min(series++, 16);
      blockedUntil = now + wait;
      fails = 0;
      msg.setText(
          I18n.t(
              "Code faux. Trop d'essais : attendre " + wait / 1000 + " s",
              "Wrong code. Too many attempts: wait " + wait / 1000 + " s"));
    } else {
      msg.setText(I18n.t("Code faux", "Wrong code"));
    }
    RelayService s = RelayService.instance;
    if (s != null) {
      s.log(I18n.t("Appli du relais : code d'accès faux", "Relay app: wrong access code"));
    }
  }

  private static void logRescue(boolean rescue) {
    RelayService s = RelayService.instance;
    if (s != null && rescue) {
      s.log(
          I18n.t(
              "Appli du relais ouverte avec le code de secours",
              "Relay app opened with the recovery code"));
    }
  }

  private void open() {
    String n = getIntent().getStringExtra(NEXT);
    try {
      startActivity(new Intent(this, Class.forName(n != null ? n : MainActivity.class.getName())));
    } catch (Exception e) {
      startActivity(new Intent(this, MainActivity.class));
    }
    finish();
    overridePendingTransition(0, 0);
  }

  @Override
  protected void onResume() {
    super.onResume();
    h.post(watch);
  }

  @Override
  protected void onPause() {
    super.onPause();
    h.removeCallbacks(watch);
  }
}

package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.Window;
import com.zerogen3.relay.RelayService;

/**
 * Base des écrans de l'appli du relais (0.11.10, une seule logique) : sans barre de titre, thème
 * appliqué, service démarré ; à l'affichage, écran de code si l'appli est verrouillée, sinon
 * rafraîchissement périodique (tick) arrêté quand l'écran est masqué.
 */
public abstract class RelayActivity extends Activity {
  protected final Handler handler = new Handler();

  private final Runnable loop =
      new Runnable() {
        @Override
        public void run() {
          long next = tick();
          if (next > 0) {
            handler.postDelayed(this, next);
          }
        }
      };

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    Ui.apply(this);
    startService(new Intent(this, RelayService.class));
  }

  /** Rafraîchissement : délai avant le suivant (ms), 0 pour s'arrêter. */
  protected long tick() {
    return 0;
  }

  /** Écran affiché et déverrouillé. */
  protected void shown() {
    // rien par défaut
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (AppLock.guard(this)) {
      return; // téléphone associé absent : code d'accès
    }
    handler.post(loop);
    shown();
  }

  @Override
  protected void onPause() {
    handler.removeCallbacks(loop);
    super.onPause();
  }
}

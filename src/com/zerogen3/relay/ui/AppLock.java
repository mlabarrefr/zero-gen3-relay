package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Access;

/**
 * Accès à l'appli du relais (protection en cas de vol) : libre si l'iPhone associé a fait une
 * requête valide depuis moins de 60 s, ou si aucun téléphone n'est associé (première installation)
 * ; sinon le code affiché sur l'iPhone (Réglages → Codes d'accès) est demandé. Après saisie,
 * l'appli reste ouverte tant qu'on s'en sert (2 min sans écran de l'appli → nouveau verrouillage).
 * Le relais (Bluetooth, guidage, réveil, journaux) tourne sans le code.
 */
final class AppLock {
  static final long SEEN_MS = 60000, IDLE_MS = 120000;
  private static long unlockedUntil; // horloge depuis le démarrage du téléphone

  static boolean needed(Activity a) {
    if (SystemClock.elapsedRealtime() < unlockedUntil) {
      return false;
    }
    Access acc = new Access(RelayService.prefsStore(a));
    if (!acc.paired()) {
      return false;
    }
    RelayService s = RelayService.instance;
    long seen = s != null ? s.pairedLastSeen() : 0;
    return seen == 0 || System.currentTimeMillis() - seen > SEEN_MS;
  }

  /** À appeler dans onResume : true si l'écran a été remplacé par l'écran de code. */
  static boolean guard(Activity a) {
    if (!needed(a)) {
      touch();
      return false;
    }
    Intent i =
        new Intent(a, LockActivity.class).putExtra(LockActivity.NEXT, a.getClass().getName());
    a.startActivity(i);
    a.finish();
    a.overridePendingTransition(0, 0);
    return true;
  }

  /** L'appli est utilisée : prolonge l'ouverture. */
  static void touch() {
    if (unlockedUntil > 0) {
      unlockedUntil = Math.max(unlockedUntil, SystemClock.elapsedRealtime() + IDLE_MS);
    }
  }

  static void unlock() {
    unlockedUntil = SystemClock.elapsedRealtime() + IDLE_MS;
  }
}

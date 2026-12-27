package com.zerogen3.relay.service;

/** Copie externe (0.12.2) : quand la faire, où elle est acceptée. */
public class CopyTest {
  static int bad = 0;

  static void ok(boolean c, String m) {
    System.out.println((c ? "OK " : "KO ") + m);
    if (!c) bad++;
  }

  public static void main(String[] a) {
    long h = 3600000L, now = 1766900000000L;
    long[] none = {0, 0};
    ok(ExternalCopy.due(now, 0, none, false), "première copie tout de suite");
    ok(!ExternalCopy.due(now, now - 5 * h, none, true), "nouveau trajet le même jour : attendre");
    ok(ExternalCopy.due(now, now - 25 * h, none, true), "nouveau trajet, copie d'hier : copier");
    ok(!ExternalCopy.due(now, now - 25 * h, none, false), "rien de nouveau : pas d'envoi");
    ok(ExternalCopy.due(now, now - 169 * h, none, false), "rien de nouveau depuis une semaine : copier");
    ok(!ExternalCopy.due(now, now - 25 * h, new long[] {now - h / 4, now - h / 4}, true), "échec il y a 15 min : attendre");
    ok(ExternalCopy.due(now, now - 5 * h, new long[] {now - h, now - h}, false), "échec il y a 1 h : nouvel essai");
    ok(!ExternalCopy.due(now, 0, new long[] {now - 9 * h, now - 5 * h}, true), "échecs depuis 9 h : toutes les 6 h");
    ok(ExternalCopy.due(now, 0, new long[] {now - 9 * h, now - 6 * h}, true), "6 h plus tard : nouvel essai");
    ok(ExternalCopy.onPhone("com.android.externalstorage.documents"), "carte SD refusée");
    ok(ExternalCopy.onPhone("com.android.providers.downloads.documents"), "Téléchargements refusé");
    ok(!ExternalCopy.onPhone("com.google.android.apps.docs.storage"), "Google Drive accepté");
    System.out.println(bad + " ÉCHEC");
  }
}

package com.zerogen3.relay;

import java.util.List;

/**
 * Accès public à NavListener (lecture des notifications Maps), dont le code reste inchangé : ses
 * membres sont visibles dans ce paquet seulement.
 */
public final class MapsAccess {
  /** Paquet Android de Google Maps. */
  public static final String MAPS = NavListener.MAPS;

  private MapsAccess() {}

  /** Accès aux notifications connecté. */
  public static boolean listening() {
    return NavListener.instance != null;
  }

  /** Une notification de guidage Maps est affichée. */
  public static boolean mapsGuiding() {
    NavListener l = NavListener.instance;
    return l != null && l.mapsNav() != null;
  }

  /** Appuie sur « Quitter la navigation » ; résultat de NavListener, « no_listener » sans accès. */
  public static String quitMaps() {
    NavListener l = NavListener.instance;
    return l == null ? "no_listener" : l.quitMaps();
  }

  /** Contenu brut des notifications Maps (diagnostic), null sans accès. */
  public static List<String> capture() {
    NavListener l = NavListener.instance;
    return l == null ? null : l.capture();
  }
}

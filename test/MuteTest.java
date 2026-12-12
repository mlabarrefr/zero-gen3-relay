package com.zerogen3.relay.ble;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Moto muette (0.9.31) : une réponse à la trame de guidage compte comme un crédit rendu. */
public class MuteTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static void set(Object o, String f, Object v) throws Exception { Field x = ZeroBle.class.getDeclaredField(f); x.setAccessible(true); x.set(o, v); }
  static Object get(Object o, String f) throws Exception { Field x = ZeroBle.class.getDeclaredField(f); x.setAccessible(true); return x.get(o); }

  public static void main(String[] a) throws Exception {
    Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true);
    sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
    ZeroBle b = (ZeroBle) u.allocateInstance(ZeroBle.class);
    final List<String> log = new ArrayList<String>();
    Object l = Proxy.newProxyInstance(MuteTest.class.getClassLoader(), new Class<?>[] {ZeroBle.Listener.class},
        (p, m, x) -> { if (m.getName().equals("onLog")) log.add((String) x[0]); return null; });
    set(b, "l", l); set(b, "ready", true);
    Class<?> k = Class.forName("com.zerogen3.relay.ble.ZeroBle$1");   // navCreditCheck (1re classe anonyme)
    java.lang.reflect.Constructor<?> c = k.getDeclaredConstructors()[0]; c.setAccessible(true);
    Runnable check = (Runnable) c.newInstance(b);
    // trame 1 : réponse de la moto, pas de crédit
    set(b, "navCreditSeen", false); set(b, "navAwaiting", true);
    b.navReplied(2);
    check.run();
    // trame 2 : réponse, pas de crédit
    set(b, "navCreditSeen", false); set(b, "navAwaiting", true);
    b.navReplied(2);
    check.run();
    t("2 trames avec réponse sans crédit : pas d'alerte " + log, log.isEmpty() && (Integer) get(b, "navCreditMisses") == 0);
    t("aucune trame comptée sans crédit", (Integer) get(b, "statNavNoCredit") == 0);
    // trame 3 : ni crédit ni réponse → un manque (l'alerte vient au 2e)
    set(b, "navCreditSeen", false);
    check.run();
    t("trame sans crédit ni réponse : 1 manque, pas encore d'alerte", (Integer) get(b, "navCreditMisses") == 1 && log.isEmpty());
    // trame 4 : réponse → compteur remis à zéro
    set(b, "navCreditSeen", false); set(b, "navAwaiting", true);
    b.navReplied(2);
    check.run();
    t("réponse suivante : manques remis à zéro", (Integer) get(b, "navCreditMisses") == 0);
    set(b, "measure", true); set(b, "navCreditSeen", false); check.run();
    t("mesure : « ni crédit ni réponse » au journal " + log, log.size() == 1 && log.get(0).startsWith("Mesure : ni crédit ni réponse 5 s"));
    System.out.println("MuteTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}

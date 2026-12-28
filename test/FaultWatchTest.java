import com.zerogen3.relay.model.FaultWatch;

/** Lecture automatique des codes défaut (0.12.3) : rythme, arrêt sans réponse, codes nouveaux. */
public class FaultWatchTest {
  static int bad = 0;

  static void ok(boolean c, String m) {
    System.out.println((c ? "OK " : "KO ") + m);
    if (!c) bad++;
  }

  public static void main(String[] a) {
    FaultWatch w = new FaultWatch();
    long s = 1000, t = 100 * s;
    ok(!w.due(true, true, t), "à la connexion : attendre");
    ok(!w.due(true, true, t + 29 * s), "29 s : attendre");
    ok(w.due(true, true, t + 30 * s), "30 s : lire");
    ok(!w.due(true, true, t + 35 * s), "juste après : attendre");
    ok(w.due(true, true, t + 330 * s), "5 min plus tard : lire");
    w.stop();
    ok(!w.due(true, true, t + 999 * s), "sans réponse : plus d'essai");
    ok(!w.due(false, true, t + 1000 * s), "moto déconnectée : rien");
    ok(!w.due(true, true, t + 1005 * s) && w.due(true, true, t + 1035 * s), "reconnexion : reprise");
    FaultWatch n = new FaultWatch();
    ok(!n.due(true, false, t) && !n.due(true, false, t + 999 * s), "jamais répondu : rien");
    ok("41".equals(FaultWatch.fresh("25,41", "25")), "un nouveau code");
    ok("".equals(FaultWatch.fresh("", "25")) && "".equals(FaultWatch.fresh("8", "8")), "rien de nouveau");
    ok("".equals(FaultWatch.stillThere("25", "")), "code disparu : oublié");
    ok("25".equals(FaultWatch.fresh("25", FaultWatch.stillThere("25", ""))), "code revenu : signalé");
    ok("25".equals(FaultWatch.stillThere("25,8", "25,41")), "code consulté encore présent");
    System.out.println(bad + " ÉCHEC");
  }
}

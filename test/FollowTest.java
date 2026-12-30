import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import com.zerogen3.relay.service.AutoStop;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.ui.I18n;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Réglages du téléphone associé suivis par le relais (0.12.4) : langue, distance, arrêt du guidage. */
public class FollowTest {
  static int bad = 0;
  static final Map<String, Object> P = new HashMap<String, Object>();

  static void ok(boolean c, String m) {
    System.out.println((c ? "OK " : "KO ") + m);
    if (!c) bad++;
  }

  static class Ctx extends ContextWrapper {
    Ctx() { super(null); }
    @Override public SharedPreferences getSharedPreferences(String n, int mode) { return prefs(); }
  }

  static SharedPreferences prefs() {
    final Object[] ed = new Object[1];
    ed[0] = Proxy.newProxyInstance(FollowTest.class.getClassLoader(), new Class<?>[] {SharedPreferences.Editor.class}, (px, m, a) -> {
      if (m.getName().startsWith("put")) P.put((String) a[0], a[1]);
      return m.getReturnType() == SharedPreferences.Editor.class ? ed[0] : null;
    });
    return (SharedPreferences) Proxy.newProxyInstance(FollowTest.class.getClassLoader(), new Class<?>[] {SharedPreferences.class}, (px, m, a) ->
        m.getName().equals("edit") ? ed[0] : P.containsKey(a[0]) ? P.get(a[0]) : a[1]);
  }

  public static void main(String[] a) throws Exception {
    Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true);
    Context c = (Context) ((sun.misc.Unsafe) uf.get(null)).allocateInstance(Ctx.class);
    P.put("lang", "fr"); P.put("mode", "relay"); I18n.load(c);
    ok("fr".equals(Lang.now()) && !I18n.mph, "départ : français, km");
    ok(!I18n.follow(c, "lang", "fr") && !I18n.follow(c, "unit", "kmh"), "même choix : rien ne change");
    ok(I18n.follow(c, "lang", "en") && "en".equals(Lang.now()) && "en".equals(P.get("lang")), "anglais : suivi et gardé");
    ok(I18n.follow(c, "unit", "mph") && I18n.mph && "mph".equals(P.get("unit")), "miles : suivi et gardé");
    ok(!I18n.follow(c, "lang", null) && !I18n.follow(c, "lang", "de") && !I18n.follow(c, "unit", "x") && "en".equals(Lang.now()) && I18n.mph, "absent ou inconnu : ignoré");
    ok(I18n.follow(c, "lang", "fr") && "fr".equals(Lang.now()), "retour au français");
    P.put("theme", "dark");
    ok("auto".equals(I18n.theme(c)), "relais : thème du téléphone, ancien choix ignoré");
    P.put("mode", Checks.MODE_LOCAL);
    ok("dark".equals(I18n.theme(c)), "autonome : thème choisi dans l'appli");
    List<String> log = new ArrayList<String>();
    AutoStop.setDelay(c, 30, log::add);
    ok(Integer.valueOf(30).equals(P.get("autoStopSec")) && log.size() == 1 && log.get(0).endsWith("délai 30 s"), "arrêt automatique : 30 s, noté");
    AutoStop.setDelay(c, 30, log::add); AutoStop.setDelay(c, 7, log::add); AutoStop.setDelay(c, 0, log::add);
    ok(Integer.valueOf(30).equals(P.get("autoStopSec")) && log.size() == 1, "même délai ou délai non proposé : ignoré");
    System.out.println(bad + " ÉCHEC");
  }
}

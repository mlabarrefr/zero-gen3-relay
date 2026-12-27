import com.zerogen3.relay.model.*;
import com.zerogen3.relay.ui.I18n;
import java.util.*;

/** Monnaie et prix non renseignés (0.11.15). */
public class CurrencyTest {
  static int ko = 0;
  static void ck(String n, boolean v) { System.out.println((v ? "OK  " : "ÉCHEC ") + n); if (!v) ko++; }
  static Access.Store mem() {
    final Map<String, String> m = new HashMap<String, String>();
    return new Access.Store() {
      public String get(String k) { return m.get(k); }
      public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); }
    };
  }
  static ChargeLog.Last charge(Tariff t) {
    ChargeLog c = new ChargeLog(mem()); long at = 1766700000000L; TimeZone z = TimeZone.getTimeZone("Europe/Paris");
    for (int i = 0; i <= 360; i++) c.update(true, true, 50 + i / 36, at + i * 10000L, 3000, t, z);
    c.update(true, false, 60, at + 3610000L, 0, t, z); c.update(false, false, 60, at + 3620000L, 0, t, z);
    return c.last();
  }
  public static void main(String[] a) {
    Access.Store s = mem();
    Tariff t = Tariff.load(s);
    ck("défaut : euro, prix proposés", t.toJson().contains("\"cur\":\"EUR\"") && t.priced() && t.describe().equals("Base 0.2001"));
    s.put("tariff", "hphc|0.2001|0.2142|0.1589|1380|420|-1|-1|0.0|14.4");
    t = Tariff.load(s);
    ck("ancien réglage sans monnaie : euro, HP/HC gardés", t.hphc && t.capKwh == 14.4 && t.toJson().contains("\"cur\":\"EUR\"") && t.describe().equals("HP 0.2142 HC 0.1589 (23:00-07:00)"));
    t = new Tariff(); t.setCurrency("GBP"); t.base = 0.25; t.lossPct = 5; t.save(s); t = Tariff.load(s);
    ck("livre enregistrée et relue", t.describe().equals("Base 0.2500 +5.0% GBP") && Tariff.currencyOf(t.describe()).equals("GBP"));
    ck("ancienne charge : euro", Tariff.currencyOf("HP 0.2142 HC 0.1589 (23:00-07:00)").equals("EUR") && Tariff.currencyOf("").equals("EUR"));
    ChargeLog.Last l = charge(t);
    ck("coût en livres : " + l.cost + " " + l.tariff, Math.abs(l.cost - 3 * 0.25 * 1.05) < 0.01 && l.tariff.endsWith("GBP"));
    t.base = Tariff.UNSET; t.save(s); t = Tariff.load(s);
    l = charge(t);
    ck("sans prix : énergie mesurée, pas de coût", !t.priced() && l.cost == 0 && l.tariff.isEmpty() && Math.abs(l.kwhHp - 3) < 0.05);
    t.hphc = true; t.hp = 0.3; t.hc = Tariff.UNSET;
    ck("HP sans HC : prix incomplets", !t.priced());
    boolean no = false; try { t.setCurrency("XXX"); } catch (IllegalArgumentException e) { no = true; }
    ck("monnaie inconnue refusée", no);
    Journal j = new Journal(mem()); j.addCharge(1, 10, 60, 60, true, 1, 2, 0.75, true, "Base 0.2500 GBP", Journal.ChargeExtra.NONE);
    ck("journal : monnaie relue", Tariff.currencyOf(j.charges().get(0).tariff).equals("GBP"));
    if (ko > 0) { System.out.println("CurrencyTest : " + ko + " ÉCHEC"); System.exit(1); }
    System.out.println("CurrencyTest : OK");
  }
}

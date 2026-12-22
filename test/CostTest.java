import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.ChargeLog;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.Tariff;
import java.util.*;
public class CostTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  public static void main(String[] a){
    TimeZone tz = TimeZone.getTimeZone("Europe/Paris");
    final Map<String,String> m = new HashMap<String,String>();
    Access.Store st = new Access.Store(){ public String get(String k){return m.get(k);} public void put(String k,String v){ if(v==null) m.remove(k); else m.put(k,v);} };
    Tariff tf = new Tariff(); tf.hphc = true; tf.r1s = 23*60; tf.r1e = 7*60; tf.r2s = 12*60; tf.r2e = 15*60;
    Calendar c = Calendar.getInstance(tz); c.set(2026, 11, 8, 22, 0, 0); c.set(Calendar.MILLISECOND, 0); long t22 = c.getTimeInMillis();
    t("22:00 HP", !tf.isHc(t22, tz)); t("23:30 HC", tf.isHc(t22 + 90*60000L, tz)); t("06:59 HC", tf.isHc(t22 + 539*60000L, tz)); t("07:00 HP", !tf.isHc(t22 + 540*60000L, tz));
    t("13:00 HC (2e plage)", tf.isHc(t22 + 15*3600000L, tz));
    tf.save(st); Tariff t2 = Tariff.load(st); t("sauvegarde", t2.hphc && t2.r2s == 720 && t2.hp == 0.2142);
    // charge : 3 kW de 22:00 à 00:00 (1 h HP + 1 h HC), relevés toutes les 5 s, 40 → 72 %
    ChargeLog cl = new ChargeLog(st);
    cl.update(false,false,40,t22-60000, 0, tf, tz);
    long now = t22; cl.update(true,true,40,now,3000,tf,tz);
    for (int i=1;i<=1440;i++){ now = t22 + i*5000L; cl.update(true,true,40 + i*32/1440,now,3000,tf,tz); }
    cl.update(true,false,72,now+5000,0,tf,tz); cl.update(false,false,72,now+60000,0,tf,tz);
    ChargeLog.Last l = cl.last();
    System.out.printf(Locale.ROOT, "HP %.3f kWh, HC %.3f kWh, coût %.4f €, %s%n", l.kwhHp, l.kwhHc, l.cost, l.tariff);
    t("3 kWh HP", Math.abs(l.kwhHp-3.0)<0.01); t("3 kWh HC", Math.abs(l.kwhHc-3.0)<0.01);
    t("coût 3×0,2142 + 3×0,1589 = 1,1193 €", Math.abs(l.cost-1.1193)<0.001); t("mesure complète", l.complete);
    // trou de 2 min : mesure incomplète
    m.remove("cl.last"); cl.update(false,false,50,t22,0,tf,tz); cl.update(true,true,50,t22+1000,2000,tf,tz); cl.update(true,true,55,t22+6000,2000,tf,tz);
    cl.update(true,true,60,t22+126000,2000,tf,tz); cl.update(false,false,60,t22+130000,0,tf,tz);
    t("trou > 30 s : incomplète", !cl.last().complete);
    // pertes 10 % en prix unique
    m.clear(); Tariff b = new Tariff(); b.lossPct = 10; cl = new ChargeLog(st); cl.update(true,true,20,0,1000,b,tz);
    for (int i=1;i<=720;i++) cl.update(true,true,20,i*5000L,1000,b,tz);  // 1 h à 1 kW
    cl.update(false,false,30,3605000,0,b,tz); l = cl.last();
    t("prix unique + 10 % : 1 kWh → 0,2201 €", Math.abs(l.kwhHp-1.0)<0.01 && Math.abs(l.cost-0.22011)<0.0005);
    // capacité mesurée et Wh/km
    Journal j = new Journal(st); j.setCapacityDefault(14.4);
    t("capacité par défaut", j.capacityUsed()==14.4);
    j.addCharge(1,30,70,200,true,2.8,2.8,1.0,true,"x",Journal.ChargeExtra.NONE);   // 5,6 kWh pour 40 % → 14 kWh
    j.addCharge(2,50,60,30,true,1.5,0,0.3,true,"x",Journal.ChargeExtra.NONE);      // 10 % : exclue
    int[] n=new int[1]; double cap=j.capacity(n); t("capacité 14,0 kWh sur 1 charge", Math.abs(cap-14.0)<1e-9 && n[0]==1);
    j.power(true,0); j.bike(false,80,100.0,1000); j.bike(false,70,120.0,600000); j.power(false,601000);
    t("Wh/km = 10 % × 14 kWh / 20 km = 70", j.trips().get(0).whKm==70);
    System.out.println("CostTest : " + ok + " OK, " + ko + " échec(s)"); if (ko>0) System.exit(1);
  }
}

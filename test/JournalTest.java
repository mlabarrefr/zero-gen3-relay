import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.Journal;
import java.util.*;
public class JournalTest {
  static int ok=0, ko=0; static void t(String n, boolean c){ if(c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  public static void main(String[] a){
    final Map<String,String> m = new HashMap<String,String>();
    Access.Store st = new Access.Store(){ public String get(String k){return m.get(k);} public void put(String k,String v){ if(v==null) m.remove(k); else m.put(k,v);} };
    Journal j = new Journal(st); long M=60000;
    // trajet complet : 20 km, 80 → 64 %
    j.power(true, 0); j.bike(false, 80, 1000.0, 10000); j.temp(8); j.bike(false, 72, 1010.0, 20*M); j.temp(10); j.bike(false, 64, 1020.0, 40*M); j.power(false, 40*M + 5000);
    List<Journal.Trip> tr = j.trips(); Journal.Trip x = tr.get(0);
    t("1 trajet", tr.size()==1);
    t("20 km 80→64, 40 min, 9 °C, complet", x.km==20.0 && x.from==80 && x.to==64 && x.min==40 && x.tempC==9.0 && x.ok);
    t("vitesse moyenne 30 km/h", Math.abs(x.kmh()-30)<0.01);
    int[] n = new int[1]; t("1,25 km/% sur 1 trajet", Math.abs(j.kmPerPct(n)-1.25)<1e-9 && n[0]==1);
    // contact mis sans rouler : rien
    j.power(true, 50*M); j.bike(false, 64, 1020.0, 50*M+1000); j.power(false, 51*M); t("sans rouler : ignoré", j.trips().size()==1);
    // court trajet : gardé, exclu de la moyenne
    j.power(true, 60*M); j.bike(false, 64, 1020.0, 60*M+1000); j.bike(false, 62, 1023.0, 70*M); j.power(false, 70*M+1000);
    t("court trajet gardé", j.trips().size()==2 && !j.trips().get(1).usable()); j.kmPerPct(n); t("court exclu de la moyenne", n[0]==1);
    // relais connecté en retard (3 min) : incomplet
    j.power(true, 100*M); j.bike(false, 90, 2000.0, 103*M); j.bike(false, 70, 2030.0, 130*M); j.power(false, 130*M+1000);
    t("retard : incomplet", !j.trips().get(2).ok); j.kmPerPct(n); t("incomplet exclu", n[0]==1);
    // perte des données avant la fin : incomplet
    j.power(true, 200*M); j.bike(false, 90, 3000.0, 200*M+1000); j.bike(false, 80, 3010.0, 210*M); j.power(false, 215*M);
    t("fin sans données : incomplet", !j.trips().get(3).ok);
    // charge au contact : pas de trajet, puis départ après débranchement du chargeur
    j.power(true, 300*M); j.bike(true, 50, 4000.0, 300*M+1000); t("en charge : pas de trajet", !j.tripActive());
    j.bike(false, 90, 4000.0, 400*M); j.bike(false, 80, 4012.0, 420*M); j.power(false, 420*M+1000);
    t("trajet après débranchement du chargeur", j.trips().size()==5 && j.trips().get(4).ok && j.trips().get(4).km==12.0);
    j.kmPerPct(n); t("2 trajets retenus", n[0]==2);
    // charges
    j.addCharge(1000, 32, 78, 245, true); j.addCharge(2000, 40, 85, 0, false);
    t("2 charges", j.charges().size()==2 && j.charges().get(0).durMin==245 && !j.charges().get(1).exact);
    for (int i=0;i<2010;i++) j.addCharge(3000+i, 10, 20, 5, true);
    t("2 000 charges au plus", j.charges().size()==2000 && j.charges().get(1999).at==5009);
    j.clear("charges"); t("effacement charges", j.charges().isEmpty() && j.trips().size()==5);
    System.out.println("JournalTest : " + ok + " OK, " + ko + " échec(s)"); if (ko>0) System.exit(1);
  }
}

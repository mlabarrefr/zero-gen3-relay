import com.zerogen3.relay.model.RateStats;
import com.zerogen3.relay.model.SensorReport;

/** Étape « Capteurs » (0.10.3) : fréquences et textes. */
public class SensorReportTest {
  private static int fails = 0;

  private static void eq(String what, Object got, Object want) {
    boolean ok = want.equals(got);
    System.out.println((ok ? "OK   " : "FAIL ") + what + " : " + got);
    if (!ok) {
      fails++;
    }
  }

  public static void main(String[] a) {
    RateStats r = new RateStats();
    for (int i = 0; i <= 10; i++) {
      r.add(i * 1000000000L + (i % 2 == 0 ? 0 : 10000000L));
    }
    eq("GPS 11 positions en 10 s : 1,0 Hz", RateStats.hzText(r.hz(), false), "1,0 Hz");
    eq("intervalle min", RateStats.secText(r.minS(), false), "0,99");
    eq("intervalle max", RateStats.secText(r.maxS(), false), "1,01");
    RateStats dup = new RateStats();
    dup.add(5);
    dup.add(5);
    eq("horodatage répété ignoré", dup.count(), 1);
    eq("moins de 2 mesures : 0 Hz", dup.hz(), 0.0);
    SensorReport rep = new SensorReport();
    for (int i = 0; i <= 10; i++) {
      rep.gps.add(i * 1000000000L);
    }
    for (int i = 0; i <= 1000; i++) {
      rep.accel.add(i * 5000000L);
    }
    rep.gpsSeconds = 10;
    rep.accSum = 40;
    rep.accN = 10;
    rep.sats = 18;
    rep.accelMax = 400;
    rep.gyroMax = -1;
    eq("texte court", rep.brief(false), "GPS 1,0 Hz · accéléromètre 200 Hz · gyroscope absent");
    eq(
        "texte journal",
        rep.full(false),
        "GPS 1,0 Hz (11 positions en 10 s, intervalle 1,00 à 1,00 s), précision 4 m, 18 satellites"
            + " · accéléromètre 200 Hz (annoncé 400 Hz max) · gyroscope absent");
    eq("texte anglais", rep.brief(true), "GPS 1.0 Hz · accelerometer 200 Hz · gyroscope absent");
    System.out.println(fails == 0 ? "SensorReportTest : tout OK" : "SensorReportTest : " + fails + " échec(s)");
    if (fails > 0) {
      System.exit(1);
    }
  }
}

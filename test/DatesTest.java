import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.model.Translated;
import java.util.Calendar;
import java.util.Locale;

/** Formats de date fr / UK / US (0.10.1). */
public class DatesTest {
  private static int fails = 0;

  private static void eq(String what, Object got, Object want) {
    boolean ok = want.equals(got);
    System.out.println((ok ? "OK   " : "FAIL ") + what + " : " + got);
    if (!ok) {
      fails++;
    }
  }

  private static void use(String lang, Locale phone) {
    Lang.use(lang, phone);
    Dates.use(phone);
  }

  public static void main(String[] a) {
    Calendar c = Calendar.getInstance();
    c.clear();
    c.set(2026, Calendar.DECEMBER, 13, 14, 20);
    final long t = c.getTimeInMillis();
    use("fr", Locale.US);
    eq("fr jour", Dates.day(t), "13/12/2026");
    eq("fr jour+heure", Dates.dayTime(t), "13/12/2026 à 14:20");
    eq("fr mois", Dates.month(t), "décembre 2026");
    eq("fr radars", Dates.fromFr("30/12/2025"), "30/12/2025");
    use("en", Locale.FRANCE);
    eq("uk jour", Dates.day(t), "13/12/2026");
    eq("uk jour+heure", Dates.dayTime(t), "13/12/2026 at 14:20");
    eq("uk mois", Dates.month(t), "December 2026");
    use("en", Locale.US);
    eq("us jour", Dates.day(t), "12/13/2026");
    eq("us jour+heure", Dates.dayTime(t), "12/13/2026 at 2:20 PM");
    eq("us mois", Dates.month(t), "December 2026");
    eq("us radars", Dates.fromFr("30/12/2025"), "12/30/2025");
    eq("texte non date", Dates.fromFr("?"), "?");
    use("en", Locale.UK);
    eq("uk jour, tél. en-GB", Dates.day(t), "13/12/2026");
    use("fr", Locale.FRANCE);
    eq("deux langues, chacune son « à »", Translated.key("x").in("fr") + Translated.of(new Translated.Text() { public String get() { return Dates.dayTime(t); } }).in("en"), "x13/12/2026 at 14:20");
    System.out.println(fails == 0 ? "DatesTest : tout OK" : "DatesTest : " + fails + " échec(s)");
    if (fails > 0) {
      System.exit(1);
    }
  }
}

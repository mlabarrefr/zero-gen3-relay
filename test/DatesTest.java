import com.zerogen3.relay.model.Dates;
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

  public static void main(String[] a) {
    Calendar c = Calendar.getInstance();
    c.clear();
    c.set(2026, Calendar.DECEMBER, 13, 14, 20);
    long t = c.getTimeInMillis();
    eq("style fr", Dates.styleOf(false, Locale.US), Dates.FR);
    eq("style en + tél. fr = UK", Dates.styleOf(true, Locale.FRANCE), Dates.UK);
    eq("style en + tél. en-GB", Dates.styleOf(true, Locale.UK), Dates.UK);
    eq("style en + tél. en-US", Dates.styleOf(true, Locale.US), Dates.US);
    Dates.use(Dates.FR);
    eq("fr jour", Dates.day(t), "13/12/2026");
    eq("fr jour+heure", Dates.dayTime(t), "13/12/2026 à 14:20");
    eq("fr mois", Dates.month(t), "décembre 2026");
    eq("fr radars", Dates.fromFr("30/12/2025"), "30/12/2025");
    Dates.use(Dates.UK);
    eq("uk jour", Dates.day(t), "13/12/2026");
    eq("uk jour+heure", Dates.dayTime(t), "13/12/2026 at 14:20");
    eq("uk mois", Dates.month(t), "December 2026");
    Dates.use(Dates.US);
    eq("us jour", Dates.day(t), "12/13/2026");
    eq("us jour+heure", Dates.dayTime(t), "12/13/2026 at 2:20 PM");
    eq("us mois", Dates.month(t), "December 2026");
    eq("us radars", Dates.fromFr("30/12/2025"), "12/30/2025");
    eq("texte non date", Dates.fromFr("?"), "?");
    Dates.use(Dates.FR);
    System.out.println(fails == 0 ? "DatesTest : tout OK" : "DatesTest : " + fails + " échec(s)");
    if (fails > 0) {
      System.exit(1);
    }
  }
}

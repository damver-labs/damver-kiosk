package nl.damver.kiosk;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Alle instellingen op een plek; het scherm op de tablet en de beheerpagina worden hieruit opgebouwd. */
final class Inst {
  static final class Veld {
    final String groep, sleutel, soort, naam, uitleg; final Object basis; final int min, max; final String[] keuzes;
    Veld(String g, String s, String soort, Object basis, int min, int max, String naam, String uitleg, String... k) {
      groep = g; sleutel = s; this.soort = soort; this.basis = basis; this.min = min; this.max = max; this.naam = naam; this.uitleg = uitleg; keuzes = k;
    }
  }
  private static Veld aan(String g, String s, boolean b, String n, String u) { return new Veld(g, s, "aan", b, 0, 0, n, u); }
  private static Veld schuif(String g, String s, int b, int min, int max, String n, String u) { return new Veld(g, s, "schuif", b, min, max, n, u); }
  private static Veld getal(String g, String s, int b, int min, int max, String n, String u) { return new Veld(g, s, "getal", b, min, max, n, u); }
  private static Veld tekst(String g, String s, String soort, String b, String n, String u) { return new Veld(g, s, soort, b, 0, 0, n, u); }

  static final Veld[] VELDEN = {
    tekst("Dashboard", "urls", "regels", "", "Dashboards", "Eén adres per regel. Meer dan één? Veeg met twee vingers opzij om te wisselen."),
    new Veld("Dashboard", "stand", "keuze", 0, 0, 3, "Schermstand", "Geldt alleen voor deze app.", "Draait mee", "Liggend", "Staand", "Vast zoals nu"),
    new Veld("Dashboard", "vingers", "keuze", 0, 0, 2, "Instellingen openen met", "Houd zoveel vingers twee tellen stil op het scherm, meer mag ook. De hoek rechtsboven twee tellen vasthouden werkt altijd.", "3 vingers", "4 vingers", "5 vingers"),
    aan("Dashboard", "trek", true, "Omlaag trekken ververst", "Begin helemaal bovenaan het scherm."),
    aan("Dashboard", "microfoon", false, "Microfoon voor het dashboard", "Voor spraak in Home Assistant. Werkt alleen als het adres met https begint."),

    aan("Scherm en licht", "dim", true, "Dimmen op omgevingslicht", "Alleen in deze app; de helderheid van de tablet zelf blijft zoals hij is."),
    schuif("Scherm en licht", "dimMin", 5, 1, 100, "Helderheid in het donker (%)", ""),
    schuif("Scherm en licht", "dimMax", 100, 1, 100, "Helderheid in het licht (%)", "Ook de vaste helderheid als dimmen uit staat."),
    getal("Scherm en licht", "uitNa", 120, 0, 86400, "Scherm uit na (seconden niemand)", "0 = nooit."),
    aan("Scherm en licht", "zwart", false, "Alleen zwart in plaats van echt uit", "Zet dit aan als het scherm niet vanzelf wakker wordt."),
    aan("Scherm en licht", "donkerUit", false, "Scherm uit als het donker is", "Gaat weer aan als het licht wordt."),
    getal("Scherm en licht", "donkerLux", 2, 0, 1000, "Donker onder (lux)", ""),
    getal("Scherm en licht", "donkerNa", 10, 0, 3600, "Zo lang donker (seconden)", "Pas daarna gaat het scherm uit. Na een tik blijft het altijd minstens 10 seconden aan."),
    tekst("Scherm en licht", "nachtVan", "tijd", "23:00", "Nacht begint", "Leeg laten = geen nachtstand."),
    tekst("Scherm en licht", "nachtTot", "tijd", "07:00", "Nacht eindigt", ""),
    schuif("Scherm en licht", "nachtMax", 15, 1, 100, "Hoogste helderheid in de nacht (%)", ""),
    aan("Scherm en licht", "nachtWek", false, "'s Nachts ook vanzelf aan", "Uit = 's nachts alleen aan door te tikken of de aan-knop."),

    aan("Aanwezigheid", "camera", true, "Kijken met de camera", "Beelden blijven op de tablet en worden niet bewaard. De camera staat uit buiten het dashboard."),
    aan("Aanwezigheid", "gezicht", false, "Alleen op een gezicht reageren", "Ziet dat er een gezicht is, niet van wie. Werkt minder goed in het donker en van opzij."),
    schuif("Aanwezigheid", "gevoelig", 60, 1, 100, "Gevoeligheid voor beweging", ""),
    aan("Aanwezigheid", "kijkUit", true, "Blijven kijken als het scherm uit is", "Nodig om het scherm vanzelf aan te zetten. Stopt onder 20% accu zonder lader."),

    aan("Blijven draaien", "opstart", true, "Starten als de tablet aangaat", ""),
    aan("Blijven draaien", "terug", true, "Terug naar het dashboard", "Zet je het scherm uit in een andere app, dan staat het dashboard daarna klaar. Niet zolang er geluid speelt."),
    aan("Blijven draaien", "bovenSlot", true, "Zichtbaar boven het vergrendelscherm", "Het dashboard staat er meteen; voor de rest van de tablet blijft de code nodig."),
    schuif("Accu", "accuLaag", 20, 0, 50, "Waarschuwen onder (%)", "0 = niet waarschuwen."),

    tekst("Home Assistant", "naam", "tekst", "Tablet", "Naam van deze tablet", ""),
    tekst("Home Assistant", "mqtt", "tekst", "", "Adres van de MQTT-server", "Bijvoorbeeld 192.168.1.10:1883, of ssl://naam:8883. Leeg = uit."),
    tekst("Home Assistant", "mqttNaam", "tekst", "", "Gebruikersnaam", ""),
    tekst("Home Assistant", "mqttWw", "geheim", "", "Wachtwoord", "Gaat niet mee als je de instellingen bewaart."),

    aan("Op afstand", "beheer", false, "Beheerpagina", "Alleen binnen je eigen netwerk, en pas als er een pincode is."),
    aan("Op afstand", "camAfstand", false, "Camerabeeld op de beheerpagina", "Alleen hier op de tablet aan te zetten."),
  };

  final SharedPreferences p;
  Inst(Context c) { p = c.getSharedPreferences("inst", 0); }

  static Veld veld(String s) { for (Veld v : VELDEN) if (v.sleutel.equals(s)) return v; return null; }
  boolean b(String s) { return p.getBoolean(s, (Boolean) veld(s).basis); }
  int i(String s) { return p.getInt(s, (Integer) veld(s).basis); }
  String t(String s) { return p.getString(s, (String) veld(s).basis); }
  Object waarde(Veld v) { return v.basis instanceof Boolean ? b(v.sleutel) : v.basis instanceof Integer ? (Object) i(v.sleutel) : t(v.sleutel); }

  List<String> urls() {
    List<String> l = new ArrayList<>();
    for (String r : t("urls").split("\n")) if (Kern.webadres(r.trim())) l.add(r.trim());
    return l;
  }
  String id() {
    String s = p.getString("_id", null);
    if (s == null) { s = UUID.randomUUID().toString().replace("-", "").substring(0, 10); p.edit().putString("_id", s).apply(); }
    return s;
  }
  boolean heeftPin() { return p.contains("_pin"); }
  boolean pinKlopt(String pin) { return Kern.klopt(pin, p.getString("_pin", null)); }
  void zetPin(String pin) { if (pin.isEmpty()) p.edit().remove("_pin").remove("_vinger").apply(); else p.edit().putString("_pin", Kern.verberg(pin)).apply(); }

  /** Alleen naast een pincode, en alleen op de tablet zelf aan te zetten (dus geen Veld). */
  boolean vinger() { return heeftPin() && p.getBoolean("_vinger", false); }
  void zetVinger(boolean aan) { p.edit().putBoolean("_vinger", aan).apply(); }

  /** Geeft null terug als het goed is, anders wat er mis is. */
  String zet(String s, Object w) {
    Veld v = veld(s);
    if (v == null) return "onbekende instelling " + s;
    SharedPreferences.Editor e = p.edit();
    if (v.basis instanceof Boolean) {
      if (!(w instanceof Boolean)) return v.naam + ": aan of uit verwacht";
      e.putBoolean(s, (Boolean) w);
    } else if (v.basis instanceof Integer) {
      int n;
      try { n = Integer.parseInt(String.valueOf(w).trim()); } catch (NumberFormatException x) { return v.naam + ": vul een getal in"; }
      if (n < v.min || n > v.max) return v.naam + ": kies " + v.min + " tot en met " + v.max;
      e.putInt(s, n);
    } else {
      String t = String.valueOf(w).trim();
      if (t.length() > 8000) return v.naam + ": te lang";
      if (v.soort.equals("tijd") && !t.isEmpty() && Kern.tijd(t) < 0) return v.naam + ": gebruik uu:mm";
      if (s.equals("urls")) for (String r : t.split("\n")) if (!r.trim().isEmpty() && !Kern.webadres(r.trim())) return "Een adres begint met http:// of https://";
      if (s.equals("mqtt") && !t.isEmpty() && !t.matches("(\\w+://)?[\\w.\\-]+(:\\d{1,5})?/?")) return "Adres van de MQTT-server klopt niet";
      e.putString(s, t);
    }
    e.apply();
    return null;
  }

  JSONObject json() {
    JSONObject o = new JSONObject();
    try { for (Veld v : VELDEN) if (!v.soort.equals("geheim")) o.put(v.sleutel, waarde(v)); } catch (JSONException e) { throw new IllegalStateException(e); }
    return o;
  }

  /** opAfstand: wat de privacy raakt blijft een keuze op de tablet zelf. */
  String lees(JSONObject o, boolean opAfstand) {
    StringBuilder fout = new StringBuilder();
    for (Veld v : VELDEN) {
      if (!o.has(v.sleutel) || opAfstand && (v.sleutel.equals("camAfstand") || v.sleutel.equals("beheer"))) continue;
      String f = zet(v.sleutel, o.opt(v.sleutel));
      if (f != null) fout.append(fout.length() > 0 ? "\n" : "").append(f);
    }
    return fout.toString();
  }

  static JSONArray schema() {
    JSONArray a = new JSONArray();
    try {
      for (Veld v : VELDEN) a.put(new JSONObject().put("groep", v.groep).put("sleutel", v.sleutel).put("soort", v.soort).put("naam", v.naam)
          .put("uitleg", v.uitleg).put("min", v.min).put("max", v.max).put("keuzes", new JSONArray(Arrays.asList(v.keuzes))));
    } catch (JSONException e) { throw new IllegalStateException(e); }
    return a;
  }
}

package nl.damver.kiosk;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.*;
import android.media.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.speech.tts.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** Het hart: blijft draaien, houdt licht, aanwezigheid en accu bij en beslist wat het dashboard doet. Alles op de hoofddraad. */
public final class Dienst extends Service implements SensorEventListener, Mqtt.Oor {
  static Dienst ik;
  final Handler hoofd = new Handler(Looper.getMainLooper());
  Inst inst; Kijker kijker;
  boolean voor, slaap, pauze, voorbeeld, laadt, schermAan = true;
  /** Zelf uitgezet: pas weer vanzelf aan als er eerst een minuut niemand was. */
  private boolean rust;
  int accu = -1; float lux = -1, glad = -1, beweging; int gezichten;
  long laatst, gezien = -999999, donkerSinds; String mqttStaat = "uit";
  private boolean lichtsensor;
  private SensorManager sensoren; private PowerManager power; private AudioManager geluid; private PowerManager.WakeLock wakker;
  private Mqtt mqtt; private String mqttSleutel = "", laatsteStaat = ""; private Handler net; private HandlerThread netDraad;
  private Web web; private TextToSpeech stem; private boolean stemKlaar; private final List<String> straks = new ArrayList<>(); private MediaPlayer speler;
  private int meldType = -1; private String meldTekst = "";

  static long nu() { return SystemClock.elapsedRealtime(); }

  static void begin(Context c) {
    new Inst(c).p.edit().putBoolean("_gestopt", false).apply();
    // Niet "begin": dat haalt het dashboard naar voren, ook over de instellingen heen. Alleen Start.java doet dat.
    c.startForegroundService(new Intent(c, Dienst.class).setAction("aan"));
  }

  private final BroadcastReceiver ontvanger = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) {
      switch (String.valueOf(i.getAction())) {
        case Intent.ACTION_SCREEN_OFF:
          schermAan = false;
          if (voor && !slaap) { slaap = true; rust = true; scherm(); }
          if (!voor && !pauze && inst.b("terug")) hoofd.postDelayed(terug, 5000);
          break;
        case Intent.ACTION_SCREEN_ON:
          schermAan = true; hoofd.removeCallbacks(terug);
          if (voor) wek();
          hoofd.postDelayed(() -> { if (voor && power.isInteractive() && (Scherm.ik == null || !Scherm.ik.zicht)) voorgrond(false); }, 4000); // er kwam intussen iets anders naar voren
          break;
        case Intent.ACTION_BATTERY_CHANGED:
          accu = Math.round(100f * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)));
          laadt = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
      }
      tik();
    }
  };
  private final Runnable terug = () -> { if (!power.isInteractive() && !voor && !pauze && !geluid.isMusicActive()) toon(); };
  private final Runnable klok = new Runnable() { @Override public void run() { tik(); hoofd.postDelayed(this, 1000); } };
  private final ConnectivityManager.NetworkCallback netwerk = new ConnectivityManager.NetworkCallback() {
    @Override public void onAvailable(Network n) { hoofd.post(() -> { if (Scherm.ik != null) Scherm.ik.netTerug(); }); }
  };

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public void onCreate() {
    ik = this; inst = new Inst(this);
    sensoren = getSystemService(SensorManager.class); power = getSystemService(PowerManager.class); geluid = getSystemService(AudioManager.class);
    pauze = inst.p.getBoolean("_pauze", false);
    laatst = nu(); schermAan = power.isInteractive();
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("loopt", "Kiosk draait", NotificationManager.IMPORTANCE_LOW));
    melding();
    wakker = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kiosk:kijken"); wakker.setReferenceCounted(false);
    kijker = new Kijker(this, this::cameraZag);
    Sensor s = sensoren.getDefaultSensor(Sensor.TYPE_LIGHT);
    lichtsensor = s != null && sensoren.registerListener(this, s, 500000, hoofd);
    IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED); f.addAction(Intent.ACTION_SCREEN_ON); f.addAction(Intent.ACTION_SCREEN_OFF);
    registerReceiver(ontvanger, f);
    getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(netwerk);
    netDraad = new HandlerThread("net"); netDraad.start(); net = new Handler(netDraad.getLooper());
    hoofd.post(klok);
    ververs();
  }

  @Override public int onStartCommand(Intent i, int vlag, int id) {
    meldType = -1; melding();
    String a = i == null ? "herstart" : String.valueOf(i.getAction());
    switch (a) {
      case "pauze": zetPauze(!pauze); break;
      case "bijwerken": Bijwerken.antwoord(this, i); break;
      case "stop": stopAlles(); return START_NOT_STICKY;
      case "begin": if (Scherm.ik == null && !pauze) toon(); break;
      case "herstart": if (inst.p.getBoolean("_voor", false) && !pauze) toon();
    }
    return START_STICKY;
  }

  @Override public void onDestroy() {
    hoofd.removeCallbacksAndMessages(null);
    unregisterReceiver(ontvanger); sensoren.unregisterListener(this);
    getSystemService(ConnectivityManager.class).unregisterNetworkCallback(netwerk);
    kijker.einde(); if (wakker.isHeld()) wakker.release();
    if (mqtt != null) mqtt.stop();
    if (web != null) web.stop();
    if (stem != null) stem.shutdown();
    if (speler != null) speler.release();
    netDraad.quitSafely(); ik = null;
  }

  void stopAlles() {
    inst.p.edit().putBoolean("_gestopt", true).putBoolean("_voor", false).apply();
    if (Scherm.ik != null) Scherm.ik.finishAndRemoveTask();
    stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
  }

  void zetPauze(boolean p) {
    pauze = p; inst.p.edit().putBoolean("_pauze", p).apply();
    if (p) { slaap = false; rust = false; }
    laatst = nu(); scherm(); tik();
  }

  /** Haalt het dashboard naar voren; mag alleen met het recht "over andere apps". */
  private void toon() {
    if (!Settings.canDrawOverlays(this) || inst.urls().isEmpty()) return;
    try { startActivity(new Intent(this, Scherm.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { /* dan blijft het bij de melding */ }
  }

  void voorgrond(boolean v) {
    if (voor == v) return;
    voor = v; inst.p.edit().putBoolean("_voor", v).apply();
    laatst = nu(); glad = -1;
    if (v && power.isInteractive()) { slaap = false; rust = false; }
    if (!v) slaap = false;
    scherm(); tik();
  }

  void aangeraakt() { laatst = nu(); if (slaap) wek(); }

  private boolean isNacht() { Calendar k = Calendar.getInstance(); return Kern.nacht(inst.t("nachtVan"), inst.t("nachtTot"), k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE)); }
  private float licht() { return lichtsensor ? lux : kijker.lux; }
  private boolean donker() { float l = licht(); return inst.b("donkerUit") && l >= 0 && l < inst.i("donkerLux"); }
  boolean aanwezig() { return nu() - gezien < 30000; }

  private void cameraZag(float b, int g) {
    beweging = b; gezichten = g;
    boolean raak = inst.b("gezicht") ? g > 0 : b >= Kern.drempel(inst.i("gevoelig"));
    if (!raak) return;
    long stil = nu() - gezien;
    gezien = nu();
    if (!voor || pauze) return;
    if (slaap && rust && stil > 60000) rust = false;
    if (slaap) { if (!rust && !donker() && (!isNacht() || inst.b("nachtWek"))) wek(); }
    else if (!donker() && (!isNacht() || inst.b("nachtWek"))) laatst = nu(); // in het donker telt bewegen niet, anders ging het nooit uit
  }

  @SuppressWarnings("deprecation")
  void wek() {
    laatst = nu(); slaap = false; rust = false; donkerSinds = 0;
    if (!power.isInteractive()) power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "kiosk:aan").acquire(10000);
    scherm(); tik();
  }

  void slaap(boolean zelf) { if (!voor || pauze) return; slaap = true; rust = zelf; scherm(); tik(); }

  private void scherm() { if (Scherm.ik != null) Scherm.ik.stand(); }

  private void tik() {
    if (ik == null) return;
    long nu = nu();
    boolean leeg = accu >= 0 && accu < 20 && !laadt;
    boolean kijk = inst.b("camera") && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        && (voorbeeld || voor && !pauze && (!slaap && schermAan || inst.b("kijkUit") && !leeg));
    if (kijk != kijker.aan()) {
      if (kijk) { meldCamera(true); kijker.start(); } else { kijker.stop(); meldCamera(false); beweging = 0; gezichten = 0; }
    }
    kijker.gezicht = inst.b("gezicht"); kijker.bewaar = voorbeeld || web != null && inst.b("camAfstand");
    boolean houd = voor && slaap && !pauze && kijk;
    if (houd && !wakker.isHeld()) wakker.acquire(); else if (!houd && wakker.isHeld()) wakker.release();

    if (voor && !pauze && !slaap) {
      float l = licht();
      if (l >= 0) glad = glad < 0 ? l : glad + (l - glad) * 0.25f;
      if (maaktGeluid()) laatst = nu;
      int na = inst.i("uitNa");
      if (donker()) { if (donkerSinds == 0) donkerSinds = nu; } else donkerSinds = 0;
      if (na > 0 && nu - laatst > na * 1000L) slaap(false);
      else if (donkerSinds > 0 && nu - donkerSinds >= inst.i("donkerNa") * 1000L && nu - laatst > 10000) slaap(false);
    } else if (voor && slaap && !rust && inst.b("donkerUit") && donkerSinds > 0 && licht() > 2 * inst.i("donkerLux") + 1 && (!isNacht() || inst.b("nachtWek"))) wek();
    if (Scherm.ik != null) Scherm.ik.tik();
    melding(); deel();
  }

  /** Helderheid voor het dashboard, 1-100. */
  int helder() {
    int max = inst.i("dimMax"), min = Math.min(inst.i("dimMin"), max);
    if (isNacht()) { max = Math.min(max, inst.i("nachtMax")); min = Math.min(min, max); }
    return inst.b("dim") && glad >= 0 ? Kern.helderheid(glad, min, max) : max;
  }
  boolean accuLaag() { return accu >= 0 && !laadt && accu < inst.i("accuLaag"); }

  // --- melding in de balk
  private boolean meldCam;
  private void meldCamera(boolean c) { meldCam = c; melding(); }

  private PendingIntent naar(String actie) { return PendingIntent.getService(this, actie.hashCode(), new Intent(this, Dienst.class).setAction(actie), PendingIntent.FLAG_IMMUTABLE); }

  private void melding() {
    int type = 0;
    if (Build.VERSION.SDK_INT >= 34) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
    if (meldCam && Build.VERSION.SDK_INT >= 30) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
    String t = pauze ? "Pauze: de app doet niets" : meldCam ? "Draait, camera kijkt mee" : "Draait";
    if (type == meldType && t.equals(meldTekst)) return;
    PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, Scherm.class), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stel = PendingIntent.getActivity(this, 2, new Intent(this, InstScherm.class), PendingIntent.FLAG_IMMUTABLE);
    Notification n = new Notification.Builder(this, "loopt").setSmallIcon(R.drawable.balk).setContentTitle("Damver Kiosk").setContentText(t).setOngoing(true).setContentIntent(open)
        .addAction(new Notification.Action.Builder(null, pauze ? "Verder" : "Pauze", naar("pauze")).build())
        .addAction(new Notification.Action.Builder(null, "Instellingen", stel).build())
        .addAction(new Notification.Action.Builder(null, "Stoppen", naar("stop")).build()).build();
    try { startForeground(1, n, type); meldType = type; meldTekst = t; }
    catch (Exception e) { // de camera mag alleen starten als het dashboard in beeld is
      if (!meldCam) throw e;
      meldCam = false; kijker.fout = "camera mag nu niet starten"; melding();
    }
  }

  // --- licht
  @Override public void onSensorChanged(SensorEvent e) { lux = e.values[0]; }
  @Override public void onAccuracyChanged(Sensor s, int n) { }

  // --- instellingen gewijzigd
  void ververs() {
    String sleutel = inst.t("mqtt") + "\n" + inst.t("mqttNaam") + "\n" + inst.t("mqttWw");
    if (!sleutel.equals(mqttSleutel)) {
      mqttSleutel = sleutel;
      if (mqtt != null) mqtt.stop();
      mqtt = null; mqttStaat = "uit";
      if (!inst.t("mqtt").isEmpty()) { mqttStaat = "verbinden"; mqtt = new Mqtt(inst.t("mqtt"), inst.t("mqttNaam"), inst.t("mqttWw"), "kiosk-" + inst.id(), basis() + "/online", this); mqtt.start(); }
    } else if (mqtt != null && mqtt.verbonden()) net.post(this::ontdek);
    boolean wil = inst.b("beheer") && inst.heeftPin();
    if (wil && web == null) { web = new Web(this); web.start(); } else if (!wil && web != null) { web.stop(); web = null; }
    laatsteStaat = ""; scherm(); tik();
  }

  // --- opdrachten van Home Assistant en de beheerpagina
  String doe(String wat, String w) {
    boolean mag = voor && !pauze;
    switch (wat) {
      case "pauze": zetPauze(w.equals("ON")); return "";
      case "spreek": spreek(w); return "";
      case "geluid": return speel(w);
      case "stem": inst.p.edit().putString("_stem", w).apply(); if (stemKlaar) kiesStem(); spreek("Hallo, zo klink ik. Het is buiten elf graden."); return "";
      case "dim": inst.zet("dim", w.equals("ON")); ververs(); return "";
      case "helderheid":
        String f = inst.zet("dimMax", w);
        if (f != null) return f;
        inst.zet("dim", false); ververs(); return "";
    }
    if (!mag) return "Het dashboard staat niet in beeld, dus dit doe ik nu niet.";
    switch (wat) {
      case "scherm": if (w.equals("ON")) wek(); else slaap(true); return "";
      case "herlaad": Scherm.ik.herlaad(); return "";
      case "pagina": if (!Kern.webadres(w)) return "Een adres begint met http:// of https://"; if (Kern.isGeluid(w)) return speel(w); wek(); Scherm.ik.open(w); return "";
      case "dashboard": int n = namen().indexOf(w); if (n < 0) return "onbekend dashboard"; wek(); Scherm.ik.kies(n); return "";
    }
    return "onbekende opdracht";
  }

  List<String> namen() {
    List<String> l = new ArrayList<>();
    for (String u : inst.urls()) { String p = Uri.parse(u).getPath(); l.add((l.size() + 1) + " " + (p == null || p.length() < 2 ? Uri.parse(u).getHost() : p.substring(1))); }
    return l;
  }

  /** Liefst de spraak van Google; staat die er niet op, dan pakt Android vanzelf de standaard. */
  void stemStart() {
    if (stem != null) return;
    stem = new TextToSpeech(this, s -> hoofd.post(() -> {
      if (ik == null || stem == null) return;
      if (s != TextToSpeech.SUCCESS) { stem.shutdown(); stem = null; straks.clear(); return; }
      stem.setLanguage(new Locale("nl", "NL")); stemKlaar = true; kiesStem();
      for (String t : straks) zeg(t);
      straks.clear();
    }), "com.google.android.tts");
  }

  /** Nederlandse stemmen op de tablet, de beste eerst; stemmen die via internet werken achteraan. */
  private List<Voice> stemLijst() {
    List<Voice> l = new ArrayList<>();
    Set<Voice> alle = stemKlaar ? stem.getVoices() : null;
    if (alle != null) for (Voice v : alle) if (v.getLocale().getLanguage().equals("nl") && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) l.add(v);
    l.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(v -> !v.getLocale().getCountry().startsWith("N")).thenComparing(v -> -v.getQuality()).thenComparing(Voice::getName));
    return l;
  }
  JSONArray stemmen() {
    JSONArray a = new JSONArray(); String nu = inst.p.getString("_stem", "");
    try { for (Voice v : stemLijst()) a.put(new JSONObject().put("naam", v.getName()).put("land", v.getLocale().getCountry().startsWith("B") ? "Vlaams" : "Nederlands").put("net", v.isNetworkConnectionRequired()).put("nu", v.getName().equals(nu))); } catch (JSONException e) { throw new IllegalStateException(e); }
    return a;
  }
  private void kiesStem() {
    List<Voice> l = stemLijst(); if (l.isEmpty()) return;
    Voice k = l.get(0);
    for (Voice v : l) if (v.getName().equals(inst.p.getString("_stem", ""))) k = v;
    stem.setVoice(k);
  }

  private void spreek(String t) {
    if (t.trim().isEmpty()) return;
    stemStart();
    if (stemKlaar) zeg(t); else straks.add(t);
  }
  private void zeg(String t) { stem.speak(t, TextToSpeech.QUEUE_ADD, null, "k"); wekVoorGeluid(); }

  /** Bij geluid hoort beeld, behalve 's nachts, in het donker of als het scherm zelf is uitgezet. */
  private void wekVoorGeluid() { if (voor && !pauze && slaap && !rust && !donker() && (!isNacht() || inst.b("nachtWek"))) wek(); }
  private boolean maaktGeluid() { return speler != null || stemKlaar && stem.isSpeaking(); }

  private String speel(String u) {
    if (speler != null) { speler.release(); speler = null; }
    if (u.isEmpty() || u.equals("stop")) return "";
    if (!Kern.webadres(u)) return "Een adres begint met http:// of https://";
    try {
      speler = new MediaPlayer(); speler.setDataSource(u);
      speler.setOnPreparedListener(MediaPlayer::start);
      speler.setOnCompletionListener(m -> { m.release(); if (speler == m) speler = null; });
      speler.setOnErrorListener((m, a, b) -> { m.release(); if (speler == m) speler = null; return true; });
      speler.prepareAsync(); wekVoorGeluid(); return "";
    } catch (Exception e) { return "Geluid afspelen lukt niet"; }
  }

  // --- Home Assistant via MQTT
  private String basis() { return "damverkiosk/" + inst.id(); }
  @Override public void verbonden() { hoofd.post(() -> { mqttStaat = "verbonden"; laatsteStaat = ""; net.post(() -> { Mqtt m = mqtt; if (m == null) return; m.stuur(basis() + "/online", "online", true); m.luister(basis() + "/zet/+"); m.luister("homeassistant/status"); ontdek(); }); }); }
  @Override public void weg(String reden) { hoofd.post(() -> mqttStaat = "niet verbonden: " + reden); }
  @Override public void bericht(String topic, String t) {
    if (topic.equals("homeassistant/status")) { if (t.equals("online")) net.post(this::ontdek); return; }
    hoofd.post(() -> { if (ik != null) { doe(topic.substring(topic.lastIndexOf('/') + 1), t); deel(); } });
  }

  JSONObject staat() {
    float l = licht();
    try {
      return new JSONObject().put("scherm", voor && !slaap ? "ON" : "OFF").put("voor", voor ? "ON" : "OFF").put("aanwezig", aanwezig() ? "ON" : "OFF").put("pauze", pauze ? "ON" : "OFF")
          .put("camera", kijker.aan() ? "ON" : "OFF").put("accu", accu < 0 ? JSONObject.NULL : accu).put("laadt", laadt ? "ON" : "OFF").put("laag", accuLaag() ? "ON" : "OFF").put("dim", inst.b("dim") ? "ON" : "OFF")
          .put("helderheid", helder()).put("licht", l < 0 ? JSONObject.NULL : l < 10 ? Math.round(l * 10) / 10.0 : (double) rond(l)).put("dashboard", Scherm.ik == null ? JSONObject.NULL : Scherm.ik.naam());
    } catch (JSONException e) { throw new IllegalStateException(e); }
  }
  private static long rond(float l) { long s = l < 100 ? 1 : l < 1000 ? 10 : 100; return Math.round(l / s) * s; }

  private void deel() {
    final Mqtt m = mqtt;
    if (m == null || !m.verbonden()) return;
    final String s = staat().toString();
    if (s.equals(laatsteStaat)) return;
    laatsteStaat = s; net.post(() -> m.stuur(basis() + "/staat", s, true));
  }

  private void ontdek() {
    try {
      meld("sensor", "licht", "Licht", new JSONObject().put("device_class", "illuminance").put("unit_of_measurement", "lx").put("state_class", "measurement"));
      meld("sensor", "accu", "Accu", new JSONObject().put("device_class", "battery").put("unit_of_measurement", "%").put("state_class", "measurement"));
      meld("binary_sensor", "laadt", "Aan de lader", new JSONObject().put("device_class", "plug"));
      meld("binary_sensor", "laag", "Accu laag", new JSONObject().put("device_class", "battery"));
      meld("binary_sensor", "aanwezig", "Aanwezigheid", new JSONObject().put("device_class", "occupancy"));
      meld("binary_sensor", "voor", "Dashboard in beeld", new JSONObject());
      meld("binary_sensor", "camera", "Camera kijkt", new JSONObject());
      meld("switch", "scherm", "Scherm", new JSONObject());
      meld("switch", "dim", "Dimmen op licht", new JSONObject());
      meld("switch", "pauze", "Pauze", new JSONObject());
      meld("number", "helderheid", "Helderheid", new JSONObject().put("min", 1).put("max", 100).put("unit_of_measurement", "%"));
      meld("button", "herlaad", "Herladen", new JSONObject());
      if (!namen().isEmpty()) meld("select", "dashboard", "Dashboard", new JSONObject().put("options", new JSONArray(namen())));
      for (String[] x : new String[][] {{"pagina", "Pagina openen"}, {"spreek", "Uitspreken"}, {"geluid", "Geluid afspelen"}}) meld("text", x[0], x[1], new JSONObject().put("max", 255));
    } catch (JSONException e) { throw new IllegalStateException(e); }
  }

  private void meld(String soort, String s, String naam, JSONObject o) throws JSONException {
    Mqtt m = mqtt; if (m == null) return;
    o.put("name", naam).put("unique_id", "damverkiosk_" + inst.id() + "_" + s).put("availability_topic", basis() + "/online")
        .put("device", new JSONObject().put("identifiers", new JSONArray().put("damverkiosk_" + inst.id())).put("name", inst.t("naam")).put("manufacturer", "Damver").put("model", "Kiosk"));
    if (!soort.equals("button") && !soort.equals("text")) o.put("state_topic", basis() + "/staat").put("value_template", "{{ value_json." + s + " }}");
    if (!soort.endsWith("sensor")) o.put("command_topic", basis() + "/zet/" + s);
    m.stuur("homeassistant/" + soort + "/damverkiosk_" + inst.id() + "/" + s + "/config", o.toString(), true);
  }

  /** Haalt de tablet weer weg uit Home Assistant. */
  void vergeet() {
    final Mqtt m = mqtt; if (m == null) return;
    net.post(() -> {
      for (String x : "sensor/licht sensor/accu binary_sensor/laadt binary_sensor/laag binary_sensor/aanwezig binary_sensor/voor binary_sensor/camera switch/scherm switch/dim switch/pauze number/helderheid button/herlaad select/dashboard text/pagina text/spreek text/geluid".split(" ")) {
        String[] d = x.split("/"); m.stuur("homeassistant/" + d[0] + "/damverkiosk_" + inst.id() + "/" + d[1] + "/config", "", true);
      }
      m.stuur(basis() + "/staat", "", true);
    });
  }

  static String adres() {
    try {
      for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) for (InetAddress a : Collections.list(n.getInetAddresses()))
        if (a instanceof Inet4Address && a.isSiteLocalAddress()) return "http://" + a.getHostAddress() + ":" + Web.POORT;
    } catch (Exception e) { /* geen netwerk */ }
    return "";
  }
}

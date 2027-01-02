package nl.damver.kiosk;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.biometrics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** Instellingen op de tablet; opgebouwd uit Inst.VELDEN. */
public final class InstScherm extends Activity {
  private static final Kern.Rem rem = new Kern.Rem();
  private final Handler h = new Handler(Looper.getMainLooper());
  private Inst inst; private LinearLayout lijst; private boolean open; private LinearLayout rechten; private TextView staat; private ImageView beeld; private TextView kijk; private LinearLayout menu, blok; private ScrollView rol; private String deel = "Dashboard"; private boolean breed; private int breedte; private TextView toest;
  private final Map<String, EditText> velden = new LinkedHashMap<>();
  private final Runnable klok = new Runnable() { @Override public void run() { toonStaat(); h.postDelayed(this, 500); } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (b != null) deel = b.getString("deel", deel);
    inst = new Inst(this);
    if (inst.heeftPin() && !(b != null && b.getBoolean("open"))) { if (inst.vinger() && vingerKan()) vraagVinger("Instellingen openen", "Pincode", this::bouw, this::vraagPin, this::finish); else vraagPin(); } else bouw();
  }
  @Override protected void onSaveInstanceState(Bundle b) { b.putBoolean("open", open); b.putString("deel", deel); super.onSaveInstanceState(b); }

  /** Alleen een sterke lezer telt: gezichtsherkenning met een gewone camera dus niet. */
  private boolean vingerKan() {
    BiometricManager m = getSystemService(BiometricManager.class);
    return m != null && (Build.VERSION.SDK_INT >= 30 ? m.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) : m.canAuthenticate()) == BiometricManager.BIOMETRIC_SUCCESS;
  }
  /** Roept precies een van de drie aan. Lukt de lezer niet (kapot, te vaak fout), dan anders; afgebroken is weg. */
  private void vraagVinger(String kop, String knop, Runnable goed, Runnable anders, Runnable weg) {
    boolean[] klaar = {false};
    java.util.function.Consumer<Runnable> een = r -> { if (klaar[0] || isFinishing() || isDestroyed()) return; klaar[0] = true; r.run(); };
    BiometricPrompt.Builder b = new BiometricPrompt.Builder(this).setTitle(kop).setNegativeButton(knop, getMainExecutor(), (d, w) -> een.accept(anders));
    if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG);
    b.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
      @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { een.accept(goed); }
      @Override public void onAuthenticationError(int c, CharSequence t) { een.accept(c == BiometricPrompt.BIOMETRIC_ERROR_CANCELED || c == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ? weg : anders); }
    });
  }
  private void wisselVinger() {
    if (inst.vinger()) { inst.zetVinger(false); meld("Vingerafdruk staat uit"); toon(); return; }
    if (!inst.heeftPin()) { meld("Stel eerst een pincode in"); return; }
    if (!vingerKan()) { meld("Deze tablet heeft geen vingerafdruklezer, of er is nog geen vinger ingesteld bij Android"); return; }
    Runnable niets = () -> {};
    vraagVinger("Vingerafdruk aanzetten", "Terug", () -> { inst.zetVinger(true); meld("Vingerafdruk staat aan"); toon(); }, niets, niets);
  }

  private void vraagPin() {
    EditText t = new EditText(this); t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    new AlertDialog.Builder(this).setTitle("Pincode").setView(t).setCancelable(false).setNegativeButton("Terug", (d, w) -> finish())
        .setPositiveButton("Verder", (d, w) -> {
          long nu = Dienst.nu();
          if (rem.mag(nu) && inst.pinKlopt(t.getText().toString())) { rem.goed(); bouw(); return; }
          if (rem.mag(nu)) rem.mis(nu);
          meld(rem.mag(nu) ? "Pincode klopt niet" : "Te vaak fout. Probeer het over een kwartier opnieuw."); finish();
        }).show();
  }

  private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
  private void meld(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }
  private TextView tekst(String t, int sp, int kleur) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(kleur); return v; }
  private static final int GEEL = 0xffffd60a, INKT = 0xff111114, GRIJS = 0xffa9a9b2, VLAK = 0xff1a1a1f, VLAK2 = 0xff2a2a31, WIT = 0xfff4f4f6;
  /** Onderdelen in het menu; elk toont een of meer groepen uit Inst.VELDEN. */
  private static final String[][] DELEN = {
    {"Dashboard", "Wat er in beeld staat", "Dashboard"}, {"Scherm en licht", "Helderheid, uitgaan en de nacht", "Scherm en licht"},
    {"Aanwezigheid", "Aangaan als er iemand is", "Aanwezigheid"}, {"Blijven draaien", "Opstarten, terugkomen en de accu", "Blijven draaien", "Accu"},
    {"Home Assistant", "De tablet als apparaat in je huis", "Home Assistant"}, {"Op afstand", "Bedienen vanaf een ander apparaat", "Op afstand"},
    {"Toestemmingen", "Wat Android de app laat doen"}, {"App en pincode", "Beveiligen, bewaren en opruimen"}};

  private Drawable vlak(int kleur, int rond) { GradientDrawable g = new GradientDrawable(); g.setColor(kleur); g.setCornerRadius(dp(rond)); return g; }
  private Drawable tikbaar(int kleur, int rond) { return new RippleDrawable(ColorStateList.valueOf(0x33ffffff), vlak(kleur, rond), vlak(Color.WHITE, rond)); }
  private static LinearLayout.LayoutParams lp(int b, int h, float deel) { return new LinearLayout.LayoutParams(b, h, deel); }
  private static final int VUL = ViewGroup.LayoutParams.MATCH_PARENT, PAS = ViewGroup.LayoutParams.WRAP_CONTENT;
  private TextView vet(String t, int sp, int kleur) { TextView v = tekst(t, sp, kleur); v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return v; }
  private LinearLayout doos(int richting) { LinearLayout l = new LinearLayout(this); l.setOrientation(richting); return l; }

  private TextView knop(String t, Runnable r) { return knop(t, r, VLAK2, WIT); }
  private TextView knop(String t, Runnable r, int kleur, int letter) {
    TextView b = vet(t, 16, letter); b.setGravity(Gravity.CENTER); b.setPadding(dp(20), dp(10), dp(20), dp(10)); b.setMinHeight(dp(52)); b.setBackground(tikbaar(kleur, 16));
    b.setFocusable(true); b.setAccessibilityDelegate(new View.AccessibilityDelegate() { @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(v, i); i.setClassName("android.widget.Button"); } });
    b.setOnClickListener(v -> r.run()); return b;
  }
  /** Een blok met afgeronde hoeken; alles wat erin komt krijgt ruimte en een scheiding. */
  private void nieuwBlok(String kop) {
    if (kop != null) { TextView k = vet(kop, 17, WIT); k.setPadding(dp(4), dp(22), 0, dp(10)); lijst.addView(k); }
    blok = doos(LinearLayout.VERTICAL); blok.setBackground(vlak(VLAK, 22)); blok.setPadding(dp(20), dp(6), dp(20), dp(6));
    LinearLayout.LayoutParams p = lp(VUL, PAS, 0); p.bottomMargin = dp(14); lijst.addView(blok, p);
  }
  private void rij(View v) {
    if (blok.getChildCount() > 0) { View l = new View(this); l.setBackgroundColor(0x14ffffff); blok.addView(l, lp(VUL, Math.max(1, dp(1)), 0)); }
    blok.addView(v, lp(VUL, PAS, 0));
  }
  /** Naam met uitleg links, bediening rechts. */
  private LinearLayout regel(String naam, String uitleg, View rechts, int breedte) {
    LinearLayout r = doos(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(12), 0, dp(12)); r.setMinimumHeight(dp(64));
    LinearLayout t = doos(LinearLayout.VERTICAL); t.addView(tekst(naam, 17, WIT));
    if (!uitleg.isEmpty()) { TextView u = tekst(uitleg, 14, GRIJS); u.setPadding(0, dp(2), 0, 0); t.addView(u); }
    LinearLayout.LayoutParams p = lp(0, PAS, 1); p.rightMargin = dp(16); r.addView(t, p);
    if (rechts != null) r.addView(rechts, lp(breedte, PAS, 0));
    return r;
  }

  private void bouw() {
    open = true; breedte = getResources().getConfiguration().screenWidthDp; breed = breedte >= 720;
    LinearLayout alles = doos(breed ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL); alles.setBackgroundColor(0xff0b0b0d); alles.setFitsSystemWindows(true); alles.setFocusableInTouchMode(true);
    LinearLayout kant = doos(LinearLayout.VERTICAL); kant.setPadding(dp(20), dp(20), dp(breed ? 8 : 20), dp(breed ? 20 : 6));
    TextView titel = vet("Damver Kiosk", 24, WIT); kant.addView(titel);
    staat = tekst("", 14, GRIJS); staat.setPadding(0, dp(4), 0, dp(14)); kant.addView(staat);
    menu = doos(breed ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    TextView naar = knop("Naar het dashboard", () -> { if (!bewaar()) return; if (inst.urls().isEmpty()) { deel = "Dashboard"; toon(); meld("Vul eerst een dashboard in"); } else { startActivity(new Intent(this, Scherm.class)); finish(); } }, GEEL, INKT);
    if (breed) { ScrollView m = new ScrollView(this); m.addView(menu); kant.addView(m, lp(VUL, 0, 1)); LinearLayout.LayoutParams p = lp(VUL, PAS, 0); p.topMargin = dp(12); kant.addView(naar, p); alles.addView(kant, lp(dp(300), VUL, 0)); }
    else { kant.addView(naar, lp(VUL, PAS, 0)); HorizontalScrollView m = new HorizontalScrollView(this); m.setHorizontalScrollBarEnabled(false); m.setPadding(0, dp(10), 0, 0); m.addView(menu); kant.addView(m, lp(VUL, PAS, 0)); alles.addView(kant, lp(VUL, PAS, 0)); }
    rol = new ScrollView(this); FrameLayout midden = new FrameLayout(this); rol.addView(midden);
    lijst = doos(LinearLayout.VERTICAL); lijst.setPadding(dp(20), dp(breed ? 20 : 8), dp(20), dp(40));
    int ruim = breedte - (breed ? 300 : 0); midden.addView(lijst, new FrameLayout.LayoutParams(ruim > 760 ? dp(760) : VUL, PAS, Gravity.CENTER_HORIZONTAL));
    alles.addView(rol, breed ? lp(0, VUL, 1) : lp(VUL, 0, 1)); setContentView(alles);
    toon(); h.removeCallbacks(klok); h.post(klok);
    if (!inst.urls().isEmpty() && Dienst.ik == null && !inst.p.getBoolean("_gestopt", false)) Dienst.begin(this);
  }

  /** Zet het gekozen onderdeel neer. */
  private void toon() {
    menu.removeAllViews(); velden.clear(); lijst.removeAllViews(); rechten = null; beeld = null; kijk = null; if (Dienst.ik != null) Dienst.ik.voorbeeld = false;
    for (String[] d : DELEN) {
      boolean nu = d[0].equals(deel); TextView k = vet(d[0], 16, nu ? INKT : WIT); k.setGravity(Gravity.CENTER_VERTICAL); k.setMinHeight(dp(breed ? 44 : 48)); k.setPadding(dp(16), 0, dp(16), 0); k.setBackground(tikbaar(nu ? WIT : 0, 16)); k.setSelected(nu); k.setFocusable(true);
      k.setOnClickListener(v -> { if (d[0].equals(deel) || !bewaar()) return; deel = d[0]; toon(); rol.scrollTo(0, 0); });
      LinearLayout.LayoutParams p = lp(breed ? VUL : PAS, PAS, 0); p.bottomMargin = dp(2); p.rightMargin = dp(breed ? 0 : 6); menu.addView(k, p);
      if (d[0].equals("Toestemmingen")) { toest = k; telRechten(); }
      if (nu) menu.post(() -> k.requestRectangleOnScreen(new Rect(0, 0, k.getWidth(), k.getHeight())));
      if (!nu) continue;
      TextView t = vet(d[0], 28, WIT); lijst.addView(t); TextView u = tekst(d[1], 16, GRIJS); u.setPadding(0, dp(2), 0, dp(18)); lijst.addView(u);
      for (int i = 2; i < d.length; i++) { nieuwBlok(null); for (Inst.Veld v : Inst.VELDEN) if (v.groep.equals(d[i])) veld(v); }
      if (deel.equals("Aanwezigheid")) voorbeeld();
      if (deel.equals("Toestemmingen")) { rechten = doos(LinearLayout.VERTICAL); lijst.addView(rechten); toonRechten(); }
      if (deel.equals("App en pincode")) beheer();
    }
  }

  private void beheer() {
    nieuwBlok(null);
    rij(regel("Pincode", "Beveiligt deze instellingen en de beheerpagina.", knop(inst.heeftPin() ? "Wijzigen" : "Instellen", this::nieuwePin), PAS));
    rij(regel("Vingerafdruk", "Opent deze instellingen met elke vinger die bij Android op deze tablet staat. De pincode blijft ook werken.", knop(inst.vinger() ? "Uitzetten" : "Aanzetten", this::wisselVinger), PAS));
    nieuwBlok("Instellingen meenemen");
    rij(regel("Bewaren in een bestand", "Zonder wachtwoord en pincode.", knop("Bewaren", () -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "kiosk-instellingen.json"), 1)), PAS));
    rij(regel("Terugzetten uit een bestand", "", knop("Kiezen", () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)), PAS));
    nieuwBlok("Over deze app");
    String v; try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { v = "?"; }
    rij(regel("Versie " + v, "Gratis te gebruiken, zonder garantie. Aanpassen of zelf uitbrengen mag niet. Licentie: PolyForm Strict 1.0.0.", null, 0));
    nieuwBlok("Stoppen en opruimen");
    rij(regel("App stoppen", "Tot je hem zelf weer opent.", knop("Stoppen", () -> { if (Dienst.ik != null) Dienst.ik.stopAlles(); finishAndRemoveTask(); }), PAS));
    rij(regel("Alles van deze app wissen", "Andere apps blijven zoals ze zijn.", knop("Wissen", () -> new AlertDialog.Builder(this).setTitle("Alles wissen?")
        .setMessage("Instellingen, pincode en het inloggen op je dashboard verdwijnen van deze tablet, en de tablet verdwijnt uit Home Assistant. Andere apps blijven zoals ze zijn.")
        .setNegativeButton("Nee", null).setPositiveButton("Wissen", (d, w) -> { if (Dienst.ik != null) Dienst.ik.vergeet(); h.postDelayed(() -> getSystemService(ActivityManager.class).clearApplicationUserData(), 1500); }).show(), 0xff4a1d20, 0xffffb3b0), PAS));
  }

  private void voorbeeld() {
    beeld = new ImageView(this); beeld.setAdjustViewBounds(true); beeld.setMaxHeight(dp(320)); beeld.setVisibility(View.GONE); beeld.setContentDescription("Voorbeeld van de camera");
    kijk = knop("Voorbeeldbeeld tonen", () -> { if (Dienst.ik == null) { meld("Vul eerst een dashboard in en open het een keer"); return; } Dienst.ik.voorbeeld = !Dienst.ik.voorbeeld; });
    lijst.addView(kijk, lp(VUL, PAS, 0)); beeld.setPadding(0, dp(12), 0, 0); lijst.addView(beeld, lp(VUL, PAS, 0));
  }

  private void toonStaat() {
    Dienst d = Dienst.ik;
    if (d == null) { staat.setText("De app draait nog niet."); return; }
    StringBuilder t = new StringBuilder("Home Assistant: " + d.mqttStaat);
    JSONObject o = d.staat();
    t.append("\nLicht: ").append(o.isNull("licht") ? "nog niet gemeten" : o.opt("licht") + " lux").append("\nAccu: ").append(d.accu).append("%");
    if (!d.kijker.fout.isEmpty() && inst.b("camera")) t.append("\nCamera: ").append(d.kijker.fout);
    if (inst.b("beheer")) t.append("\nBeheerpagina: ").append(inst.heeftPin() ? Dienst.adres() : "stel eerst een pincode in");
    if (!t.toString().contentEquals(staat.getText())) staat.setText(t);
    if (beeld == null || kijk == null) return;
    byte[] f = d.voorbeeld ? d.kijker.foto : null;
    if (f != null) beeld.setImageBitmap(BitmapFactory.decodeByteArray(f, 0, f.length));
    beeld.setVisibility(f == null ? View.GONE : View.VISIBLE);
    kijk.setText(!d.voorbeeld ? "Voorbeeldbeeld tonen" : inst.b("gezicht") ? "Gezichten: " + d.gezichten + "  (tik om te stoppen)"
        : String.format(Locale.forLanguageTag("nl"), "Beweging %.1f%%, aan vanaf %.1f%%%s  (tik om te stoppen)", d.beweging, Kern.drempel(inst.i("gevoelig")), d.beweging >= Kern.drempel(inst.i("gevoelig")) ? " ✓" : ""));
  }

  private boolean magKijken() { return mag(Manifest.permission.CAMERA) && (Build.VERSION.SDK_INT < 33 || mag(Manifest.permission.POST_NOTIFICATIONS)) && (!inst.b("microfoon") || mag(Manifest.permission.RECORD_AUDIO)); }
  private boolean magDoor() { return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); }
  /** Laat in het menu zien dat er nog iets toe te staan is. */
  private void telRechten() { int n = (magKijken() ? 0 : 1) + (Settings.canDrawOverlays(this) ? 0 : 1) + (magDoor() ? 0 : 1); toest.setText(n == 0 ? "Toestemmingen" : "Toestemmingen (nog " + n + ")"); }

  private void toonRechten() {
    if (toest != null) telRechten();
    if (rechten == null) return;
    rechten.removeAllViews(); LinearLayout oud = lijst; lijst = rechten; nieuwBlok(null);
    recht("Camera, microfoon en meldingen", "Om te zien of er iemand is en om te melden dat de app draait.", magKijken(), () -> {
      List<String> l = new ArrayList<>(); l.add(Manifest.permission.CAMERA);
      if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS);
      if (inst.b("microfoon")) l.add(Manifest.permission.RECORD_AUDIO);
      requestPermissions(l.toArray(new String[0]), 3);
    });
    recht("Over andere apps openen", "Voor vanzelf terugkomen en starten.", Settings.canDrawOverlays(this), () -> ga(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    recht("Geen accubeperking", "Zo laat Android de app draaien.", magDoor(), () -> ga(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS));
    recht("Zichzelf bijwerken", "Niet verplicht. Voor nieuwe versies via de beheerpagina; alleen voor deze app.", getPackageManager().canRequestPackageInstalls(), () -> ga(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES));
    rij(regel("App-info van Android", "Xiaomi: zet daar ook 'Automatisch starten' aan.", knop("Openen", () -> ga(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)), PAS));
    lijst = oud;
  }
  private boolean mag(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
  private void ga(String a) { try { startActivity(new Intent(a, Uri.parse("package:" + getPackageName()))); } catch (ActivityNotFoundException e) { meld("Deze tablet heeft dat scherm niet"); } }
  private void recht(String t, String uitleg, boolean goed, Runnable r) { rij(regel(t, uitleg, goed ? vet("✓ Goed", 16, 0xff7bd88f) : knop("Toestaan", r, GEEL, INKT), PAS)); }

  private EditText invoer(Inst.Veld v) {
    EditText e = new EditText(this); e.setText(String.valueOf(inst.waarde(v))); e.setTextSize(17); e.setTextColor(WIT); e.setMinHeight(dp(52)); e.setPadding(dp(16), dp(12), dp(16), dp(12)); e.setBackground(vlak(VLAK2, 14)); e.setContentDescription(v.naam);
    e.setInputType(v.soort.equals("getal") ? InputType.TYPE_CLASS_NUMBER : v.soort.equals("geheim") ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        : v.soort.equals("regels") ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_MULTI_LINE : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    if (v.soort.equals("regels")) { e.setMinLines(2); e.setHint("https://…"); e.setHintTextColor(0xff7c7c86); }
    e.setOnFocusChangeListener((w, f) -> { if (!f) bewaar(); });
    velden.put(v.sleutel, e); return e;
  }

  private void veld(Inst.Veld v) {
    if (v.soort.equals("aan")) {
      Switch s = new Switch(this); s.setChecked(inst.b(v.sleutel)); s.setContentDescription(v.naam);
      s.setOnCheckedChangeListener((k, a) -> { inst.zet(v.sleutel, a); na(v); });
      LinearLayout r = regel(v.naam, v.uitleg, s, PAS); r.setOnClickListener(w -> s.toggle()); r.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); rij(r);
    } else if (v.soort.equals("getal")) { EditText e = invoer(v); e.setGravity(Gravity.CENTER); rij(regel(v.naam, v.uitleg, e, dp(112))); }
    else if (v.soort.equals("tijd")) {
      TextView[] k = new TextView[1]; String nu = inst.t(v.sleutel);
      k[0] = knop(nu.isEmpty() ? "Uit" : nu, () -> {
        int m = Math.max(0, Kern.tijd(inst.t(v.sleutel)));
        TimePickerDialog d = new TimePickerDialog(this, (w, u, n) -> zetTijd(v, k[0], String.format(Locale.ROOT, "%02d:%02d", u, n)), m / 60, m % 60, true);
        if (v.uitleg.startsWith("Leeg")) d.setButton(DialogInterface.BUTTON_NEUTRAL, "Uit", (x, w) -> zetTijd(v, k[0], ""));
        d.show();
      });
      k[0].setContentDescription(v.naam + " " + k[0].getText()); rij(regel(v.naam, "", k[0], dp(112)));
    } else {
      LinearLayout r = doos(LinearLayout.VERTICAL); r.setPadding(0, dp(14), 0, dp(14)); LinearLayout kop = doos(LinearLayout.HORIZONTAL); kop.addView(tekst(v.naam.replace(" (%)", ""), 17, WIT), lp(0, PAS, 1)); r.addView(kop);
      if (!v.uitleg.isEmpty()) { TextView u = tekst(v.uitleg, 14, GRIJS); u.setPadding(0, dp(2), 0, 0); r.addView(u); }
      LinearLayout.LayoutParams p = lp(VUL, PAS, 0); p.topMargin = dp(10);
      if (v.soort.equals("schuif")) {
        String e = v.naam.contains("%") ? "%" : ""; TextView n = vet(inst.i(v.sleutel) + e, 17, GEEL); kop.addView(n);
        SeekBar s = new SeekBar(this); s.setMin(v.min); s.setMax(v.max); s.setProgress(inst.i(v.sleutel)); s.setPadding(dp(8), 0, dp(8), 0); s.setMinimumHeight(dp(44)); s.setContentDescription(v.naam);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
          @Override public void onProgressChanged(SeekBar b, int w, boolean m) { n.setText(w + e); if (m) inst.zet(v.sleutel, w); }
          @Override public void onStartTrackingTouch(SeekBar b) { }
          @Override public void onStopTrackingTouch(SeekBar b) { na(v); }
        }); p.topMargin = 0; r.addView(s, p);
      } else if (v.soort.equals("keuze")) {
        LinearLayout k = doos(LinearLayout.HORIZONTAL); k.setBackground(vlak(VLAK2, 16)); k.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < v.keuzes.length; i++) { int nr = i; TextView t = knop(v.keuzes[i], () -> { if (nr == inst.i(v.sleutel)) return; inst.zet(v.sleutel, nr); kies(k, nr); na(v); }); t.setPadding(dp(6), dp(6), dp(6), dp(6)); t.setTextSize(15); t.setMinHeight(dp(48)); k.addView(t, lp(0, VUL, 1)); }
        kies(k, inst.i(v.sleutel)); r.addView(k, p);
      } else r.addView(invoer(v), p);
      rij(r);
    }
  }
  private void kies(LinearLayout k, int nr) { for (int i = 0; i < k.getChildCount(); i++) { TextView t = (TextView) k.getChildAt(i); t.setBackground(tikbaar(i == nr ? WIT : 0, 13)); t.setTextColor(i == nr ? INKT : WIT); t.setSelected(i == nr); } }
  private void zetTijd(Inst.Veld v, TextView k, String t) { inst.zet(v.sleutel, t); k.setText(t.isEmpty() ? "Uit" : t); k.setContentDescription(v.naam + " " + k.getText()); na(v); }

  private void na(Inst.Veld v) {
    if (v.sleutel.equals("beheer") && inst.b("beheer") && !inst.heeftPin()) nieuwePin();
    if (v.sleutel.equals("microfoon")) toonRechten();
    if (Dienst.ik != null) Dienst.ik.ververs();
  }

  /** Geeft false als er iets niet klopt; dan blijft het onderdeel staan. */
  private boolean bewaar() {
    boolean anders = false, goed = true;
    for (Map.Entry<String, EditText> e : velden.entrySet()) {
      String w = e.getValue().getText().toString().trim();
      if (w.equals(String.valueOf(inst.waarde(Inst.veld(e.getKey()))))) continue;
      String f = inst.zet(e.getKey(), w);
      e.getValue().setError(f);
      if (f != null) { meld(f); goed = false; } else anders = true;
    }
    if (anders && Dienst.ik != null) Dienst.ik.ververs();
    return goed;
  }

  private void nieuwePin() {
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(24), dp(8), dp(24), 0);
    EditText a = new EditText(this), b = new EditText(this);
    for (EditText t : new EditText[] {a, b}) { t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); l.addView(t); }
    a.setHint("Minstens 4 tekens"); b.setHint("Nog een keer");
    new AlertDialog.Builder(this).setTitle("Nieuwe pincode").setMessage("Leeg laten = geen pincode. De beheerpagina staat dan uit.").setView(l).setNegativeButton("Terug", null).setPositiveButton("Opslaan", (d, w) -> {
      String p = a.getText().toString();
      if (!p.equals(b.getText().toString())) { meld("De twee zijn niet gelijk"); return; }
      if (!p.isEmpty() && p.length() < 4) { meld("Neem minstens 4 tekens"); return; }
      inst.zetPin(p); if (Dienst.ik != null) Dienst.ik.ververs(); meld(p.isEmpty() ? "Pincode is weg" : "Pincode opgeslagen"); if (deel.equals("App en pincode")) toon();
    }).show();
  }

  @Override public void onRequestPermissionsResult(int c, String[] p, int[] g) { toonRechten(); for (int i = 0; i < p.length; i++) if (g[i] != 0 && !shouldShowRequestPermissionRationale(p[i])) { ga(Settings.ACTION_APPLICATION_DETAILS_SETTINGS); return; } }

  @Override protected void onActivityResult(int c, int r, Intent i) {
    if (r != RESULT_OK || i == null || i.getData() == null) return;
    try {
      if (c == 1) { try (OutputStream o = getContentResolver().openOutputStream(i.getData(), "wt")) { o.write(inst.json().toString(2).getBytes(StandardCharsets.UTF_8)); } meld("Bewaard, zonder wachtwoord en pincode"); }
      else if (c == 2) {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] d = new byte[4096];
        try (InputStream in = getContentResolver().openInputStream(i.getData())) { for (int n; (n = in.read(d)) > 0 && b.size() < 200000; ) b.write(d, 0, n); }
        String f = inst.lees(new JSONObject(b.toString("UTF-8")), false);
        meld(f.isEmpty() ? "Instellingen teruggezet" : f); velden.clear();
        if (Dienst.ik != null) Dienst.ik.ververs();
        bouw();
      }
    } catch (Exception e) { meld("Dat bestand lukt niet"); }
  }

  @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); if (open && c.screenWidthDp != breedte && bewaar()) bouw(); }
  @Override protected void onResume() { super.onResume(); if (open) { toonRechten(); h.removeCallbacks(klok); h.post(klok); } }
  @Override protected void onPause() { super.onPause(); h.removeCallbacks(klok); if (open) bewaar(); if (Dienst.ik != null) Dienst.ik.voorbeeld = false; }
}

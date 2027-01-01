package nl.damver.kiosk;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.net.http.SslError;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.List;

/** Het dashboard, schermvullend. Helderheid en schermstand gelden alleen voor dit venster. */
@SuppressWarnings("deprecation")
public final class Scherm extends Activity {
  static Scherm ik;
  private final Handler h = new Handler(Looper.getMainLooper());
  private Inst inst; private FrameLayout wortel; private WebView web; private View zwart, video; private TextView balk, fout;
  private WebChromeClient.CustomViewCallback videoKlaar;
  boolean zicht;
  private int nr, traag; private String los; private boolean mis, stil, slikken;
  private float x0, y0; private final float[] tx = new float[2], ty = new float[2]; private long t0, t2; private boolean trek, veeg, hoek;
  private final Runnable opnieuw = () -> { if (mis) herlaad(); };
  private final Runnable naarInst = () -> { if (hoek) { hoek = false; startActivity(new Intent(this, InstScherm.class)); } };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    ik = this; inst = new Inst(this); nr = inst.p.getInt("_nr", 0);
    wortel = new FrameLayout(this); wortel.setBackgroundColor(Color.BLACK);
    fout = tekst(18); fout.setGravity(Gravity.CENTER); fout.setVisibility(View.GONE);
    balk = tekst(15); balk.setGravity(Gravity.CENTER); balk.setBackgroundColor(0xffb3261e); balk.setPadding(20, 14, 20, 14); balk.setVisibility(View.GONE);
    zwart = new View(this); zwart.setBackgroundColor(Color.BLACK); zwart.setVisibility(View.GONE);
    wortel.addView(fout, vol()); wortel.addView(balk, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); wortel.addView(zwart, vol());
    setContentView(wortel);
    if (!inst.urls().isEmpty()) laad();
  }

  private TextView tekst(int sp) { TextView t = new TextView(this); t.setTextColor(Color.WHITE); t.setTextSize(sp); return t; }
  private static FrameLayout.LayoutParams vol() { return new FrameLayout.LayoutParams(-1, -1); }

  @Override protected void onStart() {
    super.onStart();
    zicht = true;
    if (inst.urls().isEmpty()) { startActivity(new Intent(this, InstScherm.class)); return; }
    Dienst.begin(this);
  }

  @Override protected void onResume() {
    super.onResume();
    if (web == null && !inst.urls().isEmpty()) laad();
    h.post(new Runnable() { int n; @Override public void run() { if (Dienst.ik != null) Dienst.ik.voorgrond(true); else if (n++ < 20) h.postDelayed(this, 100); } });
    stand();
  }

  @Override protected void onStop() {
    super.onStop();
    zicht = false;
    // Scherm uit telt niet als weggaan: dan blijft het dashboard klaarstaan.
    if (Dienst.ik != null && getSystemService(PowerManager.class).isInteractive()) Dienst.ik.voorgrond(false);
  }

  @Override protected void onDestroy() {
    h.removeCallbacksAndMessages(null);
    if (web != null) web.destroy();
    if (ik == this) { ik = null; if (Dienst.ik != null) Dienst.ik.voorgrond(false); }
    super.onDestroy();
  }

  @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) volledig(); }
  private void volledig() {
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      WindowInsetsController c = getWindow().getInsetsController();
      if (c != null) { c.hide(WindowInsets.Type.systemBars()); c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
    } else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
  }

  /** Past het venster aan op de toestand van de dienst. */
  void stand() {
    Dienst d = Dienst.ik;
    boolean pauze = d != null && d.pauze, slaap = d != null && d.slaap;
    int[] s = {ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LOCKED};
    if (getRequestedOrientation() != s[inst.i("stand")]) setRequestedOrientation(s[inst.i("stand")]);
    setShowWhenLocked(inst.b("bovenSlot"));
    if (!pauze && (!slaap || inst.b("zwart"))) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    zwart.setVisibility(slaap ? View.VISIBLE : View.GONE);
    if (web != null && slaap != stil) { stil = slaap; if (slaap) web.onPause(); else web.onResume(); }
    tik();
  }

  /** Elke seconde: helderheid en waarschuwing. */
  void tik() {
    Dienst d = Dienst.ik; if (d == null) return;
    WindowManager.LayoutParams p = getWindow().getAttributes();
    float wil = d.pauze ? -1 : d.slaap ? 0.004f : d.helder() / 100f, nu = p.screenBrightness;
    if (wil > 0 && nu > 0 && !d.slaap && Math.abs(wil - nu) < Math.max(0.005f, nu * 0.08f)) wil = nu; // niet blijven flikkeren bij kleine verschillen
    if (wil != nu) { p.screenBrightness = wil; getWindow().setAttributes(p); }
    d.kijker.draaiing = getWindowManager().getDefaultDisplay().getRotation() * 90;
    balk.setVisibility(d.accuLaag() && !d.slaap && !d.pauze ? View.VISIBLE : View.GONE);
    if (d.accuLaag()) balk.setText("Accu nog " + d.accu + "%. Leg de tablet aan de lader.");
  }

  // --- pagina
  private String doel() { List<String> l = inst.urls(); if (l.isEmpty()) return null; if (nr >= l.size()) nr = 0; return los != null ? los : l.get(nr); }
  String naam() { List<String> l = Dienst.ik == null ? null : Dienst.ik.namen(); return l == null || l.isEmpty() ? null : l.get(Math.min(nr, l.size() - 1)); }
  void kies(int n) { nr = n; los = null; inst.p.edit().putInt("_nr", n).apply(); laad(); }
  void open(String u) { los = u; laad(); }
  void herlaad() { los = null; laad(); }
  void netTerug() { if (mis) { h.removeCallbacks(opnieuw); h.postDelayed(opnieuw, 1500); } }

  private void maak() {
    web = new WebView(this);
    web.setBackgroundColor(Color.BLACK);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !Kern.webadres(r.getUrl().toString()); }
      @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) fout("Het dashboard is niet bereikbaar."); }
      @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse a) { if (r.isForMainFrame() && a.getStatusCode() >= 500) fout("De server geeft een fout (" + a.getStatusCode() + ")."); }
      @Override public void onReceivedSslError(WebView v, SslErrorHandler k, SslError e) { k.cancel(); if (e.getUrl().equals(v.getUrl()) || e.getUrl().equals(doel())) fout("Het beveiligingscertificaat van deze site klopt niet."); }
      @Override public void onPageFinished(WebView v, String u) { if (!mis) { fout.setVisibility(View.GONE); v.setVisibility(View.VISIBLE); } CookieManager.getInstance().flush(); }
      @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { weg(); h.postDelayed(() -> laad(), 2000); return true; }
    });
    web.setWebViewRenderProcessClient(new WebViewRenderProcessClient() {
      @Override public void onRenderProcessUnresponsive(WebView v, WebViewRenderProcess p) { if (++traag >= 12 && p != null) { traag = 0; p.terminate(); } } // komt elke 5 s, dus na een minuut
      @Override public void onRenderProcessResponsive(WebView v, WebViewRenderProcess p) { traag = 0; }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public void onPermissionRequest(PermissionRequest r) {
        boolean eigen = false;
        for (String u : inst.urls()) { android.net.Uri a = android.net.Uri.parse(u), b = r.getOrigin(); eigen |= String.valueOf(a.getScheme()).equals(b.getScheme()) && String.valueOf(a.getAuthority()).equals(b.getAuthority()); }
        boolean mic = false;
        for (String x : r.getResources()) mic |= x.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
        if (eigen && mic && inst.b("microfoon") && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) r.grant(new String[] {PermissionRequest.RESOURCE_AUDIO_CAPTURE}); else r.deny();
      }
      @Override public void onShowCustomView(View v, CustomViewCallback k) { if (video != null) { k.onCustomViewHidden(); return; } video = v; videoKlaar = k; wortel.addView(v, 1, vol()); }
      @Override public void onHideCustomView() { if (video == null) return; wortel.removeView(video); video = null; videoKlaar.onCustomViewHidden(); }
    });
    wortel.addView(web, 0, vol());
    if (stil) web.onPause();
  }

  private void weg() { if (web != null) { wortel.removeView(web); web.destroy(); web = null; } }

  private void laad() {
    String u = doel(); if (u == null) return;
    h.removeCallbacks(opnieuw); mis = false; traag = 0;
    if (web == null) maak();
    if (u.equals(web.getUrl())) web.reload(); else web.loadUrl(u);
  }

  private void fout(String t) {
    mis = true; web.setVisibility(View.INVISIBLE);
    fout.setText(t + "\nIk probeer het vanzelf opnieuw.\n\nInstellingen: houd " + (3 + inst.i("vingers")) + " vingers twee tellen op het scherm."); fout.setVisibility(View.VISIBLE);
    h.removeCallbacks(opnieuw); h.postDelayed(opnieuw, 15000);
  }

  // --- vegen: van boven naar beneden, of vlot opzij met twee vingers, zodat draaien en zoomen in het 3D-beeld blijft werken
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    Dienst d = Dienst.ik;
    int a = e.getActionMasked(), b = wortel.getWidth(), ho = wortel.getHeight(); float dp = getResources().getDisplayMetrics().density;
    if (a == MotionEvent.ACTION_DOWN && d != null && d.slaap) slikken = true; // de eerste tik zet alleen het scherm aan
    if (d != null) d.aangeraakt();
    if (slikken) { if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) slikken = false; return true; }
    float x = e.getX(), y = e.getY();
    if (a == MotionEvent.ACTION_DOWN) {
      x0 = x; y0 = y; t0 = e.getEventTime();
      trek = inst.b("trek") && y < 56 * dp; veeg = false; hoek = x > b - 64 * dp && y < 64 * dp;
      if (hoek) h.postDelayed(naarInst, 2000);
    } else if (a == MotionEvent.ACTION_POINTER_DOWN) {
      h.removeCallbacks(naarInst); trek = false;
      hoek = e.getPointerCount() >= 3 + inst.i("vingers"); // vingers stilhouden, waar dan ook: instellingen
      if (hoek) { x0 = x; y0 = y; h.postDelayed(naarInst, 2000); }
      veeg = e.getPointerCount() == 2 && inst.urls().size() > 1;
      if (veeg) { t2 = e.getEventTime(); for (int i = 0; i < 2; i++) { tx[i] = e.getX(i); ty[i] = e.getY(i); } }
    } else if (a == MotionEvent.ACTION_POINTER_UP && hoek) { hoek = false; h.removeCallbacks(naarInst);
    } else if (a == MotionEvent.ACTION_POINTER_UP && veeg) {
      veeg = false;
      int k = Kern.veeg2(e.getX(0) - tx[0], e.getY(0) - ty[0], e.getX(1) - tx[1], e.getY(1) - ty[1], b, e.getEventTime() - t2), n = inst.urls().size();
      if (k != 0) { stop(e); slikken = true; kies((nr + k + n) % n); return true; } // de vinger die nog ligt telt niet meer mee
    }
    else if (a == MotionEvent.ACTION_MOVE && hoek && Math.hypot(x - x0, y - y0) > 24 * dp) hoek = false;
    else if (a == MotionEvent.ACTION_UP) {
      hoek = false;
      boolean vlot = e.getEventTime() - t0 < 1200; float dx = x - x0, dy = y - y0;
      if (vlot && trek && dy > ho * 0.3f && Math.abs(dx) < dy / 2) { stop(e); herlaad(); return true; }
    }
    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { hoek = false; h.removeCallbacks(naarInst); }
    return super.dispatchTouchEvent(e);
  }
  private void stop(MotionEvent e) { h.removeCallbacks(naarInst); MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle(); }

  @Override public void onBackPressed() { if (video != null) web.getWebChromeClient().onHideCustomView(); else if (web != null && web.canGoBack()) web.goBack(); }
}

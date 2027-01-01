package nl.damver.kiosk;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Beheerpagina voor in het eigen netwerk. Alles behalve de inlogpagina vraagt een geldige sessie. */
final class Web implements Runnable {
  static final int POORT = 2424;
  private final Dienst d; private volatile boolean aan = true; private volatile ServerSocket s;
  private final ExecutorService werk = Executors.newFixedThreadPool(4);
  private final Kern.Rem rem = new Kern.Rem();
  private volatile String sessie; private volatile long tot;
  private final byte[] pagina;

  Web(Dienst d) { this.d = d; try (InputStream i = d.getResources().openRawResource(R.raw.beheer)) { pagina = lees(i, i.available()); } catch (IOException e) { throw new IllegalStateException(e); } }
  void start() { Thread t = new Thread(this, "web"); t.setDaemon(true); t.start(); }
  void stop() { aan = false; try { if (s != null) s.close(); } catch (IOException e) { /* al dicht */ } werk.shutdownNow(); }

  @Override public void run() {
    while (aan) {
      try (ServerSocket x = new ServerSocket()) {
        s = x; x.setReuseAddress(true); x.bind(new InetSocketAddress(POORT));
        while (aan) { final Socket k = x.accept(); try { werk.execute(() -> klant(k)); } catch (RejectedExecutionException e) { k.close(); } }
      } catch (IOException e) { if (aan) try { Thread.sleep(5000); } catch (InterruptedException i) { return; } }
    }
  }

  private static byte[] lees(InputStream i, int n) throws IOException { byte[] b = new byte[n]; new DataInputStream(i).readFully(b); return b; }

  private static String regel(InputStream i) throws IOException {
    StringBuilder b = new StringBuilder();
    for (int c; (c = i.read()) != '\n'; ) { if (c < 0) throw new EOFException(); if (c != '\r') b.append((char) c); if (b.length() > 8192) throw new IOException("te lang"); }
    return b.toString();
  }

  private void klant(Socket k) {
    try (Socket kk = k) {
      k.setSoTimeout(8000);
      if (!Kern.thuis(k.getInetAddress())) return;
      InputStream in = new BufferedInputStream(k.getInputStream());
      String[] vraag = regel(in).split(" ");
      Map<String, String> kop = new HashMap<>();
      for (String r; !(r = regel(in)).isEmpty(); ) { int p = r.indexOf(':'); if (p > 0) kop.put(r.substring(0, p).toLowerCase(Locale.ROOT), r.substring(p + 1).trim()); if (kop.size() > 60) return; }
      if (vraag.length < 2) return;
      int n = Integer.parseInt(kop.getOrDefault("content-length", "0"));
      if (vraag[0].equals("POST") && vraag[1].equals("/nieuw") && n > 0 && n <= Bijwerken.MAX) {
        if (!"1".equals(kop.get("x-kiosk")) || !geldig(kop.get("cookie"))) { stuur(k, 401, "text/plain", new byte[0], null); return; }
        String f; try { f = Bijwerken.begin(d, in, n); } catch (IOException | RuntimeException e) { f = "Niet gelukt: " + e.getMessage(); }
        stuur(k, 200, "application/json", new JSONObject().put("fout", f).toString().getBytes(StandardCharsets.UTF_8), null); return;
      }
      if (n < 0 || n > 65536) { stuur(k, 413, "text/plain", "te groot".getBytes(), null); return; }
      String lijf = new String(lees(in, n), StandardCharsets.UTF_8), pad = vraag[1].replaceAll("\\?.*", "");
      boolean post = vraag[0].equals("POST");
      if (!post && pad.equals("/")) { stuur(k, 200, "text/html; charset=utf-8", pagina, null); return; }
      // Een vreemde website kan deze kop niet meesturen, dus ook geen opdrachten namens jou geven.
      if (post && !"1".equals(kop.get("x-kiosk"))) { stuur(k, 403, "text/plain", new byte[0], null); return; }
      if (post && pad.equals("/in")) { in(k, new JSONObject(lijf).optString("pin")); return; }
      if (!geldig(kop.get("cookie"))) { stuur(k, 401, "text/plain", new byte[0], null); return; }
      if (!post && pad.equals("/camera.jpg")) {
        byte[] f = d.inst.b("camAfstand") ? d.kijker.foto : null;
        if (f == null) stuur(k, 404, "text/plain", new byte[0], null); else stuur(k, 200, "image/jpeg", f, null);
        return;
      }
      FutureTask<JSONObject> t = new FutureTask<>(() -> antwoord(post, pad, lijf));
      d.hoofd.post(t);
      JSONObject o = t.get(5, TimeUnit.SECONDS);
      stuur(k, o == null ? 404 : 200, "application/json", o == null ? new byte[0] : o.toString().getBytes(StandardCharsets.UTF_8), null);
    } catch (Exception e) { /* afgebroken of onzin: niets terugsturen */ }
  }

  /** Draait op de hoofddraad. */
  private JSONObject antwoord(boolean post, String pad, String lijf) throws Exception {
    if (!post && pad.equals("/staat")) return d.staat().put("naam", d.inst.t("naam")).put("mqtt", d.mqttStaat).put("versie", d.getPackageManager().getPackageInfo(d.getPackageName(), 0).versionName).put("bijwerken", Bijwerken.stand).put("camAfstand", d.inst.b("camAfstand")).put("dashboards", new org.json.JSONArray(d.namen())).put("stemmen", d.stemmen());
    if (!post && pad.equals("/inst")) d.stemStart();
    if (!post && pad.equals("/inst")) return new JSONObject().put("velden", Inst.schema()).put("waarden", d.inst.json());
    if (post && pad.equals("/inst")) { String f = d.inst.lees(new JSONObject(lijf), true); d.ververs(); return new JSONObject().put("fout", f); }
    if (post && pad.equals("/doe")) { JSONObject o = new JSONObject(lijf); return new JSONObject().put("fout", d.doe(o.getString("wat"), o.optString("waarde"))); }
    if (post && pad.equals("/uit")) { sessie = null; return new JSONObject(); }
    return null;
  }

  private synchronized void in(Socket k, String pin) throws IOException {
    long nu = Dienst.nu();
    if (!rem.mag(nu)) { stuur(k, 429, "text/plain", new byte[0], null); return; }
    if (!d.inst.pinKlopt(pin)) { rem.mis(nu); stuur(k, 403, "text/plain", new byte[0], null); return; }
    rem.goed();
    byte[] b = new byte[24]; new SecureRandom().nextBytes(b);
    sessie = Base64.getUrlEncoder().withoutPadding().encodeToString(b); tot = nu + 12 * 3600000L;
    stuur(k, 200, "application/json", "{}".getBytes(), "kiosk=" + sessie + "; HttpOnly; SameSite=Strict; Path=/");
  }

  private boolean geldig(String cookie) {
    String x = sessie;
    if (cookie == null || x == null || Dienst.nu() > tot) return false;
    for (String c : cookie.split(";")) if (java.security.MessageDigest.isEqual(c.trim().getBytes(), ("kiosk=" + x).getBytes())) return true;
    return false;
  }

  private static void stuur(Socket k, int code, String soort, byte[] b, String cookie) throws IOException {
    OutputStream o = new BufferedOutputStream(k.getOutputStream());
    o.write(("HTTP/1.1 " + code + " X\r\nContent-Type: " + soort + "\r\nContent-Length: " + b.length + "\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\n"
        + "Content-Security-Policy: default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src 'self' blob:\r\n" + (cookie == null ? "" : "Set-Cookie: " + cookie + "\r\n") + "\r\n").getBytes());
    o.write(b); o.flush();
  }
}

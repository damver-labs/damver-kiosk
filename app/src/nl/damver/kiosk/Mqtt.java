package nl.damver.kiosk;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Kleine MQTT 3.1.1-client. ponytail: alleen QoS 0; neem een bibliotheek als berichten nooit verloren mogen gaan. */
class Mqtt implements Runnable {
  interface Oor { void verbonden(); void bericht(String topic, String tekst); void weg(String reden); }

  /** Een server mag de tablet niet laten vastlopen met een reuzenbericht. */
  static final int MAX = 1_000_000;
  private final String host, naam, wachtwoord, id, wil;
  private final int poort;
  private final boolean tls;
  private final Oor oor;
  private volatile boolean aan = true, klaar;
  private Socket s;
  private DataOutputStream uit;

  Mqtt(String adres, String naam, String wachtwoord, String id, String wil, Oor oor) {
    String a = adres.trim();
    tls = a.startsWith("ssl://") || a.startsWith("mqtts://");
    a = a.replaceFirst("^\\w+://", "").replaceAll("/.*$", "");
    int p = a.lastIndexOf(':');
    host = p > 0 ? a.substring(0, p) : a;
    poort = p > 0 ? Integer.parseInt(a.substring(p + 1)) : tls ? 8883 : 1883;
    this.naam = naam; this.wachtwoord = wachtwoord; this.id = id; this.wil = wil; this.oor = oor;
  }

  void start() { Thread t = new Thread(this, "mqtt"); t.setDaemon(true); t.start(); }

  void stop() {
    aan = false;
    new Thread(() -> { if (klaar) stuur(wil, "offline", true); sluit(); }).start();
  }

  private synchronized void sluit() { klaar = false; try { if (s != null) s.close(); } catch (IOException e) { /* was al dicht */ } }

  @Override public void run() {
    int wacht = 2;
    while (aan) {
      String reden = "verbinding verbroken";
      try {
        Socket k = new Socket();
        k.connect(new InetSocketAddress(host, poort), 8000);
        if (tls) {
          SSLSocket t = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(k, host, poort, true);
          SSLParameters sp = t.getSSLParameters(); sp.setEndpointIdentificationAlgorithm("HTTPS"); t.setSSLParameters(sp);
          t.startHandshake(); k = t;
        }
        k.setSoTimeout(20000);
        synchronized (this) { s = k; uit = new DataOutputStream(new BufferedOutputStream(k.getOutputStream())); }
        DataInputStream in = new DataInputStream(new BufferedInputStream(k.getInputStream()));
        groet();
        boolean vraagt = false;
        while (aan) {
          int kop;
          try { kop = in.readUnsignedByte(); vraagt = false; }
          catch (SocketTimeoutException e) { if (vraagt) throw new IOException("geen antwoord"); vraagt = true; pakket(0xC0, new byte[0]); continue; }
          int lang = lengte(in); if (lang > MAX) throw new IOException("bericht te groot");
          byte[] d = new byte[lang];
          in.readFully(d);
          int soort = kop >> 4;
          if (soort == 2) {
            if (d[1] != 0) { wacht = 60; throw new IOException(d[1] == 4 || d[1] == 5 ? "naam of wachtwoord klopt niet" : "geweigerd (" + d[1] + ")"); }
            klaar = true; wacht = 2; oor.verbonden();
          } else if (soort == 3) {
            int n = (d[0] & 255) << 8 | d[1] & 255, na = 2 + n + ((kop >> 1 & 3) > 0 ? 2 : 0);
            oor.bericht(new String(d, 2, n, StandardCharsets.UTF_8), new String(d, na, d.length - na, StandardCharsets.UTF_8));
          }
        }
      } catch (Exception e) { reden = e.getMessage() == null ? e.toString() : e.getMessage(); }
      sluit();
      if (!aan) return;
      oor.weg(reden);
      try { Thread.sleep(wacht * 1000L); } catch (InterruptedException e) { return; }
      wacht = Math.min(60, wacht * 2);
    }
  }

  static int lengte(InputStream in) throws IOException {
    int n = 0;
    for (int i = 0; i < 4; i++) { int b = in.read(); if (b < 0) throw new EOFException("verbinding gesloten"); n |= (b & 127) << 7 * i; if (b < 128) return n; }
    throw new IOException("kapot pakket");
  }

  private static void tekst(DataOutputStream d, String t) throws IOException { byte[] b = t.getBytes(StandardCharsets.UTF_8); d.writeShort(b.length); d.write(b); }

  private void groet() throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream(); DataOutputStream d = new DataOutputStream(b);
    boolean n = !naam.isEmpty();
    tekst(d, "MQTT"); d.write(4); d.write(0x02 | 0x04 | 0x20 | (n ? 0xC0 : 0)); d.writeShort(45);
    tekst(d, id); tekst(d, wil); tekst(d, "offline");
    if (n) { tekst(d, naam); tekst(d, wachtwoord); }
    pakket(0x10, b.toByteArray());
  }

  private synchronized void pakket(int kop, byte[] d) throws IOException {
    uit.write(kop);
    int n = d.length;
    do { int b = n & 127; n >>= 7; uit.write(n > 0 ? b | 128 : b); } while (n > 0);
    uit.write(d); uit.flush();
  }

  void luister(String topic) {
    try { ByteArrayOutputStream b = new ByteArrayOutputStream(); DataOutputStream d = new DataOutputStream(b); d.writeShort(1); tekst(d, topic); d.write(0); pakket(0x82, b.toByteArray()); }
    catch (IOException e) { sluit(); }
  }

  boolean verbonden() { return klaar; }

  void stuur(String topic, String t, boolean bewaar) {
    if (!klaar) return;
    try { ByteArrayOutputStream b = new ByteArrayOutputStream(); DataOutputStream d = new DataOutputStream(b); tekst(d, topic); d.write(t.getBytes(StandardCharsets.UTF_8)); pakket(bewaar ? 0x31 : 0x30, b.toByteArray()); }
    catch (IOException e) { sluit(); }
  }
}

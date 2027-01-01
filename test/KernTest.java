package nl.damver.kiosk;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class KernTest {
  static int n;
  static void ok(boolean b, String wat) { n++; if (!b) throw new AssertionError(wat); }

  public static void main(String[] a) throws Exception {
    ok(Kern.helderheid(0, 5, 100) == 5 && Kern.helderheid(400, 5, 100) == 100 && Kern.helderheid(90000, 5, 100) == 100, "uitersten");
    int v = 0; for (int l = 0; l < 500; l += 5) { int h = Kern.helderheid(l, 5, 100); ok(h >= v, "loopt op"); v = h; }
    ok(Kern.nacht("23:00", "07:00", 30) && Kern.nacht("23:00", "07:00", 1400) && !Kern.nacht("23:00", "07:00", 420) && !Kern.nacht("", "07:00", 30) && Kern.nacht("13:00", "14:00", 800), "nacht");
    ok(Kern.tijd("24:00") < 0 && Kern.tijd("7:05") == 425, "tijd");

    byte[] leeg = new byte[640 * 480], lamp = new byte[640 * 480], mens = new byte[640 * 480];
    for (int i = 0; i < leeg.length; i++) { int x = i % 640, y = i / 640; leeg[i] = (byte) (40 + x / 10); lamp[i] = (byte) (2 * (40 + x / 10)); mens[i] = x > 250 && x < 390 && y > 120 ? (byte) 200 : leeg[i]; }
    float[] l = Kern.vakken(leeg, 640, 480);
    ok(Kern.beweging(l, l) == 0 && Kern.beweging(l, null) == 0, "stil");
    ok(Kern.beweging(Kern.vakken(lamp, 640, 480), l) < 1, "lamp aan is geen beweging");
    ok(Kern.beweging(Kern.vakken(mens, 640, 480), l) > Kern.drempel(60), "mens is beweging");
    ok(Math.abs(Kern.drempel(1) - 20) < .01 && Math.abs(Kern.drempel(100) - .5) < .01, "drempel");

    String p = Kern.verberg("geheim1");
    ok(!p.contains("geheim1") && Kern.klopt("geheim1", p) && !Kern.klopt("geheim2", p) && !Kern.klopt("x", null), "pincode");
    Kern.Rem r = new Kern.Rem(); for (int i = 0; i < 4; i++) r.mis(0); ok(r.mag(1), "4 fout mag"); r.mis(0); ok(!r.mag(1) && r.mag(900001), "5 fout dicht");
    ok(Kern.thuis(InetAddress.getByName("192.168.1.10")) && !Kern.thuis(InetAddress.getByName("8.8.8.8")), "eigen netwerk");
    ok(Kern.webadres("http://a:8123/x") && !Kern.webadres("javascript:alert(1)") && !Kern.webadres("file:///x"), "adres");
    ok(Kern.veeg2(-400, 20, -380, 10, 1600, 300) == 1 && Kern.veeg2(400, 20, 380, 10, 1600, 300) == -1, "twee vingers opzij");
    ok(Kern.veeg2(-400, 0, 400, 0, 1600, 300) == 0 && Kern.veeg2(-400, 0, -50, 0, 1600, 300) == 0, "zoomen wisselt niet");
    ok(Kern.veeg2(-400, 0, -400, 0, 1600, 1500) == 0 && Kern.veeg2(-300, 400, -300, 400, 1600, 300) == 0 && Kern.veeg2(-60, 0, -60, 0, 1600, 200) == 0, "schuiven wisselt niet");
    ok(Kern.isGeluid("http://a/x.mp3") && Kern.isGeluid("https://a/b.WAV?t=1") && !Kern.isGeluid("https://a/kamer") && !Kern.isGeluid("https://a/?f=x.mp3"), "geluid");

    // MQTT tegen een nagemaakte server: aanmelden, ontvangen, versturen (ook > 127 bytes) en opnieuw verbinden.
    ServerSocket s = new ServerSocket(0);
    BlockingQueue<String> uit = new LinkedBlockingQueue<>();
    Mqtt m = new Mqtt("mqtt://127.0.0.1:" + s.getLocalPort(), "jan", "ww", "id", "x/online", new Mqtt.Oor() {
      public void verbonden() { uit.add("verbonden"); } public void bericht(String t, String w) { uit.add(t + "=" + w); } public void weg(String x) { uit.add("weg"); } });
    m.start();
    for (int ronde = 0; ronde < 2; ronde++) {
      Socket k = s.accept(); DataInputStream in = new DataInputStream(k.getInputStream()); OutputStream o = k.getOutputStream();
      ok(in.read() == 0x10, "aanmelden"); byte[] d = new byte[Mqtt.lengte(in)]; in.readFully(d);
      ok(new String(d).contains("jan") && (d[7] & 0xC0) == 0xC0 && (d[7] & 0x24) == 0x24, "naam en testament");
      o.write(new byte[] {0x20, 2, 0, 0, 0x30, 5, 0, 1, 't', 'j', 'a'}); o.flush();
      ok("verbonden".equals(uit.poll(5, TimeUnit.SECONDS)) && "t=ja".equals(uit.poll(5, TimeUnit.SECONDS)), "ontvangen");
      m.stuur("q", "é".repeat(300), true);
      ok(in.read() == 0x31, "bewaren"); d = new byte[Mqtt.lengte(in)]; in.readFully(d); ok(d.length == 603, "lang bericht");
      k.close(); ok("weg".equals(uit.poll(5, TimeUnit.SECONDS)), "verbroken");
    }
    try (Socket k = s.accept()) { // een reuzenbericht mag de app niet laten omvallen
      DataInputStream in = new DataInputStream(k.getInputStream()); byte[] d; in.read(); d = new byte[Mqtt.lengte(in)]; in.readFully(d);
      k.getOutputStream().write(new byte[] {0x20, 2, 0, 0, 0x30, -1, -1, -1, 127}); k.getOutputStream().flush();
      ok("verbonden".equals(uit.poll(5, TimeUnit.SECONDS)) && "weg".equals(uit.poll(5, TimeUnit.SECONDS)), "te groot bericht geweigerd");
    }
    m.stop();
    System.out.println(n + " controles goed");
    System.exit(0);
  }
}

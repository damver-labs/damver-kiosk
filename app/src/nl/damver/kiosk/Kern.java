package nl.damver.kiosk;

import java.net.InetAddress;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Rekenwerk zonder Android, zodat test/KernTest.java het op de computer kan nalopen. */
final class Kern {
  static final int B = 32, H = 24;

  /** Omgevingslicht (lux) naar schermhelderheid in procenten; logaritmisch, zoals het oog. 400 lux is een goed verlichte kamer. */
  static int helderheid(float lux, int min, int max) {
    if (max < min) max = min;
    double d = Math.log10(1 + Math.max(0, lux)) / Math.log10(401);
    return (int) Math.round(min + (max - min) * Math.min(1, d));
  }

  /** Minuten na middernacht, of -1. */
  static int tijd(String s) {
    if (s == null || !s.trim().matches("([01]?\\d|2[0-3]):[0-5]\\d")) return -1;
    String[] d = s.trim().split(":");
    return Integer.parseInt(d[0]) * 60 + Integer.parseInt(d[1]);
  }

  static boolean nacht(String van, String tot, int nu) {
    int a = tijd(van), b = tijd(tot);
    if (a < 0 || b < 0 || a == b) return false;
    return a < b ? nu >= a && nu < b : nu >= a || nu < b;
  }

  /** Verkleint een grijsbeeld tot 32x24 vakgemiddelden. */
  static float[] vakken(byte[] y, int b, int h) {
    float[] uit = new float[B * H];
    for (int j = 0; j < H; j++) for (int i = 0; i < B; i++) {
      int x0 = i * b / B, x1 = (i + 1) * b / B, y0 = j * h / H, y1 = (j + 1) * h / H, som = 0, n = 0;
      for (int yy = y0; yy < y1; yy += 2) for (int xx = x0; xx < x1; xx += 2) { som += y[yy * b + xx] & 255; n++; }
      uit[j * B + i] = n == 0 ? 0 : (float) som / n;
    }
    return uit;
  }

  static float gemiddeld(float[] v) { float s = 0; for (float x : v) s += x; return s / v.length; }

  /** Deel van het beeld (0-100) dat veranderde. Een lamp die aangaat verandert alles evenredig en telt dus niet mee. */
  static float beweging(float[] a, float[] b) {
    if (a == null || b == null) return 0;
    float ga = Math.max(1, gemiddeld(a)), gb = Math.max(1, gemiddeld(b)), schaal = ga / gb;
    int n = 0;
    for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - b[i] * schaal) > 7 + 0.04f * ga) n++;
    return 100f * n / a.length;
  }

  /** Gevoeligheid 1-100 naar het deel van het beeld dat moet bewegen: 1 = 20%, 100 = 0,5%. */
  static float drempel(int gevoelig) { return (float) (20 * Math.pow(0.025, (Math.max(1, Math.min(100, gevoelig)) - 1) / 99.0)); }

  static String verberg(String pin) {
    byte[] zout = new byte[16];
    new SecureRandom().nextBytes(zout);
    return Base64.getEncoder().encodeToString(zout) + ":" + Base64.getEncoder().encodeToString(hash(pin, zout));
  }

  static boolean klopt(String pin, String bewaard) {
    if (pin == null || bewaard == null || !bewaard.contains(":")) return false;
    String[] d = bewaard.split(":");
    return MessageDigest.isEqual(hash(pin, Base64.getDecoder().decode(d[0])), Base64.getDecoder().decode(d[1]));
  }

  private static byte[] hash(String pin, byte[] zout) {
    try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pin.toCharArray(), zout, 20000, 256)).getEncoded(); }
    catch (Exception e) { throw new IllegalStateException(e); }
  }

  static boolean thuis(InetAddress a) {
    byte[] b = a.getAddress();
    return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || (b.length == 16 && (b[0] & 0xfe) == 0xfc);
  }

  static boolean webadres(String u) { return u != null && u.matches("(?i)https?://[^\\s/]+.*"); }

  /** Telt foute pogingen: na 5 fouten een kwartier dicht. */
  static final class Rem {
    int fout; long dicht;
    synchronized boolean mag(long nu) { return nu >= dicht; }
    synchronized void mis(long nu) { if (++fout >= 5) { fout = 0; dicht = nu + 15 * 60000L; } }
    synchronized void goed() { fout = 0; }
  }

  /** Een geluidsbestand als pagina openen geeft alleen een zwart scherm. */
  static boolean isGeluid(String u) { return u.toLowerCase(java.util.Locale.ROOT).matches("[^?#]+[.](mp3|wav|ogg|oga|opus|m4a|aac|flac)([?#].*)?"); }

  /** Vlotte veeg opzij met twee vingers: 1 = volgende, -1 = vorige, 0 = iets anders, zoals zoomen of schuiven. */
  static int veeg2(float ax, float ay, float bx, float by, int breed, long ms) {
    float min = Math.min(Math.abs(ax), Math.abs(bx)), max = Math.max(Math.abs(ax), Math.abs(bx));
    if (ms > 700 || ax * bx <= 0 || min < breed * 0.12f || min < max * 0.6f || Math.max(Math.abs(ay), Math.abs(by)) > max / 2) return 0;
    return ax < 0 ? 1 : -1;
  }
}

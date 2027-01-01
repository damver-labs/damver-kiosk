package nl.damver.kiosk;

import android.content.Context;
import android.graphics.*;
import android.hardware.camera2.*;
import android.media.*;
import android.os.*;
import android.util.*;
import android.view.Surface;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.*;

/** Kijkt een paar keer per seconde mee met de camera aan de voorkant. Beelden blijven in het geheugen. */
@SuppressWarnings("deprecation")
final class Kijker {
  interface Oor { void gezien(float beweging, int gezichten); }
  private static final int ELKE = 400;

  private final Context c; private final Oor oor; private final Handler hoofd = new Handler(Looper.getMainLooper());
  private final HandlerThread draad = new HandlerThread("kijker", android.os.Process.THREAD_PRIORITY_BACKGROUND); private final Handler h;
  private final Runnable openen = this::open;
  private CameraDevice toestel; private ImageReader lezer;
  private volatile boolean aan; private long vorige; private float[] oud;
  private int hoek; private boolean voorkant;
  volatile boolean gezicht, bewaar; volatile int draaiing; volatile float lux = -1; volatile String fout = "";
  volatile byte[] foto; volatile long fotoTijd; private volatile double belichting;

  Kijker(Context c, Oor oor) { this.c = c; this.oor = oor; draad.start(); h = new Handler(draad.getLooper()); }
  boolean aan() { return aan; }

  void start() {
    if (aan) return;
    aan = true; oud = null; vorige = 0;
    h.post(openen);
  }

  void stop() {
    if (!aan) return;
    aan = false; foto = null; lux = -1;
    h.removeCallbacks(openen); h.post(this::dicht);
  }

  void einde() { stop(); draad.quitSafely(); }

  private void dicht() {
    try { if (toestel != null) toestel.close(); } catch (Exception e) { /* al dicht */ }
    if (lezer != null) lezer.close();
    toestel = null; lezer = null;
  }

  private void opnieuw(String f) { fout = f; dicht(); h.removeCallbacks(openen); if (aan) h.postDelayed(openen, 10000); }

  private void open() {
    if (!aan) return;
    try {
      CameraManager m = c.getSystemService(CameraManager.class);
      String id = null;
      for (String s : m.getCameraIdList()) { Integer f = m.getCameraCharacteristics(s).get(CameraCharacteristics.LENS_FACING); if (id == null || f != null && f == CameraMetadata.LENS_FACING_FRONT) { id = s; if (f != null && f == CameraMetadata.LENS_FACING_FRONT) break; } }
      if (id == null) { fout = "geen camera gevonden"; return; }
      CameraCharacteristics k = m.getCameraCharacteristics(id);
      hoek = k.get(CameraCharacteristics.SENSOR_ORIENTATION);
      voorkant = k.get(CameraCharacteristics.LENS_FACING) == CameraMetadata.LENS_FACING_FRONT;
      Size maat = null;
      for (Size s : k.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.YUV_420_888))
        if (maat == null || Math.abs(s.getWidth() * s.getHeight() - 307200) < Math.abs(maat.getWidth() * maat.getHeight() - 307200)) maat = s;
      Range<Integer> tempo = null;
      for (Range<Integer> r : k.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))
        if (tempo == null || r.getLower() < tempo.getLower() || r.getLower().equals(tempo.getLower()) && r.getUpper() < tempo.getUpper()) tempo = r;
      final Range<Integer> traag = tempo;
      lezer = ImageReader.newInstance(maat.getWidth(), maat.getHeight(), ImageFormat.YUV_420_888, 2);
      lezer.setOnImageAvailableListener(this::beeld, h);
      m.openCamera(id, new CameraDevice.StateCallback() {
        @Override public void onOpened(CameraDevice d) {
          if (!aan) { d.close(); return; }
          toestel = d;
          try {
            final Surface vlak = lezer.getSurface();
            d.createCaptureSession(Collections.singletonList(vlak), new CameraCaptureSession.StateCallback() {
              @Override public void onConfigured(CameraCaptureSession s) {
                if (!aan || toestel == null) return;
                try {
                  CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                  b.addTarget(vlak);
                  if (traag != null) b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, traag);
                  s.setRepeatingRequest(b.build(), new CameraCaptureSession.CaptureCallback() {
                    @Override public void onCaptureCompleted(CameraCaptureSession ss, CaptureRequest r, TotalCaptureResult u) {
                      Long t = u.get(CaptureResult.SENSOR_EXPOSURE_TIME); Integer iso = u.get(CaptureResult.SENSOR_SENSITIVITY);
                      belichting = t == null || iso == null ? 0 : t / 1e9 * iso;
                    }
                  }, h);
                  fout = "";
                } catch (Exception e) { opnieuw(String.valueOf(e.getMessage())); }
              }
              @Override public void onConfigureFailed(CameraCaptureSession s) { opnieuw("camera weigert"); }
            }, h);
          } catch (Exception e) { opnieuw(String.valueOf(e.getMessage())); }
        }
        @Override public void onDisconnected(CameraDevice d) { d.close(); opnieuw("een andere app gebruikt de camera"); }
        @Override public void onError(CameraDevice d, int n) { d.close(); opnieuw("camerafout " + n); }
      }, h);
    } catch (SecurityException e) { fout = "geen toestemming voor de camera"; }
    catch (Exception e) { opnieuw(String.valueOf(e.getMessage())); }
  }

  private void beeld(ImageReader r) {
    try (Image im = r.acquireLatestImage()) {
      long nu = SystemClock.elapsedRealtime();
      if (im == null || !aan || nu - vorige < ELKE) return;
      vorige = nu;
      int b = im.getWidth(), ho = im.getHeight();
      byte[] y = vlak(im.getPlanes()[0], b, ho);
      float[] v = Kern.vakken(y, b, ho);
      final float beweging = Kern.beweging(v, oud);
      oud = v;
      if (belichting > 0) lux = (float) (1000 / belichting * Kern.gemiddeld(v) / 118); // schatting: belichtingsformule met f/2
      int graden = ((voorkant ? hoek + draaiing : hoek - draaiing) + 360) % 360;
      int n = 0;
      if (gezicht) n = gezichten(y, b, ho, graden);
      if (bewaar) { foto = jpeg(im, y, b, ho, graden); fotoTijd = nu; } else foto = null;
      final int g = n;
      hoofd.post(() -> { if (aan) oor.gezien(beweging, g); });
    } catch (IllegalStateException e) { /* camera ging net dicht */ }
  }

  private static byte[] vlak(Image.Plane p, int b, int h) {
    ByteBuffer bron = p.getBuffer(); int rij = p.getRowStride(), stap = p.getPixelStride();
    byte[] uit = new byte[b * h], r = new byte[rij];
    for (int j = 0; j < h; j++) {
      bron.position(j * rij);
      int n = Math.min(rij, bron.remaining());
      bron.get(r, 0, n);
      if (stap == 1) System.arraycopy(r, 0, uit, j * b, b); else for (int i = 0; i < b; i++) uit[j * b + i] = r[i * stap];
    }
    return uit;
  }

  // ponytail: de gezichtszoeker die in Android zit, alleen van voren en tot een paar meter; ML Kit als dat te weinig blijkt.
  private static int gezichten(byte[] y, int b, int h, int graden) {
    boolean kwart = graden % 180 != 0; int bb = (kwart ? h : b) & ~1, hh = kwart ? b : h;
    short[] uit = new short[bb * hh];
    for (int j = 0; j < hh; j++) for (int i = 0; i < bb; i++) {
      int x, yy;
      switch (graden) { case 90: x = j; yy = h - 1 - i; break; case 180: x = b - 1 - i; yy = h - 1 - j; break; case 270: x = b - 1 - j; yy = i; break; default: x = i; yy = j; }
      int g = y[yy * b + x] & 255;
      uit[j * bb + i] = (short) ((g >> 3) << 11 | (g >> 2) << 5 | g >> 3);
    }
    Bitmap bm = Bitmap.createBitmap(bb, hh, Bitmap.Config.RGB_565);
    bm.copyPixelsFromBuffer(java.nio.ShortBuffer.wrap(uit));
    FaceDetector.Face[] f = new FaceDetector.Face[3];
    int n = new FaceDetector(bb, hh, 3).findFaces(bm, f);
    bm.recycle();
    return n;
  }

  private static byte[] jpeg(Image im, byte[] y, int b, int h, int graden) {
    byte[] u = vlak(im.getPlanes()[1], b / 2, h / 2), v = vlak(im.getPlanes()[2], b / 2, h / 2), nv = Arrays.copyOf(y, b * h + 2 * (b / 2) * (h / 2));
    for (int i = 0; i < u.length; i++) { nv[b * h + 2 * i] = v[i]; nv[b * h + 2 * i + 1] = u[i]; }
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    new YuvImage(nv, ImageFormat.NV21, b, h, null).compressToJpeg(new Rect(0, 0, b, h), 80, o);
    if (graden == 0) return o.toByteArray();
    Bitmap bm = BitmapFactory.decodeByteArray(o.toByteArray(), 0, o.size()); Matrix m = new Matrix(); m.postRotate(graden);
    Bitmap d = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
    o.reset(); d.compress(Bitmap.CompressFormat.JPEG, 80, o); bm.recycle(); d.recycle();
    return o.toByteArray();
  }
}

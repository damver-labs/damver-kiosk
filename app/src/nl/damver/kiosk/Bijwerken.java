package nl.damver.kiosk;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;

/** Werkt alleen deze app zelf bij. Android weigert een bestand dat niet met dezelfde sleutel is gemaakt. */
final class Bijwerken {
  static final int MAX = 30_000_000;
  /** Wat er met de laatste poging gebeurde; staat op de beheerpagina. */
  static volatile String stand = "";

  /** Geeft leeg terug als de tablet ermee bezig is, anders wat er mis is. */
  static synchronized String begin(Context c, InputStream in, int n) throws IOException {
    File f = new File(c.getCacheDir(), "nieuw.apk");
    try {
      try (OutputStream o = new FileOutputStream(f)) { byte[] b = new byte[65536]; for (int over = n; over > 0; ) { int k = in.read(b, 0, Math.min(b.length, over)); if (k < 0) throw new EOFException(); o.write(b, 0, k); over -= k; } }
      PackageManager pm = c.getPackageManager();
      if (!pm.canRequestPackageInstalls()) return "Sta bijwerken eerst toe op de tablet, bij Toestemmingen.";
      PackageInfo p = pm.getPackageArchiveInfo(f.getPath(), 0);
      if (p == null || !p.packageName.equals(c.getPackageName())) return "Dit is geen bestand van Damver Kiosk.";
      long nu; try { nu = pm.getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (PackageManager.NameNotFoundException e) { throw new IOException(e); }
      if (p.getLongVersionCode() < nu) return "Dit is een oudere versie (" + p.versionName + ").";
      PackageInstaller pi = pm.getPackageInstaller();
      PackageInstaller.SessionParams s = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
      s.setAppPackageName(c.getPackageName()); s.setSize(f.length());
      if (Build.VERSION.SDK_INT >= 31) s.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
      int id = pi.createSession(s);
      try (PackageInstaller.Session z = pi.openSession(id)) {
        try (InputStream i = new FileInputStream(f); OutputStream o = z.openWrite("app", 0, f.length())) { byte[] b = new byte[65536]; for (int k; (k = i.read(b)) > 0; ) o.write(b, 0, k); z.fsync(o); }
        stand = "Bezig met versie " + p.versionName;
        z.commit(PendingIntent.getService(c, 9, new Intent(c, Dienst.class).setAction("bijwerken"), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
      } catch (IOException | RuntimeException e) { pi.abandonSession(id); throw e; }
      return "";
    } finally { f.delete(); }
  }

  /** Antwoord van Android; bij gelukt is de app al opnieuw gestart. */
  static void antwoord(Dienst d, Intent i) {
    int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
    if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      stand = "Tik op de tablet op Bijwerken"; if (d.slaap) d.wek();
      Intent vraag = i.getParcelableExtra(Intent.EXTRA_INTENT);
      try { d.startActivity(vraag.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { stand = "Android liet de vraag niet zien"; }
    } else if (s != PackageInstaller.STATUS_SUCCESS) stand = s == PackageInstaller.STATUS_FAILURE_ABORTED ? "Geannuleerd op de tablet" : "Niet gelukt: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
  }
}

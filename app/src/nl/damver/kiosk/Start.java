package nl.damver.kiosk;

import android.content.*;

/** Na het opstarten van de tablet of een update van de app. */
public final class Start extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    String a = i.getAction();
    Inst inst = new Inst(c);
    if (inst.p.getBoolean("_gestopt", false) || inst.urls().isEmpty()) return;
    if (Intent.ACTION_BOOT_COMPLETED.equals(a) ? inst.b("opstart") : Intent.ACTION_MY_PACKAGE_REPLACED.equals(a))
      c.startForegroundService(new Intent(c, Dienst.class).setAction(Intent.ACTION_BOOT_COMPLETED.equals(a) ? "begin" : "herstart")); // na een update alleen terug als het dashboard al in beeld was
  }
}

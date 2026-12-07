package com.zerogen3.relay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Relance le relais au démarrage du téléphone. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        c.startService(new Intent(c, RelayService.class).putExtra("boot", true));   // « boot » : Maps est ouvert 15 s après
    }
}

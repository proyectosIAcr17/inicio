package com.familia.inicio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Abre la pantalla de inicio sencilla en cuanto se enciende la tele. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        context.startActivity(i);
    }
}

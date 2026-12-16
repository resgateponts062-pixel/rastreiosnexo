package com.exemplo.rastreiovpn;

import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.IOException;

public class LocalVpnService extends VpnService {
    public static final String ACTION_START = "com.exemplo.rastreiovpn.START_VPN";
    public static final String ACTION_STOP = "com.exemplo.rastreiovpn.STOP_VPN";

    private ParcelFileDescriptor vpnInterface;
    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!running) {
            startVpn();
        }
        return START_STICKY;
    }

    private void startVpn() {
        try {
            Builder builder = new Builder();
            builder.setSession("RastreioVPN");
            builder.addAddress("10.0.0.2", 32);
            builder.addRoute("10.0.0.0", 24);
            vpnInterface = builder.establish();
            running = (vpnInterface != null);
        } catch (Exception e) {
            running = false;
        }
    }

    private void stopVpn() {
        running = false;
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException ignored) {
            }
            vpnInterface = null;
        }
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }
}

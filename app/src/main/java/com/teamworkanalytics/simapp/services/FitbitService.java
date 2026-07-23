package com.teamworkanalytics.simapp.services;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import com.teamworkanalytics.simapp.config.Config;
import com.teamworkanalytics.simapp.config.SystemNotifications;
import com.teamworkanalytics.simapp.data.LocalHttpServer;
import com.teamworkanalytics.simapp.data.MasterServerConnector;
import com.teamworkanalytics.simapp.data.WebSocketNotifierClient;
import com.teamworkanalytics.simapp.utils.NotificationReceiver;

import java.io.IOException;

public class FitbitService extends Service {

    private static final String TAG = "FitbitService";

    private LocalHttpServer localHttpServer;
    private WebSocketNotifierClient notifierClient;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(SystemNotifications.FITBIT_SERVICE_NOTIFICATION, createNotification());

        // Tear down any previous session first: if this service is already running and
        // gets started again, creating a new LocalHttpServer without stopping the old one
        // would orphan it still bound to the port, and the new one would fail to bind.
        stopService();

        String currentRole = intent.getStringExtra(Config.CURRENT_ROLE_KEY);
        String masterServerIP = intent.getStringExtra(Config.MASTER_SERVER_IP_KEY);
        int simulationId = intent.getIntExtra(Config.CURRENT_SIMULATION0_ID_KEY, Config.CURRENT_SIMULATION_ID);

        MasterServerConnector masterServerConnector = new MasterServerConnector();
        masterServerConnector.setMasterServerIP(masterServerIP);

        localHttpServer = new LocalHttpServer(Config.HOSTING_PORT, masterServerConnector, simulationId);
        localHttpServer.setCurrentRole(currentRole);

        notifierClient = new WebSocketNotifierClient();
        notifierClient.setMessageListener(message -> {
            localHttpServer.queueMessageForWatch(message);
            new NotificationReceiver(this).triggerNotification("New message", message);
        });

        localHttpServer.setButtonResponseListener((button, message, timestamp) ->
                notifierClient.sendButtonResponse(simulationId, button, message, timestamp));

        try {
            localHttpServer.start();
        } catch (IOException e) {
            Log.e(TAG, "Failed to start local HTTP server", e);
        }

        notifierClient.connect(masterServerIP, Config.MASTER_SERVER_PORT, currentRole);

        return super.onStartCommand(intent, flags, startId);
    }

    public void stopService() {
        if (notifierClient != null) {
            notifierClient.disconnect();
        }
        if (localHttpServer != null) {
            localHttpServer.stop();
        }
    }

    @Override
    public void onDestroy() {
        stopService();
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    @Override
    public IBinder onBind(Intent intent) {
        throw new UnsupportedOperationException("Not yet implemented");
    }

    private void createNotificationChannel() {
        android.app.NotificationChannel channel = new android.app.NotificationChannel(
                SystemNotifications.FITBIT_SERVICE_NOTIFICATION_CHANNEL,
                SystemNotifications.FITBIT_SERVICE_NOTIFICATION_CHANNEL,
                android.app.NotificationManager.IMPORTANCE_LOW
        );
        android.app.NotificationManager manager = getSystemService(android.app.NotificationManager.class);
        manager.createNotificationChannel(channel);
    }

    private Notification createNotification() {
        createNotificationChannel();

        return new Notification.Builder(this, SystemNotifications.FITBIT_SERVICE_NOTIFICATION_CHANNEL)
                .setContentTitle("Fitbit Connected")
                .setContentText("Tracking Fitbit activity")
                .build();
    }
}

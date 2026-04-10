package com.teamworkanalytics.simapp.services;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import com.teamworkanalytics.simapp.config.Config;
import com.teamworkanalytics.simapp.config.SystemNotifications;
import com.teamworkanalytics.simapp.data.MasterServerDataService;

import java.io.IOException;

public class FitbitService extends Service {

    private MasterServerDataService dataServerThread;

    public FitbitService() throws IOException {
        this.dataServerThread = new MasterServerDataService();
    }

    public Thread getDataServerThread() {
        return dataServerThread;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(SystemNotifications.AUDIO_SERVICE_NOTIFICATION, createNotification());

        String currentRole = intent.getStringExtra(Config.CURRENT_ROLE_KEY);
        String masterServerIP = intent.getStringExtra(Config.MASTER_SERVER_IP_KEY);

        dataServerThread.setCurrentRole(currentRole);
        dataServerThread.setMasterServerIP(masterServerIP);
        dataServerThread.start();
        return super.onStartCommand(intent, flags, startId);
    }

    public void stopService() {
        this.dataServerThread.interrupt();
    }

    @Override
    public void onDestroy() {
        stopService();
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }

    private void createNotificationChannel() {
        // Create notification channel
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
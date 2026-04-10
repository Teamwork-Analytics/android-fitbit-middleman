package com.teamworkanalytics.simapp.services;

import android.Manifest;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.IBinder;

import androidx.annotation.RequiresPermission;

import com.teamworkanalytics.simapp.config.Config;
import com.teamworkanalytics.simapp.config.SystemNotifications;
import com.teamworkanalytics.simapp.data.AudioDataRecordingService;
import com.teamworkanalytics.simapp.data.AudioDataSendingService;

import java.io.IOException;

public class AudioService extends Service {
    private AudioManager audioManager;
    private String filePath;
    AudioDataRecordingService audioThread;
    AudioDataSendingService audioSendThread;

    public AudioService() {
        String myService = "AudioService";
    }
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        startForeground(SystemNotifications.AUDIO_SERVICE_NOTIFICATION, createNotification());

        audioManager = (AudioManager) getApplication().getSystemService(Context.AUDIO_SERVICE);
        String currentRole = intent.getStringExtra(Config.CURRENT_ROLE_KEY);
        String serverIP = intent.getStringExtra(Config.MASTER_SERVER_IP_KEY);
        int simulationId = intent.getIntExtra(Config.CURRENT_SIMULATION0_ID_KEY, Config.CURRENT_SIMULATION_ID);

        AudioDeviceInfo selectedMic = findMicDevice();
        filePath = getExternalFilesDir(null).getAbsolutePath() + "/" + simulationId + "_audio_"  + currentRole;

        try {
            audioThread = new AudioDataRecordingService(audioManager, filePath, selectedMic, getApplicationContext());
            audioSendThread = new AudioDataSendingService(getApplicationContext(), simulationId, serverIP);

            audioThread.startRecording();
            audioSendThread.startAudioDataSending();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

//        return super.onStartCommand(intent, flags, startId);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        audioThread.stopRecording();
        audioSendThread.stopAudioDataSending();

        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private AudioDeviceInfo findMicDevice() {

        AudioDeviceInfo[] devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS);
        for (AudioDeviceInfo device : devices) {
            if (device.getType() == AudioDeviceInfo.TYPE_USB_DEVICE) {
                return device;
            }
        }
        return null;
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }

    private void createNotificationChannel() {
        // Create notification channel
        android.app.NotificationChannel channel = new android.app.NotificationChannel(
                SystemNotifications.AUDIO_SERVICE_NOTIFICATION_CHANNEL,
                SystemNotifications.AUDIO_SERVICE_NOTIFICATION_CHANNEL,
                android.app.NotificationManager.IMPORTANCE_LOW
        );
        android.app.NotificationManager manager = getSystemService(android.app.NotificationManager.class);
        manager.createNotificationChannel(channel);
    }

    private Notification createNotification() {
        createNotificationChannel();

        return new Notification.Builder(this, SystemNotifications.AUDIO_SERVICE_NOTIFICATION_CHANNEL)
                .setContentTitle("Audio Recording")
                .setContentText("Recording audio for SimApp")
                .build();
    }
}
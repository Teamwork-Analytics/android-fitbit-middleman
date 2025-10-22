package com.teamworkanalytics.simapp.services;

import android.Manifest;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.IBinder;
import android.media.MediaRecorder;
import android.util.Log;

import androidx.annotation.RequiresPermission;

import com.teamworkanalytics.simapp.config.Config;
import com.teamworkanalytics.simapp.data.AudioDataRecordingService;

import java.io.IOException;

public class AudioService extends Service {

    private AudioManager audioManager;
    private String filePath;
    AudioDataRecordingService audioThread;

    public AudioService() {
        String myService = "MySevice";
    }
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        audioManager = (AudioManager) getApplication().getSystemService(Context.AUDIO_SERVICE);
        String currentRole = intent.getStringExtra(Config.ACTUAL_ROLE_KEY);
        String simulationId = "506";
        AudioDeviceInfo selectedMic = findMicDevice();
        filePath = getExternalFilesDir(null).getAbsolutePath() + "/" + simulationId + "_audio_"  + currentRole + "_";

        try {
            audioThread = new AudioDataRecordingService(audioManager, filePath, selectedMic, getApplicationContext());
            audioThread.startRecording();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

//        return super.onStartCommand(intent, flags, startId);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        audioThread.stopRecording();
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
}
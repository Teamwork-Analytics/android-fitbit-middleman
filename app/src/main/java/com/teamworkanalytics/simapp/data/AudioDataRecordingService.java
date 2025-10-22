package com.teamworkanalytics.simapp.data;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRecorder;
import android.util.Log;

public class AudioDataRecordingService {

    private ExecutorService executor;
    private AudioManager audioManager;
    private String filePath;
    private AudioDeviceInfo selectedMic;
    private MediaRecorder recorder;
    public AudioDataRecordingService(AudioManager manager, String pFilePath, AudioDeviceInfo deviceInfo, Context context) throws IOException {

        executor = Executors.newSingleThreadExecutor(); // Shared executor
        audioManager = manager;
        filePath = pFilePath;
        selectedMic = deviceInfo;

        recorder = new MediaRecorder(context);

        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setPreferredDevice(selectedMic);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
        recorder.setOutputFile(filePath);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);



    }

    public void run() {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                Log.d("AUDIO", "... Initialise recording ... ");
                try {
                    recorder.prepare();
                    recorder.start();
                    Log.d("AUDIO", "Start recording");
                } catch (IOException e) {
                    e.printStackTrace();
                    Log.e("AUDIO", "Start recording", e);
                }
            }
        });
    }

    public void stopRecording() {
        // Stop execution.
        executor.shutdownNow();

        // Stop recorder.
        recorder.stop();
        recorder.release();
        recorder = null;
    }
}

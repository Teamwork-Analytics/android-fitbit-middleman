package com.teamworkanalytics.simapp.data;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.teamworkanalytics.simapp.config.DataStatus;

import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

public class AudioDataSendingService {

    private static final int FAILED = -1;
    private static final int RETRY = 0;
    private static final int OK = 1;

    private ScheduledExecutorService executor;
    private Context context;
    private boolean running;
    private MasterServerConnector masterServerConnector;
    private int simulationId;

    public AudioDataSendingService(Context context, int simulation, String serverIP) {
        executor = Executors.newSingleThreadScheduledExecutor(); // Shared executor
        this.context = context;

        masterServerConnector = new MasterServerConnector();
        masterServerConnector.setMasterServerIP(serverIP);

        simulationId = simulation;
    }

    public void startAudioDataSending() {
        executor.execute(this::startSendingData);
    }

    public void stopAudioDataSending() {
        executor.shutdownNow();
    }

    private void startSendingData() {
        running = true;
        int initialDelay = 30 * 1000;
        int currentDelay = initialDelay;

        File fileProcessing = null;

        while(running) {

            try {

                File[] files = ContextCompat.getExternalFilesDirs(context, null);
                ArrayList<File> audioFiles = new ArrayList<>();

                for (File file : files) {
                    if (file.isDirectory()) {
                        for (File subFile : file.listFiles()) {
                            if (subFile.getName().contains("_audio_") && subFile.getName().contains(DataStatus.PENDING)) {
                                audioFiles.add(subFile);
                            }
                        }
                    } else {
                        if (file.getName().contains("_audio_") && file.getName().contains(DataStatus.PENDING)) {
                            audioFiles.add(file);
                        }
                    }
                }

                for (File file : audioFiles) {
                    fileProcessing = file;

                   int responseFromSever =  masterServerConnector.sendAudioData(simulationId, fileProcessing);
                   processAudioStatus(fileProcessing, responseFromSever);
                }

                Thread.sleep(currentDelay);

            } catch (Exception e) {
                Log.e("Audio", e.getStackTrace().toString());
                currentDelay = currentDelay * 2;
                processAudioStatus(fileProcessing, FAILED);
            }
        }

    }
    private boolean processAudioStatus(File sentAudio, int responseFromServer) {

        // -1 means an Exception or Error and 500 status.
        // 0 means failed uploading but retry.
        // 1 means audio sent.
        // State Machine START -> PENDING -> FAILED | SENT

        boolean isRenamed = false;
        String audioName = sentAudio.getAbsolutePath();

        switch (responseFromServer) {
            case OK:
                audioName = audioName.replace(DataStatus.PENDING, DataStatus.SENT);
                break;
            case FAILED:
                audioName = audioName.replace(DataStatus.PENDING, DataStatus.FAILED);
                break;
        }

        return sentAudio.renameTo(new File(audioName));
    }
}

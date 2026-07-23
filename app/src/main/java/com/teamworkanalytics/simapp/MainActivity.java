package com.teamworkanalytics.simapp;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;

import com.google.android.material.internal.TextWatcherAdapter;
import com.google.android.material.textfield.TextInputEditText;
import com.teamworkanalytics.simapp.config.Config;
import com.teamworkanalytics.simapp.services.AudioService;
import com.teamworkanalytics.simapp.services.FitbitService;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {
    // TODO: try configure app to increase background runtime/ always run on background
    // Bug Found: 1. notification when in app will crash app
    // TO FIX: The Firebase token is exposed on public repo. Please update a new one and remove from repo.

    private static final int AUDIO_REQUEST_CODE = 200;
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 100;
    private static final String FIREBASE_NOTIFICATION_CHANNEL_ID = "firebase_notification_channel";
    private static final String FIREBASE_NOTIFICATION_CHANNEL_NAME = "Analytic Simulation Messaging Service";
    private static final String FIREBASE_NOTIFICATION_CHANNEL_DESCRIPTION = "Notification channel for messaging teaching team/nurses via Firebase messaging service.";

    private Config config;

    private boolean hasSimulationStarted; // Initial status for simulation

    private ArrayList<Intent> availableServices;

    private Map<Integer, Class> allFeatureFlagServicesMap;

    // Life-Cycle Methods
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        config = new Config(getPreferences(Context.MODE_PRIVATE));

        // Initial values
        availableServices = new ArrayList<>();
        allFeatureFlagServicesMap = InitialiseAvailableServicesMap();
        hasSimulationStarted = false;
        changeSimulationStatus(hasSimulationStarted);

        // Add Listeners
        EditText editTextAddress = findViewById(R.id.ipAddressText);
        editTextAddress.setText(config.getMasterServerIP());
        editTextAddress.addTextChangedListener(new SimpleTextWatcher(s -> {
            config.setMasterServerIP(s);
        }));

        EditText currentUserText = findViewById(R.id.currentUserText);
        currentUserText.setText(config.getCurrentUser());
        currentUserText.addTextChangedListener(new SimpleTextWatcher(s -> {
            config.setCurrentUser(s);
        }));

        EditText simulationIdText = findViewById(R.id.simulationIdText);
        simulationIdText.setText(String.valueOf(config.getCurrentSimulationId()));
        simulationIdText.addTextChangedListener(new SimpleTextWatcher(s -> {

            try {
                int simulationId = Integer.parseInt(s);
                config.setCurrentSimulationId(simulationId);
            } catch (NumberFormatException e) {
                Log.e("UI", "Error setting the Simulation ID");
            }
        }));

        listAllAudios();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // If SDK is TIRAMISU (XIAOMI 11) only request audio_record
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            requestAudioPermissionUpsideDownCake();
        } else {
            requestAudioPermissionTiramisu();
        }
        requestNotificationPermission();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // TODO This must be calling a list of services. And the services interrupt the Threads.
//        // Shutdown DataThread's executor
//        if (serverThread != null) {
//            serverThread.interrupt();
//        }
//        // Close server socket when activity is destroyed
//        try {
//            if (serverSocket != null) {
//                serverSocket.close();
//            }
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
    }

    // Override Methods
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission was granted. Do action that requires this permission or display messages.
            } else {
                // Permission denied. Handle the feature without this permission or inform the user as necessary.
            }
        }

        if (requestCode == AUDIO_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission was granted. Do action that requires this permission or display messages.
            } else {
                // Permission denied. Handle the feature without this permission or inform the user as necessary.
            }
        }
    }

    /**
     * Method to request notification permission. Triggered when the app is installed or restarted
     */
    private void requestNotificationPermission() {
        // Not checking SDK version as the code is built for the latest API (34)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST_CODE);
        }
    }

    /**
     * Method to request notification permission. Triggered when the app is installed or restarted
     */
    private void requestAudioPermissionTiramisu() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_REQUEST_CODE);
        }
    }
    /**
     * Method to request notification permission. Triggered when the app is installed or restarted
     */
    @RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private void requestAudioPermissionUpsideDownCake() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.FOREGROUND_SERVICE_MICROPHONE, Manifest.permission.RECORD_AUDIO}, AUDIO_REQUEST_CODE);
        }
    }

    /**
     * Method to create notification channel. The channel created will be used in NotificationReceiver.
     */
    private void createNotificationChannel() {
        int notificationImportance = NotificationManager.IMPORTANCE_HIGH;
        NotificationChannel channel = new NotificationChannel(FIREBASE_NOTIFICATION_CHANNEL_ID,
                FIREBASE_NOTIFICATION_CHANNEL_NAME, notificationImportance);
        channel.setDescription(FIREBASE_NOTIFICATION_CHANNEL_DESCRIPTION);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(channel);
    }


    // In your Activity or Fragment
    private Map<Integer, Class> InitialiseAvailableServicesMap() {
        Map<Integer, Class> allFeatureFlagServices = new HashMap<>();
        allFeatureFlagServices.put(R.id.fitBitSensorSwitch, FitbitService.class);
        allFeatureFlagServices.put(R.id.audioSensorSwitch, AudioService.class);
//        allFeatureFlagServices.put(R.id.notificationsSwitch, FitbitService.class);
//        allFeatureFlagServices.put(R.id.nextSensorSwitch, FitbitService.class);

        return allFeatureFlagServices;
    }
    private List<View> getAllFeatureFlagServices() {
        Set<Integer> featureFlagIds = this.allFeatureFlagServicesMap.keySet();
        List<View> allFeatureFlagServices = new ArrayList<>();
        for (Integer id : featureFlagIds) {
            allFeatureFlagServices.add(findViewById(id));
        }
        return allFeatureFlagServices;
    }

    private void setAllAvailableServices(@NonNull List<View> allFeatureFlagServices) {

        // Reset everytime the AvailableServices
        this.availableServices = new ArrayList<>();
        for (View flag : allFeatureFlagServices) {
            if (((Switch) flag).isChecked()) { // Needs the Cast.
                Integer id = flag.getId();
                Class classService = this.allFeatureFlagServicesMap.get(id);
                Intent service = new Intent(this, classService);

                service.putExtra(Config.CURRENT_ROLE_KEY, config.getCurrentUser());
                service.putExtra(Config.MASTER_SERVER_IP_KEY, config.getMasterServerIP());
                service.putExtra(Config.CURRENT_SIMULATION0_ID_KEY, config.getCurrentSimulationId());

                this.availableServices.add(service);
            }
        }
    }

    private void startAllAvailableServices() {
        for (Intent service : this.availableServices) {
//            ContextCompat.startForegroundService(this, service);
            startForegroundService(service);
        }
    }

    private void stopAllAvailableServices() {
        for (Intent service : this.availableServices) {
            stopService(service);
        }
    }

    private void playTheLastRecording() {
        MediaPlayer mediaPlayer = new MediaPlayer();
        // TODO please pleaase do not use hardcodded values.

        Spinner listView = findViewById(R.id.spinnerAudioList);
        String filePath  = (String) listView.getSelectedItem();

        try {
            mediaPlayer.setDataSource(filePath);
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (IOException e) {
            Log.e("AUDIO", "prepare() failed");
        }
    }


    private void listAllAudios() {

        File[] files = getExternalFilesDirs(null);
        ArrayList<String> audioFiles = new ArrayList<>();

        for (File file : files) {
            if (file.isDirectory()) {
                for (File subFile : file.listFiles()) {
                    if (subFile.getName().contains("_audio_")) {
                        audioFiles.add(subFile.getAbsolutePath());
                    }
                }
            } else {
                if (file.getName().contains("_audio_")) {
                    audioFiles.add(file.getAbsolutePath());
                }
            }
        }

        Spinner listView = findViewById(R.id.spinnerAudioList);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_selectable_list_item,
                audioFiles
        );
        listView.setAdapter(adapter);
    }

    private void changeSimulationStatus(boolean simulationStarted) {

        // Simulation Buttons
        Button startButton = findViewById(R.id.startSimulationButton);
        Button stopButton = findViewById(R.id.stopSimulationButton);
        startButton.setEnabled(!simulationStarted);
        stopButton.setEnabled(simulationStarted);

        // Feature flags services. Change feature flags enabled/disabled.
        for (View flag: this.getAllFeatureFlagServices()) {
            flag.setEnabled(!simulationStarted);
        }

        this.hasSimulationStarted = simulationStarted;
    }

    public void onStartButtonClick(View view) {
        // Start logic
        setAllAvailableServices(getAllFeatureFlagServices());
        startAllAvailableServices();
        // Change the current simulation status
        changeSimulationStatus(true);
    }

    public void onStopButtonClick(View view) {
        // Stop logic
        // Stop all services and their Threads.
        // Change the current simulation status
        changeSimulationStatus(false);
        stopAllAvailableServices();
    }


    public void onPlayBtnClick(View view) {
        playTheLastRecording();
    }
    public void onDeleteBtnClick(View view) {
        File[] files = getExternalFilesDirs(null);
        ArrayList<String> audioFiles = new ArrayList<>();

        for (File file : files) {
            if (file.isDirectory()) {
                for (File subFile : file.listFiles()) {
                    if (subFile.getName().contains("_audio_")) {
                        subFile.delete();
                    }
                }
            } else {
                if (file.getName().contains("_audio_")) {
                    file.delete();
                }
            }
        }

    }
    public void onRefreshBtnClick(View view) {
        listAllAudios();
        // Perform actions directly here, or call a method that handles the logic.

//        try {
//
//            MediaType JSON = MediaType.get("application/json");
//
//            OkHttpClient client = new OkHttpClient();
//            Random random = new Random();
//
//            String json = "{" + random.nextGaussian() + "}";
//
//            RequestBody body = RequestBody.create(JSON, json);
//            Request request = new Request.Builder()
//                    .url("http://127.0.0.1:3000/")
//                    .post(body)
//                    .build();
//
//            client.newCall(request).enqueue(new Callback() {
//
//                @Override
//                public void onFailure(Call call, IOException e) {
//                    Log.e("response", call.request().body().toString());
//                    call.request().body().toString();
//                }
//
//                @Override
//                public void onResponse(Call call, Response response) throws IOException {
//                    Log.d("Error", response.toString());
//                }
//
//
//            });
//        } catch (Exception e) {
//            throw new RuntimeException(e);
//        }
    }

    private static class SimpleTextWatcher implements android.text.TextWatcher {
        interface OnChange { void onChange(String s); }
        private final OnChange cb;
        SimpleTextWatcher(OnChange cb) { this.cb = cb; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(android.text.Editable s) { cb.onChange(s.toString()); }
    }


}


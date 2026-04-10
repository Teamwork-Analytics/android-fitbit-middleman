package com.teamworkanalytics.simapp.config;

import android.content.SharedPreferences;

public class Config {
    private SharedPreferences sharedPreferences;
    private static final String ACTUAL_USER = "blue"; // !!ChangeMe: Replace with actual user/role until login page done
    private static final String MASTER_SERVER_IP = "49.127.33.177"; // !!ChangeMe: Check the IP for the PC.
    public static final int CURRENT_SIMULATION_ID = 200;
    public static final int HOSTING_PORT = 9000;
    public static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 100;
    public static final String FIREBASE_NOTIFICATION_CHANNEL_ID = "firebase_notification_channel";
    public static final String FIREBASE_NOTIFICATION_CHANNEL_NAME = "Analytic Simulation Messaging Service";
    public static final String FIREBASE_NOTIFICATION_CHANNEL_DESCRIPTION = "Notification channel for messaging teaching team/nurses via Firebase messaging service.";
    public static final String CURRENT_ROLE_KEY = "ACTUAL_USER";
    public static final String MASTER_SERVER_IP_KEY = "MASTER_SERVER_IP";
    public static final String CURRENT_SIMULATION0_ID_KEY = "CURRENT_SIMULATION0_ID_KEY";

    public static final int MASTER_SERVER_PORT = 3168;

    public static final int NUMBER_ATTEMPTS_TO_SEND_SERVER = 10;

    public Config(SharedPreferences sharedPreferences) {
        this.sharedPreferences = sharedPreferences;
    }

    public String getCurrentUser() {
        return sharedPreferences.getString(CURRENT_ROLE_KEY, ACTUAL_USER);
    }

    public String getMasterServerIP() {
        return sharedPreferences.getString(MASTER_SERVER_IP_KEY, MASTER_SERVER_IP);
    }

    public int getCurrentSimulationId() {
        return sharedPreferences.getInt(CURRENT_SIMULATION0_ID_KEY, CURRENT_SIMULATION_ID);
    }

    public void setCurrentUser(String currentUser) {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString(CURRENT_ROLE_KEY, currentUser);
        editor.apply();
    }

    public void setMasterServerIP(String severIP) {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString(MASTER_SERVER_IP_KEY, severIP);
        editor.apply();
    }

    public void setCurrentSimulationId(int simulationId) {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt(CURRENT_SIMULATION0_ID_KEY, simulationId);
        editor.apply();
    }
}

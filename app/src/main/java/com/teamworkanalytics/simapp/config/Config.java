package com.teamworkanalytics.simapp.config;

import android.content.SharedPreferences;

public class Config {
    private SharedPreferences sharedPreferences;
    private static final String ACTUAL_USER = "blue"; // !!ChangeMe: Replace with actual user/role until login page done
    private static final String MASTER_SERVER_IP = "49.127.33.177"; // !!ChangeMe: Check the IP for the PC.
    public static final int HOSTING_PORT = 9000;
    public static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 100;
    public static final String FIREBASE_NOTIFICATION_CHANNEL_ID = "firebase_notification_channel";
    public static final String FIREBASE_NOTIFICATION_CHANNEL_NAME = "Analytic Simulation Messaging Service";
    public static final String FIREBASE_NOTIFICATION_CHANNEL_DESCRIPTION = "Notification channel for messaging teaching team/nurses via Firebase messaging service.";

    public static final String ACTUAL_ROLE_KEY = "ACTUAL_USER";
    public static final String MASTER_SERVER_IP_KEY = "MASTER_SERVER_IP";
    public Config(SharedPreferences sharedPreferences) {
        this.sharedPreferences = sharedPreferences;
    }

    public String getActualUser() {
        return sharedPreferences.getString(ACTUAL_ROLE_KEY, ACTUAL_USER);
    }

    public String getMasterServerIP() {
        return sharedPreferences.getString(MASTER_SERVER_IP_KEY, MASTER_SERVER_IP);
    }


}

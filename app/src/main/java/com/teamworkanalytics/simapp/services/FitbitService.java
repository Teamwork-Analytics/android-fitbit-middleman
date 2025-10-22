package com.teamworkanalytics.simapp.services;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import com.teamworkanalytics.simapp.config.Config;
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

        String currentRole = intent.getStringExtra(Config.ACTUAL_ROLE_KEY);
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
    public IBinder onBind(Intent intent) {
        // TODO: Return the communication channel to the service.
        throw new UnsupportedOperationException("Not yet implemented");
    }
}
package com.teamworkanalytics.simapp.data;

import android.util.Log;

import com.teamworkanalytics.simapp.config.Config;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * DataThread send the data to pc server.
 */
public class MasterServerDataService extends Thread {
    private Socket socket;
    private String masterServerIP;
    private MasterServerConnector masterServerConnector;
    private ExecutorService executor;
    private String currentRole;

    /**
     * This constructor throws IOException
     * @throws IOException
     */
    public MasterServerDataService() throws IOException {
        this.executor = Executors.newSingleThreadExecutor(); // Shared executor
        this.masterServerConnector = new MasterServerConnector();
    }

    public void setCurrentRole(String currentRole) {
        this.currentRole = currentRole;
    }

    public void setMasterServerIP(String serverIP) {
        masterServerIP = serverIP;
        masterServerConnector.setMasterServerIP(masterServerIP);
    }

    public void run() {
        try {
            if (masterServerIP == null) {
                Log.e("ServerThread", "Master Server IP must be defined");
            }

            if (currentRole == null) {
                Log.e("ServerThread", "Current Role must be defined");
            }

            // The socket should be executed while the thread is running.
            this.socket = new ServerSocket(Config.HOSTING_PORT, 0, InetAddress.getLocalHost()).accept();
            BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String inputLine;
            int contentLength = -1;

            // Read headers
            while ((inputLine = input.readLine()) != null && !inputLine.isEmpty()) {
                if (inputLine.startsWith("Content-Length:")) {
                    contentLength = Integer.parseInt(inputLine.split(": ")[1].trim());
                }
                // Avoid logging the header
                // Log.d("ServerThread", "Received Header: " + inputLine);
            }

            // Read body if Content-Length is found
            if (contentLength > -1) {
                char[] buffer = new char[contentLength];
                input.read(buffer, 0, contentLength);
                final String receivedData = new String(buffer);

                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        Log.d("ServerThread", "Received Data: " + receivedData);
                        String modifiedData = modifyUserData(receivedData);
                        masterServerConnector.sendHeartRateData(modifiedData);
                    }
                });
            }

            input.close();
            socket.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void interrupt() {
        super.interrupt();
        executor.shutdownNow(); // Shutdown the executor
    }

    private String modifyUserData(String data) {
        try {
            JSONObject jsonObject = new JSONObject(data);
            jsonObject.put("user", currentRole); // Modify user value
            return jsonObject.toString();
        } catch (Exception e) {
            e.printStackTrace();
            return data; // Return original data in case of error
        }
    }
}
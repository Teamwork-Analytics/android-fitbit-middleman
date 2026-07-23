package com.teamworkanalytics.simapp.data;

import static com.teamworkanalytics.simapp.config.Config.MASTER_SERVER_PORT;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Date;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;


public class MasterServerConnector {

    private String masterServerIP;
    private String baseServerURL;

    public void setMasterServerIP(String serverIP) {
        masterServerIP = serverIP;
        setServerURL();
    }

    public void setServerURL() {
        baseServerURL = "http://" + masterServerIP + ":" + MASTER_SERVER_PORT + "/"; // Use the fetched IP
    }

    public void sendHeartRateData(int simulationId, String data) {
        try {
            URL url = new URL(baseServerURL + "api/simulations/" + simulationId + "/data");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);

            OutputStream os = conn.getOutputStream();
            os.write(data.getBytes(StandardCharsets.UTF_8)); // Specify charset
            os.flush();
            os.close();

            int responseCode = conn.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                // Handle success
                Log.d("DataThread", "Successfully forwarded data. Response: " + responseCode);
            } else {
                // Handle server error
                Log.d("DataThread", "Error forwarding data. Response: " + responseCode);
            }

            conn.disconnect();
        } catch (Exception e) {
            Log.e("DataThread", e.getStackTrace().toString());
        }
    }

    public int sendAudioData(int simulationId, File audioFile) throws IOException {

        OkHttpClient client = new OkHttpClient();

        String api = "api/simulations/"+ simulationId + "/audio-recordings";
        String url = baseServerURL + api;

        String mimeType = Files.probeContentType(Paths.get(audioFile.getPath()));
        mimeType = mimeType == null ? "application/octet-stream" : mimeType;

        // Use the imgur image upload API as documented at https://api.imgur.com/endpoints/image
        RequestBody requestBody = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", audioFile.getName(),
                        RequestBody.create(MediaType.parse(mimeType), audioFile))
                .build();

        Request request = new Request.Builder().url(url).post(requestBody).build();

        try (Response response = client.newCall(request).execute()) {

            Log.i("Audio", response.body().string());

            if (response.isSuccessful()) return 1;
            else return 0;
        }

    }
}

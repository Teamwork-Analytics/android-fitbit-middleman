package com.teamworkanalytics.simapp.data;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Persistent WebSocket connection from this phone up to the fitbit-receiver
 * server: receives messages to relay down to the watch, and forwards button
 * click responses back up. Reconnects with exponential backoff on drop, since
 * up to ~10 of these connect to the same server concurrently.
 */
public class WebSocketNotifierClient {

    public interface MessageListener {
        void onMessageReceived(String message);
    }

    private static final String TAG = "WebSocketNotifier";
    private static final long INITIAL_BACKOFF_MS = 1000;
    private static final long MAX_BACKOFF_MS = 30000;

    private final OkHttpClient client;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String serverIP;
    private int serverPort;
    private String deviceId;
    private MessageListener messageListener;
    private WebSocket webSocket;
    private long currentBackoffMs = INITIAL_BACKOFF_MS;
    private boolean shouldReconnect = false;

    public WebSocketNotifierClient() {
        this.client = new OkHttpClient.Builder()
                .pingInterval(20, TimeUnit.SECONDS)
                .build();
    }

    public void setMessageListener(MessageListener listener) {
        this.messageListener = listener;
    }

    public void connect(String serverIP, int serverPort, String deviceId) {
        this.serverIP = serverIP;
        this.serverPort = serverPort;
        this.deviceId = deviceId;
        this.shouldReconnect = true;
        currentBackoffMs = INITIAL_BACKOFF_MS;
        openSocket();
    }

    private void openSocket() {
        String url = "ws://" + serverIP + ":" + serverPort + "/ws?deviceId=" + deviceId;
        Request request = new Request.Builder().url(url).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                Log.d(TAG, "Connected to " + url);
                currentBackoffMs = INITIAL_BACKOFF_MS;
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                handleIncoming(text);
            }

            @Override
            public void onClosing(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                webSocket.close(1000, null);
            }

            @Override
            public void onClosed(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                Log.d(TAG, "Closed: " + reason);
                scheduleReconnect();
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable Response response) {
                Log.e(TAG, "WebSocket failure", t);
                scheduleReconnect();
            }
        });
    }

    private void handleIncoming(String text) {
        try {
            JSONObject json = new JSONObject(text);
            if ("message".equals(json.optString("type"))) {
                String message = json.optString("text", "");
                if (messageListener != null) {
                    messageListener.onMessageReceived(message);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "Invalid message from server: " + text, e);
        }
    }

    private void scheduleReconnect() {
        if (!shouldReconnect) {
            return;
        }
        handler.postDelayed(() -> {
            if (shouldReconnect) {
                openSocket();
            }
        }, currentBackoffMs);
        currentBackoffMs = Math.min(currentBackoffMs * 2, MAX_BACKOFF_MS);
    }

    public void sendButtonResponse(int simulationId, String button, String message, long timestamp) {
        if (webSocket == null) {
            Log.w(TAG, "Cannot send button response, socket not connected");
            return;
        }
        try {
            JSONObject json = new JSONObject();
            json.put("type", "buttonResponse");
            json.put("simulationId", simulationId);
            json.put("button", button);
            json.put("message", message);
            json.put("timestamp", timestamp);
            webSocket.send(json.toString());
        } catch (JSONException e) {
            Log.e(TAG, "Failed to build button response JSON", e);
        }
    }

    public void disconnect() {
        shouldReconnect = false;
        handler.removeCallbacksAndMessages(null);
        if (webSocket != null) {
            webSocket.close(1000, "Client shutting down");
        }
        client.dispatcher().executorService().shutdown();
    }
}

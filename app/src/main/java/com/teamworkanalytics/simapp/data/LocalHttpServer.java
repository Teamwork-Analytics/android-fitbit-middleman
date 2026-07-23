package com.teamworkanalytics.simapp.data;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Persistent local HTTP server the Fitbit companion talks to over loopback.
 * Serves sensor-data ingestion (POST /data), a poll endpoint for messages
 * pushed down from fitbit-receiver (GET /pending-message), and watch button
 * clicks forwarded back up (POST /button-response). Polling is used here
 * rather than a WebSocket because the companion sandbox on this project's
 * target devices/SDK version (@fitbit/sdk 6.1.0, atlas/vulcan) does not
 * support the companion WebSocket API; fetch() is the confirmed-working
 * networking API for this hop. Hand-parses the small HTTP subset the
 * companion sends since com.sun.net.httpserver is not part of Android's
 * bootclasspath and this feature must not add a new dependency.
 */
public class LocalHttpServer {

    public interface ButtonResponseListener {
        void onButtonResponse(String button, String message, long timestamp);
    }

    private static final String TAG = "LocalHttpServer";

    private final int port;
    private final MasterServerConnector masterServerConnector;
    private final int simulationId;
    private final AtomicReference<String> currentRole = new AtomicReference<>();
    private final AtomicReference<String> pendingMessage = new AtomicReference<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ButtonResponseListener buttonResponseListener;
    private ExecutorService executorService;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public LocalHttpServer(int port, MasterServerConnector masterServerConnector, int simulationId) {
        this.port = port;
        this.masterServerConnector = masterServerConnector;
        this.simulationId = simulationId;
    }

    public void setCurrentRole(String role) {
        currentRole.set(role);
    }

    public void setButtonResponseListener(ButtonResponseListener listener) {
        this.buttonResponseListener = listener;
    }

    /** Queues a message pushed from the server so the next companion poll picks it up. */
    public void queueMessageForWatch(String message) {
        pendingMessage.set(message);
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket();
        // Explicitly enable SO_REUSEADDR (rather than relying on the 3-arg constructor's
        // implicit default) so a restart can immediately rebind a port this same process
        // just released, instead of racing the OS's socket teardown.
        serverSocket.setReuseAddress(true);
        // Hardcoded IPv4 literal rather than getLocalHost()/getLoopbackAddress(): this must
        // match the companion's SERVER_URL (also a hardcoded "127.0.0.1") exactly, and parsing
        // an IP literal does no DNS lookup, so it's safe to call from the main thread.
        serverSocket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 50);
        executorService = Executors.newCachedThreadPool();
        running.set(true);

        acceptThread = new Thread(() -> {
            while (running.get()) {
                try {
                    Socket client = serverSocket.accept();
                    executorService.execute(() -> handleConnection(client));
                } catch (IOException e) {
                    if (running.get()) {
                        Log.e(TAG, "Error accepting connection", e);
                    }
                }
            }
        }, "LocalHttpServer-Accept");
        acceptThread.start();
        Log.d(TAG, "Started on port " + port);
    }

    public void stop() {
        running.set(false);
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException e) {
            Log.e(TAG, "Error closing server socket", e);
        }
        // Wait for the accept loop to actually exit before returning, so a caller that
        // immediately starts a new server on the same port right after doesn't race this teardown.
        if (acceptThread != null) {
            try {
                acceptThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (executorService != null) {
            executorService.shutdownNow();
        }
    }

    private void handleConnection(Socket client) {
        Log.d(TAG, "Accepted connection from " + client.getRemoteSocketAddress());
        try (Socket socket = client) {
            BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String requestLine = input.readLine();
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] requestParts = requestLine.split(" ");
            if (requestParts.length < 2) {
                return;
            }
            String method = requestParts[0];
            String path = requestParts[1];

            int contentLength = 0;
            String headerLine;
            while ((headerLine = input.readLine()) != null && !headerLine.isEmpty()) {
                if (headerLine.toLowerCase().startsWith("content-length:")) {
                    contentLength = Integer.parseInt(headerLine.split(":", 2)[1].trim());
                }
            }

            String body = "";
            if (contentLength > 0) {
                char[] buffer = new char[contentLength];
                int totalRead = 0;
                while (totalRead < contentLength) {
                    int read = input.read(buffer, totalRead, contentLength - totalRead);
                    if (read == -1) {
                        break;
                    }
                    totalRead += read;
                }
                body = new String(buffer, 0, totalRead);
            }

            dispatch(socket, method, path, body);
        } catch (IOException e) {
            if (running.get()) {
                Log.e(TAG, "Error handling connection", e);
            }
        }
    }

    private void dispatch(Socket socket, String method, String path, String body) throws IOException {
        Log.d(TAG, "Dispatching " + method + " " + path);
        switch (path) {
            case "/data":
                handleData(socket, method, body);
                break;
            case "/pending-message":
                handlePendingMessage(socket, method);
                break;
            case "/button-response":
                handleButtonResponse(socket, method, body);
                break;
            default:
                sendResponse(socket, 404, "Not found");
        }
    }

    private void handleData(Socket socket, String method, String body) throws IOException {
        if (!"POST".equalsIgnoreCase(method)) {
            sendResponse(socket, 405, "Method not allowed");
            return;
        }
        masterServerConnector.sendHeartRateData(simulationId, modifyUserData(body));
        sendResponse(socket, 200, "Data received");
    }

    private void handlePendingMessage(Socket socket, String method) throws IOException {
        if (!"GET".equalsIgnoreCase(method)) {
            sendResponse(socket, 405, "Method not allowed");
            return;
        }
        String message = pendingMessage.getAndSet(null);
        if (message == null) {
            sendResponse(socket, 204, "");
            return;
        }
        JSONObject json = new JSONObject();
        try {
            json.put("message", message);
        } catch (JSONException e) {
            Log.e(TAG, "Failed to build pending-message JSON", e);
        }
        sendResponse(socket, 200, json.toString());
    }

    private void handleButtonResponse(Socket socket, String method, String body) throws IOException {
        if (!"POST".equalsIgnoreCase(method)) {
            sendResponse(socket, 405, "Method not allowed");
            return;
        }
        try {
            JSONObject json = new JSONObject(body);
            String button = json.optString("button", null);
            String message = json.optString("message", null);
            long timestamp = json.optLong("timestamp", System.currentTimeMillis());
            if (buttonResponseListener != null) {
                buttonResponseListener.onButtonResponse(button, message, timestamp);
            }
            sendResponse(socket, 200, "Button response received");
        } catch (JSONException e) {
            Log.e(TAG, "Invalid button-response payload: " + body, e);
            sendResponse(socket, 400, "Invalid JSON");
        }
    }

    private void sendResponse(Socket socket, int statusCode, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String reason;
        switch (statusCode) {
            case 200: reason = "OK"; break;
            case 204: reason = "No Content"; break;
            case 404: reason = "Not Found"; break;
            case 405: reason = "Method Not Allowed"; break;
            default: reason = "Bad Request";
        }

        StringBuilder header = new StringBuilder();
        header.append("HTTP/1.1 ").append(statusCode).append(" ").append(reason).append("\r\n");
        header.append("Content-Type: application/json\r\n");
        header.append("Content-Length: ").append(bytes.length).append("\r\n");
        header.append("Connection: close\r\n\r\n");

        OutputStream os = socket.getOutputStream();
        os.write(header.toString().getBytes(StandardCharsets.UTF_8));
        if (bytes.length > 0) {
            os.write(bytes);
        }
        os.flush();
    }

    private String modifyUserData(String data) {
        try {
            JSONObject jsonObject = new JSONObject(data);
            jsonObject.put("user", currentRole.get());
            return jsonObject.toString();
        } catch (JSONException e) {
            Log.e(TAG, "Failed to modify user data", e);
            return data;
        }
    }
}

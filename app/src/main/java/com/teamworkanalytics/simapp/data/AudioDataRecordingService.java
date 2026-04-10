package com.teamworkanalytics.simapp.data;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;

import androidx.annotation.RequiresPermission;

import com.teamworkanalytics.simapp.config.DataStatus;

public class AudioDataRecordingService {
    private static final long CHUNK_DURATION_MS =  10 * 1000;  // Minutes * 60 seconds * 1000 miliseconds

    private Timer timer;
    public static final int SAMPLE_RATE = 16_000;
    public static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO;
    public static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;
    private static final int BITS_PER_SAMPLE = 16;
    private static final int CHANNELS = 1;
    private volatile boolean running = false;

    // Chunk state
    private int minBuffer;
    private RandomAccessFile currentChunk;
    private long currentDataBytes;
    private final Object chunkLock;
    private ScheduledExecutorService executor;
    private int currentChunkNumber;
    private String currentChunkStatus;
    private String filePath;
    private String currentChunkFilePath;
    private AudioDeviceInfo selectedMic;
    private AudioRecord recorder;
    public AudioDataRecordingService(AudioManager manager, String pFilePath, AudioDeviceInfo deviceInfo, Context context) throws IOException {

        executor = Executors.newSingleThreadScheduledExecutor(); // Shared executor

        currentChunkNumber = 0;
        currentChunkStatus = DataStatus.START;
        currentDataBytes = 0;

        filePath = pFilePath;
        currentChunkFilePath =  getCurrentChunkFilePath();

        selectedMic = deviceInfo;
        chunkLock = new Object();

        minBuffer = Math.max(AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT), 2048);
    }
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    public void startRecording() throws IllegalStateException {
        Log.d("AUDIO", "... Initialise recording ... ");
        recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, minBuffer);
        recorder.setPreferredDevice(selectedMic);

        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            throw new IllegalStateException("AudioRecord init failed");
        }

        recorder.startRecording();
        executor.execute(this::startLoopRecording);

    }
    public void startLoopRecording() {
        // Code to read in chunks using minBuffer values.
        byte[] buffer = new byte[minBuffer];
        long startTime = android.os.SystemClock.elapsedRealtime();
        try {
            running = true;
            startNewChunk();
            while (running) {
                long elapsedTime = android.os.SystemClock.elapsedRealtime();
                if ((elapsedTime - startTime) >= CHUNK_DURATION_MS) {
                    endCurrentChunk();
                    startNewChunk();
                    startTime = elapsedTime;
                }

                int read = recorder.read(buffer, 0, buffer.length);
                if (read <= 0) continue;

                synchronized (chunkLock) {
                    if (currentChunk != null) {
                        currentChunk.write(buffer, 0, read);
                        currentDataBytes += read;
                    }
                }
            }
        } catch (IOException e) {
            Log.e("AUDIO", Arrays.toString(e.getStackTrace()));
        }
    }
    public void stopRecording() {
        try {
            running = false;
            synchronized (chunkLock) {
                endCurrentChunk(); // writes final WAV header
            }
            // Stop execution.
            executor.shutdownNow();

            // Stop and release all recorders.
            if (recorder != null) {
                recorder.stop();
                recorder.release();
                recorder = null;
            }
        } catch (IOException e) {
            Log.e("AUDIO", Arrays.toString(e.getStackTrace()));
        }
    }
    public void startNewChunk() throws IOException {
        currentChunkNumber++;
        currentChunkStatus = DataStatus.START;
        currentChunkFilePath =  getCurrentChunkFilePath();

        synchronized (chunkLock) {
            currentChunk = new RandomAccessFile(currentChunkFilePath, "rw");
            currentChunk.setLength(0);                // overwrite if exists
            writeWavHeaderPlaceholder(currentChunk);  // 44 bytes placeholder
            currentDataBytes = 0;
        }
    }
    public void endCurrentChunk() throws IOException {
        currentChunkStatus  = DataStatus.PENDING;
        String currentChunkFilePathNextStatus = getCurrentChunkFilePath();
        synchronized (chunkLock) {
            if (currentChunk != null) {
                try {
                    // Fill in the RIFF/WAVE header with the real sizes
                    finalizeWavHeader(currentChunk, currentDataBytes);
                    // Rename file to have the next status
                    File currentChunkFile = new File(currentChunkFilePath);
                    boolean isRenamed = currentChunkFile.renameTo(new File(currentChunkFilePathNextStatus));
                    Log.i("AUDIO", "Current chunk renamed: " + isRenamed);
                } catch (IOException e) {
                    Log.e("AUDIO", Arrays.toString(e.getStackTrace()));
                } finally {
                    currentChunk.close();
                    currentChunk = null;
                }
            }
            currentDataBytes = 0;
        }
    }

    @SuppressLint("DefaultLocale")
    public String getCurrentChunkFilePath(){
        return String.format("%s_%d_%s.wav", filePath, currentChunkNumber, currentChunkStatus);
    }
    private void finalizeWavHeader(RandomAccessFile raf, long dataBytes) throws IOException {
        // RIFF chunk size = 36 + dataBytes
        long riffSize = 36L + dataBytes;
        // data chunk size = dataBytes

        // Write ChunkSize at byte offset 4
        raf.seek(4);
        raf.write(intLE((int) riffSize));

        // Write Subchunk2Size at byte offset 40
        raf.seek(40);
        raf.write(intLE((int) dataBytes));
    }
    private byte[] intLE(int v) {
        return new byte[] {
                (byte)(v & 0xFF),
                (byte)((v >> 8) & 0xFF),
                (byte)((v >> 16) & 0xFF),
                (byte)((v >> 24) & 0xFF)
        };
    }
    private void writeWavHeaderPlaceholder(RandomAccessFile raf) throws IOException {
        // RIFF header for PCM (little endian)
        ByteBuffer hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);

        int byteRate = SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8);
        short blockAlign = (short) (CHANNELS * (BITS_PER_SAMPLE / 8));

        // ChunkID "RIFF"
        hdr.put((byte) 'R').put((byte) 'I').put((byte) 'F').put((byte) 'F');
        // ChunkSize (placeholder)
        hdr.putInt(36); // will be overwritten
        // Format "WAVE"
        hdr.put((byte) 'W').put((byte) 'A').put((byte) 'V').put((byte) 'E');
        // Subchunk1ID "fmt "
        hdr.put((byte) 'f').put((byte) 'm').put((byte) 't').put((byte) ' ');
        // Subchunk1Size (PCM = 16)
        hdr.putInt(16);
        // AudioFormat (1 = PCM)
        hdr.putShort((short) 1);
        // NumChannels
        hdr.putShort((short) CHANNELS);
        // SampleRate
        hdr.putInt(SAMPLE_RATE);
        // ByteRate
        hdr.putInt(byteRate);
        // BlockAlign
        hdr.putShort(blockAlign);
        // BitsPerSample
        hdr.putShort((short) BITS_PER_SAMPLE);
        // Subchunk2ID "data"
        hdr.put((byte) 'd').put((byte) 'a').put((byte) 't').put((byte) 'a');
        // Subchunk2Size (placeholder)
        hdr.putInt(0); // will be overwritten

        raf.seek(0);
        raf.write(hdr.array(), 0, hdr.capacity());
    }
}

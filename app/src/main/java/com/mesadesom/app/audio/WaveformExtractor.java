package com.mesadesom.app.audio;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class WaveformExtractor {
    public static final int DEFAULT_BINS = 1200;
    private static final long LONG_AUDIO_THRESHOLD_US = 180_000_000L; // 3 minutos
    private static final long PARTIAL_UPDATE_INTERVAL_MS = 180L;
    private static final long CODEC_TIMEOUT_US = 5_000L;
    private static final String CACHE_DIR_NAME = "waveforms";

    public interface Callback {
        void onPartialWaveform(float[] peaks);

        void onWaveformReady(float[] peaks);
    }

    private final File cacheDir;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public WaveformExtractor(Context context) {
        this.cacheDir = new File(context.getApplicationContext().getCacheDir(), CACHE_DIR_NAME);
        if (!this.cacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.cacheDir.mkdirs();
        }
    }

    public void cancel() {
        cancelled.set(true);
    }

    public void extract(String filePath, long fallbackDurationMs, Callback callback) {
        if (callback == null) {
            return;
        }
        if (filePath == null || filePath.trim().isEmpty()) {
            callback.onWaveformReady(buildFallbackPeaks(DEFAULT_BINS));
            return;
        }

        File audioFile = new File(filePath);
        if (!audioFile.exists() || !audioFile.canRead()) {
            callback.onWaveformReady(buildFallbackPeaks(DEFAULT_BINS));
            return;
        }

        File cacheFile = buildCacheFile(audioFile, DEFAULT_BINS);
        float[] cached = readCache(cacheFile, DEFAULT_BINS);
        if (cached != null) {
            if (!cancelled.get()) {
                callback.onWaveformReady(cached);
            }
            return;
        }

        float[] result;
        try {
            result = decodePeaks(audioFile, fallbackDurationMs, DEFAULT_BINS, callback);
        } catch (Throwable t) {
            result = buildFallbackPeaks(DEFAULT_BINS);
        }

        if (cancelled.get()) {
            return;
        }

        fillEmptyBins(result);
        normalizePeaks(result);
        writeCache(cacheFile, result);
        callback.onWaveformReady(result);
    }

    private float[] decodePeaks(File audioFile, long fallbackDurationMs, int bins, Callback callback) throws IOException {
        float[] peaks = new float[bins];
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;

        try {
            extractor.setDataSource(audioFile.getAbsolutePath());
            int audioTrackIndex = findAudioTrackIndex(extractor);
            if (audioTrackIndex < 0) {
                return buildFallbackPeaks(bins);
            }

            extractor.selectTrack(audioTrackIndex);
            MediaFormat format = extractor.getTrackFormat(audioTrackIndex);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime == null) {
                return buildFallbackPeaks(bins);
            }

            long durationUs = 0L;
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                durationUs = format.getLong(MediaFormat.KEY_DURATION);
            }
            if (durationUs <= 0L && fallbackDurationMs > 0L) {
                durationUs = fallbackDurationMs * 1000L;
            }
            if (durationUs <= 0L) {
                durationUs = 1_000_000L;
            }

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            boolean useSeekStride = durationUs > LONG_AUDIO_THRESHOLD_US;
            long strideStepUs = Math.max(250_000L, durationUs / 480L);
            long windowDecodeUs = 60_000L;
            long currentWindowStartUs = 0L;
            long nextSeekTargetUs = 0L;
            boolean inputDone = false;
            boolean outputDone = false;
            int pcmEncoding = AudioFormat.ENCODING_PCM_16BIT;
            int sampleStride = useSeekStride ? 4 : 6;
            long lastPartialEmitMs = System.currentTimeMillis();
            boolean hasAnySignal = false;

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            while (!outputDone && !cancelled.get()) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US);
                    if (inIndex >= 0) {
                        ByteBuffer inputBuffer = codec.getInputBuffer(inIndex);
                        if (inputBuffer != null) {
                            int sampleSize = extractor.readSampleData(inputBuffer, 0);
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                long sampleTimeUs = Math.max(0L, extractor.getSampleTime());
                                codec.queueInputBuffer(inIndex, 0, sampleSize, sampleTimeUs, 0);

                                if (useSeekStride && sampleTimeUs - currentWindowStartUs >= windowDecodeUs) {
                                    long candidateTarget = nextSeekTargetUs + strideStepUs;
                                    if (candidateTarget >= durationUs) {
                                        inputDone = true;
                                    } else {
                                        extractor.seekTo(candidateTarget, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                                        long actualTime = extractor.getSampleTime();
                                        if (actualTime > sampleTimeUs + 1_000L) {
                                            nextSeekTargetUs = actualTime;
                                            currentWindowStartUs = actualTime;
                                            codec.flush();
                                        } else {
                                            // Codec não avançou no seek; segue lendo normalmente.
                                            useSeekStride = false;
                                            extractor.advance();
                                        }
                                    }
                                } else {
                                    extractor.advance();
                                }
                            }
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US);
                if (outIndex >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    if (info.size > 0) {
                        ByteBuffer outBuffer = codec.getOutputBuffer(outIndex);
                        if (outBuffer != null) {
                            outBuffer.position(info.offset);
                            outBuffer.limit(info.offset + info.size);
                            outBuffer.order(ByteOrder.LITTLE_ENDIAN);

                            float bufferPeak = readPeakAmplitude(outBuffer, pcmEncoding, sampleStride);
                            if (bufferPeak > 0f) {
                                hasAnySignal = true;
                                long ptsUs = Math.max(0L, info.presentationTimeUs);
                                int binIdx = (int) Math.min(bins - 1, Math.max(0L, (ptsUs * bins) / durationUs));
                                if (bufferPeak > peaks[binIdx]) {
                                    peaks[binIdx] = bufferPeak;
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFormat = codec.getOutputFormat();
                    if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                }

                if (inputDone && useSeekStride) {
                    // Termina rapidamente após o último salto do modo longo.
                    outputDone = true;
                }

                long now = System.currentTimeMillis();
                if (hasAnySignal && now - lastPartialEmitMs >= PARTIAL_UPDATE_INTERVAL_MS && !cancelled.get()) {
                    lastPartialEmitMs = now;
                    float[] partial = Arrays.copyOf(peaks, bins);
                    fillEmptyBins(partial);
                    normalizePeaks(partial);
                    callback.onPartialWaveform(partial);
                }
            }

            if (!hasAnySignal) {
                return buildFallbackPeaks(bins);
            }
            return peaks;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (IllegalStateException ignored) {
                    // Ignora caso já tenha sido interrompido.
                }
                codec.release();
            }
            extractor.release();
        }
    }

    private int findAudioTrackIndex(MediaExtractor extractor) {
        int count = extractor.getTrackCount();
        for (int i = 0; i < count; i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                return i;
            }
        }
        return -1;
    }

    private float readPeakAmplitude(ByteBuffer buffer, int pcmEncoding, int sampleStride) {
        float peak = 0f;
        int remaining = buffer.remaining();
        if (remaining <= 0) {
            return 0f;
        }

        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            int count = remaining / 4;
            int step = Math.max(1, sampleStride);
            int base = buffer.position();
            for (int i = 0; i < count; i += step) {
                float v = Math.abs(buffer.getFloat(base + i * 4));
                if (!Float.isNaN(v) && v > peak) {
                    peak = Math.min(1.0f, v);
                }
            }
        } else if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
            int step = Math.max(1, sampleStride);
            int base = buffer.position();
            for (int i = 0; i < remaining; i += step) {
                int unsignedByte = buffer.get(base + i) & 0xFF;
                float v = Math.abs(unsignedByte - 128) / 128.0f;
                if (v > peak) {
                    peak = v;
                }
            }
        } else {
            // Padrão ENCODING_PCM_16BIT little-endian
            int count = remaining / 2;
            int step = Math.max(1, sampleStride);
            int base = buffer.position();
            for (int i = 0; i < count; i += step) {
                short sample = buffer.getShort(base + i * 2);
                int abs = Math.abs((int) sample);
                float v = Math.min(1.0f, abs / 32768.0f);
                if (v > peak) {
                    peak = v;
                }
            }
        }
        return peak;
    }

    private void fillEmptyBins(float[] peaks) {
        int n = peaks.length;
        int lastNonZero = -1;
        for (int i = 0; i < n; i++) {
            if (peaks[i] > 0f) {
                if (lastNonZero >= 0 && i - lastNonZero > 1) {
                    float startVal = peaks[lastNonZero];
                    float endVal = peaks[i];
                    int gap = i - lastNonZero;
                    for (int k = 1; k < gap; k++) {
                        float t = (float) k / gap;
                        peaks[lastNonZero + k] = startVal + (endVal - startVal) * t;
                    }
                }
                lastNonZero = i;
            }
        }

        // Preenche bordas iniciais/finais se ainda estiverem zeradas
        int firstNonZero = -1;
        for (int i = 0; i < n; i++) {
            if (peaks[i] > 0f) {
                firstNonZero = i;
                break;
            }
        }
        if (firstNonZero > 0) {
            float val = peaks[firstNonZero];
            for (int i = 0; i < firstNonZero; i++) {
                peaks[i] = val * 0.6f;
            }
        }
        if (lastNonZero >= 0 && lastNonZero < n - 1) {
            float val = peaks[lastNonZero];
            for (int i = lastNonZero + 1; i < n; i++) {
                peaks[i] = val * 0.6f;
            }
        }
    }

    private void normalizePeaks(float[] peaks) {
        int n = peaks.length;
        if (n == 0) {
            return;
        }
        float[] sorted = Arrays.copyOf(peaks, n);
        Arrays.sort(sorted);
        float maxVal = sorted[n - 1];
        float p99Val = sorted[Math.min(n - 1, Math.max(0, (int) (n * 0.99f)))];
        float reference = (p99Val > 0.01f) ? p99Val : maxVal;
        if (reference <= 0.0001f) {
            Arrays.fill(peaks, 0.05f);
            return;
        }
        for (int i = 0; i < n; i++) {
            float normalized = peaks[i] / reference;
            peaks[i] = Math.max(0.02f, Math.min(1.0f, normalized));
        }
    }

    private float[] buildFallbackPeaks(int bins) {
        float[] fallback = new float[bins];
        for (int i = 0; i < bins; i++) {
            double x = (double) i / bins;
            double wave = 0.25 + 0.55 * Math.abs(Math.sin(x * Math.PI * 14.0)) * (0.65 + 0.35 * Math.sin(x * Math.PI));
            fallback[i] = (float) Math.max(0.08, Math.min(0.92, wave));
        }
        return fallback;
    }

    private File buildCacheFile(File audioFile, int bins) {
        String key = audioFile.getAbsolutePath() + "|" + audioFile.length() + "|" + audioFile.lastModified() + "|" + bins;
        String fileName = "wf_" + Integer.toHexString(key.hashCode()) + "_" + audioFile.length() + ".bin";
        return new File(cacheDir, fileName);
    }

    private float[] readCache(File cacheFile, int expectedBins) {
        if (!cacheFile.exists() || cacheFile.length() != (long) expectedBins * 4L) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new FileInputStream(cacheFile))) {
            float[] data = new float[expectedBins];
            for (int i = 0; i < expectedBins; i++) {
                float v = in.readFloat();
                if (Float.isNaN(v) || v < 0f || v > 1.5f) {
                    return null;
                }
                data[i] = v;
            }
            return data;
        } catch (IOException ignored) {
            return null;
        }
    }

    private void writeCache(File cacheFile, float[] peaks) {
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            return;
        }
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(cacheFile))) {
            for (float v : peaks) {
                out.writeFloat(v);
            }
            out.flush();
        } catch (IOException ignored) {
            // Falha no cache não impede o uso da onda já extraída.
        }
    }
}

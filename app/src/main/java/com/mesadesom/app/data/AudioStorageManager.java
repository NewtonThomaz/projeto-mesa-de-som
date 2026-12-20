package com.mesadesom.app.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.UUID;

public class AudioStorageManager {
    private static final String SOUNDS_DIR_NAME = "sounds";
    private static final int COPY_BUFFER_SIZE = 16 * 1024;

    private final Context appContext;
    private final File soundsDir;

    public static class ImportedAudio {
        public final String title;
        public final String filePath;
        public final String originalFileName;
        public final long durationMs;

        public ImportedAudio(String title, String filePath, String originalFileName, long durationMs) {
            this.title = title;
            this.filePath = filePath;
            this.originalFileName = originalFileName;
            this.durationMs = durationMs;
        }
    }

    public AudioStorageManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.soundsDir = new File(this.appContext.getFilesDir(), SOUNDS_DIR_NAME);
        if (!this.soundsDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.soundsDir.mkdirs();
        }
    }

    public ImportedAudio importAudioFromUri(Uri uri) throws IOException {
        if (!soundsDir.exists() && !soundsDir.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta interna de áudios.");
        }

        ContentResolver resolver = appContext.getContentResolver();
        String displayName = queryDisplayName(resolver, uri);
        String extension = extractSafeExtension(resolver, uri, displayName);
        String title = buildCleanTitle(displayName);

        String targetName = "pad_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8) + extension;
        File destination = new File(soundsDir, targetName);

        long totalBytes = 0L;
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Não foi possível abrir o arquivo selecionado.");
            }
            try (FileOutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[COPY_BUFFER_SIZE];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    totalBytes += read;
                }
                out.flush();
            }
        } catch (IOException e) {
            deleteQuietly(destination);
            throw e;
        }

        if (totalBytes <= 0L) {
            deleteQuietly(destination);
            throw new IOException("O arquivo selecionado está vazio.");
        }

        long durationMs;
        try {
            durationMs = readAndValidateDuration(destination);
        } catch (IOException e) {
            deleteQuietly(destination);
            throw e;
        }

        return new ImportedAudio(title, destination.getAbsolutePath(), displayName, durationMs);
    }

    public boolean deleteLocalFile(String filePath) {
        if (filePath == null || filePath.trim().isEmpty()) {
            return false;
        }
        try {
            File target = new File(filePath).getCanonicalFile();
            File baseDir = soundsDir.getCanonicalFile();
            if (!target.getPath().startsWith(baseDir.getPath() + File.separator)) {
                return false;
            }
            if (target.exists()) {
                return target.delete();
            }
        } catch (IOException ignored) {
            return false;
        }
        return false;
    }

    private long readAndValidateDuration(File audioFile) throws IOException {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(audioFile.getAbsolutePath());
            String durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (durationStr == null) {
                return 0L;
            }
            return Math.max(0L, Long.parseLong(durationStr));
        } catch (RuntimeException e) {
            throw new IOException("Arquivo de áudio inválido ou formato não suportado.", e);
        } finally {
            try {
                retriever.release();
            } catch (IOException ignored) {
                // Ignorado durante liberação do recurso.
            }
        }
    }

    private String queryDisplayName(ContentResolver resolver, Uri uri) {
        String name = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    name = cursor.getString(idx);
                }
            }
        } catch (RuntimeException ignored) {
            // Usa fallback abaixo.
        }
        if (name == null || name.trim().isEmpty()) {
            String segment = uri.getLastPathSegment();
            name = (segment != null && !segment.trim().isEmpty()) ? segment : "Som_" + System.currentTimeMillis();
        }
        return name.trim();
    }

    private String extractSafeExtension(ContentResolver resolver, Uri uri, String displayName) {
        String ext = null;
        int dotIndex = displayName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < displayName.length() - 1) {
            String candidate = displayName.substring(dotIndex + 1).toLowerCase(Locale.US);
            if (candidate.matches("[a-z0-9]{1,8}")) {
                ext = candidate;
            }
        }
        if (ext == null) {
            String mimeType = resolver.getType(uri);
            if (mimeType != null) {
                String fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
                if (fromMime != null && fromMime.matches("[a-z0-9]{1,8}")) {
                    ext = fromMime.toLowerCase(Locale.US);
                }
            }
        }
        return (ext != null) ? ("." + ext) : ".audio";
    }

    private String buildCleanTitle(String displayName) {
        String clean = displayName;
        int dotIndex = clean.lastIndexOf('.');
        if (dotIndex > 0) {
            clean = clean.substring(0, dotIndex);
        }
        clean = clean.replace('_', ' ').replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) {
            return "Novo Som";
        }
        return clean;
    }

    private void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}

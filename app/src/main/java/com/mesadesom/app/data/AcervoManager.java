package com.mesadesom.app.data;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AcervoManager {
    private static final String CATALOG_ASSET_PATH = "acervo/catalog.json";
    private static final String SOUNDS_DIR_NAME = "sounds";
    private static final int COPY_BUFFER_SIZE = 16 * 1024;

    public static class AcervoItem {
        public final String id;
        public final String title;
        public final String category;
        public final String assetPath;
        public final long durationMs;

        public AcervoItem(String id, String title, String category, String assetPath, long durationMs) {
            this.id = id;
            this.title = title;
            this.category = category;
            this.assetPath = assetPath;
            this.durationMs = Math.max(0L, durationMs);
        }
    }

    private final Context appContext;
    private final AssetManager assetManager;
    private final File soundsDir;

    public AcervoManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.assetManager = this.appContext.getAssets();
        this.soundsDir = new File(this.appContext.getFilesDir(), SOUNDS_DIR_NAME);
        if (!this.soundsDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            this.soundsDir.mkdirs();
        }
    }

    public List<AcervoItem> loadCatalog() {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = assetManager.open(CATALOG_ASSET_PATH);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (FileNotFoundException e) {
            return Collections.emptyList();
        } catch (IOException e) {
            return Collections.emptyList();
        }

        List<AcervoItem> items = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(sb.toString());
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                String id = obj.optString("id", "item_" + i);
                String title = obj.optString("title", "Som " + (i + 1));
                String category = obj.optString("category", "Acervo");
                String assetPath = obj.optString("assetPath", "");
                long durationMs = obj.optLong("durationMs", 0L);
                if (!assetPath.isEmpty()) {
                    items.add(new AcervoItem(id, title, category, assetPath, durationMs));
                }
            }
        } catch (JSONException ignored) {
            return Collections.emptyList();
        }
        return items;
    }

    public int getBundledCount() {
        return loadCatalog().size();
    }

    public AudioStorageManager.ImportedAudio copyAcervoItemToOfflineStorage(AcervoItem item) throws IOException {
        if (item == null || item.assetPath == null || item.assetPath.isEmpty()) {
            throw new IOException("Item do acervo inválido.");
        }
        if (!soundsDir.exists() && !soundsDir.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta interna de áudios.");
        }

        String ext = extractExtension(item.assetPath);
        String targetName = "acervo_" + System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().substring(0, 8) + ext;
        File destination = new File(soundsDir, targetName);

        long totalBytes = 0L;
        try (InputStream in = assetManager.open(item.assetPath);
             FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                totalBytes += read;
            }
            out.flush();
        } catch (IOException e) {
            if (destination.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destination.delete();
            }
            throw e;
        }

        if (totalBytes <= 0L) {
            if (destination.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destination.delete();
            }
            throw new IOException("O áudio do acervo está vazio.");
        }

        String originalName = item.title + ext;
        return new AudioStorageManager.ImportedAudio(
                item.title,
                destination.getAbsolutePath(),
                originalName,
                item.durationMs
        );
    }

    private String extractExtension(String path) {
        int dot = path.lastIndexOf('.');
        if (dot > 0 && dot < path.length() - 1) {
            String ext = path.substring(dot).toLowerCase(Locale.US);
            if (ext.matches("\\.[a-z0-9]{1,6}")) {
                return ext;
            }
        }
        return ".mp3";
    }
}

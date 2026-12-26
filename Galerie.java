package com.studio.videoia;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Enregistre le film dans le dossier « genevideo » du téléphone (Films/genevideo). */
final class Galerie {
    static final String DOSSIER = "genevideo";

    static void enregistrer(Context c, String signature) throws IOException {
        String nom = "film_" + System.currentTimeMillis() + ".mp4";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues infos = new ContentValues();
            infos.put(MediaStore.Video.Media.DISPLAY_NAME, nom);
            infos.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            infos.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/" + DOSSIER);
            infos.put(MediaStore.Video.Media.IS_PENDING, 1);
            Uri uri = c.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, infos);
            if (uri == null) throw new IOException("Impossible de créer le fichier");
            try (InputStream in = new FileInputStream(Projet.film(c));
                 OutputStream out = c.getContentResolver().openOutputStream(uri)) {
                AgnesApi.copier(in, out);
            } catch (IOException | RuntimeException e) {
                c.getContentResolver().delete(uri, null, null);
                throw new IOException(e.getMessage());
            }
            ContentValues fini = new ContentValues();
            fini.put(MediaStore.Video.Media.IS_PENDING, 0);
            c.getContentResolver().update(uri, fini, null, null);
        } else {
            File dossier = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), DOSSIER);
            if (!dossier.isDirectory() && !dossier.mkdirs()) {
                throw new IOException("Autorisez l'accès au stockage puis touchez « Télécharger »");
            }
            File fichier = new File(dossier, nom);
            try (InputStream in = new FileInputStream(Projet.film(c));
                 OutputStream out = new FileOutputStream(fichier)) {
                AgnesApi.copier(in, out);
            }
            MediaScannerConnection.scanFile(c, new String[]{fichier.getPath()}, new String[]{"video/mp4"}, null);
        }
        c.getSharedPreferences("reglages", Context.MODE_PRIVATE).edit()
                .putString("enregistre", signature).putString("nom", nom).apply();
    }

    /** Durée au format m:ss. */
    static String duree(File video) {
        MediaMetadataRetriever lecteur = new MediaMetadataRetriever();
        try {
            lecteur.setDataSource(video.getPath());
            long ms = Long.parseLong(lecteur.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            long s = Math.round(ms / 1000.0);
            return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
        } catch (RuntimeException e) {
            return "?";
        } finally {
            try { lecteur.release(); } catch (Exception ignore) { }
        }
    }
}

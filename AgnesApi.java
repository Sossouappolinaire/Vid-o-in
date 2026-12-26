package com.studio.videoia;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Appels à l'API Agnes AI (modèles « flash » gratuits au moment de l'écriture). */
public class AgnesApi {
    private static final String BASE = "https://apihub.agnes-ai.com";
    private static final String MODELE_IMAGE = "agnes-image-2.5-flash";
    private static final String MODELE_VIDEO = "agnes-video-2.5-flash";

    static class Occupe extends IOException {
        Occupe(String m) { super(m); }
    }

    /** Clé refusée ou épuisée : une autre clé peut prendre le relais. */
    static class Refuse extends IOException {
        Refuse(String m) { super(m); }
    }

    private final List<String> cles;
    private int courante = 0;

    AgnesApi(List<String> cles) { this.cles = cles; }

    int nombreDeCles() { return cles.size(); }

    void cleSuivante() { courante = (courante + 1) % cles.size(); }

    int empreinteCle() { return cles.get(courante).hashCode(); }

    /** Une vidéo doit être suivie avec la clé qui l'a lancée. */
    boolean choisirCle(int empreinte) {
        for (int i = 0; i < cles.size(); i++) {
            if (cles.get(i).hashCode() == empreinte) {
                courante = i;
                return true;
            }
        }
        return false;
    }

    /** Interroge le modèle texte et renvoie sa réponse. */
    String discuter(String consigne, String message) throws IOException, JSONException {
        JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", consigne))
                .put(new JSONObject().put("role", "user").put("content", message));
        JSONObject corps = new JSONObject().put("model", "agnes-3.0-flash")
                .put("temperature", 0.2).put("messages", messages);
        return appel("POST", BASE + "/v1/chat/completions", corps)
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
    }

    /** Crée une image et renvoie son URL. Les références sont des fichiers locaux. */
    String creerImage(String prompt, List<File> references, String format) throws IOException, JSONException {
        JSONObject extra = new JSONObject().put("response_format", "url");
        if (!references.isEmpty()) {
            JSONArray images = new JSONArray();
            for (File f : references) images.put(dataUri(f));
            extra.put("image", images);
        }
        JSONObject corps = new JSONObject()
                .put("model", MODELE_IMAGE)
                .put("prompt", prompt)
                .put("size", "1K")
                .put("ratio", format)
                .put("extra_body", extra);
        JSONObject r = appel("POST", BASE + "/v1/images/generations", corps);
        return r.getJSONArray("data").getJSONObject(0).getString("url");
    }

    /** Lance une vidéo à partir d'une première image et renvoie son identifiant. */
    String creerVideo(String prompt, String premiereImage, String format, int secondes)
            throws IOException, JSONException {
        JSONObject corps = new JSONObject()
                .put("model", MODELE_VIDEO)
                .put("prompt", prompt)
                .put("mode", "keyframe")
                .put("first_frame", premiereImage)
                .put("seconds", String.valueOf(secondes))
                .put("size", "720P")
                .put("aspect_ratio", format);
        return appel("POST", BASE + "/v1/videos", corps).getString("video_id");
    }

    JSONObject etatVideo(String videoId) throws IOException, JSONException {
        return appel("GET", BASE + "/agnesapi?video_id=" + URLEncoder.encode(videoId, "UTF-8")
                + "&model_name=" + MODELE_VIDEO, null);
    }

    static void telecharger(String adresse, File destination) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(adresse).openConnection();
        c.setConnectTimeout(30000);
        c.setReadTimeout(180000);
        File tmp = new File(destination.getPath() + ".tmp");
        try {
            if (c.getResponseCode() != 200) throw new IOException("Téléchargement refusé : " + c.getResponseCode());
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                copier(in, out);
            }
            if (!tmp.renameTo(destination)) throw new IOException("Écriture impossible");
        } finally {
            c.disconnect();
        }
    }

    private JSONObject appel(String methode, String adresse, JSONObject corps) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(adresse).openConnection();
        try {
            c.setRequestMethod(methode);
            c.setConnectTimeout(30000);
            c.setReadTimeout(360000);
            c.setRequestProperty("Authorization", "Bearer " + cles.get(courante));
            if (corps != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(corps.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            InputStream flux = code < 400 ? c.getInputStream() : c.getErrorStream();
            String texte = "";
            if (flux != null) {
                try (InputStream in = flux) {
                    texte = new String(lire(in), StandardCharsets.UTF_8);
                }
            }
            if (code == 429 || code >= 500) throw new Occupe("Serveur occupé (" + code + ")");
            if (code == 401 || code == 402 || code == 403) throw new Refuse("Clé API refusée ou accès non autorisé (" + code + ")");
            if (code >= 400) {
                throw new IOException("Erreur " + code + " : " + texte.substring(0, Math.min(300, texte.length())));
            }
            return new JSONObject(texte);
        } finally {
            c.disconnect();
        }
    }

    private static String dataUri(File f) throws IOException {
        Bitmap image = BitmapFactory.decodeFile(f.getPath());
        if (image == null) throw new IOException("Portrait illisible");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        image.compress(Bitmap.CompressFormat.JPEG, 90, out);
        image.recycle();
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    static byte[] lire(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copier(in, out);
        return out.toByteArray();
    }

    static void copier(InputStream in, OutputStream out) throws IOException {
        byte[] tampon = new byte[65536];
        int n;
        while ((n = in.read(tampon)) != -1) out.write(tampon, 0, n);
    }
}

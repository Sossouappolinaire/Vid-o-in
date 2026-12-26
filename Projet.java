package com.studio.videoia;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Données du projet, sauvegardées dans un fichier JSON. */
public class Projet {

    public static class Personnage {
        String id = UUID.randomUUID().toString();
        String nom = "";
        String description = "";
        String jumeauDe = "";   // id d'un autre personnage, vide sinon
        String traits = "";     // traits du visage attribués automatiquement
        String portrait = "";   // chemin de l'image locale

        boolean aUnPortrait() { return !portrait.isEmpty() && new File(portrait).exists(); }
    }

    public static class Scene {
        String id = UUID.randomUUID().toString();
        String texte = "";
        String video = "";      // chemin du MP4 local
        String videoId = "";    // tâche en cours sur le serveur
        int cle = 0;            // empreinte de la clé qui a lancé la tâche
        String etat = "À générer";

        boolean estPrete() { return !video.isEmpty() && new File(video).exists(); }

        void reinitialiser() {
            video = "";
            videoId = "";
            etat = "À générer";
        }
    }

    final List<Personnage> personnages = new ArrayList<>();
    final List<Scene> scenes = new ArrayList<>();
    String format = "9:16";
    int secondes = 5;

    /** Clé personnelle : garder le dépôt GitHub privé. */
    private static final String CLE_INTEGREE = "sk-eTHa8tXwT21iSAtOAqE938MW8uTfHUm3F0VpQONHP55rfrqL";

    /** Clés saisies dans les paramètres (une par ligne), sinon la clé intégrée. */
    static List<String> cles(Context c) {
        List<String> liste = new ArrayList<>();
        String saisie = c.getSharedPreferences("reglages", Context.MODE_PRIVATE).getString("cles", "");
        for (String ligne : saisie.split("\\s+")) {
            if (!ligne.isEmpty() && !liste.contains(ligne)) liste.add(ligne);
        }
        if (liste.isEmpty()) liste.add(CLE_INTEGREE);
        return liste;
    }

    /** Liste des vidéos prêtes dans l'ordre, ou null s'il n'y en a aucune. */
    String signature() {
        StringBuilder b = new StringBuilder();
        for (Scene s : scenes) {
            if (s.texte.trim().isEmpty()) continue;
            if (!s.estPrete()) continue;
            b.append(s.video).append('|');
        }
        return b.length() == 0 ? null : b.toString();
    }

    static File film(Context c) { return new File(c.getFilesDir(), "film_complet.mp4"); }

    /** Vrai si le film correspond encore aux scénarios actuels. */
    boolean filmPret(Context c) {
        String s = signature();
        return s != null && film(c).exists()
                && s.equals(c.getSharedPreferences("reglages", Context.MODE_PRIVATE).getString("film", ""));
    }

    Personnage trouver(String id) {
        for (Personnage p : personnages) if (p.id.equals(id)) return p;
        return null;
    }

    private static File fichier(Context c) { return new File(c.getFilesDir(), "projet.json"); }

    static synchronized Projet charger(Context c) {
        Projet pr = new Projet();
        File f = fichier(c);
        if (!f.exists()) return pr;
        try (FileInputStream in = new FileInputStream(f)) {
            JSONObject o = new JSONObject(new String(AgnesApi.lire(in), StandardCharsets.UTF_8));
            pr.format = o.optString("format", "9:16");
            pr.secondes = o.optInt("secondes", 5);
            JSONArray a = o.getJSONArray("personnages");
            for (int i = 0; i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i);
                Personnage p = new Personnage();
                p.id = j.getString("id");
                p.nom = j.optString("nom");
                p.description = j.optString("description");
                p.jumeauDe = j.optString("jumeauDe");
                p.traits = j.optString("traits");
                p.portrait = j.optString("portrait");
                pr.personnages.add(p);
            }
            a = o.getJSONArray("scenes");
            for (int i = 0; i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i);
                Scene s = new Scene();
                s.id = j.getString("id");
                s.texte = j.optString("texte");
                s.video = j.optString("video");
                s.videoId = j.optString("videoId");
                s.cle = j.optInt("cle");
                s.etat = j.optString("etat", "À générer");
                pr.scenes.add(s);
            }
        } catch (IOException | JSONException e) {
            android.util.Log.e("Projet", "Lecture impossible", e);
        }
        return pr;
    }

    synchronized void sauver(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("format", format);
            o.put("secondes", secondes);
            JSONArray a = new JSONArray();
            for (Personnage p : personnages) {
                a.put(new JSONObject().put("id", p.id).put("nom", p.nom)
                        .put("description", p.description).put("jumeauDe", p.jumeauDe)
                        .put("traits", p.traits).put("portrait", p.portrait));
            }
            o.put("personnages", a);
            a = new JSONArray();
            for (Scene s : scenes) {
                a.put(new JSONObject().put("id", s.id).put("texte", s.texte)
                        .put("video", s.video).put("videoId", s.videoId).put("cle", s.cle).put("etat", s.etat));
            }
            o.put("scenes", a);
            File tmp = new File(c.getFilesDir(), "projet.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(fichier(c))) throw new IOException("Sauvegarde impossible");
        } catch (IOException | JSONException e) {
            android.util.Log.e("Projet", "Sauvegarde impossible", e);
        }
    }
}

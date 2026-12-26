package com.studio.videoia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.os.PowerManager;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Génère les portraits puis les vidéos, même écran éteint. */
public class GenerationService extends Service {
    static final String ACTION_MAJ = "com.studio.videoia.MAJ";
    static final String ARRETER = "arreter";
    static volatile boolean enCours = false;
    static volatile String message = "";
    static volatile int faites = 0;
    static volatile int total = 0;
    static volatile int pourcent = 0;

    private volatile Thread tache;
    private long dernierLancement = 0;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || intent.getBooleanExtra(ARRETER, false)) {
            if (tache != null) tache.interrupt();
            else stopSelf();
            return START_NOT_STICKY;
        }
        if (tache != null) return START_NOT_STICKY;
        demarrerAuPremierPlan();
        enCours = true;
        tache = new Thread(this::travailler);
        tache.start();
        return START_NOT_STICKY;
    }

    private void demarrerAuPremierPlan() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("gen", "Génération", NotificationManager.IMPORTANCE_LOW));
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification("Préparation…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(1, notification("Préparation…"));
        }
    }

    @SuppressWarnings("deprecation")
    private Notification notification(String texte) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "gen") : new Notification.Builder(this);
        return b.setContentTitle("Studio Vidéo IA").setContentText(texte)
                .setSmallIcon(android.R.drawable.ic_menu_slideshow).build();
    }

    private void informer(String texte) {
        message = texte;
        getSystemService(NotificationManager.class).notify(1, notification(texte));
        sendBroadcast(new Intent(ACTION_MAJ).setPackage(getPackageName()));
    }

    private void travailler() {
        PowerManager.WakeLock verrou = ((PowerManager) getSystemService(Context.POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videoia:generation");
        verrou.acquire(6 * 60 * 60 * 1000L);
        Projet projet = Projet.charger(this);
        try {
            AgnesApi api = new AgnesApi(Projet.cles(this));
            total = 0;
            faites = 0;
            pourcent = 0;
            for (Projet.Scene s : projet.scenes) {
                if (s.texte.trim().isEmpty()) continue;
                total++;
                if (s.estPrete()) faites++;
            }
            String panne = null;
            if (faites < total) {
                try {
                    trouverPersonnages(projet, api);
                    creerPortraits(projet, api);
                } catch (IOException | JSONException e) {
                    panne = e.getMessage();
                }
            }
            int erreurs = 0;
            String derniere = "";
            for (int i = 0; panne == null && i < projet.scenes.size(); i++) {
                Projet.Scene s = projet.scenes.get(i);
                if (s.estPrete() || s.texte.trim().isEmpty()) continue;
                try {
                    creerScene(projet, s, i + 1, api);
                    faites++;
                    pourcent = 90 * faites / total;
                    informer(faites + " / " + total + " vidéos générées");
                } catch (IOException | JSONException e) {
                    erreurs++;
                    derniere = "\nÉtape : " + s.etat + "\nCause : " + e.getMessage();
                    s.etat = "Échec : " + e.getMessage();
                    projet.sauver(this);
                    // Toutes les clés sont indisponibles : inutile d'insister sur la suite.
                    if (e instanceof AgnesApi.Occupe || e instanceof AgnesApi.Refuse) panne = e.getMessage();
                }
            }
            // Complet ou non, on monte tout ce qui a été généré.
            if (projet.signature() != null) monter(projet);
            if (faites < total) {
                informer((projet.signature() == null ? "Aucune vidéo générée. " : "Film incomplet enregistré : "
                        + faites + " / " + total + " vidéos. ")
                        + (panne != null ? panne : erreurs + " échec(s)." + derniere));
            }
        } catch (InterruptedException e) {
            informer("Génération arrêtée.");
        } catch (Exception e) {
            informer("Erreur : " + e.getMessage());
        } finally {
            if (verrou.isHeld()) verrou.release();
            enCours = false;
            tache = null;
            sendBroadcast(new Intent(ACTION_MAJ).setPackage(getPackageName()));
            stopForeground(true);
            stopSelf();
        }
    }

    /** Montage automatique ; Media3 doit être piloté depuis le fil principal. */
    private void monter(Projet projet) throws IOException, InterruptedException {
        String signature = projet.signature();
        if (signature == null) return;
        List<String> videos = new ArrayList<>();
        for (Projet.Scene s : projet.scenes) if (!s.texte.trim().isEmpty() && s.estPrete()) videos.add(s.video);
        pourcent = 90;
        informer("Montage automatique du film…");

        File tmp = new File(getFilesDir(), "film_tmp.mp4");
        tmp.delete();
        Handler principal = new Handler(Looper.getMainLooper());
        CountDownLatch fini = new CountDownLatch(1);
        String[] erreur = {null};
        Transformer[] moteur = {null};
        principal.post(() -> {
            try {
                moteur[0] = Montage.assembler(this, videos, tmp, new Montage.Fin() {
                    @Override
                    public void reussi() { fini.countDown(); }

                    @Override
                    public void rate(String raison) {
                        erreur[0] = raison;
                        fini.countDown();
                    }
                });
            } catch (RuntimeException e) {
                erreur[0] = e.getMessage();
                fini.countDown();
            }
        });
        try {
            while (!fini.await(700, TimeUnit.MILLISECONDS)) {
                principal.post(() -> {
                    ProgressHolder avancement = new ProgressHolder();
                    if (fini.getCount() > 0 && moteur[0] != null
                            && moteur[0].getProgress(avancement) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        pourcent = 90 + avancement.progress / 10;
                        sendBroadcast(new Intent(ACTION_MAJ).setPackage(getPackageName()));
                    }
                });
            }
        } catch (InterruptedException e) {
            principal.post(() -> { if (moteur[0] != null) moteur[0].cancel(); });
            throw e;
        }
        if (erreur[0] != null) throw new IOException("Montage raté : " + erreur[0]);
        if (!tmp.renameTo(Projet.film(this))) throw new IOException("Impossible d'écrire le film");
        getSharedPreferences("reglages", MODE_PRIVATE).edit().putString("film", signature).apply();
        pourcent = 100;
        informer("Enregistrement dans le dossier genevideo…");
        try {
            Galerie.enregistrer(this, signature);
            informer("Votre film est prêt et enregistré 🎉");
        } catch (IOException | RuntimeException e) {
            informer("Film prêt, mais non enregistré : " + e.getMessage());
        }
    }

    /** Ajoute automatiquement les personnages cités dans les scénarios. */
    private void trouverPersonnages(Projet projet, AgnesApi api)
            throws IOException, JSONException, InterruptedException {
        informer("Lecture des scénarios et des personnages…");
        String reponse;
        JSONArray trouves;
        try {
            reponse = avecReprise(api, () -> api.discuter(Prompts.CONSIGNE_PERSONNAGES, Prompts.scenarios(projet)));
            int debut = reponse.indexOf('[');
            int fin = reponse.lastIndexOf(']');
            if (debut < 0 || fin < debut) throw new IOException("Personnages non reconnus, réessayez");
            trouves = new JSONArray(reponse.substring(debut, fin + 1));
        } catch (IOException | JSONException e) {
            // Avec des personnages déjà saisis, on peut continuer sans la détection.
            if (projet.personnages.isEmpty()) throw e;
            return;
        }
        List<String> jumeaux = new ArrayList<>();
        List<Projet.Personnage> nouveaux = new ArrayList<>();
        for (int i = 0; i < trouves.length(); i++) {
            JSONObject j = trouves.getJSONObject(i);
            String nom = j.optString("nom").trim();
            if (nom.isEmpty() || parNom(projet, nom) != null) continue;
            Projet.Personnage p = new Projet.Personnage();
            p.nom = nom;
            p.description = j.optString("description");
            projet.personnages.add(p);
            nouveaux.add(p);
            jumeaux.add(j.isNull("jumeau_de") ? "" : j.optString("jumeau_de").trim());
        }
        for (int i = 0; i < nouveaux.size(); i++) {
            Projet.Personnage modele = parNom(projet, jumeaux.get(i));
            if (modele != null && modele != nouveaux.get(i) && modele.jumeauDe.isEmpty()
                    && !modele.id.equals(nouveaux.get(i).jumeauDe)) {
                boolean dejaModele = false;
                for (Projet.Personnage autre : projet.personnages) dejaModele |= autre.jumeauDe.equals(nouveaux.get(i).id);
                if (!dejaModele) nouveaux.get(i).jumeauDe = modele.id;
            }
        }
        projet.sauver(this);
    }

    private static Projet.Personnage parNom(Projet projet, String nom) {
        for (Projet.Personnage p : projet.personnages) if (p.nom.trim().equalsIgnoreCase(nom)) return p;
        return null;
    }

    private void creerPortraits(Projet projet, AgnesApi api)
            throws IOException, JSONException, InterruptedException {
        // Les jumeaux passent après, car ils copient le portrait de l'autre.
        List<Projet.Personnage> ordre = new ArrayList<>();
        for (Projet.Personnage p : projet.personnages) if (p.jumeauDe.isEmpty()) ordre.add(p);
        for (Projet.Personnage p : projet.personnages) if (!p.jumeauDe.isEmpty()) ordre.add(p);

        for (Projet.Personnage p : ordre) {
            if (p.aUnPortrait()) continue;
            informer("Création du visage de " + p.nom + "…");
            Projet.Personnage modele = projet.trouver(p.jumeauDe);
            List<File> refs = new ArrayList<>();
            String prompt;
            if (modele != null) {
                if (!modele.aUnPortrait()) throw new IOException("Créez d'abord le jumeau de référence de " + p.nom);
                refs.add(new File(modele.portrait));
                prompt = Prompts.portraitJumeau(p);
            } else {
                if (p.traits.isEmpty()) p.traits = Prompts.traitsDistincts(projet.personnages.indexOf(p));
                prompt = Prompts.portrait(p);
            }
            String url = avecReprise(api, () -> api.creerImage(prompt, refs, "1:1"));
            File f = new File(getFilesDir(), "portrait_" + p.id + "_" + System.currentTimeMillis() + ".img");
            AgnesApi.telecharger(url, f);
            p.portrait = f.getPath();
            projet.sauver(this);
            informer("Visage de " + p.nom + " prêt.");
        }
    }

    private void creerScene(Projet projet, Projet.Scene s, int numero, AgnesApi api)
            throws IOException, JSONException, InterruptedException {
        // Clé retirée des paramètres : on relance la vidéo avec une autre.
        if (!s.videoId.isEmpty() && !api.choisirCle(s.cle)) s.videoId = "";
        if (s.videoId.isEmpty()) {
            List<Projet.Personnage> presents = Prompts.presents(projet, s);
            List<File> refs = new ArrayList<>();
            for (Projet.Personnage p : presents) refs.add(new File(p.portrait));
            etat(projet, s, "Création de l'image de départ…", numero);
            String image = avecReprise(api, () -> api.creerImage(Prompts.image(presents, s), refs, projet.format));

            // Offre gratuite : environ une vidéo par minute.
            long attente = 65000 - (System.currentTimeMillis() - dernierLancement);
            if (attente > 0) {
                etat(projet, s, "Attente de la limite gratuite…", numero);
                Thread.sleep(attente);
            }
            s.videoId = avecReprise(api, () -> api.creerVideo(
                    Prompts.video(presents, s), image, projet.format, projet.secondes));
            s.cle = api.empreinteCle();
            dernierLancement = System.currentTimeMillis();
            projet.sauver(this);
        }

        etat(projet, s, "Vidéo en cours de génération…", numero);
        long limite = System.currentTimeMillis() + 30 * 60 * 1000L;
        while (System.currentTimeMillis() < limite) {
            Thread.sleep(10000);
            JSONObject r = avecReprise(null, () -> api.etatVideo(s.videoId));
            String statut = r.optString("status");
            if ("completed".equals(statut)) {
                File f = new File(getFilesDir(), "scene_" + s.id + "_" + System.currentTimeMillis() + ".mp4");
                AgnesApi.telecharger(r.getString("url"), f);
                s.video = f.getPath();
                s.videoId = "";
                etat(projet, s, "Prête ✔", numero);
                return;
            }
            if ("failed".equals(statut)) {
                s.videoId = "";
                throw new IOException("Le serveur a refusé ou raté la vidéo : " + r.opt("error"));
            }
        }
        throw new IOException("Délai dépassé. Relancez pour reprendre.");
    }

    private void etat(Projet projet, Projet.Scene s, String texte, int numero) {
        s.etat = texte;
        projet.sauver(this);
        informer("Scénario " + numero + " : " + texte);
    }

    private interface Appel<T> {
        T executer() throws IOException, JSONException;
    }

    /**
     * Si une clé échoue, la suivante prend le relais. Quand toutes ont échoué, on patiente.
     * rotation = null : la clé ne doit pas changer (suivi d'une vidéo déjà lancée).
     */
    private <T> T avecReprise(AgnesApi rotation, Appel<T> appel)
            throws IOException, JSONException, InterruptedException {
        int cles = rotation == null ? 1 : rotation.nombreDeCles();
        int echecs = 0;
        int refus = 0;
        long pause = 30000;
        while (true) {
            if (Thread.interrupted()) throw new InterruptedException();
            try {
                return appel.executer();
            } catch (AgnesApi.Occupe | AgnesApi.Refuse e) {
                echecs++;
                if (e instanceof AgnesApi.Refuse) refus++;
                if (rotation != null && cles > 1) {
                    rotation.cleSuivante();
                    informer(e.getMessage() + " : passage à la clé suivante");
                }
                if (echecs % cles != 0) continue;
                // Toutes les clés ont été essayées.
                if (refus >= echecs || echecs >= 6 * cles) throw e;
                informer("Serveur occupé, nouvel essai dans " + pause / 1000 + " s");
                Thread.sleep(pause);
                pause = Math.min(pause * 2, 240000);
            }
        }
    }

    @Override
    public void onTimeout(int startId) {
        if (tache != null) tache.interrupt();
        stopSelf();
    }
}

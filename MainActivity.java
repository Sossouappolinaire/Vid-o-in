package com.studio.videoia;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.HorizontalScrollView;
import android.widget.FrameLayout;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.ProgressBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    private Projet projet;
    private LinearLayout page;
    private LinearLayout cible;   // carte en cours de remplissage
    private ScrollView defilement;
    private ProgressBar barre;
    private TextView statut;
    private TextView compteur;
    private String cleEcran = "";
    private boolean premierAffichage = true;
    private int dernierPourcent = 0;
    private int onglet = 0;     // 0 Accueil, 1 Personnages, 2 Scénarios, 3 Film
    private LinearLayout navigation;

    private final BroadcastReceiver recepteur = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Pendant le montage, seule la barre bouge : inutile de redessiner tout l'écran.
            projet = Projet.charger(MainActivity.this);
            if (cle().equals(cleEcran)) majProgression();
            else dessiner();
        }
    };

    @Override
    protected void onCreate(Bundle etat) {
        super.onCreate(etat);
        projet = Projet.charger(this);
        getWindow().setStatusBarColor(Ui.FOND);
        getWindow().setNavigationBarColor(Ui.CARTE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        LinearLayout racine = new LinearLayout(this);
        racine.setOrientation(LinearLayout.VERTICAL);
        racine.setBackgroundColor(Ui.FOND);
        racine.setFitsSystemWindows(true);
        defilement = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int m = Ui.dp(this, 16);
        page.setPadding(m, m, m, m);
        defilement.addView(page);
        racine.addView(defilement, new LinearLayout.LayoutParams(-1, 0, 1f));
        navigation = new LinearLayout(this);
        navigation.setBackgroundColor(Ui.CARTE);
        navigation.setElevation(Ui.dp(this, 12));
        racine.addView(navigation, new LinearLayout.LayoutParams(-1, -2));
        setContentView(racine);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filtre = new IntentFilter(GenerationService.ACTION_MAJ);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(recepteur, filtre, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(recepteur, filtre);
        actualiser();
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterReceiver(recepteur);
        if (!GenerationService.enCours) projet.sauver(this);
    }

    private void actualiser() {
        projet = Projet.charger(this);
        dessiner();
    }

    // ---------- Écran ----------

    private String cle() {
        StringBuilder b = new StringBuilder().append(GenerationService.enCours).append(projet.filmPret(this))
                .append(enregistre());
        for (Projet.Scene s : projet.scenes) b.append(s.etat).append(s.video);
        for (Projet.Personnage p : projet.personnages) b.append(p.portrait);
        return b.toString();
    }

    private boolean enregistre() {
        String s = projet.signature();
        return s != null && s.equals(getSharedPreferences("reglages", MODE_PRIVATE).getString("enregistre", ""));
    }

    /** Aperçu du film monté, durée totale et détail de chaque scénario. */
    private void blocFilm() {
        carte(Ui.CARTE);
        titre("🎞️ Montage des vidéos générées");
        VideoView vue = new VideoView(this);
        vue.setVideoPath(Projet.film(this).getPath());
        vue.setOnPreparedListener(m -> vue.seekTo(1));
        vue.setOnClickListener(v -> {
            if (vue.isPlaying()) vue.pause();
            else vue.start();
        });
        LinearLayout cadre = new LinearLayout(this);
        cadre.setGravity(Gravity.CENTER);
        cadre.addView(vue, new LinearLayout.LayoutParams(-1, Ui.dp(this, 360)));
        ajouter(cible, cadre);
        texte("Touchez la vidéo pour lire ou mettre en pause.").setTextColor(Ui.GRIS);
        texte("⏱️ Durée totale : " + Galerie.duree(Projet.film(this))).setTextSize(20);
        int numero = 0;
        for (Projet.Scene s : projet.scenes) {
            numero++;
            if (s.texte.trim().isEmpty()) continue;
            if (s.estPrete()) texte("✔ Scénario " + numero + " — " + Galerie.duree(new File(s.video)));
            else texte("✖ Scénario " + numero + " — manquant").setTextColor(Ui.ROSE);
        }
        if (enregistre()) {
            texte("📁 Enregistré : Films/genevideo/"
                    + getSharedPreferences("reglages", MODE_PRIVATE).getString("nom", "")).setTextColor(Ui.VERT);
        }
        cible = page;
    }

    private void dessiner() {
        cleEcran = cle();
        page.removeAllViews();
        cible = page;
        barre = null;
        boolean libre = !GenerationService.enCours;
        entete();
        if (onglet == 0) accueil(libre);
        else if (onglet == 1) ongletPersonnages(libre);
        else if (onglet == 2) ongletScenarios(libre);
        else ongletFilm(libre);
        dessinerNavigation();

        if (premierAffichage) {
            premierAffichage = false;
            page.setAlpha(0f);
            page.setTranslationY(Ui.dp(this, 40));
            page.animate().alpha(1f).translationY(0).setDuration(450).start();
        }
    }

    private void allerA(int n) {
        onglet = n;
        dessiner();
        defilement.scrollTo(0, 0);
        page.setAlpha(0f);
        page.animate().alpha(1f).setDuration(250).start();
    }

    private void entete() {
        LinearLayout haut = rangee();
        haut.setGravity(Gravity.CENTER_VERTICAL);
        TextView nom = new TextView(this);
        nom.setText("🎬 genevideo");
        nom.setTextSize(24);
        nom.setTypeface(null, Typeface.BOLD);
        nom.setTextColor(Ui.ROSE);
        haut.addView(nom, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView aide = pastille("❓ Aide", Ui.CARTE, this::aide);
        haut.addView(aide);
        TextView reglages = pastille("⚙️", Ui.CARTE, this::demanderCle);
        haut.addView(reglages);
        ajouter(page, haut);
    }

    private void accueil(boolean libre) {
        TextView recherche = pastille("🔍  Quel film créer ?\n       Personnages • Lieux • Scénarios      ➜", Ui.CARTE, () -> {
            if (libre) projet.scenes.add(new Projet.Scene());
            projet.sauver(this);
            allerA(2);
        });
        recherche.setGravity(Gravity.START);
        recherche.setElevation(Ui.dp(this, 4));
        ajouter(page, recherche);

        bouton("➕ Écrire un scénario", libre, this::nouveauScenario, Ui.VIOLET, Ui.ROSE);

        LinearLayout categories = defilant();
        categorie(categories, "👥\nPersonnages", () -> allerA(1));
        categorie(categories, "📝\nScénarios", () -> allerA(2));
        categorie(categories, "🎞️\nFilm", () -> allerA(3));
        categorie(categories, "⚙️\nClés", this::demanderCle);

        grandeCarte(libre);

        section("Vos personnages ✨");
        LinearLayout galerie = defilant();
        for (Projet.Personnage p : projet.personnages) {
            vignette(galerie, p.portrait, p.nom.isEmpty() ? "Sans nom" : p.nom, () -> allerA(1));
        }
        vignette(galerie, "", "➕ Ajouter", () -> ajouterPersonnage(libre));
    }

    private void nouveauScenario() {
        projet.scenes.add(new Projet.Scene());
        projet.sauver(this);
        allerA(2);
        defilement.post(() -> defilement.fullScroll(View.FOCUS_DOWN));
    }

    private static final String[] EXEMPLE = {
        "Awa, femme de 25 ans, longues tresses noires, robe jaune, et Koffi, homme de 30 ans, barbe courte, "
                + "chemise bleue, discutent au marché de Cotonou le matin. Awa dit en souriant : "
                + "« Ces mangues sont magnifiques ! »",
        "Awa, maintenant en robe rouge, marche avec Koffi sur la plage au coucher du soleil. "
                + "Koffi dit : « On revient demain ? »",
        "Sena et Sika, deux sœurs jumelles de 20 ans aux cheveux courts, en tenue verte, rejoignent Awa "
                + "dans un restaurant le soir. Elles rient ensemble."
    };

    private void aide() {
        StringBuilder t = new StringBuilder(
                "OÙ ÉCRIRE ?\nTouchez « Écrire un scénario » (accueil) ou l'onglet « Scénarios ».\n\n"
                + "COMMENT ?\n1 scénario = 1 vidéo courte. Écrivez :\n"
                + "• qui (nom, sexe, âge, apparence à la première apparition)\n"
                + "• où et quand\n• les vêtements\n• l'action\n• les paroles entre « »\n\n"
                + "DIALOGUES\nÉcrivez : Awa dit : « Bonjour ! » Puis : Koffi répond : « Salut ! » "
                + "Restez court : environ 2 mots par seconde.\n\n"
                + "Les personnages sont créés automatiquement. Gardez exactement le même nom "
                + "dans tous les scénarios. Écrivez « jumeaux » ou « jumelles » si vous en voulez.\n\n"
                + "EXEMPLE\n");
        for (int i = 0; i < EXEMPLE.length; i++) {
            t.append("\nScénario ").append(i + 1).append(" :\n").append(EXEMPLE[i]).append('\n');
        }
        t.append("\nENSUITE\nOnglet « Film » → « Créer mon film ». Le montage est automatique.");

        AlertDialog.Builder dialogue = new AlertDialog.Builder(this)
                .setTitle("Aide")
                .setMessage(t.toString())
                .setPositiveButton("Fermer", null);
        if (!GenerationService.enCours) {
            dialogue.setNeutralButton("Essayer cet exemple", (d, w) -> {
                projet.scenes.removeIf(s -> s.texte.trim().isEmpty());
                for (String texte : EXEMPLE) {
                    Projet.Scene s = new Projet.Scene();
                    s.texte = texte;
                    projet.scenes.add(s);
                }
                projet.sauver(this);
                allerA(2);
            });
        }
        dialogue.show();
    }

    /** Grande image d'accueil avec le titre et le bouton par-dessus. */
    private void grandeCarte(boolean libre) {
        FrameLayout cadre = new FrameLayout(this);
        cadre.setBackground(Ui.forme(this, 24, Ui.VIOLET, Ui.ROSE));
        cadre.setClipToOutline(true);
        for (Projet.Personnage p : projet.personnages) {
            if (p.aUnPortrait()) {
                ImageView fond = new ImageView(this);
                fond.setScaleType(ImageView.ScaleType.CENTER_CROP);
                fond.setImageBitmap(miniature(p.portrait, 2));
                cadre.addView(fond, new FrameLayout.LayoutParams(-1, -1));
                break;
            }
        }
        LinearLayout bas = new LinearLayout(this);
        bas.setOrientation(LinearLayout.VERTICAL);
        bas.setBackground(Ui.forme(this, 18, 0xAA000000));
        int m = Ui.dp(this, 12);
        bas.setPadding(m, m, m, m);
        cible = bas;
        texte("Créez votre film").setTextColor(Color.WHITE);
        texte(projet.personnages.size() + " personnage(s) • " + projet.scenes.size() + " scénario(s)")
                .setTextColor(Color.WHITE);
        bouton(GenerationService.enCours ? "Voir la progression" : "✨ Commencer", true,
                () -> allerA(GenerationService.enCours || projet.filmPret(this) ? 3 : 2), Ui.ROSE);
        cible = page;
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        place.setMargins(m, m, m, m);
        cadre.addView(bas, place);
        LinearLayout.LayoutParams taille = new LinearLayout.LayoutParams(-1, Ui.dp(this, 320));
        taille.setMargins(0, m, 0, 0);
        page.addView(cadre, taille);
    }

    private void ajouterPersonnage(boolean libre) {
        if (!libre) return;
        projet.personnages.add(new Projet.Personnage());
        projet.sauver(this);
        allerA(1);
        defilement.post(() -> defilement.fullScroll(View.FOCUS_DOWN));
    }

    private void ongletPersonnages(boolean libre) {
        section("👥 Personnages (" + projet.personnages.size() + ")");
        texte("Ils sont créés à partir des scénarios. Vous pouvez aussi les modifier ou en ajouter ici.")
                .setTextColor(Ui.GRIS);
        for (Projet.Personnage p : projet.personnages) {
            carte(Ui.CARTE);
            blocPersonnage(p, libre);
            cible = page;
        }
        bouton("➕ Ajouter un personnage", libre, () -> ajouterPersonnage(true), Ui.VIOLET, Ui.ROSE);
    }

    private void ongletScenarios(boolean libre) {
        section("📝 Scénarios (1 scénario = 1 vidéo)");
        texte("Écrivez qui, où, les vêtements, l'action et les paroles. "
                + "Les personnages sont créés tout seuls. Voir « ❓ Aide ».").setTextColor(Ui.GRIS);
        for (int i = 0; i < projet.scenes.size(); i++) {
            carte(Ui.CARTE);
            blocScene(i, libre);
            cible = page;
        }
        bouton("➕ Ajouter un scénario", libre, () -> {
            projet.scenes.add(new Projet.Scene());
            enregistrerEtDessiner();
        }, Ui.CARTE);
        bouton("Continuer vers le film ➜", true, () -> allerA(3), Ui.VIOLET, Ui.ROSE);
    }

    private void ongletFilm(boolean libre) {
        carte(Ui.CARTE);
        titre("Format");
        liste(new String[]{"9:16 (téléphone)", "16:9 (télé, YouTube)"},
                projet.format.equals("9:16") ? 0 : 1, libre, i -> {
                    projet.format = i == 0 ? "9:16" : "16:9";
                    // Toutes les vidéos du film doivent avoir le même format.
                    for (Projet.Scene s : projet.scenes) s.reinitialiser();
                    enregistrerEtDessiner();
                });
        String[] durees = new String[9];
        for (int i = 0; i < durees.length; i++) durees[i] = (i + 4) + " secondes par scénario";
        liste(durees, projet.secondes - 4, libre, i -> {
            projet.secondes = i + 4;
            projet.sauver(this);
        });
        cible = page;

        boolean pret = projet.filmPret(this);
        if (GenerationService.enCours || pret || !GenerationService.message.isEmpty()) {
            LinearLayout suivi = carte(Ui.CARTE);
            compteur = texte("");
            compteur.setTextSize(18);
            barre = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            barre.setMax(1000);
            barre.setProgressTintList(ColorStateList.valueOf(Ui.ROSE));
            barre.setProgress(dernierPourcent * 10);
            suivi.addView(barre, new LinearLayout.LayoutParams(-1, Ui.dp(this, 18)));
            statut = texte("");
            statut.setTextColor(Ui.GRIS);
            if (GenerationService.enCours) suivi.addView(new ProgressBar(this));
            cible = page;
            majProgression();
        }
        if (GenerationService.enCours) {
            bouton("⏹ Arrêter", true, () -> startService(new Intent(this, GenerationService.class)
                    .putExtra(GenerationService.ARRETER, true)), Ui.CARTE);
        } else if (pret) {
            blocFilm();
            boolean deja = enregistre();
            bouton(deja ? "✔ Déjà téléchargé" : "⬇️ Télécharger", !deja, this::telecharger, Ui.VERT);
            boolean manque = false;
            for (Projet.Scene s : projet.scenes) manque |= !s.texte.trim().isEmpty() && !s.estPrete();
            if (manque) bouton("🔁 Générer les vidéos manquantes", true, this::generer, Ui.VIOLET, Ui.ROSE);
        } else {
            bouton("✨ Créer mon film", true, this::generer, Ui.VIOLET, Ui.ROSE);
        }
    }

    private void dessinerNavigation() {
        navigation.removeAllViews();
        String[] noms = {"🏠\nAccueil", "👥\nPersonnages", "📝\nScénarios", "🎞️\nFilm"};
        for (int i = 0; i < noms.length; i++) {
            int n = i;
            TextView v = new TextView(this);
            v.setText(noms[i]);
            v.setTextSize(12);
            v.setGravity(Gravity.CENTER);
            v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            v.setTextColor(n == onglet ? Ui.ROSE : Ui.GRIS);
            if (n == onglet) v.setTypeface(null, Typeface.BOLD);
            v.setOnClickListener(x -> allerA(n));
            navigation.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private LinearLayout rangee() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    /** Rangée que l'on fait glisser horizontalement. */
    private LinearLayout defilant() {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout r = rangee();
        h.addView(r);
        ajouter(page, h);
        return r;
    }

    private TextView pastille(String t, int couleur, Runnable action) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Ui.ENCRE);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        int m = Ui.dp(this, 14);
        v.setPadding(m, m, m, m);
        v.setBackground(Ui.forme(this, 30, couleur));
        v.setOnClickListener(x -> action.run());
        return v;
    }

    private void categorie(LinearLayout parent, String t, Runnable action) {
        TextView v = pastille(t, Ui.CARTE, action);
        v.setTextSize(12);
        v.setBackground(Ui.forme(this, 18, Ui.CARTE));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(this, 96), -2);
        p.setMargins(0, 0, Ui.dp(this, 8), 0);
        parent.addView(v, p);
    }

    private void vignette(LinearLayout parent, String image, String nom, Runnable action) {
        FrameLayout cadre = new FrameLayout(this);
        cadre.setBackground(Ui.forme(this, 18, Ui.CHAMP));
        cadre.setClipToOutline(true);
        if (!image.isEmpty() && new File(image).exists()) {
            ImageView photo = new ImageView(this);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            photo.setImageBitmap(miniature(image, 4));
            cadre.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        }
        TextView legende = new TextView(this);
        legende.setText(nom);
        legende.setTextColor(Ui.ENCRE);
        legende.setGravity(Gravity.CENTER);
        legende.setBackgroundColor(0xDDFFFFFF);
        legende.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        cadre.addView(legende, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        cadre.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(this, 110), Ui.dp(this, 140));
        p.setMargins(0, 0, Ui.dp(this, 10), 0);
        parent.addView(cadre, p);
    }

    private android.graphics.Bitmap miniature(String chemin, int reduction) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = reduction;
        return BitmapFactory.decodeFile(chemin, o);
    }

    private void majProgression() {
        if (barre == null) return;
        boolean pret = !GenerationService.enCours && projet.filmPret(this);
        int total = 0;
        int faites = 0;
        for (Projet.Scene s : projet.scenes) {
            if (s.texte.trim().isEmpty()) continue;
            total++;
            if (s.estPrete()) faites++;
        }
        int pourcent = pret && faites == total ? 100
                : GenerationService.enCours ? GenerationService.pourcent
                : total == 0 ? 0 : 90 * faites / total;
        dernierPourcent = pourcent;
        compteur.setText(faites + " / " + total + " vidéos générées  •  " + pourcent + " %");
        statut.setText(pret && faites == total ? "Votre film est prêt 🎉" : GenerationService.message);
        ObjectAnimator.ofInt(barre, "progress", pourcent * 10).setDuration(500).start();
    }

    private void blocPersonnage(Projet.Personnage p, boolean libre) {
        titre("Personnage " + (projet.personnages.indexOf(p) + 1));
        champ(p.nom, "Nom (ex. Awa)", libre, v -> p.nom = v);
        champ(p.description, "Sexe, âge, teint, cheveux, corpulence, vêtements habituels", libre, v -> {
            if (!v.equals(p.description)) p.portrait = "";
            p.description = v;
        });

        List<String> choix = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        choix.add("Visage unique (pas de jumeau)");
        ids.add("");
        for (Projet.Personnage autre : projet.personnages) {
            if (autre != p && autre.jumeauDe.isEmpty()) {
                choix.add("Jumeau / jumelle de " + (autre.nom.isEmpty() ? "(sans nom)" : autre.nom));
                ids.add(autre.id);
            }
        }
        liste(choix.toArray(new String[0]), Math.max(0, ids.indexOf(p.jumeauDe)), libre, i -> {
            p.jumeauDe = ids.get(i);
            p.portrait = "";
            enregistrerEtDessiner();
        });

        if (p.aUnPortrait()) {
            ImageView image = new ImageView(this);
            image.setImageBitmap(BitmapFactory.decodeFile(p.portrait));
            image.setAdjustViewBounds(true);
            cible.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 180), Ui.dp(this, 180)));
            bouton("Changer ce visage", libre, () -> {
                p.portrait = "";
                // Nouveau tirage de traits du visage.
                p.traits = Prompts.traitsDistincts((int) (System.currentTimeMillis() % 1000) + 10);
                enregistrerEtDessiner();
            });
        }
        bouton("Supprimer ce personnage", libre, () -> {
            projet.personnages.remove(p);
            for (Projet.Personnage autre : projet.personnages) {
                if (autre.jumeauDe.equals(p.id)) {
                    autre.jumeauDe = "";
                    autre.portrait = "";
                }
            }
            enregistrerEtDessiner();
        });
    }

    private void blocScene(int i, boolean libre) {
        Projet.Scene s = projet.scenes.get(i);
        titre("Scénario " + (i + 1));
        champ(s.texte, "Ex. : Awa, en robe rouge, rit au marché avec Koffi.", libre, v -> {
            if (!v.equals(s.texte)) s.reinitialiser();
            s.texte = v;
        });
        if (libre) {
            LinearLayout noms = rangee();
            for (Projet.Personnage p : projet.personnages) {
                if (p.nom.trim().isEmpty()) continue;
                TextView puce = pastille("+ " + p.nom, Ui.CHAMP, () -> {
                    s.texte = (s.texte.isEmpty() ? "" : s.texte.trim() + " ") + p.nom;
                    s.reinitialiser();
                    enregistrerEtDessiner();
                });
                LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, -2);
                place.setMargins(0, 0, Ui.dp(this, 6), 0);
                noms.addView(puce, place);
            }
            HorizontalScrollView h = new HorizontalScrollView(this);
            h.addView(noms);
            ajouter(cible, h);
        }
        texte(s.etat);
        if (s.estPrete()) {
            bouton("Voir cette vidéo", true, () -> lire(new File(s.video)));
            bouton("Refaire cette vidéo", libre, () -> {
                s.reinitialiser();
                enregistrerEtDessiner();
            });
        }
        if (i > 0) {
            bouton("Monter avant le précédent", libre, () -> {
                Collections.swap(projet.scenes, i, i - 1);
                enregistrerEtDessiner();
            });
        }
        bouton("Supprimer ce scénario", libre, () -> {
            projet.scenes.remove(s);
            enregistrerEtDessiner();
        });
    }

    // ---------- Actions ----------

    private void generer() {
        projet.personnages.removeIf(p -> p.nom.trim().isEmpty() && p.description.trim().isEmpty());
        for (Projet.Personnage p : projet.personnages) {
            if (p.nom.trim().isEmpty() || p.description.trim().isEmpty()) {
                alerte("Donnez un nom et une description à chaque personnage.");
                return;
            }
        }
        if (projet.scenes.isEmpty()) {
            alerte("Ajoutez au moins un scénario.");
            return;
        }
        boolean unTexte = false;
        for (Projet.Scene s : projet.scenes) unTexte |= !s.texte.trim().isEmpty();
        if (!unTexte) {
            alerte("Écrivez au moins un scénario.");
            return;
        }
        projet.sauver(this);
        demanderStockage();
        dernierPourcent = 0;
        GenerationService.pourcent = 0;
        GenerationService.enCours = true;
        GenerationService.message = "Démarrage…";
        onglet = 3;
        Intent intent = new Intent(this, GenerationService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
        else startService(intent);
        dessiner();
        defilement.scrollTo(0, 0);
    }

    /** Sert seulement si l'enregistrement automatique a échoué. */
    private void telecharger() {
        demanderStockage();
        String signature = projet.signature();
        new Thread(() -> {
            String message = "Film enregistré dans genevideo ✔";
            try {
                Galerie.enregistrer(this, signature);
            } catch (Exception e) {
                message = "Téléchargement raté : " + e.getMessage();
            }
            String fin = message;
            runOnUiThread(() -> {
                Toast.makeText(this, fin, Toast.LENGTH_LONG).show();
                actualiser();
            });
        }).start();
    }

    private void demanderStockage() {
        if (Build.VERSION.SDK_INT < 29) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 2);
        }
    }

    private void demanderCle() {
        EditText saisie = new EditText(this);
        saisie.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        saisie.setMinLines(4);
        saisie.setText(android.text.TextUtils.join("\n", Projet.cles(this)));
        new AlertDialog.Builder(this)
                .setTitle("Paramètres : clés API Agnes AI")
                .setMessage("Une clé par ligne. Si l'une échoue, la suivante prend le relais.")
                .setView(saisie)
                .setPositiveButton("Enregistrer", (d, w) -> getSharedPreferences("reglages", MODE_PRIVATE)
                        .edit().putString("cles", saisie.getText().toString().trim()).apply())
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void lire(File f) {
        VideoView vue = new VideoView(this);
        MediaController commandes = new MediaController(this);
        commandes.setAnchorView(vue);
        vue.setMediaController(commandes);
        vue.setVideoPath(f.getPath());
        LinearLayout cadre = new LinearLayout(this);
        cadre.addView(vue, new LinearLayout.LayoutParams(-1, Ui.dp(this, 420)));
        new AlertDialog.Builder(this).setView(cadre).setPositiveButton("Fermer", null).show();
        vue.start();
    }

    // ---------- Petits outils d'interface ----------

    private void enregistrerEtDessiner() {
        projet.sauver(this);
        dessiner();
    }

    private void alerte(String m) {
        new AlertDialog.Builder(this).setMessage(m).setPositiveButton("OK", null).show();
    }

    /** Ouvre une carte arrondie ; les éléments suivants y sont ajoutés. */
    private LinearLayout carte(int... couleurs) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.forme(this, 20, couleurs));
        int m = Ui.dp(this, 14);
        c.setPadding(m, m, m, m);
        ajouter(page, c);
        cible = c;
        return c;
    }

    private void ajouter(LinearLayout parent, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        parent.addView(v, p);
    }

    private void section(String t) {
        TextView v = texte(t);
        v.setTextSize(20);
        v.setPadding(0, Ui.dp(this, 18), 0, 0);
    }

    private void titre(String t) {
        TextView v = texte(t);
        v.setTextSize(17);
        v.setTextColor(Ui.ROSE);
    }

    private TextView texte(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Ui.ENCRE);
        cible.addView(v);
        return v;
    }

    private void bouton(String t, boolean actif, Runnable action, int... couleurs) {
        ajouter(cible, Ui.bouton(this, t, actif, action, couleurs.length == 0 ? new int[]{Ui.CHAMP} : couleurs));
    }

    private void champ(String valeur, String indice, boolean actif, Consumer<String> change) {
        EditText e = new EditText(this);
        e.setHint(indice);
        e.setText(valeur);
        e.setEnabled(actif);
        e.setTextColor(Ui.ENCRE);
        e.setHintTextColor(Ui.GRIS);
        e.setBackground(Ui.forme(this, 12, Ui.CHAMP));
        int marge = Ui.dp(this, 12);
        e.setPadding(marge, marge, marge, marge);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { change.accept(s.toString()); }
        });
        ajouter(cible, e);
    }

    private void liste(String[] choix, int actuel, boolean actif, Consumer<Integer> change) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, choix));
        s.setSelection(actuel);
        s.setEnabled(actif);
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private int dernier = actuel;

            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == dernier) return;
                dernier = position;
                change.accept(position);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        ajouter(cible, s);
    }
}

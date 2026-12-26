package com.studio.videoia;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Construit les consignes envoyées à l'IA. */
public class Prompts {

    private static final String[][] TRAITS = {
        {"oval face", "round face", "square face", "heart-shaped face", "long face", "diamond-shaped face"},
        {"narrow nose", "broad nose", "button nose", "straight long nose", "slightly curved nose", "short wide nose"},
        {"large round eyes", "almond eyes", "deep-set eyes", "wide-set eyes", "close-set eyes", "hooded eyes"},
        {"thick straight eyebrows", "thin arched eyebrows", "bushy eyebrows", "soft rounded eyebrows", "angular eyebrows", "sparse eyebrows"},
        {"full lips", "thin lips", "wide mouth", "small mouth", "defined cupid's bow", "slight natural smile"},
        {"a small mole on the left cheek", "dimples", "high cheekbones", "a strong chin", "freckle-like beauty spots near the nose", "a cleft chin"}
    };

    /** Chaque personnage reçoit des traits différents des autres. */
    static String traitsDistincts(int numero) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < TRAITS.length; i++) {
            if (i > 0) b.append(", ");
            int decalage = i * (numero / TRAITS[i].length);
            b.append(TRAITS[i][(numero + decalage) % TRAITS[i].length]);
        }
        return b.toString();
    }

    static final String CONSIGNE_PERSONNAGES =
            "Tu lis les scénarios d'un film de fiction et tu listes les personnages qui y apparaissent. "
            + "Réponds uniquement par un tableau JSON : [{\"nom\":\"\",\"description\":\"\",\"jumeau_de\":\"\"}]. "
            + "description : sexe, âge, teint, cheveux, corpulence, vêtements habituels ; reprends ce que dit le texte "
            + "et invente le reste, différent d'un personnage à l'autre. "
            + "jumeau_de : le nom de l'autre personnage seulement si le texte dit qu'ils sont jumeaux ou jumelles. "
            + "N'inclus pas les personnages déjà connus.";

    static String scenarios(Projet projet) {
        StringBuilder b = new StringBuilder("Personnages déjà connus : ");
        for (Projet.Personnage p : projet.personnages) b.append(p.nom).append("; ");
        int n = 0;
        for (Projet.Scene s : projet.scenes) b.append("\nScénario ").append(++n).append(" : ").append(s.texte);
        return b.toString();
    }

    static String portrait(Projet.Personnage p) {
        return "Photorealistic front-facing portrait, head and shoulders, neutral grey background, soft light. "
                + "A fictional, invented person. Description: " + p.description + ". "
                + "Unique face with: " + p.traits + ". "
                + "The description above has priority. This person must not look like anyone else.";
    }

    static String portraitJumeau(Projet.Personnage p) {
        return "Photorealistic front-facing portrait of the identical twin of the person in the reference image: "
                + "same face, same skin tone. Neutral grey background. Description: " + p.description + ".";
    }

    /** Personnages nommés dans le scénario ; tous si aucun nom n'est cité. */
    static List<Projet.Personnage> presents(Projet projet, Projet.Scene s) {
        List<Projet.Personnage> liste = new ArrayList<>();
        for (Projet.Personnage p : projet.personnages) {
            if (p.nom.trim().isEmpty()) continue;
            Pattern motif = Pattern.compile("(?iu)(?<![\\p{L}])" + Pattern.quote(p.nom.trim()) + "(?![\\p{L}])");
            if (motif.matcher(s.texte).find()) liste.add(p);
        }
        return liste.isEmpty() ? new ArrayList<>(projet.personnages) : Collections.unmodifiableList(liste);
    }

    static String image(List<Projet.Personnage> presents, Projet.Scene s) {
        StringBuilder b = new StringBuilder("Cinematic photorealistic film still. Scene: ").append(s.texte).append("\n");
        for (int i = 0; i < presents.size(); i++) {
            Projet.Personnage p = presents.get(i);
            b.append("Reference image ").append(i + 1).append(" is ").append(p.nom)
             .append(" (").append(p.description).append("). ");
        }
        if (!presents.isEmpty()) {
            b.append("\nKeep every face exactly identical to its reference image. ")
             .append("Change clothes, hairstyle accessories, place and lighting only as the scene describes. ")
             .append("Do not merge or swap faces. Each person appears once. ")
             .append("Different people must not resemble each other unless they are declared twins.");
        }
        return b.toString();
    }

    static String video(List<Projet.Personnage> presents, Projet.Scene s) {
        StringBuilder b = new StringBuilder(s.texte);
        if (s.texte.contains("«") || s.texte.contains("\"")) {
            b.append("\nThe characters speak aloud, in French, exactly the quoted lines, in the written order, ")
             .append("one speaker at a time, with matching lip movements. No subtitles.");
        }
        b.append("\nNatural cinematic motion. Faces, identities and clothes stay the same from the first frame to the last.");
        if (!presents.isEmpty()) {
            b.append(" Characters: ");
            for (Projet.Personnage p : presents) b.append(p.nom).append("; ");
        }
        return b.toString();
    }
}

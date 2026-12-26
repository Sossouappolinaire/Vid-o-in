package com.studio.videoia;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.widget.Button;

/** Couleurs, formes et boutons animés. */
final class Ui {
    static final int FOND = Color.parseColor("#FFF1F5");
    static final int CARTE = Color.parseColor("#FFFFFF");
    static final int CHAMP = Color.parseColor("#F7ECF1");
    static final int VIOLET = Color.parseColor("#FF7A59");  // début du dégradé
    static final int ROSE = Color.parseColor("#F0356B");
    static final int VERT = Color.parseColor("#12A873");
    static final int ENCRE = Color.parseColor("#25202A");
    static final int GRIS = Color.parseColor("#7E737B");

    static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable forme(Context c, int rayon, int... couleurs) {
        GradientDrawable g = new GradientDrawable();
        g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        if (couleurs.length == 1) g.setColor(couleurs[0]);
        else g.setColors(couleurs);
        g.setCornerRadius(dp(c, rayon));
        return g;
    }

    /** Bouton arrondi qui s'enfonce et vibre légèrement au toucher. */
    static Button bouton(Context c, String texte, boolean actif, Runnable action, int... couleurs) {
        Button b = new Button(c);
        b.setText(texte);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(couleurs[0] == CARTE || couleurs[0] == CHAMP ? ENCRE : Color.WHITE);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), forme(c, 26, couleurs), null));
        b.setEnabled(actif);
        b.setAlpha(actif ? 1f : 0.4f);
        b.setOnTouchListener((v, e) -> {
            if (!v.isEnabled()) return false;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start();
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
            }
            return false;
        });
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
        return b;
    }
}

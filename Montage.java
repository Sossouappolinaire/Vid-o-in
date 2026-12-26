package com.studio.videoia;

import android.content.Context;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Met les vidéos bout à bout dans l'ordre des scénarios. À appeler depuis le fil principal. */
public class Montage {

    interface Fin {
        void reussi();
        void rate(String raison);
    }

    static Transformer assembler(Context c, List<String> videos, File sortie, Fin fin) {
        List<EditedMediaItem> morceaux = new ArrayList<>();
        for (String v : videos) {
            morceaux.add(
                    new EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(new File(v)))).build()
            );
        }
        EditedMediaItemSequence sequence = new EditedMediaItemSequence(morceaux);
        Composition composition = new Composition.Builder(sequence).build();
        Transformer transformer = new Transformer.Builder(c)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(new Transformer.Listener() {
                    @Override
                    public void onCompleted(Composition composition, ExportResult result) {
                        fin.reussi();
                    }

                    @Override
                    public void onError(Composition composition, ExportResult result, ExportException e) {
                        fin.rate(e.getMessage());
                    }
                })
                .build();
        transformer.start(composition, sortie.getPath());
        return transformer;
    }
}

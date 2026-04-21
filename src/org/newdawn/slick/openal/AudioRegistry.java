package org.newdawn.slick.openal;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

final class AudioRegistry {

    private static final Set<Audio> AUDIOS = Collections.newSetFromMap(new WeakHashMap<Audio, Boolean>());

    private AudioRegistry() {
    }

    static void register(Audio audio) {
        synchronized (AUDIOS) {
            AUDIOS.add(audio);
        }
    }

    static void refreshMusicVolume() {
        synchronized (AUDIOS) {
            for (Audio audio : AUDIOS) {
                if (audio != null) {
                    audio.refreshMusicVolume();
                }
            }
        }
    }

    static void refreshSoundVolume() {
        synchronized (AUDIOS) {
            for (Audio audio : AUDIOS) {
                if (audio != null) {
                    audio.refreshSoundVolume();
                }
            }
        }
    }
}

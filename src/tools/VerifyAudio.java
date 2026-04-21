package tools;

import java.io.FileInputStream;

import org.newdawn.slick.openal.Audio;
import org.newdawn.slick.openal.AudioLoader;
import org.newdawn.slick.openal.SoundStore;

public final class VerifyAudio {

    private VerifyAudio() {
    }

    public static void main(String[] args) throws Exception {
        SoundStore.get().setCurrentMusicVolume(0.4f);
        SoundStore.get().setMusicVolume(0.4f);
        SoundStore.get().setSoundVolume(0.6f);

        Audio music = AudioLoader.getAudio("OGG", new FileInputStream("src/data/audio/music_MM.ogg"));
        Audio fx = AudioLoader.getAudio("OGG", new FileInputStream("src/data/audio/fx_caravan.ogg"));

        if (music == null || fx == null) {
            throw new IllegalStateException("Audio files failed to load");
        }

        music.playAsMusic(1.0f, 1.0f, true);
        Thread.sleep(300);
        System.out.println("musicPlaying=" + music.isPlaying());

        fx.playAsSoundEffect(1.0f, 1.0f, false);
        Thread.sleep(100);
        System.out.println("fxPlaying=" + fx.isPlaying());

        fx.stop();
        music.stop();
        Thread.sleep(100);
        System.out.println("musicStopped=" + !music.isPlaying());
        System.out.println("fxStopped=" + !fx.isPlaying());
    }
}

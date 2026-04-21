package org.newdawn.slick.openal;

public final class SoundStore {

    private static final SoundStore INSTANCE = new SoundStore();

    private float musicVolume = 1.0f;
    private float currentMusicVolume = 1.0f;
    private float soundVolume = 1.0f;

    private SoundStore() {
    }

    public static SoundStore get() {
        return INSTANCE;
    }

    public void setMusicVolume(float musicVolume) {
        this.musicVolume = musicVolume;
        AudioRegistry.refreshMusicVolume();
    }

    public void setCurrentMusicVolume(float currentMusicVolume) {
        this.currentMusicVolume = currentMusicVolume;
        AudioRegistry.refreshMusicVolume();
    }

    public void setSoundVolume(float soundVolume) {
        this.soundVolume = soundVolume;
        AudioRegistry.refreshSoundVolume();
    }

    public float getMusicVolume() {
        return musicVolume;
    }

    public float getCurrentMusicVolume() {
        return currentMusicVolume;
    }

    public float getSoundVolume() {
        return soundVolume;
    }
}

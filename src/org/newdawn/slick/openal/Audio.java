package org.newdawn.slick.openal;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;
import javax.sound.sampled.LineUnavailableException;

/**
 * Lightweight Slick-compatible audio wrapper backed by Java Sound.
 */
public class Audio {

    private final AudioFormat format;
    private final byte[] data;
    private final Object lock;
    private final List<Clip> activeEffects;

    private Clip musicClip;

    Audio(AudioFormat format, byte[] data) {
        this.format = format;
        this.data = data;
        this.lock = new Object();
        this.activeEffects = new ArrayList<Clip>();
        AudioRegistry.register(this);
    }

    public boolean isPlaying() {
        synchronized (lock) {
            cleanupFinishedEffects();
            return (musicClip != null && musicClip.isRunning()) || !activeEffects.isEmpty();
        }
    }

    public void playAsMusic(float pitch, float gain, boolean loop) {
        synchronized (lock) {
            stopMusicClip();

            Clip clip = openClip();
            if (clip == null) {
                return;
            }

            applyGain(clip, gain * SoundStore.get().getCurrentMusicVolume());
            musicClip = clip;
            clip.start();
            if (loop) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }

    public void playAsSoundEffect(float pitch, float gain, boolean loop) {
        synchronized (lock) {
            cleanupFinishedEffects();

            final Clip clip = openClip();
            if (clip == null) {
                return;
            }

            applyGain(clip, gain * SoundStore.get().getSoundVolume());
            clip.addLineListener(new LineListener() {
                public void update(LineEvent event) {
                    if (event.getType() == LineEvent.Type.STOP || event.getType() == LineEvent.Type.CLOSE) {
                        synchronized (lock) {
                            if (activeEffects.remove(clip)) {
                                clip.close();
                            }
                        }
                    }
                }
            });

            activeEffects.add(clip);
            clip.start();
            if (loop) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }

    public void stop() {
        synchronized (lock) {
            stopMusicClip();

            for (int i = 0; i < activeEffects.size(); i++) {
                Clip clip = activeEffects.get(i);
                clip.stop();
                clip.close();
            }
            activeEffects.clear();
        }
    }

    void refreshMusicVolume() {
        synchronized (lock) {
            if (musicClip != null) {
                applyGain(musicClip, SoundStore.get().getCurrentMusicVolume());
            }
        }
    }

    void refreshSoundVolume() {
        synchronized (lock) {
            cleanupFinishedEffects();
            for (int i = 0; i < activeEffects.size(); i++) {
                applyGain(activeEffects.get(i), SoundStore.get().getSoundVolume());
            }
        }
    }

    private Clip openClip() {
        try {
            Clip clip = javax.sound.sampled.AudioSystem.getClip();
            clip.open(format, data, 0, data.length);
            clip.setFramePosition(0);
            return clip;
        } catch (LineUnavailableException e) {
            return null;
        }
    }

    private void stopMusicClip() {
        if (musicClip != null) {
            musicClip.stop();
            musicClip.close();
            musicClip = null;
        }
    }

    private void cleanupFinishedEffects() {
        Iterator<Clip> it = activeEffects.iterator();
        while (it.hasNext()) {
            Clip clip = it.next();
            if (!clip.isRunning() && !clip.isActive()) {
                clip.close();
                it.remove();
            }
        }
    }

    private void applyGain(Clip clip, float normalizedGain) {
        if (!clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            return;
        }

        FloatControl control = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
        float clamped = Math.max(0.0001f, Math.min(1.0f, normalizedGain));
        float dB = (float) (20.0 * Math.log10(clamped));
        dB = Math.max(control.getMinimum(), Math.min(control.getMaximum(), dB));
        control.setValue(dB);
    }
}

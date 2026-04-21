package org.newdawn.slick.openal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

public final class AudioLoader {

    private AudioLoader() {
    }

    public static Audio getAudio(String format, InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return null;
        }

        try (InputStream raw = inputStream;
             AudioInputStream encoded = AudioSystem.getAudioInputStream(raw)) {

            AudioFormat baseFormat = encoded.getFormat();
            AudioFormat decodedFormat = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                baseFormat.getSampleRate(),
                16,
                baseFormat.getChannels(),
                baseFormat.getChannels() * 2,
                baseFormat.getSampleRate(),
                false
            );

            try (AudioInputStream decoded = AudioSystem.getAudioInputStream(decodedFormat, encoded)) {
                return new Audio(decodedFormat, readAllBytes(decoded));
            }
        } catch (Exception e) {
            throw new IOException("Unable to load audio stream", e);
        }
    }

    private static byte[] readAllBytes(AudioInputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}

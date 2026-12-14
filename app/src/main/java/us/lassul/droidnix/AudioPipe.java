package us.lassul.droidnix;

import android.app.Application;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;

import java.io.File;
import java.io.FileDescriptor;
import java.io.InterruptedIOException;

/**
 * Sound for the shells, which have no /dev/snd: plays what is written to the
 * pipe files/audio.fifo, raw PCM, signed 16 bit little endian, 48 kHz stereo.
 * The writer is PipeWire's module-pipe-tunnel (modules/services/pipewire.nix).
 *
 * While sound comes in, the app holds the media audio focus, as any player
 * does: Android Auto sends only the focus holder's media to the car, so
 * without it the sound stops there once another app took the focus.
 */
final class AudioPipe {

    /** No data for this long = playback ended, give the focus back. */
    private static final int IDLE_MS = 3000;

    static void start(Application app) {
        File fifo = new File(app.getFilesDir(), "audio.fifo");
        AudioManager audio = app.getSystemService(AudioManager.class);
        new Thread(() -> {
            try {
                if (!fifo.exists()) Os.mkfifo(fifo.getPath(), 0600);
                AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
                AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(48000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
                AudioFocusRequest focus =
                    new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(attributes)
                        .build();
                track.play();
                byte[] buffer = new byte[16384];
                StructPollfd[] poll = { new StructPollfd() };
                poll[0].events = (short) OsConstants.POLLIN;
                while (true) {
                    // Blocks until there is a writer; read returns 0 once it is gone.
                    FileDescriptor in = Os.open(fifo.getPath(), OsConstants.O_RDONLY, 0);
                    poll[0].fd = in;
                    boolean focused = false;
                    int have = 0, n;
                    while (true) {
                        if (Os.poll(poll, focused ? IDLE_MS : -1) == 0) {
                            audio.abandonAudioFocusRequest(focus);
                            focused = false;
                            continue;
                        }
                        if ((n = Os.read(in, buffer, have, buffer.length - have)) <= 0) break;
                        if (!focused) {
                            audio.requestAudioFocus(focus);
                            focused = true;
                        }
                        have += n;
                        // AudioTrack only takes whole frames (4 bytes).
                        int frames = have - have % 4;
                        track.write(buffer, 0, frames);
                        System.arraycopy(buffer, frames, buffer, 0, have - frames);
                        have -= frames;
                    }
                    if (focused) audio.abandonAudioFocusRequest(focus);
                    Os.close(in);
                }
            } catch (ErrnoException | InterruptedIOException e) {
                Log.e("droid-nix", "audio", e);
            }
        }, "audio").start();
    }

}

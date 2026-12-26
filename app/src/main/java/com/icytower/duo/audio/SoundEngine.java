package com.icytower.duo.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Zero-asset real-time procedural PCM audio mixer & retro-modern synth engine.
 * Synthesizes springy Icy Tower jump sweeps, wall-bounce kicks, ascending combo chimes,
 * fanfare chords, Hurry-Up alarm bells, and an upbeat toggleable synth groove.
 */
public final class SoundEngine {
    private static final int SAMPLE_RATE = 22050;
    private static final int CHUNK_SAMPLES = 512;
    private static final int MAX_VOICES = 10;

    private static final class Voice {
        short[] samples;
        int pos;
        float gain;
        boolean active;
    }

    private final Voice[] voices = new Voice[MAX_VOICES];
    private final Object voiceLock = new Object();

    // Pre-generated crisp PCM SFX buffers
    private final short[][] jumpSfx = new short[4][];
    private final short[] wallBounceSfx;
    private final short[] landSfx;
    private final short[][] comboFanfare = new short[5][];
    private final short[] hurryUpSfx;
    private final short[] gameOverSfx;
    private final short[] countdownTickSfx;
    private final short[] countdownGoSfx;
    private final short[] winSfx;

    public volatile boolean sfxEnabled = true;
    public volatile boolean musicEnabled = true;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread audioThread;
    private AudioTrack audioTrack;
    private long musicSamplePos = 0L;

    // Catchy upbeat chiptune-synth pentatonic bass & arpeggio pattern (C minor / Eb major groove)
    private static final float[] BASS_NOTES = {
            130.81f, 130.81f, 155.56f, 174.61f,
            196.00f, 196.00f, 174.61f, 155.56f
    };
    private static final float[] LEAD_NOTES = {
            523.25f, 622.25f, 698.46f, 783.99f,
            932.33f, 783.99f, 698.46f, 622.25f,
            523.25f, 698.46f, 783.99f, 1046.50f,
            932.33f, 783.99f, 622.25f, 587.33f
    };

    public SoundEngine() {
        for (int i = 0; i < MAX_VOICES; i++) {
            voices[i] = new Voice();
        }
        // 4 escalating jump sounds (standing -> 2-floor -> 3-floor -> mega spin!)
        jumpSfx[0] = synthSweep(260f, 540f, 0.13f, 0.45f, false);
        jumpSfx[1] = synthSweep(320f, 760f, 0.16f, 0.50f, false);
        jumpSfx[2] = synthSweep(380f, 980f, 0.20f, 0.55f, true);
        jumpSfx[3] = synthSweep(460f, 1320f, 0.25f, 0.60f, true);

        wallBounceSfx = synthWallBounce();
        landSfx = synthSweep(170f, 95f, 0.055f, 0.25f, false);

        comboFanfare[0] = synthArpeggio(new float[]{523.25f, 659.25f, 783.99f}, 0.075f, 0.50f);
        comboFanfare[1] = synthArpeggio(new float[]{587.33f, 739.99f, 880.00f, 1174.66f}, 0.07f, 0.55f);
        comboFanfare[2] = synthArpeggio(new float[]{659.25f, 830.61f, 987.77f, 1318.51f}, 0.068f, 0.58f);
        comboFanfare[3] = synthArpeggio(new float[]{523.25f, 659.25f, 783.99f, 1046.50f, 1318.51f}, 0.062f, 0.62f);
        comboFanfare[4] = synthArpeggio(new float[]{523.25f, 659.25f, 783.99f, 1046.50f, 1318.51f, 1567.98f}, 0.06f, 0.68f);

        hurryUpSfx = synthAlarmBell();
        gameOverSfx = synthSweep(540f, 110f, 0.46f, 0.52f, false);
        countdownTickSfx = synthTone(660f, 0.09f, 0.45f);
        countdownGoSfx = synthArpeggio(new float[]{660f, 880f, 1320f}, 0.07f, 0.58f);
        winSfx = synthArpeggio(new float[]{523.25f, 659.25f, 783.99f, 1046.50f, 987.77f, 1046.50f}, 0.085f, 0.62f);
    }

    public synchronized void start() {
        if (running.get()) return;
        running.set(true);
        audioThread = new Thread(this::audioLoop, "IcyAudioThread");
        audioThread.setPriority(Thread.MAX_PRIORITY);
        audioThread.start();
    }

    public synchronized void stop() {
        running.set(false);
        if (audioThread != null) {
            try {
                audioThread.join(350);
            } catch (InterruptedException ignored) {
            }
            audioThread = null;
        }
    }

    private void audioLoop() {
        int minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufBytes = Math.max(minBuf, CHUNK_SAMPLES * 4);
        try {
            audioTrack = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            audioTrack.play();
        } catch (Throwable t) {
            running.set(false);
            return;
        }

        short[] outBuf = new short[CHUNK_SAMPLES];
        int stepSamples = SAMPLE_RATE / 6; // 180 BPM eighth-note pulse

        while (running.get()) {
            for (int i = 0; i < CHUNK_SAMPLES; i++) {
                float mix = 0f;

                if (musicEnabled) {
                    long s = musicSamplePos++;
                    int step = (int) (s / stepSamples);
                    float localT = (float) (s % stepSamples) / stepSamples;
                    float env = (float) Math.exp(-localT * 4.5f);

                    float bassFreq = BASS_NOTES[(step / 2) % BASS_NOTES.length];
                    float bassPhase = (float) ((s * bassFreq / SAMPLE_RATE) % 1.0);
                    float bassWave = (bassPhase < 0.5f ? 1f : -1f) * 0.5f
                            + (float) Math.sin(2.0 * Math.PI * bassPhase) * 0.5f;

                    float leadFreq = LEAD_NOTES[step % LEAD_NOTES.length];
                    float leadPhase = (float) ((s * leadFreq / SAMPLE_RATE) % 1.0);
                    float leadWave = (float) Math.sin(2.0 * Math.PI * leadPhase) * 0.7f
                            + (leadPhase < 0.25f ? 0.3f : -0.1f);

                    mix += (bassWave * 0.085f + leadWave * 0.055f * env);
                }

                synchronized (voiceLock) {
                    for (int v = 0; v < MAX_VOICES; v++) {
                        Voice voice = voices[v];
                        if (!voice.active) continue;
                        mix += (voice.samples[voice.pos++] / 32768f) * voice.gain;
                        if (voice.pos >= voice.samples.length) {
                            voice.active = false;
                        }
                    }
                }

                if (mix > 0.95f) mix = 0.95f;
                if (mix < -0.95f) mix = -0.95f;
                outBuf[i] = (short) (mix * 32767f);
            }

            try {
                audioTrack.write(outBuf, 0, CHUNK_SAMPLES);
            } catch (Throwable ignored) {
                break;
            }
        }

        try {
            audioTrack.stop();
            audioTrack.release();
        } catch (Throwable ignored) {
        }
        audioTrack = null;
    }

    private void trigger(short[] buffer, float gain) {
        if (!sfxEnabled || buffer == null) return;
        synchronized (voiceLock) {
            Voice slot = null;
            for (Voice v : voices) {
                if (!v.active) {
                    slot = v;
                    break;
                }
            }
            if (slot == null) slot = voices[0];
            slot.samples = buffer;
            slot.pos = 0;
            slot.gain = gain;
            slot.active = true;
        }
    }

    public void playJump(int powerTier) {
        int idx = Math.max(0, Math.min(jumpSfx.length - 1, powerTier));
        trigger(jumpSfx[idx], 0.72f);
    }

    public void playWallBounce() {
        trigger(wallBounceSfx, 0.80f);
    }

    public void playLand() {
        trigger(landSfx, 0.35f);
    }

    public void playComboTick(int comboFloors) {
        if (!sfxEnabled) return;
        float pitch = Math.min(1480f, 440f + comboFloors * 18f);
        trigger(synthTone(pitch, 0.065f, 0.36f), 0.65f);
    }

    public void playComboAward(int noticeTier) {
        int idx = Math.max(0, Math.min(comboFanfare.length - 1, noticeTier / 2));
        trigger(comboFanfare[idx], 0.85f);
    }

    public void playHurryUp() {
        trigger(hurryUpSfx, 0.90f);
    }

    public void playGameOver() {
        trigger(gameOverSfx, 0.80f);
    }

    public void playCountdown(boolean isGo) {
        trigger(isGo ? countdownGoSfx : countdownTickSfx, 0.85f);
    }

    public void playWin() {
        trigger(winSfx, 0.90f);
    }

    private static short[] synthSweep(float f0, float f1, float durSec, float amp, boolean sparkle) {
        int len = (int) (SAMPLE_RATE * durSec);
        short[] out = new short[len];
        double phase = 0.0;
        double phase2 = 0.0;
        for (int i = 0; i < len; i++) {
            float t = (float) i / len;
            float env = (1f - t) * Math.min(1f, t * 18f);
            float freq = f0 + (f1 - f0) * t;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double s = Math.sin(phase) * 0.75 + Math.sin(phase * 2.0) * 0.25;
            if (sparkle) {
                phase2 += 2.0 * Math.PI * (freq * 1.5) / SAMPLE_RATE;
                s = s * 0.7 + Math.sin(phase2) * 0.3;
            }
            out[i] = (short) (s * env * amp * 32767.0);
        }
        return out;
    }

    private static short[] synthTone(float freq, float durSec, float amp) {
        int len = (int) (SAMPLE_RATE * durSec);
        short[] out = new short[len];
        for (int i = 0; i < len; i++) {
            float t = (float) i / len;
            float env = (1f - t) * Math.min(1f, t * 25f);
            double s = Math.sin(2.0 * Math.PI * freq * i / SAMPLE_RATE);
            out[i] = (short) (s * env * amp * 32767.0);
        }
        return out;
    }

    private static short[] synthWallBounce() {
        int len = (int) (SAMPLE_RATE * 0.14f);
        short[] out = new short[len];
        double phase = 0.0;
        for (int i = 0; i < len; i++) {
            float t = (float) i / len;
            float env = (float) Math.exp(-t * 14f);
            float freq = 180f + 560f * t;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double thump = Math.sin(phase) * 0.7 + ((phase % (2 * Math.PI)) < Math.PI ? 0.3 : -0.3);
            out[i] = (short) (thump * env * 0.65 * 32767.0);
        }
        return out;
    }

    private static short[] synthArpeggio(float[] notes, float noteDur, float amp) {
        int perNote = (int) (SAMPLE_RATE * noteDur);
        int tail = (int) (SAMPLE_RATE * 0.16f);
        short[] out = new short[perNote * notes.length + tail];
        for (int n = 0; n < notes.length; n++) {
            int start = n * perNote;
            int span = Math.min(out.length - start, perNote + tail);
            for (int i = 0; i < span; i++) {
                float t = (float) i / span;
                float env = (1f - t) * Math.min(1f, t * 22f);
                double p = 2.0 * Math.PI * notes[n] * i / SAMPLE_RATE;
                double s = (Math.sin(p) * 0.68 + Math.sin(p * 2.0) * 0.22 + Math.sin(p * 3.0) * 0.10);
                int mixed = out[start + i] + (int) (s * env * amp * 20000.0);
                out[start + i] = (short) Math.max(-32767, Math.min(32767, mixed));
            }
        }
        return out;
    }

    private static short[] synthAlarmBell() {
        int len = (int) (SAMPLE_RATE * 0.45f);
        short[] out = new short[len];
        for (int i = 0; i < len; i++) {
            float t = (float) i / len;
            float ringGate = ((int) (t * 16f) % 2 == 0) ? 1f : 0.15f;
            float env = (1f - t * 0.7f) * ringGate;
            double s = Math.sin(2.0 * Math.PI * 1046.5 * i / SAMPLE_RATE) * 0.6
                    + Math.sin(2.0 * Math.PI * 1396.9 * i / SAMPLE_RATE) * 0.4;
            out[i] = (short) (s * env * 0.55 * 32767.0);
        }
        return out;
    }
}

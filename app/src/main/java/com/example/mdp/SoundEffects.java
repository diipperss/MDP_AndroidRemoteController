package com.example.mdp;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import androidx.annotation.RawRes;

import java.util.HashMap;
import java.util.Map;

public class SoundEffects {

    public enum Sfx { FORWARD, TURN, REVERSE }

    private final SoundPool soundPool;
    private final Map<Sfx, Integer> soundIds = new HashMap<>();
    private final Map<Sfx, Integer> activeStreams = new HashMap<>();

    public SoundEffects(Context ctx) {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)          // low-latency effects
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(3) // forward, turn, reverse
                .setAudioAttributes(attrs)
                .build();

        // Preload
        load(ctx, Sfx.FORWARD, R.raw.car_forward);
        load(ctx, Sfx.TURN,    R.raw.car_drift);
        load(ctx, Sfx.REVERSE, R.raw.car_reverse);
    }

    private void load(Context ctx, Sfx key, @RawRes int resId) {
        int id = soundPool.load(ctx, resId, 1);
        soundIds.put(key, id);
    }

    public void play(Sfx sfx) {
        Integer id = soundIds.get(sfx);
        if (id == null) return;

        // stop previous of same type so they don't stack
        stop(sfx);

        // volumeL, volumeR = 1.0f; priority=1; loop=0; rate=1.0f
        int streamId = soundPool.play(id, 1f, 1f, 1, 0, 1f);
        if (streamId != 0) activeStreams.put(sfx, streamId);
    }

    // Loop for continuous playback
    public void loop(Sfx sfx, float rate) {
        Integer id = soundIds.get(sfx);
        if (id == null) return;
        stop(sfx);
        int streamId = soundPool.play(id, 1f, 1f, 1, -1, rate <= 0 ? 1f : rate);
        if (streamId != 0) activeStreams.put(sfx, streamId);
    }

    public void stop(Sfx sfx) {
        Integer stream = activeStreams.remove(sfx);
        if (stream != null) soundPool.stop(stream);
    }

    public void release() {
        soundPool.release();
        soundIds.clear();
        activeStreams.clear();
    }
}


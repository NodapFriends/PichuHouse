package org.cupelt.uianimation.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A named set of tracks played together, the equivalent of a Unity AnimationClip.
 */
public final class AnimationClip {
    public enum WrapMode {
        /** Play once and hold the last frame. */
        ONCE,
        /** Restart from 0 after reaching the end. */
        LOOP,
        /** Play forward, then backward, forever. */
        PING_PONG
    }

    private String name;
    private float length = 1f;
    private int sampleRate = 60;
    private float speed = 1f;
    private WrapMode wrapMode = WrapMode.ONCE;
    private final List<AnimationTrack> tracks = new ArrayList<>();
    private final List<AnimationEvent> events = new ArrayList<>();

    public AnimationClip(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public float getLength() {
        return length;
    }

    public void setLength(float length) {
        this.length = Math.max(1f / Math.max(1, sampleRate), length);
    }

    public int getSampleRate() {
        return sampleRate;
    }

    public void setSampleRate(int sampleRate) {
        this.sampleRate = Math.max(1, Math.min(240, sampleRate));
    }

    public float getSpeed() {
        return speed;
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public WrapMode getWrapMode() {
        return wrapMode;
    }

    public void setWrapMode(WrapMode wrapMode) {
        this.wrapMode = wrapMode == null ? WrapMode.ONCE : wrapMode;
    }

    public List<AnimationTrack> getTracks() {
        return tracks;
    }

    public List<AnimationEvent> getEvents() {
        return events;
    }

    public void sortEvents() {
        events.sort(Comparator.comparingDouble(AnimationEvent::getTime));
    }

    /** Snaps a time to this clip's frame grid. */
    public float snap(float time) {
        return Math.round(time * sampleRate) / (float) sampleRate;
    }

    /**
     * Maps an unbounded playback time onto clip time according to the wrap mode.
     */
    public float wrapTime(float time) {
        if (length <= 0) return 0;
        return switch (wrapMode) {
            case ONCE -> Math.max(0, Math.min(length, time));
            case LOOP -> {
                var t = time % length;
                yield t < 0 ? t + length : t;
            }
            case PING_PONG -> {
                var period = length * 2;
                var t = time % period;
                if (t < 0) t += period;
                yield t > length ? period - t : t;
            }
        };
    }

    public AnimationClip copy() {
        var clip = new AnimationClip(name);
        clip.length = length;
        clip.sampleRate = sampleRate;
        clip.speed = speed;
        clip.wrapMode = wrapMode;
        tracks.forEach(t -> clip.tracks.add(t.copy()));
        events.forEach(e -> clip.events.add(e.copy()));
        return clip;
    }

    public CompoundTag serialize() {
        var tag = new CompoundTag();
        tag.putString("name", name);
        tag.putFloat("length", length);
        tag.putInt("sampleRate", sampleRate);
        if (speed != 1f) tag.putFloat("speed", speed);
        tag.putString("wrap", wrapMode.name());
        var trackList = new ListTag();
        tracks.forEach(t -> trackList.add(t.serialize()));
        tag.put("tracks", trackList);
        if (!events.isEmpty()) {
            var eventList = new ListTag();
            events.forEach(e -> eventList.add(e.serialize()));
            tag.put("events", eventList);
        }
        return tag;
    }

    public static AnimationClip deserialize(CompoundTag tag) {
        var clip = new AnimationClip(tag.getString("name"));
        clip.sampleRate = tag.contains("sampleRate") ? Math.max(1, tag.getInt("sampleRate")) : 60;
        clip.length = tag.contains("length") ? tag.getFloat("length") : 1f;
        clip.speed = tag.contains("speed") ? tag.getFloat("speed") : 1f;
        try {
            clip.wrapMode = WrapMode.valueOf(tag.getString("wrap"));
        } catch (IllegalArgumentException ignored) {
            clip.wrapMode = WrapMode.ONCE;
        }
        for (var t : tag.getList("tracks", Tag.TAG_COMPOUND)) {
            clip.tracks.add(AnimationTrack.deserialize((CompoundTag) t));
        }
        for (var e : tag.getList("events", Tag.TAG_COMPOUND)) {
            clip.events.add(AnimationEvent.deserialize((CompoundTag) e));
        }
        clip.sortEvents();
        return clip;
    }
}

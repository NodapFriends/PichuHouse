package org.cupelt.uianimation.data;

import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Animates one LSS property of one element. The element is found by {@link #getPath()} relative to
 * the animator's parent (see {@link ElementPath}), like a Unity animation curve's binding path.
 */
public final class AnimationTrack {
    private String path;
    private String property;
    private boolean enabled = true;
    private final List<Keyframe> keyframes = new ArrayList<>();

    public AnimationTrack(String path, String property) {
        this.path = path;
        this.property = property;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getPropertyName() {
        return property;
    }

    public void setPropertyName(String property) {
        this.property = property;
    }

    @Nullable
    public Property<?> getProperty() {
        return PropertyRegistry.byName(property);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<Keyframe> getKeyframes() {
        return keyframes;
    }

    public void sortKeys() {
        keyframes.sort(Comparator.comparingDouble(Keyframe::getTime));
    }

    /**
     * Adds a key, replacing any key that already sits on the same time (within half a frame at 120fps).
     */
    public Keyframe putKey(Keyframe keyframe) {
        keyframes.removeIf(k -> Math.abs(k.getTime() - keyframe.getTime()) < 1f / 240f);
        keyframes.add(keyframe);
        sortKeys();
        return keyframe;
    }

    @Nullable
    public Keyframe findKey(float time, float tolerance) {
        Keyframe best = null;
        float bestDist = tolerance;
        for (var key : keyframes) {
            var dist = Math.abs(key.getTime() - time);
            if (dist <= bestDist) {
                best = key;
                bestDist = dist;
            }
        }
        return best;
    }

    public float getLastKeyTime() {
        return keyframes.isEmpty() ? 0 : keyframes.getLast().getTime();
    }

    /**
     * Evaluates the track at {@code time} seconds.
     *
     * @return the interpolated value, or {@code null} when the track has no usable keys
     */
    @Nullable
    public <T> T evaluate(Property<T> p, float time) {
        if (keyframes.isEmpty()) return null;
        var first = keyframes.getFirst();
        if (keyframes.size() == 1 || time <= first.getTime()) return first.getValue(p);
        var last = keyframes.getLast();
        if (time >= last.getTime()) return last.getValue(p);
        for (int i = 0; i < keyframes.size() - 1; i++) {
            var a = keyframes.get(i);
            var b = keyframes.get(i + 1);
            if (time >= a.getTime() && time <= b.getTime()) {
                var span = b.getTime() - a.getTime();
                if (span <= 0) return b.getValue(p);
                var from = a.getValue(p);
                var to = b.getValue(p);
                if (from == null) return to;
                if (to == null) return from;
                var fraction = a.getEase().interpolate((time - a.getTime()) / span);
                return p.getInterpolator().interpolate(from, to, fraction);
            }
        }
        return last.getValue(p);
    }

    public String getDisplayName() {
        return (path.isEmpty() ? "<root>" : path) + " : " + property;
    }

    public AnimationTrack copy() {
        var track = new AnimationTrack(path, property);
        track.enabled = enabled;
        keyframes.forEach(k -> track.keyframes.add(k.copy()));
        return track;
    }

    public CompoundTag serialize() {
        var tag = new CompoundTag();
        tag.putString("path", path);
        tag.putString("property", property);
        if (!enabled) tag.putBoolean("enabled", false);
        var keys = new ListTag();
        keyframes.forEach(k -> keys.add(k.serialize()));
        tag.put("keys", keys);
        return tag;
    }

    public static AnimationTrack deserialize(CompoundTag tag) {
        var track = new AnimationTrack(tag.getString("path"), tag.getString("property"));
        if (tag.contains("enabled")) track.enabled = tag.getBoolean("enabled");
        for (var key : tag.getList("keys", Tag.TAG_COMPOUND)) {
            track.keyframes.add(Keyframe.deserialize((CompoundTag) key));
        }
        track.sortKeys();
        return track;
    }
}

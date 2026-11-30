package org.cupelt.uianimation.data;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.math.interpolate.Eases;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * One key on a {@link AnimationTrack}: a time (seconds), a style value and the easing used to travel
 * from this key to the next one.
 *
 * <p>The value is stored as the property's own codec output, so any LSS property that LDLib2 knows how
 * to serialize (numbers, colors, transforms, textures...) round-trips exactly.
 */
public final class Keyframe {
    private float time;
    private Eases ease = Eases.LINEAR;
    @Nullable
    private Tag rawValue;
    // cache
    @Nullable
    private Object value;
    private boolean decoded;

    public Keyframe(float time, @Nullable Tag rawValue, Eases ease) {
        this.time = time;
        this.rawValue = rawValue;
        this.ease = ease;
    }

    public static <T> Keyframe of(Property<T> property, float time, T value, Eases ease) {
        var key = new Keyframe(time, null, ease);
        key.setValue(property, value);
        return key;
    }

    public float getTime() {
        return time;
    }

    public void setTime(float time) {
        this.time = Math.max(0, time);
    }

    public Eases getEase() {
        return ease;
    }

    public void setEase(Eases ease) {
        this.ease = ease == null ? Eases.LINEAR : ease;
    }

    @Nullable
    public Tag getRawValue() {
        return rawValue;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public <T> T getValue(Property<T> property) {
        if (!decoded) {
            decoded = true;
            value = rawValue == null ? null : property.codec
                    .parse(Platform.getFrozenRegistry().createSerializationContext(NbtOps.INSTANCE), rawValue)
                    .result().orElse(null);
        }
        return (T) value;
    }

    public <T> void setValue(Property<T> property, @Nullable T newValue) {
        this.value = newValue;
        this.decoded = true;
        this.rawValue = newValue == null ? null : property.codec
                .encodeStart(Platform.getFrozenRegistry().createSerializationContext(NbtOps.INSTANCE), newValue)
                .result().orElse(null);
    }

    public Keyframe copy() {
        return new Keyframe(time, rawValue == null ? null : rawValue.copy(), ease);
    }

    public CompoundTag serialize() {
        var tag = new CompoundTag();
        tag.putFloat("time", time);
        if (ease != Eases.LINEAR) tag.putString("ease", ease.name());
        if (rawValue != null) tag.put("value", rawValue.copy());
        return tag;
    }

    public static Keyframe deserialize(CompoundTag tag) {
        Eases ease = Eases.LINEAR;
        if (tag.contains("ease")) {
            try {
                ease = Eases.valueOf(tag.getString("ease"));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return new Keyframe(tag.getFloat("time"), tag.contains("value") ? tag.get("value").copy() : null, ease);
    }
}

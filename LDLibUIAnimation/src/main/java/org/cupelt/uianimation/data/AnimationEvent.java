package org.cupelt.uianimation.data;

import net.minecraft.nbt.CompoundTag;

/**
 * A named marker on the timeline, like Unity's Animation Event. When playback crosses its time the
 * animator fires its event listeners with this name, so code can react (play a sound, swap a page...).
 */
public final class AnimationEvent {
    private float time;
    private String name;

    public AnimationEvent(float time, String name) {
        this.time = time;
        this.name = name;
    }

    public float getTime() {
        return time;
    }

    public void setTime(float time) {
        this.time = Math.max(0, time);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public AnimationEvent copy() {
        return new AnimationEvent(time, name);
    }

    public CompoundTag serialize() {
        var tag = new CompoundTag();
        tag.putFloat("time", time);
        tag.putString("name", name);
        return tag;
    }

    public static AnimationEvent deserialize(CompoundTag tag) {
        return new AnimationEvent(tag.getFloat("time"), tag.getString("name"));
    }
}

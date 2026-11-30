package org.cupelt.uianimation.runtime;

import com.lowdragmc.lowdraglib2.configurator.ui.BooleanConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.SelectorConfigurator;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleSlot;
import com.lowdragmc.lowdraglib2.math.interpolate.Eases;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.syncdata.ISubscription;
import com.lowdragmc.lowdraglib2.utils.animation.Animation;
import com.lowdragmc.lowdraglib2.utils.animation.AnimationRuntime;
import com.lowdragmc.lowdraglib2.utils.animation.IFrameValueHandler;
import com.lowdragmc.lowdraglib2.utils.animation.KFExecutor;
import com.lowdragmc.lowdraglib2.utils.animation.KeyFrameAnimation;
import com.lowdragmc.lowdraglib2.utils.animation.KeyFrames;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.fml.loading.FMLEnvironment;
import org.cupelt.uianimation.data.AnimationClip;
import org.cupelt.uianimation.data.AnimationEvent;
import org.cupelt.uianimation.data.AnimationTrack;
import org.cupelt.uianimation.data.ElementPath;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Unity-style Animator for LDLib2 UIs.
 *
 * <p>Drop it into a UI (Editor: hierarchy → add → animation → ui-animator). It animates its
 * <b>parent</b> and the parent's descendants. Clips are authored in the Animation window (select the
 * animator and press "Open Animation Window" in the inspector) and saved inside the {@code .ui.nbt}.
 *
 * <pre>{@code
 * UIAnimator animator = UIAnimator.find(root);       // or select by id
 * animator.play("open", () -> System.out.println("done"));
 * animator.onEvent((name, clip) -> { if (name.equals("sfx")) playSound(); });
 * }</pre>
 */
@LDLRegister(name = "ui-animator", group = "animation", registry = "ldlib2:ui_element")
public class UIAnimator extends UIElement {
    private static final Predicate<StyleSlot<?>> ANIMATOR_SLOT = slot -> slot.origin() == StyleOrigin.ANIMATION
            && slot.specificity() == 999 && slot.sourceOrder() == 0;
    private static final float CLOCK_DURATION = 1_000_000f;

    // persisted
    private final List<AnimationClip> clips = new ArrayList<>();
    private String defaultClip = "";
    private boolean playOnStart = true;

    // runtime
    @Nullable
    private AnimationClip currentClip;
    private float playbackTime;
    private float lastSampledTime = -1;
    private boolean playing;
    private boolean paused;
    private float globalSpeed = 1f;
    @Nullable
    private ISubscription clock;
    private float lastAppTime = Float.NaN;
    private boolean firstFrameChecked;
    private boolean suppressAutoPlay;
    @Nullable
    private Runnable onceFinished;
    private final List<BiConsumer<String, AnimationClip>> eventListeners = new ArrayList<>();
    private final List<Consumer<AnimationClip>> finishListeners = new ArrayList<>();
    /** Elements / properties this animator wrote to, so it can hand them back. */
    private final Map<UIElement, Set<Property<?>>> touched = new WeakHashMap<>();

    public UIAnimator() {
        // an invisible helper node: never takes space in the layout
        layout(layout -> {
            layout.positionType(TaffyPosition.ABSOLUTE);
            layout.width(0);
            layout.height(0);
        });
        moveInlineAsDefault();
        addEventListener(UIEvents.MUI_CHANGED, e -> onModularUIChanged());
    }

    // region lookup

    /** Finds the first animator in {@code root}'s subtree (root included). */
    @Nullable
    public static UIAnimator find(UIElement root) {
        if (root instanceof UIAnimator animator) return animator;
        for (var child : root.getChildren()) {
            var found = find(child);
            if (found != null) return found;
        }
        return null;
    }

    /** Collects every animator in {@code root}'s subtree. */
    public static List<UIAnimator> findAll(UIElement root) {
        var result = new ArrayList<UIAnimator>();
        collect(root, result);
        return result;
    }

    private static void collect(UIElement element, List<UIAnimator> out) {
        if (element instanceof UIAnimator animator) out.add(animator);
        for (var child : element.getChildren()) collect(child, out);
    }

    /** The element bindings are relative to: the animator's parent (or itself when detached). */
    public UIElement getAnimationRoot() {
        var parent = getParent();
        return parent == null ? this : parent;
    }

    @Nullable
    public UIElement resolve(String path) {
        return ElementPath.resolve(getAnimationRoot(), path);
    }

    // endregion

    // region clips

    public List<AnimationClip> getClips() {
        return clips;
    }

    @Nullable
    public AnimationClip getClip(String name) {
        for (var clip : clips) {
            if (clip.getName().equals(name)) return clip;
        }
        return null;
    }

    public AnimationClip addClip(String name) {
        var unique = name;
        var i = 1;
        while (getClip(unique) != null) unique = name + "_" + i++;
        var clip = new AnimationClip(unique);
        clips.add(clip);
        if (defaultClip.isEmpty()) defaultClip = unique;
        return clip;
    }

    public void removeClip(AnimationClip clip) {
        if (currentClip == clip) stop();
        clips.remove(clip);
        if (clip.getName().equals(defaultClip)) {
            defaultClip = clips.isEmpty() ? "" : clips.getFirst().getName();
        }
    }

    public String getDefaultClip() {
        return defaultClip;
    }

    public void setDefaultClip(String defaultClip) {
        this.defaultClip = defaultClip == null ? "" : defaultClip;
    }

    public boolean isPlayOnStart() {
        return playOnStart;
    }

    public void setPlayOnStart(boolean playOnStart) {
        this.playOnStart = playOnStart;
    }

    // endregion

    // region playback API

    public boolean play(String clipName) {
        return play(clipName, null);
    }

    /**
     * Plays a clip from the start. {@code onFinished} runs once when a {@code ONCE} clip reaches its end
     * (looping clips never finish on their own).
     */
    public boolean play(String clipName, @Nullable Runnable onFinished) {
        var clip = getClip(clipName);
        if (clip == null) return false;
        play(clip, onFinished);
        return true;
    }

    public void play(AnimationClip clip, @Nullable Runnable onFinished) {
        suppressAutoPlay = true;
        currentClip = clip;
        onceFinished = onFinished;
        playbackTime = clip.getSpeed() < 0 ? clip.getLength() : 0;
        lastSampledTime = -1;
        playing = true;
        paused = false;
        sample(clip, clip.wrapTime(playbackTime), true);
        lastSampledTime = clip.wrapTime(playbackTime);
        startClock();
    }

    /** Stops playback and keeps the current pose (like Unity, the last sampled values stay applied). */
    public void stop() {
        playing = false;
        paused = false;
        onceFinished = null;
        stopClock();
    }

    /** Stops playback and gives every animated property back to its stylesheet / inline value. */
    public void stopAndReset() {
        stop();
        resetPose();
    }

    public void pause() {
        if (playing) paused = true;
    }

    public void resume() {
        if (playing) {
            paused = false;
            lastAppTime = Float.NaN;
        }
    }

    public boolean isPlaying() {
        return playing && !paused;
    }

    public boolean isPaused() {
        return playing && paused;
    }

    @Nullable
    public AnimationClip getCurrentClip() {
        return currentClip;
    }

    /** Current position inside the clip, in seconds. */
    public float getTime() {
        return currentClip == null ? 0 : currentClip.wrapTime(playbackTime);
    }

    public void setTime(float time) {
        playbackTime = time;
        if (currentClip != null) {
            lastSampledTime = currentClip.wrapTime(time);
            sample(currentClip, lastSampledTime, true);
        }
    }

    public float getGlobalSpeed() {
        return globalSpeed;
    }

    public void setGlobalSpeed(float globalSpeed) {
        this.globalSpeed = globalSpeed;
    }

    /** Listens to timeline events ({@link AnimationEvent}) as playback crosses them. */
    public ISubscription onEvent(BiConsumer<String, AnimationClip> listener) {
        eventListeners.add(listener);
        return () -> eventListeners.remove(listener);
    }

    /** Listens to every {@code ONCE} clip reaching its end. */
    public ISubscription onFinished(Consumer<AnimationClip> listener) {
        finishListeners.add(listener);
        return () -> finishListeners.remove(listener);
    }

    // endregion

    // region sampling

    /**
     * Applies the pose of {@code clip} at {@code time} seconds to the bound elements, without changing
     * playback state. The editor uses this for scrubbing.
     *
     * @param resetMissing also releases properties that the clip does not animate any more
     */
    public void sample(AnimationClip clip, float time, boolean resetMissing) {
        var root = getAnimationRoot();
        Set<UIElement> seenElements = resetMissing ? new HashSet<>() : null;
        Map<UIElement, Set<Property<?>>> written = resetMissing ? new WeakHashMap<>() : null;
        for (var track : clip.getTracks()) {
            if (!track.isEnabled()) continue;
            var property = track.getProperty();
            if (property == null) continue;
            var target = ElementPath.resolve(root, track.getPath());
            if (target == null) continue;
            if (applyTrack(target, property, track, time) && written != null) {
                written.computeIfAbsent(target, k -> new HashSet<>()).add(property);
                seenElements.add(target);
            }
        }
        if (written != null) {
            for (var entry : List.copyOf(touched.entrySet())) {
                var keep = written.getOrDefault(entry.getKey(), Set.of());
                for (var property : List.copyOf(entry.getValue())) {
                    if (!keep.contains(property)) {
                        entry.getKey().getStyleBag().removeCandidates(property, ANIMATOR_SLOT);
                        entry.getValue().remove(property);
                    }
                }
            }
        }
    }

    private <T> boolean applyTrack(UIElement target, Property<T> property, AnimationTrack track, float time) {
        var value = track.evaluate(property, time);
        if (value == null) return false;
        target.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION, property, value);
        touched.computeIfAbsent(target, k -> new HashSet<>()).add(property);
        return true;
    }

    /** Removes every value this animator applied. */
    public void resetPose() {
        for (var entry : List.copyOf(touched.entrySet())) {
            for (var property : entry.getValue()) {
                entry.getKey().getStyleBag().removeCandidates(property, ANIMATOR_SLOT);
            }
        }
        touched.clear();
    }

    // endregion

    // region clock

    private void onModularUIChanged() {
        if (getModularUI() == null) {
            stopClock();
            return;
        }
        if (playing) {
            startClock();
        } else if (playOnStart && !suppressAutoPlay && FMLEnvironment.dist.isClient()) {
            var clip = getClip(defaultClip);
            if (clip == null && !clips.isEmpty()) clip = clips.getFirst();
            if (clip != null) {
                firstFrameChecked = false;
                play(clip, null);
                // autoplay never counts as a user call: a later re-host may autoplay again
                suppressAutoPlay = false;
            }
        }
    }

    private void startClock() {
        stopClock();
        var mui = getModularUI();
        if (mui == null) return;
        lastAppTime = Float.NaN;
        var keyFrames = KeyFrames.<Float>of((from, to, f) -> from + (to - from) * f, 0f, 1f);
        var executor = new KFExecutor<>(keyFrames, new IFrameValueHandler<Float>() {
            @Override
            public void accept(AnimationRuntime runtime, Float ignored) {
                var current = getModularUI();
                if (current != null) tick(current.getAnimationEngine().getAppTime());
            }

            @Override
            public void onFinished(AnimationRuntime runtime) {
                // the clock ran its (very long) course: chain a new one while still playing
                if (playing && clock != null) {
                    clock = null;
                    startClock();
                }
            }

            @Override
            public Object owner() {
                return UIAnimator.this;
            }
        });
        clock = mui.getAnimationEngine().play(new KeyFrameAnimation(new KFExecutor<?>[]{executor},
                new Animation(CLOCK_DURATION, 0, Eases.LINEAR)));
    }

    private void stopClock() {
        if (clock != null) {
            var c = clock;
            clock = null;
            c.unsubscribe();
        }
    }

    private void tick(float appTime) {
        if (!firstFrameChecked) {
            firstFrameChecked = true;
            if (!suppressAutoPlay && FMLEnvironment.dist.isClient() && isEditorPreview()) {
                // autoplay inside the editor's design preview would fight with the timeline
                stop();
                resetPose();
                return;
            }
        }
        var clip = currentClip;
        if (clip == null || !playing) {
            stopClock();
            return;
        }
        if (Float.isNaN(lastAppTime) || paused) {
            lastAppTime = appTime;
            return;
        }
        var dt = Math.max(0, appTime - lastAppTime);
        lastAppTime = appTime;
        var previous = clip.wrapTime(playbackTime);
        playbackTime += dt * clip.getSpeed() * globalSpeed;

        var finished = clip.getWrapMode() == AnimationClip.WrapMode.ONCE
                && (clip.getSpeed() * globalSpeed >= 0 ? playbackTime >= clip.getLength() : playbackTime <= 0);
        var now = clip.wrapTime(playbackTime);
        sample(clip, now, false);
        fireEvents(clip, previous, now, dt * clip.getSpeed() * globalSpeed);
        lastSampledTime = now;

        if (finished) {
            playing = false;
            stopClock();
            var callback = onceFinished;
            onceFinished = null;
            if (callback != null) callback.run();
            for (var listener : List.copyOf(finishListeners)) listener.accept(clip);
        }
    }

    private void fireEvents(AnimationClip clip, float from, float to, float delta) {
        if (clip.getEvents().isEmpty() || eventListeners.isEmpty() || delta == 0) return;
        var forward = delta > 0;
        // wrapped around (loop) or bounced (ping-pong): split into two ranges
        if (forward && to < from) {
            fireRange(clip, from, clip.getLength());
            fireRange(clip, -1, to);
        } else if (!forward && to > from) {
            fireRange(clip, -1, from);
            fireRange(clip, to, clip.getLength());
        } else {
            fireRange(clip, Math.min(from, to), Math.max(from, to));
        }
    }

    /** Fires the events in the half-open range (start, end]. */
    private void fireRange(AnimationClip clip, float start, float end) {
        for (var event : clip.getEvents()) {
            var t = event.getTime();
            if (t > start && t <= end) {
                for (var listener : List.copyOf(eventListeners)) listener.accept(event.getName(), clip);
            }
        }
    }

    private boolean isEditorPreview() {
        return org.cupelt.uianimation.editor.EditorBridge.isEditorPreview(getModularUI());
    }

    @Override
    protected void onRemoved() {
        super.onRemoved();
        stopClock();
    }

    // endregion

    // region editor

    @Override
    protected void additionalConfigurators(ConfiguratorGroup father) {
        super.additionalConfigurators(father);
        var group = new ConfiguratorGroup("Animator");
        group.addConfigurators(new BooleanConfigurator("Play On Start", this::isPlayOnStart, this::setPlayOnStart, true, true));
        var names = new ArrayList<String>();
        names.add("");
        clips.forEach(c -> names.add(c.getName()));
        group.addConfigurators(new SelectorConfigurator<>("Default Clip", this::getDefaultClip, this::setDefaultClip,
                "", true, names, s -> s == null || s.isEmpty() ? "<none>" : s));
        if (FMLEnvironment.dist.isClient()) {
            org.cupelt.uianimation.editor.EditorBridge.addOpenWindowButton(this, group);
        }
        father.addConfigurators(group);
    }

    // endregion

    // region serialization

    @Override
    public void beforeDeserialize() {
        super.beforeDeserialize();
        clips.clear();
        defaultClip = "";
        playOnStart = true;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.@NotNull Provider provider) {
        var tag = super.serializeNBT(provider);
        var animation = new CompoundTag();
        var list = new ListTag();
        clips.forEach(c -> list.add(c.serialize()));
        animation.put("clips", list);
        animation.putString("default", defaultClip);
        animation.putBoolean("playOnStart", playOnStart);
        tag.put("animator", animation);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.@NotNull Provider provider, CompoundTag tag) {
        super.deserializeNBT(provider, tag);
        if (tag.contains("animator")) {
            var animation = tag.getCompound("animator");
            clips.clear();
            for (var c : animation.getList("clips", Tag.TAG_COMPOUND)) {
                clips.add(AnimationClip.deserialize((CompoundTag) c));
            }
            defaultClip = animation.getString("default");
            playOnStart = !animation.contains("playOnStart") || animation.getBoolean("playOnStart");
        }
    }

    // endregion
}

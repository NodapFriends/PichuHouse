package org.cupelt.uianimation.editor;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.NumberConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.SelectorConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.StringConfigurator;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.View;
import com.lowdragmc.lowdraglib2.gui.editor.view.UIEditorView;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Inspector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.math.interpolate.Eases;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.cupelt.uianimation.data.AnimationClip;
import org.cupelt.uianimation.data.AnimationEvent;
import org.cupelt.uianimation.data.AnimationTrack;
import org.cupelt.uianimation.data.ElementPath;
import org.cupelt.uianimation.data.Keyframe;
import org.cupelt.uianimation.runtime.UIAnimator;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The "Animation" window: a Unity-like dope sheet for a {@link UIAnimator}.
 *
 * <ul>
 *     <li>toolbar: clip select / add / delete, play-pause-stop, time, length, fps, wrap mode, speed</li>
 *     <li>left column: tracks (element path : property), mute, add key at playhead, delete</li>
 *     <li>timeline: ruler (click/drag to scrub, wheel to zoom, shift+wheel to pan), keyframes
 *     (click select, drag move with frame snapping, double-click add, right-click menu)</li>
 *     <li>right column: inspector for the selected key (time, ease, value with the property's own
 *     editor) or event (time, name)</li>
 * </ul>
 * Every edit is pushed to the UI editor's undo history and marks the tab dirty, so Ctrl+Z / Save work
 * like any other edit. Clips are stored on the animator and saved into the {@code .ui.nbt}.
 */
public class AnimationWindowView extends View {
    public static final String VIEW_NAME = "ui_animation.window";
    private static final Map<UIEditorView, AnimationWindowView> OPENED = new WeakHashMap<>();

    static final float HEADER_WIDTH = 170;
    static final float ROW_HEIGHT = 14;
    static final float RULER_HEIGHT = 16;
    static final float INSPECTOR_WIDTH = 150;
    private static final float KEY_HIT = 4;
    private static final float LANE_INSET = 6;
    private static final float[] TICK_STEPS = {1 / 60f, 1 / 30f, 0.05f, 0.1f, 0.25f, 0.5f, 1, 2, 5, 10, 30, 60};

    private static final int COL_BG = 0xFF1E1E1E;
    private static final int COL_ROW = 0xFF262626;
    private static final int COL_ROW_ALT = 0xFF2B2B2B;
    private static final int COL_OUTSIDE = 0x80000000;
    private static final int COL_TICK = 0xFF555555;
    private static final int COL_TICK_MAJOR = 0xFF888888;
    private static final int COL_TEXT = 0xFFCCCCCC;
    private static final int COL_KEY = 0xFFB0B0B0;
    private static final int COL_KEY_SELECTED = 0xFF4FA3FF;
    private static final int COL_EVENT = 0xFFE8C34A;
    private static final int COL_PLAYHEAD = 0xFFFF4040;

    // binding
    private final Editor editor;
    private UIEditorView editorView;
    private UIAnimator animator;

    // state
    @Nullable
    private String clipName;
    private float time;
    private boolean previewPlaying;
    private long lastFrameNanos;
    private float viewStart = 0;
    private float viewDuration = 1.2f;
    @Nullable
    private Object selection; // Keyframe or AnimationEvent
    @Nullable
    private AnimationTrack selectionTrack;
    @Nullable
    private CompoundTag dragSnapshot;
    private String newTrackProperty = "opacity";

    // ui
    private final UIElement toolbar = new UIElement();
    private final UIElement trackToolbar = new UIElement();
    private final ScrollerView rows = new ScrollerView();
    private final Inspector inspector = new Inspector();
    private final TextElement timeLabel = new TextElement();
    private final Button playButton = new Button();
    // handles for the dev UI scenario
    @Nullable
    Button addClipButton;
    @Nullable
    Button addTrackButton;
    @Nullable
    UIElement rulerLane;
    @Nullable
    UIElement eventLane;
    final List<UIElement> trackLanes = new ArrayList<>();

    // region open

    public static void open(Editor editor, UIEditorView editorView, UIAnimator animator) {
        var existing = OPENED.get(editorView);
        if (existing != null && existing.getEditor() != null) {
            existing.bind(animator);
            var container = existing.getViewContainer();
            if (container != null) container.selectView(existing);
            return;
        }
        var view = new AnimationWindowView(editor, editorView, animator);
        OPENED.put(editorView, view);
        editor.placeView(view, () -> editor.bottomWindow.getLeftTop());
        var container = view.getViewContainer();
        if (container != null) container.selectView(view);
    }

    public AnimationWindowView(Editor editor, UIEditorView editorView, UIAnimator animator) {
        super(VIEW_NAME, Icons.PLAY_PAUSE);
        this.editor = editor;
        this.editorView = editorView;
        this.animator = animator;
        setCanRemove(true);
        setFloatable(false);
        setDynamicName(() -> Component.translatable(VIEW_NAME).append(" - ").append(animatorLabel()));

        layout(layout -> {
            layout.widthPercent(100);
            layout.heightPercent(100);
            layout.flexDirection(FlexDirection.COLUMN);
        });

        toolbar.layout(layout -> {
            layout.widthPercent(100);
            layout.height(16);
            layout.flexDirection(FlexDirection.ROW);
            layout.alignItems(AlignItems.CENTER);
            layout.paddingAll(1);
        }).style(style -> style.backgroundTexture(Sprites.RECT_SOLID));

        trackToolbar.layout(layout -> {
            layout.widthPercent(100);
            layout.height(16);
            layout.flexDirection(FlexDirection.ROW);
            layout.alignItems(AlignItems.CENTER);
            layout.paddingAll(1);
        });

        var body = new UIElement().layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
            layout.flexDirection(FlexDirection.ROW);
        });
        rows.layout(layout -> {
            layout.flex(1);
            layout.heightPercent(100);
        });
        var inspectorScroll = new ScrollerView();
        inspectorScroll.layout(layout -> {
            layout.width(INSPECTOR_WIDTH);
            layout.heightPercent(100);
        });
        inspectorScroll.addScrollViewChild(inspector);
        inspector.layout(layout -> layout.widthPercent(100));
        body.addChildren(rows, inspectorScroll);

        addChildren(toolbar, trackToolbar, body);

        // Ctrl+Z / Ctrl+Y while this window has focus go to the UI editor tab's history
        addEventListener(UIEvents.VALIDATE_COMMAND, e -> {
            if ((CommandEvents.UNDO.equals(e.command) && editorView.historyStack.getUndoStack().size() > 1)
                    || (CommandEvents.REDO.equals(e.command) && !editorView.historyStack.getRedoStack().isEmpty())) {
                e.stopPropagation();
            }
        });
        addEventListener(UIEvents.EXECUTE_COMMAND, e -> {
            if (CommandEvents.UNDO.equals(e.command) && editorView.historyStack.getUndoStack().size() > 1) {
                e.stopPropagation();
                editorView.historyStack.undo();
            } else if (CommandEvents.REDO.equals(e.command) && !editorView.historyStack.getRedoStack().isEmpty()) {
                e.stopPropagation();
                editorView.historyStack.redo();
            }
        });
        rebuild();
    }

    private String animatorLabel() {
        var id = animator.getId();
        return id == null || id.isEmpty() ? "ui-animator" : id;
    }

    public void bind(UIAnimator newAnimator) {
        if (newAnimator == animator) return;
        animator.resetPose();
        animator = newAnimator;
        clipName = null;
        selection = null;
        selectionTrack = null;
        previewPlaying = false;
        rebuild();
    }

    // endregion

    // region model helpers

    @Nullable
    private AnimationClip clip() {
        if (clipName != null) {
            var clip = animator.getClip(clipName);
            if (clip != null) return clip;
        }
        if (animator.getClips().isEmpty()) return null;
        var clip = animator.getClip(animator.getDefaultClip());
        if (clip == null) clip = animator.getClips().getFirst();
        clipName = clip.getName();
        return clip;
    }

    /** Applies a change as one undoable step in the UI editor's history. */
    private void edit(String name, Runnable change) {
        edit(name, null, change);
    }

    /**
     * @param mergeSource consecutive edits with the same name and an equal source collapse into one undo
     *                    step (typing into a field), {@code null} never merges
     */
    private void edit(String name, @Nullable Object mergeSource, Runnable change) {
        var before = animator.snapshotOwnState();
        change.run();
        commit(name, before, mergeSource);
    }

    private void commit(String name, CompoundTag before) {
        commit(name, before, null);
    }

    private void commit(String name, CompoundTag before, @Nullable Object mergeSource) {
        var after = animator.snapshotOwnState();
        if (after.equals(before)) {
            refreshPreview();
            return;
        }
        var target = animator;
        editorView.historyStack.pushHistory(Component.literal("Animation: " + name), EditAction.of(() -> {
            target.restoreOwnState(after);
            onRestored();
        }, () -> {
            target.restoreOwnState(before);
            onRestored();
        }), mergeSource == null ? null : List.of(name, mergeSource), false);
        editorView.markAsDirty();
        refreshPreview();
    }

    /** After undo/redo the animator holds fresh clip objects: drop references and rebuild. */
    private void onRestored() {
        selection = null;
        selectionTrack = null;
        rebuild();
        refreshPreview();
    }

    private void refreshPreview() {
        var clip = clip();
        if (clip == null) {
            animator.resetPose();
        } else {
            time = Math.max(0, Math.min(time, clip.getLength()));
            animator.sample(clip, time, true);
        }
        timeLabel.setText(formatTime(clip, time));
    }

    private static String formatTime(@Nullable AnimationClip clip, float t) {
        var frame = clip == null ? 0 : Math.round(t * clip.getSampleRate());
        return String.format(Locale.ROOT, "%.2fs  [%d]", t, frame);
    }

    private float snap(AnimationClip clip, float t) {
        return Math.max(0, clip.snap(t));
    }

    // endregion

    // region build

    private void rebuild() {
        buildToolbar();
        buildTrackToolbar();
        buildRows();
        inspectSelection();
        refreshPreview();
    }

    private static Button iconButton(String text, String tooltip, Runnable onClick) {
        var button = new Button();
        button.setText(text, false);
        button.setOnClick(e -> onClick.run());
        button.layout(layout -> {
            layout.height(14);
            layout.paddingHorizontal(3);
        });
        button.style(style -> style.tooltips(tooltip));
        return button;
    }

    private static TextElement label(String text) {
        var label = new TextElement();
        label.setText(text, false);
        label.textStyle(textStyle -> textStyle.adaptiveWidth(true)
                .textAlignVertical(Vertical.CENTER)
                .textAlignHorizontal(Horizontal.LEFT));
        label.layout(layout -> {
            layout.heightPercent(100);
            layout.paddingHorizontal(3);
        });
        return label;
    }

    private static TextField numberField(float value, float min, float max, java.util.function.Consumer<Float> onChange) {
        var field = new TextField();
        field.setNumbersOnlyFloat(min, max);
        field.setValue(trim(value), false);
        field.setTextResponder(text -> {
            try {
                onChange.accept(Float.parseFloat(text));
            } catch (NumberFormatException ignored) {
            }
        });
        field.layout(layout -> {
            layout.width(34);
            layout.height(14);
        });
        return field;
    }

    /** Selector providers are also asked to render "nothing selected yet", i.e. null. */
    private static Component literal(@Nullable String text) {
        return Component.literal(text == null ? "" : text);
    }

    private static String trim(float value) {
        if (value == (int) value) return Integer.toString((int) value);
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "");
    }

    private void buildToolbar() {
        toolbar.clearAllChildren();
        var clip = clip();

        var names = new ArrayList<String>();
        animator.getClips().forEach(c -> names.add(c.getName()));
        var clipSelector = new Selector<String>();
        clipSelector.setCandidateUIProvider(UIElementProvider.text(AnimationWindowView::literal));
        clipSelector.setCandidates(names);
        if (clip != null) clipSelector.setSelected(clip.getName(), false);
        clipSelector.setOnValueChanged(name -> {
            clipName = name;
            selection = null;
            selectionTrack = null;
            previewPlaying = false;
            time = 0;
            rebuild();
        });
        clipSelector.layout(layout -> layout.width(80));

        addClipButton = iconButton("+", "ui_animation.add_clip", () -> edit("add clip", () -> {
            var created = animator.addClip("clip");
            clipName = created.getName();
            time = 0;
        }), true);
        toolbar.addChildren(clipSelector, addClipButton);
        if (clip != null) {
            toolbar.addChildren(
                    iconButton("-", "ui_animation.remove_clip", () -> edit("remove clip", () -> {
                        animator.removeClip(clip);
                        clipName = null;
                        selection = null;
                        selectionTrack = null;
                    }), true),
                    iconButton("|<", "ui_animation.to_start", () -> {
                        previewPlaying = false;
                        time = 0;
                        refreshPreview();
                    }),
                    playButton,
                    iconButton(">|", "ui_animation.to_end", () -> {
                        previewPlaying = false;
                        time = clip.getLength();
                        refreshPreview();
                    }),
                    timeLabel,
                    label("len"),
                    numberField(clip.getLength(), 0.01f, 3600, v -> edit("clip length", clip, () -> clip.setLength(v))),
                    label("fps"),
                    numberField(clip.getSampleRate(), 1, 240, v -> edit("sample rate", clip, () -> clip.setSampleRate(Math.round(v)))),
                    label("speed"),
                    numberField(clip.getSpeed(), -100, 100, v -> edit("clip speed", clip, () -> clip.setSpeed(v))),
                    wrapSelector(clip),
                    iconButton("ren", "ui_animation.rename_clip", () -> inspectClip(clip))
            );
            playButton.setText(previewPlaying ? "||" : ">", false);
            playButton.setOnClick(e -> togglePlay());
            playButton.layout(layout -> {
                layout.height(14);
                layout.paddingHorizontal(3);
            });
            timeLabel.textStyle(textStyle -> textStyle.adaptiveWidth(true).textAlignVertical(Vertical.CENTER));
            timeLabel.layout(layout -> {
                layout.heightPercent(100);
                layout.paddingHorizontal(4);
            });
        } else {
            toolbar.addChild(label("No clip yet: press + to create one"));
        }
    }

    private Button iconButton(String text, String tooltip, Runnable onClick, boolean structural) {
        return iconButton(text, tooltip, () -> {
            onClick.run();
            if (structural) rebuild();
        });
    }

    private Selector<AnimationClip.WrapMode> wrapSelector(AnimationClip clip) {
        var selector = new Selector<AnimationClip.WrapMode>();
        selector.setCandidateUIProvider(UIElementProvider.text(mode -> literal(mode == null ? null : mode.name().toLowerCase(Locale.ROOT))));
        selector.setCandidates(Arrays.asList(AnimationClip.WrapMode.values()));
        selector.setSelected(clip.getWrapMode(), false);
        selector.setOnValueChanged(mode -> edit("wrap mode", () -> clip.setWrapMode(mode)));
        selector.layout(layout -> layout.width(56));
        return selector;
    }

    private void buildTrackToolbar() {
        trackToolbar.clearAllChildren();
        var clip = clip();
        if (clip == null) return;
        var properties = new ArrayList<String>();
        for (var property : PropertyRegistry.all()) properties.add(property.name);
        properties.sort(String::compareTo);
        var propertySelector = new Selector<String>();
        propertySelector.setCandidateUIProvider(UIElementProvider.text(AnimationWindowView::literal));
        propertySelector.setCandidates(properties);
        propertySelector.setSelected(newTrackProperty, false);
        propertySelector.setOnValueChanged(name -> newTrackProperty = name);
        propertySelector.layout(layout -> layout.width(110));

        trackToolbar.addChildren(
                label("property"),
                propertySelector,
                addTrackButton = iconButton("+ track", "ui_animation.add_track", this::addTrackForSelection),
                iconButton("+ event", "ui_animation.add_event", () -> {
                    var t = snap(clip, time);
                    edit("add event", () -> {
                        var event = new AnimationEvent(t, "event");
                        clip.getEvents().add(event);
                        clip.sortEvents();
                        selection = event;
                        selectionTrack = null;
                    });
                    inspectSelection();
                })
        );
    }

    private void addTrackForSelection() {
        var clip = clip();
        if (clip == null) return;
        var selected = editorView.hierarchy.getSelectedOne().orElse(null);
        var root = animator.getAnimationRoot();
        if (selected == null || selected == animator) selected = root;
        var path = ElementPath.of(root, selected);
        if (path == null) {
            timeLabel.setText("select an element under the animator's parent", false);
            return;
        }
        var property = PropertyRegistry.byName(newTrackProperty);
        if (property == null) return;
        for (var track : clip.getTracks()) {
            if (track.getPath().equals(path) && track.getPropertyName().equals(property.name)) {
                return;
            }
        }
        var target = selected;
        edit("add track", () -> {
            var track = new AnimationTrack(path, property.name);
            addKeyFromElement(track, property, target, 0);
            clip.getTracks().add(track);
        });
        rebuild();
    }

    private <T> void addKeyFromElement(AnimationTrack track, Property<T> property, UIElement target, float t) {
        T value = track.getKeyframes().isEmpty() ? null : track.evaluate(property, t);
        if (value == null) {
            // the value without this animator's own override
            animator.resetPose();
            value = target.getStyleBag().getComputed(property);
            if (value == null) value = property.initialValue;
        }
        track.putKey(Keyframe.of(property, t, value, Eases.LINEAR));
    }

    private void buildRows() {
        rows.clearAllScrollViewChildren();
        trackLanes.clear();
        rulerLane = null;
        eventLane = null;
        var clip = clip();
        if (clip == null) return;
        rulerLane = new RulerLane();
        rows.addScrollViewChild(row(new TextElement(), rulerLane));
        for (var track : clip.getTracks()) {
            var lane = new TrackLane(track);
            trackLanes.add(lane);
            rows.addScrollViewChild(row(trackHeader(clip, track), lane));
        }
        // a plain container: a bare label is adaptive-width and would ignore the fixed header column
        var eventsHeader = new UIElement().addChild(label("Events"));
        eventLane = new EventLane();
        rows.addScrollViewChild(row(eventsHeader, eventLane));
    }

    // region test accessors
    UIAnimator getAnimator() {
        return animator;
    }

    @Nullable
    AnimationClip currentClip() {
        return clip();
    }

    float getTime() {
        return time;
    }

    @Nullable
    Object getSelection() {
        return selection;
    }

    /** World position of time {@code t} on a lane, at the lane's vertical centre. */
    float[] lanePoint(UIElement lane, float t) {
        var world = lane.getWorldMouse(timeToX(lane, t), lane.getPositionY() + lane.getSizeHeight() / 2f);
        return new float[]{world.x, world.y};
    }
    // endregion

    private UIElement row(UIElement header, UIElement lane) {
        var row = new UIElement().layout(layout -> {
            layout.widthPercent(100);
            layout.height(lane instanceof RulerLane ? RULER_HEIGHT : ROW_HEIGHT);
            layout.flexDirection(FlexDirection.ROW);
        });
        header.layout(layout -> {
            layout.width(HEADER_WIDTH);
            layout.heightPercent(100);
        });
        header.setOverflowVisible(false);
        lane.layout(layout -> {
            layout.flex(1);
            layout.heightPercent(100);
        });
        return row.addChildren(header, lane);
    }

    private UIElement trackHeader(AnimationClip clip, AnimationTrack track) {
        var header = new UIElement().layout(layout -> {
            layout.flexDirection(FlexDirection.ROW);
            layout.alignItems(AlignItems.CENTER);
        });
        var resolved = animator.resolve(track.getPath()) != null && track.getProperty() != null;
        var name = label((resolved ? "" : "(missing) ") + track.getDisplayName());
        name.layout(layout -> layout.flex(1));
        name.textStyle(textStyle -> textStyle.adaptiveWidth(false).textColor(track.isEnabled() ? COL_TEXT : 0xFF707070));
        name.addEventListener(UIEvents.MOUSE_DOWN, e -> {
            var target = animator.resolve(track.getPath());
            if (target != null) editorView.focusElement(target);
        });
        header.addChildren(
                name,
                iconButton(track.isEnabled() ? "on" : "off", "ui_animation.mute_track",
                        () -> edit("mute track", () -> track.setEnabled(!track.isEnabled())), true),
                iconButton("+k", "ui_animation.add_key", () -> addKeyAtPlayhead(clip, track)),
                iconButton("x", "ui_animation.remove_track", () -> edit("remove track", () -> {
                    clip.getTracks().remove(track);
                    if (selectionTrack == track) {
                        selection = null;
                        selectionTrack = null;
                    }
                }), true)
        );
        return header;
    }

    private void addKeyAtPlayhead(AnimationClip clip, AnimationTrack track) {
        var property = track.getProperty();
        var target = animator.resolve(track.getPath());
        if (property == null || target == null) return;
        var t = snap(clip, time);
        edit("add key", () -> {
            addKeyFromElement(track, property, target, t);
            selection = track.findKey(t, 1e-4f);
            selectionTrack = track;
        });
        inspectSelection();
    }

    // endregion

    // region inspector

    private void inspectSelection() {
        var clip = clip();
        if (clip != null && selection instanceof Keyframe key && selectionTrack != null && clip.getTracks().contains(selectionTrack)
                && selectionTrack.getKeyframes().contains(key)) {
            inspectKey(clip, selectionTrack, key);
        } else if (clip != null && selection instanceof AnimationEvent event && clip.getEvents().contains(event)) {
            inspectEvent(clip, event);
        } else {
            selection = null;
            selectionTrack = null;
            inspector.clear();
        }
    }

    private void inspect(java.util.function.Consumer<ConfiguratorGroup> builder) {
        inspector.inspect(new IConfigurable() {
            @Override
            public void buildConfigurator(ConfiguratorGroup father) {
                builder.accept(father);
            }
        }, null, null, null);
    }

    private void inspectClip(AnimationClip clip) {
        selection = null;
        selectionTrack = null;
        inspect(father -> {
            var group = new ConfiguratorGroup("Clip", false);
            group.addConfigurators(new StringConfigurator("name", clip::getName, name -> {
                if (name.isBlank() || animator.getClip(name) != null) return;
                var wasDefault = clip.getName().equals(animator.getDefaultClip());
                edit("rename clip", () -> {
                    clip.setName(name);
                    if (wasDefault) animator.setDefaultClip(name);
                });
                clipName = name;
                buildToolbar();
            }, clip.getName(), true));
            father.addConfigurators(group);
        });
    }

    private void inspectKey(AnimationClip clip, AnimationTrack track, Keyframe key) {
        inspect(father -> {
            var group = new ConfiguratorGroup("Keyframe", false);
            group.addConfigurators(new NumberConfigurator("time", key::getTime, v -> edit("key time", key, () -> {
                key.setTime(snap(clip, v.floatValue()));
                track.sortKeys();
            }), 0f, true).setRange(0, 3600).setWheel(1f / clip.getSampleRate()));
            group.addConfigurators(new SelectorConfigurator<>("ease (to next)", key::getEase,
                    ease -> edit("key ease", () -> key.setEase(ease)), Eases.LINEAR, true,
                    Arrays.asList(Eases.values()), ease -> ease == null ? "" : ease.name().toLowerCase(Locale.ROOT)));
            var property = track.getProperty();
            if (property != null) addValueConfigurator(group, property, key);
            father.addConfigurators(group);
        });
    }

    private <T> void addValueConfigurator(ConfiguratorGroup group, Property<T> property, Keyframe key) {
        var defaultValue = property.initialValue;
        group.addConfigurators(property.createConfigurator(() -> {
            T value = key.getValue(property);
            return value == null ? defaultValue : value;
        }, value -> edit("key value", key, () -> key.setValue(property, value)), defaultValue));
    }

    private void inspectEvent(AnimationClip clip, AnimationEvent event) {
        inspect(father -> {
            var group = new ConfiguratorGroup("Event", false);
            group.addConfigurators(new NumberConfigurator("time", event::getTime, v -> edit("event time", event, () -> {
                event.setTime(snap(clip, v.floatValue()));
                clip.sortEvents();
            }), 0f, true).setRange(0, 3600).setWheel(1f / clip.getSampleRate()));
            group.addConfigurators(new StringConfigurator("name", event::getName,
                    name -> edit("event name", event, () -> event.setName(name)), "event", true));
            father.addConfigurators(group);
        });
    }

    // endregion

    // region playback

    private void togglePlay() {
        var clip = clip();
        if (clip == null) return;
        previewPlaying = !previewPlaying;
        if (previewPlaying && clip.getWrapMode() == AnimationClip.WrapMode.ONCE && time >= clip.getLength()) {
            time = 0;
        }
        lastFrameNanos = System.nanoTime();
        playButton.setText(previewPlaying ? "||" : ">", false);
    }

    private float playTime;

    @Override
    public void drawBackgroundAdditional(GUIContext guiContext) {
        super.drawBackgroundAdditional(guiContext);
        if (!validateBinding()) return;
        var clip = clip();
        if (previewPlaying && clip != null) {
            var now = System.nanoTime();
            var dt = (now - lastFrameNanos) / 1_000_000_000f;
            lastFrameNanos = now;
            if (clip.getWrapMode() == AnimationClip.WrapMode.ONCE) {
                time += dt * Math.abs(clip.getSpeed());
                if (time >= clip.getLength()) {
                    time = clip.getLength();
                    previewPlaying = false;
                    playButton.setText(">", false);
                }
                playTime = time;
            } else {
                playTime += dt * clip.getSpeed();
                time = clip.wrapTime(playTime);
            }
            refreshPreview();
        } else {
            playTime = time;
        }
    }

    /** Follows the animator across template reloads, and closes with its editor tab. */
    private boolean validateBinding() {
        if (editorView.getEditor() == null || editorView.getCurrentUI() == null) {
            removeSelf();
            return false;
        }
        var root = editorView.getCurrentUI().rootElement;
        if (EditorBridge.topRoot(animator) != root) {
            var animators = UIAnimator.findAll(root);
            if (animators.isEmpty()) {
                removeSelf();
                return false;
            }
            animator = animators.getFirst();
            selection = null;
            selectionTrack = null;
            rebuild();
        }
        return true;
    }

    @Override
    protected void onRemoved() {
        super.onRemoved();
        animator.resetPose();
        OPENED.remove(editorView, this);
    }

    // endregion

    // region lanes

    private float timeToX(UIElement lane, float t) {
        return lane.getPositionX() + LANE_INSET + (t - viewStart) / viewDuration * laneSpan(lane);
    }

    private float xToTime(UIElement lane, float x) {
        return viewStart + (x - lane.getPositionX() - LANE_INSET) / laneSpan(lane) * viewDuration;
    }

    /** Usable width: a small inset keeps the key on 0s fully visible and clickable. */
    private static float laneSpan(UIElement lane) {
        return Math.max(1, lane.getSizeWidth() - LANE_INSET * 2);
    }

    private void onWheel(UIElement lane, UIEvent event) {
        var mouseX = lane.getLocalMouse(event.x, event.y).x;
        if (Screen.hasShiftDown()) {
            viewStart = Math.max(0, viewStart - Math.signum(event.deltaY) * viewDuration * 0.1f);
        } else {
            var anchor = xToTime(lane, mouseX);
            var factor = event.deltaY > 0 ? 1 / 1.15f : 1.15f;
            viewDuration = Math.max(0.05f, Math.min(3600, viewDuration * factor));
            viewStart = Math.max(0, anchor - (anchor - viewStart) * factor);
        }
        event.stopPropagation();
    }

    private void scrubTo(UIElement lane, float x) {
        var clip = clip();
        if (clip == null) return;
        previewPlaying = false;
        playButton.setText(">", false);
        time = Math.max(0, Math.min(clip.getLength(), snap(clip, xToTime(lane, x))));
        refreshPreview();
    }

    private void drawLaneBackground(GuiGraphics graphics, UIElement lane, int color, @Nullable AnimationClip clip) {
        var x = lane.getPositionX();
        var y = lane.getPositionY();
        var w = lane.getSizeWidth();
        var h = lane.getSizeHeight();
        DrawerHelper.drawSolidRect(graphics, x, y, w, h, color);
        if (clip != null) {
            var endX = timeToX(lane, clip.getLength());
            if (endX < x + w) DrawerHelper.drawSolidRect(graphics, Math.max(x, endX), y, x + w - Math.max(x, endX), h, COL_OUTSIDE);
        }
    }

    private void drawPlayhead(GuiGraphics graphics, UIElement lane) {
        var px = timeToX(lane, time);
        if (px >= lane.getPositionX() && px <= lane.getPositionX() + lane.getSizeWidth()) {
            DrawerHelper.drawSolidRect(graphics, px, lane.getPositionY(), 1, lane.getSizeHeight(), COL_PLAYHEAD);
        }
    }

    private static void drawDiamond(GuiGraphics graphics, float cx, float cy, float r, int color) {
        // stacked horizontal slices approximate a diamond without a custom shader
        for (int i = 0; i <= (int) r; i++) {
            var half = r - i;
            DrawerHelper.drawSolidRect(graphics, cx - half, cy - i, half * 2 + 1, 1, color);
            if (i > 0) DrawerHelper.drawSolidRect(graphics, cx - half, cy + i, half * 2 + 1, 1, color);
        }
    }

    private void clipToLane(GUIContext ctx, UIElement lane) {
        ctx.graphics.flush();
        ctx.enableScissor(lane.getPositionX(), lane.getPositionY(), lane.getSizeWidth(), lane.getSizeHeight());
    }

    private void endClip(GUIContext ctx) {
        ctx.graphics.flush();
        ctx.disableScissor();
    }

    /** Time ruler: draws ticks and labels; click or drag to scrub. */
    private class RulerLane extends UIElement {
        RulerLane() {
            addEventListener(UIEvents.MOUSE_DOWN, e -> {
                if (e.button != 0) return;
                scrubTo(this, getLocalMouse(e.x, e.y).x);
                startDrag(this, null);
                e.stopPropagation();
            });
            addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> scrubTo(this, getLocalMouse(e.x, e.y).x));
            addEventListener(UIEvents.MOUSE_WHEEL, e -> onWheel(this, e));
        }

        @Override
        public void drawBackgroundAdditional(GUIContext ctx) {
            var clip = clip();
            var graphics = ctx.graphics;
            clipToLane(ctx, this);
            drawLaneBackground(graphics, this, COL_BG, clip);
            var pps = laneSpan(this) / viewDuration;
            var step = TICK_STEPS[TICK_STEPS.length - 1];
            for (var candidate : TICK_STEPS) {
                if (candidate * pps >= 40) {
                    step = candidate;
                    break;
                }
            }
            var minor = step / 5;
            var start = (float) Math.floor(viewStart / minor) * minor;
            var y = getPositionY();
            var h = getSizeHeight();
            for (var t = start; t <= viewStart + viewDuration; t += minor) {
                var x = timeToX(this, t);
                var major = Math.abs(t / step - Math.round(t / step)) < 1e-3;
                DrawerHelper.drawSolidRect(graphics, x, y + (major ? 0 : h * 0.6f), 1, major ? h : h * 0.4f, major ? COL_TICK_MAJOR : COL_TICK);
                if (major) {
                    DrawerHelper.drawText(graphics, trim(Math.round(t * 1000) / 1000f), x + 2, y + 1, 0.75f, COL_TEXT);
                }
            }
            if (clip != null) {
                for (var event : clip.getEvents()) {
                    var x = timeToX(this, event.getTime());
                    DrawerHelper.drawSolidRect(graphics, x - 1, y + h - 3, 3, 3, COL_EVENT);
                }
            }
            drawPlayhead(graphics, this);
            endClip(ctx);
        }
    }

    private record KeyDrag(Object item, float originalTime, float grabOffset) {}

    /** Shared mouse logic for track and event lanes. */
    private abstract class ItemLane extends UIElement {
        ItemLane() {
            addEventListener(UIEvents.MOUSE_DOWN, this::onDown);
            addEventListener(UIEvents.DOUBLE_CLICK, e -> {
                if (e.button != 0) return;
                var clip = clip();
                if (clip == null) return;
                var mx = getLocalMouse(e.x, e.y).x;
                if (hit(clip, mx) == null) {
                    createAt(clip, snap(clip, xToTime(this, mx)));
                }
                e.stopPropagation();
            });
            addEventListener(UIEvents.DRAG_SOURCE_UPDATE, e -> {
                var clip = clip();
                if (clip == null || !(e.dragHandler.draggingObject instanceof KeyDrag drag)) return;
                var mx = getLocalMouse(e.x, e.y).x;
                var t = snap(clip, xToTime(this, mx) - drag.grabOffset());
                move(clip, drag.item(), t);
            });
            addEventListener(UIEvents.DRAG_END, e -> {
                if (dragSnapshot != null) {
                    var before = dragSnapshot;
                    dragSnapshot = null;
                    commit("move", before);
                    inspectSelection();
                }
            });
            addEventListener(UIEvents.MOUSE_WHEEL, e -> onWheel(this, e));
        }

        private void onDown(UIEvent e) {
            var clip = clip();
            if (clip == null) return;
            var mx = getLocalMouse(e.x, e.y).x;
            var item = hit(clip, mx);
            if (e.button == 1) {
                if (item != null) openItemMenu(clip, item, e);
                e.stopPropagation();
                return;
            }
            if (e.button != 0) return;
            if (item == null) {
                selection = null;
                selectionTrack = null;
                inspectSelection();
                scrubTo(this, mx);
            } else {
                select(item);
                inspectSelection();
                var itemTime = itemTime(item);
                dragSnapshot = animator.snapshotOwnState();
                startDrag(new KeyDrag(item, itemTime, xToTime(this, mx) - itemTime), null);
            }
            e.stopPropagation();
        }

        private void openItemMenu(AnimationClip clip, Object item, UIEvent e) {
            select(item);
            inspectSelection();
            var menu = TreeBuilder.Menu.start()
                    .leaf(Icons.DELETE, "delete", () -> {
                        edit("delete", () -> remove(clip, item));
                        selection = null;
                        selectionTrack = null;
                        inspectSelection();
                    });
            if (item instanceof Keyframe key) {
                menu.branch("ease", sub -> {
                    for (var ease : Eases.values()) {
                        sub.leaf(ease == key.getEase() ? Icons.CHECK : Icons.ICON, ease.name().toLowerCase(Locale.ROOT),
                                () -> {
                                    edit("key ease", () -> key.setEase(ease));
                                    inspectSelection();
                                });
                    }
                });
            }
            editor.openMenu(this, e.x, e.y, menu);
        }

        @Nullable
        private Object hit(AnimationClip clip, float mx) {
            Object best = null;
            var bestDist = KEY_HIT + 1;
            for (var item : items(clip)) {
                var dist = Math.abs(timeToX(this, itemTime(item)) - mx);
                if (dist < bestDist) {
                    best = item;
                    bestDist = dist;
                }
            }
            return best;
        }

        abstract List<?> items(AnimationClip clip);

        abstract float itemTime(Object item);

        abstract void select(Object item);

        abstract void move(AnimationClip clip, Object item, float t);

        abstract void remove(AnimationClip clip, Object item);

        abstract void createAt(AnimationClip clip, float t);

        abstract int itemColor(Object item);

        int rowColor() {
            return COL_ROW;
        }

        @Override
        public void drawBackgroundAdditional(GUIContext ctx) {
            var clip = clip();
            var graphics = ctx.graphics;
            clipToLane(ctx, this);
            drawLaneBackground(graphics, this, rowColor(), clip);
            if (clip != null) {
                var cy = getPositionY() + getSizeHeight() / 2f;
                for (var item : items(clip)) {
                    var x = timeToX(this, itemTime(item));
                    drawDiamond(graphics, x, cy, 4, selection == item ? COL_KEY_SELECTED : itemColor(item));
                }
            }
            drawPlayhead(graphics, this);
            endClip(ctx);
        }
    }

    private class TrackLane extends ItemLane {
        private final AnimationTrack track;

        TrackLane(AnimationTrack track) {
            this.track = track;
        }

        @Override
        List<?> items(AnimationClip clip) {
            return track.getKeyframes();
        }

        @Override
        float itemTime(Object item) {
            return ((Keyframe) item).getTime();
        }

        @Override
        void select(Object item) {
            selection = item;
            selectionTrack = track;
        }

        @Override
        void move(AnimationClip clip, Object item, float t) {
            var key = (Keyframe) item;
            // never stack two keys on the same frame
            for (var other : track.getKeyframes()) {
                if (other != key && Math.abs(other.getTime() - t) < 1e-4f) return;
            }
            key.setTime(t);
            track.sortKeys();
            refreshPreview();
        }

        @Override
        void remove(AnimationClip clip, Object item) {
            track.getKeyframes().remove(item);
        }

        @Override
        void createAt(AnimationClip clip, float t) {
            var property = track.getProperty();
            var target = animator.resolve(track.getPath());
            if (property == null || target == null) return;
            edit("add key", () -> {
                addKeyFromElement(track, property, target, t);
                selection = track.findKey(t, 1e-4f);
                selectionTrack = track;
            });
            inspectSelection();
        }

        @Override
        int itemColor(Object item) {
            return track.isEnabled() ? COL_KEY : 0xFF606060;
        }

        @Override
        int rowColor() {
            var clip = clip();
            var index = clip == null ? 0 : clip.getTracks().indexOf(track);
            return (index & 1) == 0 ? COL_ROW : COL_ROW_ALT;
        }
    }

    private class EventLane extends ItemLane {
        @Override
        List<?> items(AnimationClip clip) {
            return clip.getEvents();
        }

        @Override
        float itemTime(Object item) {
            return ((AnimationEvent) item).getTime();
        }

        @Override
        void select(Object item) {
            selection = item;
            selectionTrack = null;
        }

        @Override
        void move(AnimationClip clip, Object item, float t) {
            ((AnimationEvent) item).setTime(t);
            clip.sortEvents();
        }

        @Override
        void remove(AnimationClip clip, Object item) {
            clip.getEvents().remove(item);
        }

        @Override
        void createAt(AnimationClip clip, float t) {
            edit("add event", () -> {
                var event = new AnimationEvent(t, "event");
                clip.getEvents().add(event);
                clip.sortEvents();
                selection = event;
                selectionTrack = null;
            });
            inspectSelection();
        }

        @Override
        int itemColor(Object item) {
            return COL_EVENT;
        }
    }

    // endregion
}

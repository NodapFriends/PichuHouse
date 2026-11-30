package org.cupelt.uianimation.editor;

import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.EditorWindow;
import com.lowdragmc.lowdraglib2.gui.editor.UIEditor;
import com.lowdragmc.lowdraglib2.gui.editor.view.UIEditorView;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UITemplate;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import org.cupelt.uianimation.data.AnimationEvent;
import org.cupelt.uianimation.data.Keyframe;
import org.cupelt.uianimation.runtime.UIAnimator;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only end-to-end check of the plugin inside the real LDLib2 UI editor, driven with input events.
 * Run: {@code ./gradlew :LDLibUIAnimation:runUiTest}.
 */
@LDLRegisterClient(name = "ui_animation_window", group = "ui_animation", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class AnimationWindowScenario implements UIScenario {
    private static final String EDITOR = "editor", VIEW = "view", WINDOW = "window", TEMPLATE = "template",
            EVENTS = "events", FINISHED = "finished";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(40).tags("ui_animation").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("ui_editor", AnimationWindowScenario::buildEditor)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .frames(5)
                .step("open the design tab with a box and an animator", ctx -> {
                    var editor = ctx.<Editor>get(EDITOR);
                    var root = new UIElement().setId("doc").layout(l -> {
                        l.width(160);
                        l.height(100);
                    });
                    var box = new UIElement().setId("box").layout(l -> {
                        l.width(40);
                        l.height(40);
                    });
                    box.style(st -> st.backgroundTexture(ColorPattern.PINK.rectTexture()));
                    root.addChildren(box, new UIAnimator().setId("anim"));
                    var view = new UIEditorView().loadTemplate(UITemplate.of(root), t -> ctx.put(TEMPLATE, t));
                    view.setCanRemove(true);
                    editor.placeView(view, () -> editor.centerWindow.getLeftTop());
                    ctx.put(VIEW, view);
                })
                .frames(5)
                .check("the animator survived the template round trip (registered element)", ctx -> animator(ctx) != null)
                .step("press 'Open Animation Window' path", ctx -> EditorBridge.open(animator(ctx), animator(ctx)))
                .frames(5)
                .check("the Animation window is docked in the editor", ctx -> window(ctx) != null)
                .screenshot("01_window_empty")

                .group("create a clip with the + button", g -> g
                        .step("click +", ctx -> clickCenter(ctx, window(ctx).addClipButton))
                        .frames(3)
                        .checkEquals("one clip named 'clip'", List.of("clip"), ctx -> clipNames(ctx))
                        .checkEquals("it becomes the default clip", "clip", ctx -> animator(ctx).getDefaultClip()))

                .group("add an opacity track for the box selected in the hierarchy", g -> g
                        .step("select the box", ctx -> view(ctx).focusElement(box(ctx)))
                        .frames(2)
                        .step("click + track", ctx -> clickCenter(ctx, window(ctx).addTrackButton))
                        .frames(3)
                        .checkEquals("one track bound to box:opacity", "box : opacity",
                                ctx -> window(ctx).currentClip().getTracks().getFirst().getDisplayName())
                        .checkEquals("with a first key at 0 holding the current opacity", 1f,
                                ctx -> firstTrackKeys(ctx).getFirst().getValue(PropertyRegistry.OPACITY)))

                .group("double-click the lane at 1s adds a key, then set its value to 0.2", g -> g
                        .step("double-click at t=1", ctx -> {
                            var w = window(ctx);
                            var p = w.lanePoint(w.trackLanes.getFirst(), 1f);
                            ctx.input().mouseDown(p[0], p[1], 0);
                            ctx.input().mouseUp(p[0], p[1], 0);
                            ctx.input().mouseDown(p[0], p[1], 0);
                            ctx.input().mouseUp(p[0], p[1], 0);
                        })
                        .frames(3)
                        .checkEquals("two keys", 2, ctx -> firstTrackKeys(ctx).size())
                        .checkEquals("the new key sits on frame 60", 1f, ctx -> firstTrackKeys(ctx).getLast().getTime())
                        .check("and is selected for the inspector", ctx -> window(ctx).getSelection() == firstTrackKeys(ctx).getLast())
                        .step("set the value", ctx -> firstTrackKeys(ctx).getLast().setValue(PropertyRegistry.OPACITY, 0.2f)))

                .group("scrubbing on the ruler poses the preview", g -> g
                        .step("click the ruler at 0.5s", ctx -> {
                            var w = window(ctx);
                            var p = w.lanePoint(w.rulerLane, 0.5f);
                            ctx.input().mouseDown(p[0], p[1], 0);
                            ctx.input().mouseUp(p[0], p[1], 0);
                        })
                        .frames(3)
                        .check("playhead near 0.5s", ctx -> Math.abs(window(ctx).getTime() - 0.5f) <= 1f / 60f + 1e-4f)
                        .check("box opacity is interpolated (~0.6)", ctx -> near(opacity(box(ctx)), 0.6f, 0.03f))
                        .check("every lane lines up with the ruler", ctx -> {
                            var w = window(ctx);
                            var x = w.rulerLane.getPositionX();
                            return w.eventLane.getPositionX() == x && w.trackLanes.stream().allMatch(l -> l.getPositionX() == x);
                        })
                        .screenshot("02_scrubbed"))

                .group("dragging a key moves it and Ctrl+Z puts it back", g -> g
                        .step("drag the key at 1s to 0.75s", ctx -> {
                            var w = window(ctx);
                            var lane = w.trackLanes.getFirst();
                            var from = w.lanePoint(lane, 1f);
                            var to = w.lanePoint(lane, 0.75f);
                            ctx.input().mouseDown(from[0], from[1], 0);
                            ctx.input().dragTo(to[0], to[1], 0);
                            ctx.input().mouseUp(to[0], to[1], 0);
                        })
                        .frames(3)
                        .check("the key moved to ~0.75s (frame snapped)",
                                ctx -> near(firstTrackKeys(ctx).getLast().getTime(), 0.75f, 1f / 60f + 1e-4f))
                        .step("focus the Animation window", ctx -> window(ctx).focus())
                        .key(GLFW.GLFW_KEY_Z, Keys.MOD_CONTROL)
                        .frames(3)
                        .checkEquals("undo restores 1s", 1f, ctx -> firstTrackKeys(ctx).getLast().getTime())
                        .key(GLFW.GLFW_KEY_Y, Keys.MOD_CONTROL)
                        .frames(3)
                        .check("redo moves it again", ctx -> firstTrackKeys(ctx).getLast().getTime() < 0.9f)
                        .key(GLFW.GLFW_KEY_Z, Keys.MOD_CONTROL)
                        .frames(3)
                        .checkEquals("and undo brings it back", 1f, ctx -> firstTrackKeys(ctx).getLast().getTime())
                        .check("the tab is marked dirty", ctx -> view(ctx).isTemplateDirty() || view(ctx).saveButton.isActive()))

                .group("an event, a save, and the clip is in the template", g -> g
                        .step("add an event 'mid' at 0.5s", ctx -> window(ctx).currentClip().getEvents()
                                .add(new AnimationEvent(0.5f, "mid")))
                        .step("save", ctx -> {
                            view(ctx).markAsDirty();
                            view(ctx).notifySaved();
                        })
                        .check("the saved template carries the clip", ctx -> {
                            UITemplate template = ctx.get(TEMPLATE);
                            if (template == null) return false;
                            var copy = UIAnimator.find(template.createUI().rootElement);
                            return copy != null && copy.getClip("clip") != null
                                    && copy.getClip("clip").getTracks().getFirst().getKeyframes().size() == 2
                                    && copy.getClip("clip").getEvents().size() == 1;
                        })
                        .screenshot("03_saved"))

                .step("close the window, the preview pose is released", ctx -> window(ctx).removeSelf())
                .frames(3)
                .check("box is back at its own opacity", ctx -> near(opacity(box(ctx)), 1f, 1e-3f))
                .closeScreen()
                .frames(3)

                // runtime: the saved UI autoplays its default clip in an ordinary screen
                .openModularUI("runtime", ctx -> {
                    UITemplate template = ctx.get(TEMPLATE);
                    var ui = template.createUI();
                    var animator = UIAnimator.find(ui.rootElement);
                    var events = new ArrayList<String>();
                    animator.onEvent((name, clip) -> events.add(name));
                    animator.onFinished(clip -> ctx.put(FINISHED, clip.getName()));
                    ctx.put(EVENTS, events);
                    ctx.put("runtime_box", ui.rootElement.getChildren().getFirst());
                    return new ModularUI(ui, ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitMs(450)
                .check("mid-play the box is fading", ctx -> {
                    var o = opacity(ctx.get("runtime_box"));
                    return o < 0.95f && o > 0.2f;
                })
                .screenshot("04_runtime_playing")
                .waitUntil("the clip finished", ctx -> ctx.get(FINISHED) != null)
                .check("held on the last key (0.2)", ctx -> near(opacity(ctx.get("runtime_box")), 0.2f, 1e-3f))
                .checkEquals("the 'mid' event fired once", List.of("mid"), ctx -> ctx.get(EVENTS))
                .closeScreen();
    }

    // region helpers

    private static ModularUI buildEditor(TestContext ctx) {
        var window = EditorWindow.open(UIEditor.WINDOW_ID, UIEditor::new);
        var ui = UI.of(window, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MODERN)));
        ctx.put(EDITOR, findEditor(window));
        return new ModularUI(ui, ctx.player()).shouldCloseOnEsc(false).shouldCloseOnKeyInventory(false);
    }

    private static Editor findEditor(UIElement element) {
        if (element instanceof Editor editor) return editor;
        for (var child : element.getChildren()) {
            var found = findEditor(child);
            if (found != null) return found;
        }
        return null;
    }

    private static UIEditorView view(TestContext ctx) {
        return ctx.get(VIEW);
    }

    private static UIAnimator animator(TestContext ctx) {
        return UIAnimator.find(view(ctx).getCurrentUI().rootElement);
    }

    private static UIElement box(TestContext ctx) {
        return view(ctx).getCurrentUI().rootElement.getChildren().getFirst();
    }

    private static AnimationWindowView window(TestContext ctx) {
        for (var view : ctx.<Editor>get(EDITOR).getAllViews()) {
            if (view instanceof AnimationWindowView w) return w;
        }
        return null;
    }

    private static List<String> clipNames(TestContext ctx) {
        return animator(ctx).getClips().stream().map(c -> c.getName()).toList();
    }

    private static List<Keyframe> firstTrackKeys(TestContext ctx) {
        return window(ctx).currentClip().getTracks().getFirst().getKeyframes();
    }

    private static float opacity(UIElement element) {
        Float value = element.getStyleBag().getComputed(PropertyRegistry.OPACITY);
        return value == null ? 1f : value;
    }

    private static boolean near(float a, float b, float eps) {
        return Math.abs(a - b) <= eps;
    }

    private static void clickCenter(TestContext ctx, UIElement element) {
        var p = element.getWorldMouse(element.getPositionX() + element.getSizeWidth() / 2f,
                element.getPositionY() + element.getSizeHeight() / 2f);
        ctx.input().mouseDown(p.x, p.y, 0);
        ctx.input().mouseUp(p.x, p.y, 0);
    }

    // endregion
}

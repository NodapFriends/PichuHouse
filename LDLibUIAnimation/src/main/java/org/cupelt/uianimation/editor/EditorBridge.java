package org.cupelt.uianimation.editor;

import com.lowdragmc.lowdraglib2.configurator.ui.Configurator;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.gui.editor.view.UIEditorView;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.minecraft.client.Minecraft;
import org.cupelt.uianimation.UIAnimationMod;
import org.cupelt.uianimation.runtime.UIAnimator;
import org.jetbrains.annotations.Nullable;

/**
 * Client-only glue between {@link UIAnimator} and LDLib2's UI editor. Kept in its own class so the
 * common {@link UIAnimator} never links editor classes on a dedicated server.
 */
public final class EditorBridge {
    private EditorBridge() {}

    /** Whether {@code mui} is the design preview of a UI editor tab that is currently on screen. */
    public static boolean isEditorPreview(@Nullable ModularUI mui) {
        if (mui == null) return false;
        var screenMui = ModularUI.of(Minecraft.getInstance().screen);
        if (screenMui == null || screenMui == mui) return false;
        return findEditorView(screenMui.ui.rootElement, mui) != null;
    }

    @Nullable
    private static UIEditorView findEditorView(UIElement element, ModularUI previewMui) {
        if (element instanceof UIEditorView view && view.modularUIPreview.getPreviewModularUI() == previewMui) {
            return view;
        }
        for (var child : element.getChildren()) {
            var found = findEditorView(child, previewMui);
            if (found != null) return found;
        }
        return null;
    }

    /** Adds the "Open Animation Window" button to the animator's inspector. */
    public static void addOpenWindowButton(UIAnimator animator, ConfiguratorGroup group) {
        var configurator = new Configurator();
        var button = new Button();
        button.setText("ui_animation.open_window");
        button.setOnClick(e -> open(animator, e.currentElement));
        button.layout(layout -> layout.flex(1));
        configurator.inlineContainer.addChild(button);
        group.addConfigurators(configurator);
    }

    public static void open(UIAnimator animator, UIElement origin) {
        var editor = findEditor(origin);
        if (editor == null) {
            UIAnimationMod.LOGGER.warn("Animation window: no LDLib2 editor around {}", origin);
            return;
        }
        var editorView = findOwningEditorView(editor, animator);
        if (editorView == null) {
            UIAnimationMod.LOGGER.warn("Animation window: the animator is not part of an open UI editor tab");
            return;
        }
        AnimationWindowView.open(editor, editorView, animator);
    }

    @Nullable
    private static Editor findEditor(UIElement origin) {
        for (var element = origin; element != null; element = element.getParent()) {
            if (element instanceof Editor editor) return editor;
        }
        var screenMui = ModularUI.of(Minecraft.getInstance().screen);
        return screenMui == null ? null : findFirst(screenMui.ui.rootElement, Editor.class);
    }

    @Nullable
    private static <T> T findFirst(UIElement element, Class<T> type) {
        if (type.isInstance(element)) return type.cast(element);
        for (var child : element.getChildren()) {
            var found = findFirst(child, type);
            if (found != null) return found;
        }
        return null;
    }

    @Nullable
    static UIEditorView findOwningEditorView(Editor editor, UIElement element) {
        var top = topRoot(element);
        for (var view : editor.getAllViews()) {
            if (view instanceof UIEditorView editorView && editorView.getCurrentUI() != null
                    && editorView.getCurrentUI().rootElement == top) {
                return editorView;
            }
        }
        return null;
    }

    static UIElement topRoot(UIElement element) {
        var current = element;
        while (current.getParent() != null) current = current.getParent();
        return current;
    }
}

package org.cupelt.uianimation.data;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Binding paths, relative to a root element (the animator's parent).
 *
 * <p>A path is a {@code /}-separated list of segments. A segment is the child's id when it has one that
 * is unique among its siblings, otherwise {@code #n} where n is its index among the non-internal
 * children. The empty path is the root itself.
 */
public final class ElementPath {
    private ElementPath() {}

    public static List<UIElement> externalChildren(UIElement element) {
        var result = new ArrayList<UIElement>();
        for (var child : element.getChildren()) {
            if (!child.isInternalUI()) result.add(child);
        }
        return result;
    }

    /**
     * Builds the path of {@code target} relative to {@code root}.
     *
     * @return the path, or {@code null} if target is not root or a descendant of it
     */
    @Nullable
    public static String of(UIElement root, UIElement target) {
        var segments = new ArrayList<String>();
        var current = target;
        while (current != root) {
            if (current == null) return null;
            var parent = current.getParent();
            if (parent == null) return null;
            if (current.isInternalUI()) return null;
            segments.add(segmentOf(parent, current));
            current = parent;
        }
        Collections.reverse(segments);
        return String.join("/", segments);
    }

    private static String segmentOf(UIElement parent, UIElement child) {
        var siblings = externalChildren(parent);
        var id = child.getId();
        if (id != null && !id.isEmpty() && !id.contains("/") && !id.startsWith("#")) {
            var count = 0;
            for (var sibling : siblings) {
                if (id.equals(sibling.getId())) count++;
            }
            if (count == 1) return id;
        }
        return "#" + siblings.indexOf(child);
    }

    @Nullable
    public static UIElement resolve(UIElement root, String path) {
        if (path == null || path.isEmpty()) return root;
        var current = root;
        for (var segment : path.split("/")) {
            if (segment.isEmpty()) continue;
            var children = externalChildren(current);
            UIElement next = null;
            if (segment.startsWith("#")) {
                try {
                    var index = Integer.parseInt(segment.substring(1));
                    if (index >= 0 && index < children.size()) next = children.get(index);
                } catch (NumberFormatException ignored) {
                }
            } else {
                for (var child : children) {
                    if (segment.equals(child.getId())) {
                        next = child;
                        break;
                    }
                }
            }
            if (next == null) return null;
            current = next;
        }
        return current;
    }
}

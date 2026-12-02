package com.ironmanautopilot.testsupport;

import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.JLabel;

public final class SwingTestComponents {
    private SwingTestComponents() {
    }

    public static AbstractButton button(Container root, String text) {
        return find(root, AbstractButton.class, button -> hasButtonName(button, text))
            .orElseThrow(() -> new AssertionError("No visible button " + text));
    }

    public static boolean hasButtonName(AbstractButton button, String text) {
        return text.equals(button.getText())
            || text.equals(button.getAccessibleContext().getAccessibleName());
    }

    public static boolean hasLabel(Container root, String text) {
        return find(root, JLabel.class, label -> label.getText() != null && label.getText().contains(text))
            .isPresent();
    }

    public static Container suggestionCard(Container root, String title) {
        JLabel label = find(root, JLabel.class,
            candidate -> candidate.getText() != null && candidate.getText().contains(title))
            .orElseThrow(() -> new AssertionError("No visible suggestion card " + title));
        return label.getParent().getParent();
    }

    public static <T extends Component> Optional<T> find(Container root, Class<T> type, Predicate<T> predicate) {
        return visibleComponents(root).filter(type::isInstance).map(type::cast).filter(predicate).findFirst();
    }

    private static Stream<Component> visibleComponents(Component component) {
        if (!component.isVisible()) {
            return Stream.empty();
        }

        if (component instanceof Container) {
            Container parent = (Container) component;
            return Stream.concat(Stream.of(parent), Arrays.stream(parent.getComponents())
                .flatMap(SwingTestComponents::visibleComponents));
        }

        return Stream.of(component);
    }
}

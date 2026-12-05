package com.ironmanautopilot.testsupport;

import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class RecordingGraphics implements AutoCloseable {
    private final Graphics2D delegate = new BufferedImage(320, 240, BufferedImage.TYPE_INT_ARGB).createGraphics();
    private final Graphics2D graphics = mock(Graphics2D.class, delegatesTo(delegate));
    private final List<Shape> outlines = new ArrayList<>();
    private final List<Shape> fills = new ArrayList<>();
    private final List<Map.Entry<Color, String>> coloredText = new ArrayList<>();

    public RecordingGraphics() {
        doAnswer(invocation -> {
            Shape shape = invocation.getArgument(0);
            outlines.add(shape);
            delegate.draw(shape);
            return null;
        }).when(graphics).draw(any(Shape.class));
        doAnswer(invocation -> {
            Shape shape = invocation.getArgument(0);
            fills.add(shape);
            delegate.fill(shape);
            return null;
        }).when(graphics).fill(any(Shape.class));
        doAnswer(invocation -> {
            Rectangle bounds = new Rectangle(invocation.getArgument(0), invocation.getArgument(1),
                invocation.getArgument(2), invocation.getArgument(3));
            outlines.add(bounds);
            delegate.drawRect(bounds.x, bounds.y, bounds.width, bounds.height);
            return null;
        }).when(graphics).drawRect(anyInt(), anyInt(), anyInt(), anyInt());
        doAnswer(invocation -> {
            String label = invocation.getArgument(0);
            coloredText.add(Map.entry(delegate.getColor(), label));
            delegate.drawString(label, invocation.<Integer>getArgument(1), invocation.<Integer>getArgument(2));
            return null;
        }).when(graphics).drawString(anyString(), anyInt(), anyInt());
        doAnswer(invocation -> {
            char[] characters = invocation.getArgument(0);
            int offset = invocation.getArgument(1);
            int length = invocation.getArgument(2);
            coloredText.add(Map.entry(delegate.getColor(), new String(characters, offset, length)));
            delegate.drawChars(characters, offset, length, invocation.getArgument(3), invocation.getArgument(4));
            return null;
        }).when(graphics).drawChars(any(char[].class), anyInt(), anyInt(), anyInt(), anyInt());
    }

    public Graphics2D graphics() {
        return graphics;
    }

    public List<Shape> outlines() {
        return List.copyOf(outlines);
    }

    public List<Shape> fills() {
        return List.copyOf(fills);
    }

    public List<String> text() {
        return coloredText.stream().map(Map.Entry::getValue).collect(Collectors.toUnmodifiableList());
    }

    public List<Map.Entry<Color, String>> coloredText() {
        return List.copyOf(coloredText);
    }

    @Override
    public void close() {
        delegate.dispose();
    }
}

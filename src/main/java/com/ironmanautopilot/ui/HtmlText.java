package com.ironmanautopilot.ui;

import java.awt.FontMetrics;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class HtmlText {
    private static final Pattern WORD = Pattern.compile("\\S+");
    // Swing's BasicHTML renderer interprets CSS px at 1.3 times the component's layout units.
    private static final float SWING_PIXEL_SCALE = 1.3f;

    private HtmlText() {
    }

    static String escape(String text) {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    static String wrap(String text, int width, FontMetrics metrics) {
        Matcher words = WORD.matcher(text);
        StringBuilder html = new StringBuilder("<html><body style='width: ")
            .append(width / SWING_PIXEL_SCALE)
            .append("px'>");
        LineWidth lineWidth = new LineWidth(width, metrics);
        int position = 0;

        while (words.find()) {
            html.append(escape(text.substring(position, words.start())).replace("\n", "<br>"));
            appendWord(html, words.group(), lineWidth);
            position = words.end();
        }

        html.append(escape(text.substring(position)).replace("\n", "<br>"));
        return html.append("</body></html>").toString();
    }

    private static void appendWord(StringBuilder html, String word, LineWidth lineWidth) {
        if (lineWidth.metrics.stringWidth(word) <= lineWidth.pixels) {
            html.append(escape(word));
            return;
        }

        int start = 0;
        int end = 0;
        int usedWidth = 0;

        while (end < word.length()) {
            int codePoint = word.codePointAt(end);
            int glyphWidth = lineWidth.metrics.charWidth(codePoint);
            if (usedWidth + glyphWidth > lineWidth.pixels && end > start) {
                html.append(escape(word.substring(start, end))).append("<br>");
                start = end;
                usedWidth = 0;
            }

            usedWidth += glyphWidth;
            end += Character.charCount(codePoint);
        }

        html.append(escape(word.substring(start)));
    }

    private static final class LineWidth {
        private final int pixels;
        private final FontMetrics metrics;

        private LineWidth(int pixels, FontMetrics metrics) {
            this.pixels = pixels;
            this.metrics = metrics;
        }
    }
}

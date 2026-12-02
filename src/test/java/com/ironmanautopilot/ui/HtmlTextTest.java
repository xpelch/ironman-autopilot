package com.ironmanautopilot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.ui.theme.OsrsTheme;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

final class HtmlTextTest {
    @Test
    void wrap_explicitNewlines_preservesInteriorAndTrailingBreaks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            label.setFont(OsrsTheme.bodyFont());

            String html = HtmlText.wrap("First line\nSecond line\n", 180, label.getFontMetrics(label.getFont()));

            assertTrue(html.endsWith("First line<br>Second line<br></body></html>"), html);
        });
    }

    @Test
    void escape_markupCharacters_encodesEveryCharacterLiterally() {
        assertEquals("Use &quot;A &amp; B&quot; &lt; here &gt;", HtmlText.escape("Use \"A & B\" < here >"));
    }

    @Test
    void wrap_longUnbrokenText_fitsTheWidthWithEscapedMarkup() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            label.setFont(OsrsTheme.bodyFont());

            String html = HtmlText.wrap(
                "<img> " + "LongWord".repeat(10),
                80,
                label.getFontMetrics(label.getFont()));
            label.setText(html);

            assertTrue(html.startsWith("<html><body style='width: "));
            assertTrue(html.contains("px'>&lt;img&gt; "));
            assertTrue(html.contains("<br>"));
            assertTrue(label.getPreferredSize().width <= 80, label.getPreferredSize().toString());
            assertTrue(label.getPreferredSize().height > label.getFontMetrics(label.getFont()).getHeight());
        });
    }
}

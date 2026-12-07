package com.codeeval.submission.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The web UI ships the shared stylesheet and page shell, which the build copies in from the root ui/ folder. */
class WebUiResourcesTest {

    @Test
    void sharedShellIsPackagedAndUsedByThePage() throws IOException {
        for (String file : new String[] {"codeeval.css", "shell.js", "favicon.svg"}) {
            assertNotNull(getClass().getResource("/static/ui/" + file), file + " is copied from ui/");
        }
        String page = read("/static/index.html");
        assertTrue(page.contains("ui/codeeval.css") && page.contains("ui/shell.js"), "index.html loads the shared shell");
        assertTrue(read("/static/app.js").contains("CodeEval.sidebar('evaluations')"),
                "the page registers itself in the shared sidebar");
    }

    @Test
    void insightsAndCompareAreRoutedAndInTheSidebar() throws IOException {
        String app = read("/static/app.js");
        assertTrue(app.contains("[/^\\/insights$/, insights]"), "#/insights route");
        assertTrue(app.contains("[/^\\/compare$/, compare]"), "#/compare route");
        assertTrue(app.contains("`${API}/insights`"), "the Insights page reads the insights endpoint");
        String shell = read("/static/ui/shell.js");
        assertTrue(shell.contains("href: '#/insights'") && shell.contains("href: '#/compare'"), "sidebar links");
    }

    @Test
    void livePipelineIsRoutedAndReadsTheActivityFeed() throws IOException {
        String app = read("/static/app.js");
        assertTrue(app.contains("[/^\\/pipeline$/, pipelinePage]"), "#/pipeline route");
        assertTrue(app.contains("`${API}/activity?limit="), "the feed reads the activity endpoint");
        assertTrue(app.contains("/trace`"), "the report shows the message trace");
        assertTrue(read("/static/ui/shell.js").contains("href: '#/pipeline'"), "sidebar link");
    }

    private String read(String path) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

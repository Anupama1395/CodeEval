package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

import java.util.regex.Pattern;

/** Is there a README that tells a newcomer how to install and use the project? */
public class DocumentationAnalyzer implements RepositoryAnalyzer {

    private static final Pattern INSTALL = Pattern.compile(
            "(?im)^#{1,6}\\s*.*(install|setup|set up|getting started|quick ?start|build|requirements|prerequisites)");
    private static final Pattern USAGE = Pattern.compile("(?im)^#{1,6}\\s*.*(usage|example|how to|run|api|demo|tutorial)");

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        String readme = repo.readme();
        boolean hasReadme = !readme.isBlank() || files.hasRootStartingWith("readme");
        int length = readme.length();

        return new ScoreCard(Category.DOCUMENTATION)
                .check(hasReadme, 35, "README present", "Add a README.md that explains what the project does")
                .check(length >= 1500, 20, "README is detailed (" + length + " characters)", null)
                .check(length >= 500 && length < 1500, 10, "README has some detail (" + length + " characters)",
                        length < 500 ? "Expand the README (it has only " + length + " characters)" : null)
                .check(INSTALL.matcher(readme).find(), 15, "README has an installation or setup section",
                        "Add an Installation / Getting started section")
                .check(USAGE.matcher(readme).find(), 15, "README has a usage or examples section",
                        "Add a Usage section with an example")
                .check(files.hasRoot("docs", "doc", "documentation") || readme.contains("```"), 15,
                        "Extra documentation (docs/ folder or code examples)",
                        "Add code examples to the README or a docs/ folder")
                .result();
    }
}

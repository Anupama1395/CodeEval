package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

/** Is the project laid out the way its ecosystem expects, with a build file and tidy root? */
public class StructureAnalyzer implements RepositoryAnalyzer {

    private final BuildConvention convention;

    public StructureAnalyzer(BuildConvention convention) {
        this.convention = convention;
    }

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        boolean manifest = convention.manifests().stream().anyMatch(files::hasRoot);
        boolean sourceRoot = convention.sourceRoots().stream().anyMatch(files::anyStartsWith)
                || files.any(p -> p.endsWith("/__init__.py"));
        boolean lint = convention.lintConfigPrefixes().stream().anyMatch(files::hasRootStartingWith);
        int rootEntries = files.rootEntryCount();

        ScoreCard card = new ScoreCard(Category.STRUCTURE)
                .check(manifest, 30, "Build/dependency manifest found (" + convention.ecosystem() + ")",
                        "Add a build or dependency file, e.g. " + String.join(" or ", convention.manifests().subList(0, Math.min(2, convention.manifests().size()))))
                .check(files.hasRoot(".gitignore"), 15, ".gitignore present", "Add a .gitignore so build output is not committed")
                .check(sourceRoot, 20, "Code is in a conventional source folder", "Put code under a standard source folder such as "
                        + convention.sourceRoots().getFirst())
                .check(lint, 20, "Lint/format configuration found", "Add a linter or formatter configuration");
        if (rootEntries <= 20) {
            card.add(15, "Tidy repository root (" + rootEntries + " entries)");
        } else if (rootEntries <= 35) {
            card.add(8, "Repository root is getting crowded (" + rootEntries + " entries)");
        } else {
            card.recommend("Move files out of the crowded root folder (" + rootEntries + " entries)");
        }
        return card.result();
    }
}

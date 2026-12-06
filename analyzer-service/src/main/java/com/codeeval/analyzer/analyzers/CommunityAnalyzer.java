package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

/** Can other people legally use the project and easily contribute to it? */
public class CommunityAnalyzer implements RepositoryAnalyzer {

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        boolean license = repo.license() != null || files.hasRootStartingWith("license") || files.hasRootStartingWith("copying");
        ScoreCard card = new ScoreCard(Category.COMMUNITY)
                .check(license, 30, "License: " + (repo.license() != null ? repo.license() : "license file present"),
                        "Add a LICENSE so others know how they may use the code")
                .check(files.hasFileNamedStartingWith("contributing"), 20, "Contributing guide present",
                        "Add CONTRIBUTING.md")
                .check(files.hasFileNamedStartingWith("code_of_conduct"), 15, "Code of conduct present",
                        "Add CODE_OF_CONDUCT.md")
                .check(files.any(p -> p.startsWith(".github/issue_template") || p.contains("pull_request_template")), 15,
                        "Issue or pull request templates", "Add issue and pull request templates under .github/")
                .check(repo.description() != null && !repo.description().isBlank(), 5, "Repository has a description",
                        "Add a short repository description on GitHub")
                .check(!repo.topics().isEmpty(), 5, "Topics: " + String.join(", ", repo.topics()),
                        "Add GitHub topics so people can find the project");
        if (repo.stars() >= 50) card.add(10, repo.stars() + " stars");
        else if (repo.stars() >= 5) card.add(5, repo.stars() + " stars");
        return card.result();
    }
}

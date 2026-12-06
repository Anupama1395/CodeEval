package com.codeeval.analyzer.analyzers;

import com.codeeval.analyzer.model.Category;
import com.codeeval.analyzer.model.FileIndex;
import com.codeeval.events.CategoryResult;
import com.codeeval.events.RepositorySnapshot;

/** Does every change get built and checked automatically? */
public class CiAnalyzer implements RepositoryAnalyzer {

    @Override
    public CategoryResult analyze(RepositorySnapshot repo, FileIndex files) {
        long workflows = files.count(p -> p.startsWith(".github/workflows/") && (p.endsWith(".yml") || p.endsWith(".yaml")));
        boolean otherCi = files.hasRoot(".gitlab-ci.yml", ".travis.yml", "jenkinsfile", "azure-pipelines.yml",
                "bitbucket-pipelines.yml", ".circleci", ".drone.yml", "appveyor.yml");

        ScoreCard card = new ScoreCard(Category.CI);
        if (workflows > 0) {
            card.add(55, workflows + " GitHub Actions workflow(s)");
            card.check(workflows >= 2, 10, "Separate workflows for different jobs", null);
        } else if (otherCi) {
            card.add(50, "CI configuration found (non-GitHub CI)");
        } else {
            card.recommend("Add a GitHub Actions workflow that builds and tests every push");
        }
        return card
                .check(files.any(p -> p.equals(".github/dependabot.yml") || p.equals(".github/dependabot.yaml"))
                                || files.hasRootStartingWith("renovate") || files.any(p -> p.startsWith(".github/renovate")),
                        20, "Automated dependency updates (Dependabot/Renovate)", "Enable Dependabot or Renovate")
                .check(files.hasRoot("dockerfile", "docker-compose.yml", "docker-compose.yaml", "compose.yaml", "compose.yml",
                        ".devcontainer"), 15, "Reproducible environment (Docker or dev container)",
                        "Add a Dockerfile or dev container for reproducible builds")
                .result();
    }
}

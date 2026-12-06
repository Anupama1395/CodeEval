package com.codeeval.analyzer.model;

/** The six quality categories and their weight in the overall score (weights add up to 1.0). */
public enum Category {
    DOCUMENTATION("Documentation", 0.20),
    TESTING("Testing", 0.25),
    STRUCTURE("Structure", 0.15),
    CI("CI/CD", 0.15),
    ACTIVITY("Activity", 0.15),
    COMMUNITY("Community", 0.10);

    private final String label;
    private final double weight;

    Category(String label, double weight) {
        this.label = label;
        this.weight = weight;
    }

    public String label() {
        return label;
    }

    public double weight() {
        return weight;
    }
}

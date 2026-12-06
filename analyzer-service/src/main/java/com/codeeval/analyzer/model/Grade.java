package com.codeeval.analyzer.model;

/** Letter grade for an overall score from 0 to 100. */
public enum Grade {
    A(85), B(70), C(55), D(40), F(0);

    private final double minimum;

    Grade(double minimum) {
        this.minimum = minimum;
    }

    public static Grade of(double score) {
        for (Grade grade : values()) {
            if (score >= grade.minimum) return grade;
        }
        return F;
    }
}

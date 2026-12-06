package com.codeeval.submission;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Evaluation {
    @Id
    public String id;
    public String repoUrl;
    public String owner;
    public String repo;
    public String status;
    public Double score;
    public String grade;
    @Lob
    public String resultJson;
    public String error;
    public Instant createdAt;
}

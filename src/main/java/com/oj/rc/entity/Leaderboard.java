package com.oj.rc.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A row of the existing "leaderboards" table: the score of one team in one event.
 * The Node webhook (after the Flask worker has judged a submission) creates and updates these rows,
 * the Spring API only reads them. teamId is the user's "rc" value.
 */
@Entity
@Table(name = "leaderboards")
@Getter
@Setter
@NoArgsConstructor
public class Leaderboard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String teamname = "TEAM";

    @Column(name = "event_id", nullable = false)
    private Integer eventId;

    @Column(name = "team_id")
    private String teamId;

    // Best score per problem slot (the Node webhook maps problem ids to slots 1 to 4)
    @Column(name = "problem_1")
    private Integer problem1 = 0;

    @Column(name = "problem_2")
    private Integer problem2 = 0;

    @Column(name = "problem_3")
    private Integer problem3 = 0;

    @Column(name = "problem_4")
    private Integer problem4 = 0;

    @Column(name = "total_submissions")
    private Integer totalSubmissions = 0;

    @Column(name = "total_score")
    private Integer totalScore = 0;

    @Column(name = "last_submission_time")
    private Instant lastSubmissionTime;

    @Column(name = "isjunior", nullable = false)
    private boolean junior;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void setTimestampsOnCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void setTimestampOnUpdate() {
        updatedAt = Instant.now();
    }
}

package com.skillswap.recommendationservice.model;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

import java.time.Instant;

@RelationshipProperties
public class RatedRelationship {

    @Id
    @GeneratedValue
    private Long id;

    private Long exchangeId;
    private Long skillId;
    private int score;
    private Instant ratedAt;

    @TargetNode
    private MemberNode targetMember;

    public RatedRelationship() {
    }

    public RatedRelationship(Long exchangeId, Long skillId, int score, Instant ratedAt, MemberNode targetMember) {
        this.exchangeId = exchangeId;
        this.skillId = skillId;
        this.score = score;
        this.ratedAt = ratedAt;
        this.targetMember = targetMember;
    }

    public Long getId() {
        return id;
    }

    public Long getExchangeId() {
        return exchangeId;
    }

    public void setExchangeId(Long exchangeId) {
        this.exchangeId = exchangeId;
    }

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public Instant getRatedAt() {
        return ratedAt;
    }

    public void setRatedAt(Instant ratedAt) {
        this.ratedAt = ratedAt;
    }

    public MemberNode getTargetMember() {
        return targetMember;
    }

    public void setTargetMember(MemberNode targetMember) {
        this.targetMember = targetMember;
    }
}

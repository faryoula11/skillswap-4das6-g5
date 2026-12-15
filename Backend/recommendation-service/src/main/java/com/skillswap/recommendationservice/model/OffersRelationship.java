package com.skillswap.recommendationservice.model;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

import java.time.Instant;

@RelationshipProperties
public class OffersRelationship {

    @Id
    @GeneratedValue
    private Long id;

    private Long userSkillId;
    private String level;
    private Instant since;

    @TargetNode
    private SkillNode skill;

    public OffersRelationship() {
    }

    public OffersRelationship(Long userSkillId, String level, Instant since, SkillNode skill) {
        this.userSkillId = userSkillId;
        this.level = level;
        this.since = since;
        this.skill = skill;
    }

    public Long getId() {
        return id;
    }

    public Long getUserSkillId() {
        return userSkillId;
    }

    public void setUserSkillId(Long userSkillId) {
        this.userSkillId = userSkillId;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public Instant getSince() {
        return since;
    }

    public void setSince(Instant since) {
        this.since = since;
    }

    public SkillNode getSkill() {
        return skill;
    }

    public void setSkill(SkillNode skill) {
        this.skill = skill;
    }
}

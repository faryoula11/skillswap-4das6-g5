package com.skillswap.recommendationservice.model;

import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;

@Node("Skill")
public class SkillNode {

    @Id
    private Long skillId;

    private String name;

    public SkillNode() {
    }

    public SkillNode(Long skillId, String name) {
        this.skillId = skillId;
        this.name = name;
    }

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}

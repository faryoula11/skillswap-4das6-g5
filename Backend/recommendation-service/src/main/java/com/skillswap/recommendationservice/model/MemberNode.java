package com.skillswap.recommendationservice.model;

import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Relationship;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Node("Member")
public class MemberNode {

    @Id
    private String userId;

    private Instant updatedAt = Instant.now();

    @Relationship(type = "OFFERS", direction = Relationship.Direction.OUTGOING)
    private Set<OffersRelationship> offeredSkills = new HashSet<>();

    @Relationship(type = "WANTS", direction = Relationship.Direction.OUTGOING)
    private Set<SkillNode> wantedSkills = new HashSet<>();

    @Relationship(type = "LEARNED", direction = Relationship.Direction.OUTGOING)
    private Set<SkillNode> learnedSkills = new HashSet<>();

    @Relationship(type = "RATED", direction = Relationship.Direction.OUTGOING)
    private Set<RatedRelationship> ratingsGiven = new HashSet<>();

    public MemberNode() {
    }

    public MemberNode(String userId) {
        this.userId = userId;
        this.updatedAt = Instant.now();
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Set<OffersRelationship> getOfferedSkills() {
        return offeredSkills;
    }

    public Set<SkillNode> getWantedSkills() {
        return wantedSkills;
    }

    public Set<SkillNode> getLearnedSkills() {
        return learnedSkills;
    }

    public Set<RatedRelationship> getRatingsGiven() {
        return ratingsGiven;
    }
}

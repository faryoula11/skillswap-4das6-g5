package com.skillswap.recommendationservice.repository;

import com.skillswap.recommendationservice.model.SkillNode;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SkillNodeRepository extends Neo4jRepository<SkillNode, Long> {
}

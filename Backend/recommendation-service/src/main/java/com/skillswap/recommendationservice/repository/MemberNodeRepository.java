package com.skillswap.recommendationservice.repository;

import com.skillswap.recommendationservice.model.MemberNode;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberNodeRepository extends Neo4jRepository<MemberNode, String> {
}

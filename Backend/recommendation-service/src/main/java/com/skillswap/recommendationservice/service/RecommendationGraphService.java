package com.skillswap.recommendationservice.service;

import com.skillswap.recommendationservice.dto.GraphStatsResponse;
import com.skillswap.recommendationservice.dto.RecommendedSkillResponse;
import com.skillswap.recommendationservice.dto.RecommendedTeacherResponse;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Service principal Neo4j (requêtes Cypher) pour MS7 recommendation-service.
 * - Alimenté uniquement par les événements RabbitMQ (jamais source de vérité).
 * - Expose les requêtes de recommandation et les méthodes d'écriture prêtes pour chaque domaine :
 *   * Amal (skill-service)   : upsertUserSkillOffered / upsertUserSkillWanted / removeUserSkillRelation
 *   * Feryel (exchange)      : recordExchangeCompleted
 *   * Malek (review-service) : recordReviewCreated
 */
@Service
public class RecommendationGraphService {

    private final Neo4jClient neo4jClient;

    public RecommendationGraphService(Neo4jClient neo4jClient) {
        this.neo4jClient = neo4jClient;
    }

    // =========================================================================
    // 1. Requêtes de recommandation (Tableau 30 - Dossier Technique)
    // =========================================================================

    /**
     * GET /api/recommendations/skills?userId=&limit=
     * Filtrage collaboratif Cypher : compétences apprises/recherchées par les pairs
     * ayant des compétences communes avec userId, en excluant celles que userId possède déjà.
     * Repli automatique sur les compétences les plus offertes si le membre est nouveau dans le graphe.
     */
    public List<RecommendedSkillResponse> recommendSkillsForUser(String userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));

        String collaborativeCypher = """
            MATCH (me:Member {userId: $userId})-[:LEARNED|OFFERS|WANTS]->(shared:Skill)<-[:LEARNED|OFFERS|WANTS]-(peer:Member)
            WHERE peer.userId <> $userId
            MATCH (peer)-[:LEARNED|OFFERS]->(rec:Skill)
            WHERE NOT (me)-[:OFFERS|LEARNED]->(rec)
            OPTIONAL MATCH (mentor:Member)-[:OFFERS]->(rec)
            WHERE mentor.userId <> $userId
            WITH rec, count(DISTINCT peer) AS similarPeers, count(DISTINCT mentor) AS availableMentors
            ORDER BY similarPeers DESC, availableMentors DESC, rec.name ASC
            LIMIT $limit
            RETURN rec.skillId AS skillId,
                   rec.name AS skillName,
                   similarPeers,
                   availableMentors
            """;

        List<RecommendedSkillResponse> results = new ArrayList<>(
            neo4jClient.query(collaborativeCypher)
                .bind(userId).to("userId")
                .bind(safeLimit).to("limit")
                .fetchAs(RecommendedSkillResponse.class)
                .mappedBy((typeSystem, record) -> {
                    long peers = record.get("similarPeers").asLong(0L);
                    long mentors = record.get("availableMentors").asLong(0L);
                    return new RecommendedSkillResponse(
                        record.get("skillId").asLong(),
                        record.get("skillName").asString("Compétence"),
                        peers,
                        mentors,
                        "Recommandée par filtrage collaboratif : " + peers
                            + " membre(s) au profil similaire maîtrisent ou ont appris cette compétence."
                    );
                })
                .all()
        );

        if (!results.isEmpty()) {
            return results;
        }

        // Repli pour un membre fraîchement arrivé : compétences populaires avec mentors disponibles
        String fallbackCypher = """
            MATCH (mentor:Member)-[:OFFERS]->(rec:Skill)
            WHERE mentor.userId <> $userId
              AND NOT EXISTS {
                MATCH (me:Member {userId: $userId})-[:OFFERS|LEARNED]->(rec)
              }
            WITH rec, count(DISTINCT mentor) AS availableMentors
            ORDER BY availableMentors DESC, rec.name ASC
            LIMIT $limit
            RETURN rec.skillId AS skillId,
                   rec.name AS skillName,
                   availableMentors
            """;

        return new ArrayList<>(
            neo4jClient.query(fallbackCypher)
                .bind(userId).to("userId")
                .bind(safeLimit).to("limit")
                .fetchAs(RecommendedSkillResponse.class)
                .mappedBy((typeSystem, record) -> {
                    long mentors = record.get("availableMentors").asLong(0L);
                    return new RecommendedSkillResponse(
                        record.get("skillId").asLong(),
                        record.get("skillName").asString("Compétence"),
                        0L,
                        mentors,
                        "Compétence populaire : " + mentors + " mentor(s) actif(s) disponibles sur SkillSwap."
                    );
                })
                .all()
        );
    }

    /**
     * GET /api/recommendations/teachers?skillId=&limit=
     * Classe les enseignants offrant skillId par note moyenne (RATED) puis nombre d'échanges (TAUGHT) puis niveau.
     */
    public List<RecommendedTeacherResponse> recommendTeachersForSkill(Long skillId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));

        String cypher = """
            MATCH (t:Member)-[o:OFFERS]->(s:Skill {skillId: $skillId})
            OPTIONAL MATCH ()-[r:RATED]->(t)
            OPTIONAL MATCH (t)-[taught:TAUGHT]->(s)
            WITH t, s, o,
                 coalesce(avg(r.score), 0.0) AS avgRating,
                 count(DISTINCT taught) AS exchangesCount,
                 CASE o.level
                   WHEN 'EXPERT' THEN 3
                   WHEN 'INTERMEDIATE' THEN 2
                   ELSE 1
                 END AS levelRank
            ORDER BY avgRating DESC, exchangesCount DESC, levelRank DESC, t.userId ASC
            LIMIT $limit
            RETURN t.userId AS userId,
                   s.skillId AS skillId,
                   s.name AS skillName,
                   coalesce(o.level, 'INTERMEDIATE') AS level,
                   avgRating,
                   exchangesCount
            """;

        return new ArrayList<>(
            neo4jClient.query(cypher)
                .bind(skillId).to("skillId")
                .bind(safeLimit).to("limit")
                .fetchAs(RecommendedTeacherResponse.class)
                .mappedBy((typeSystem, record) -> {
                    double roundedRating = Math.round(record.get("avgRating").asDouble(0.0) * 100.0) / 100.0;
                    return new RecommendedTeacherResponse(
                        record.get("userId").asString(),
                        record.get("skillId").asLong(),
                        record.get("skillName").asString("Compétence"),
                        record.get("level").asString("INTERMEDIATE"),
                        roundedRating,
                        record.get("exchangesCount").asLong(0L)
                    );
                })
                .all()
        );
    }

    /**
     * GET /api/recommendations/stats (ADMIN)
     * Statistiques globales du graphe Neo4j.
     */
    public GraphStatsResponse getGraphStats() {
        String cypher = """
            OPTIONAL MATCH (m:Member)
            WITH count(DISTINCT m) AS totalMembers
            OPTIONAL MATCH (s:Skill)
            WITH totalMembers, count(DISTINCT s) AS totalSkills
            OPTIONAL MATCH ()-[o:OFFERS]->()
            WITH totalMembers, totalSkills, count(o) AS totalOffers
            OPTIONAL MATCH ()-[w:WANTS]->()
            WITH totalMembers, totalSkills, totalOffers, count(w) AS totalWants
            OPTIONAL MATCH ()-[l:LEARNED]->()
            WITH totalMembers, totalSkills, totalOffers, totalWants, count(l) AS totalLearned
            OPTIONAL MATCH ()-[r:RATED]->()
            RETURN totalMembers, totalSkills, totalOffers, totalWants, totalLearned, count(r) AS totalRated
            """;

        Map<String, Object> row = neo4jClient.query(cypher).fetch().one().orElse(Map.of());
        return new GraphStatsResponse(
            asLong(row.get("totalMembers")),
            asLong(row.get("totalSkills")),
            asLong(row.get("totalOffers")),
            asLong(row.get("totalWants")),
            asLong(row.get("totalLearned")),
            asLong(row.get("totalRated"))
        );
    }

    // =========================================================================
    // 2. Mises à jour du graphe depuis RabbitMQ (Amal : skill-service)
    // =========================================================================

    public void upsertUserSkillOffered(String userId, Long skillId, String skillName, Long userSkillId, String level) {
        String cypher = """
            MERGE (m:Member {userId: $userId})
            SET m.updatedAt = datetime()
            MERGE (s:Skill {skillId: $skillId})
            SET s.name = $skillName
            MERGE (m)-[r:OFFERS]->(s)
            SET r.userSkillId = $userSkillId,
                r.level = $level,
                r.since = datetime()
            """;

        neo4jClient.query(cypher)
            .bind(userId).to("userId")
            .bind(skillId).to("skillId")
            .bind(skillName != null ? skillName : "Skill #" + skillId).to("skillName")
            .bind(userSkillId != null ? userSkillId : 0L).to("userSkillId")
            .bind(level != null ? level : "INTERMEDIATE").to("level")
            .run();
    }

    public void upsertUserSkillWanted(String userId, Long skillId, String skillName, Long userSkillId, String level) {
        String cypher = """
            MERGE (m:Member {userId: $userId})
            SET m.updatedAt = datetime()
            MERGE (s:Skill {skillId: $skillId})
            SET s.name = $skillName
            MERGE (m)-[r:WANTS]->(s)
            SET r.userSkillId = $userSkillId,
                r.level = $level,
                r.since = datetime()
            """;

        neo4jClient.query(cypher)
            .bind(userId).to("userId")
            .bind(skillId).to("skillId")
            .bind(skillName != null ? skillName : "Skill #" + skillId).to("skillName")
            .bind(userSkillId != null ? userSkillId : 0L).to("userSkillId")
            .bind(level != null ? level : "BEGINNER").to("level")
            .run();
    }

    public void removeUserSkillRelation(String userId, Long skillId, String type) {
        String cypher;
        if ("OFFERED".equalsIgnoreCase(type)) {
            cypher = "MATCH (m:Member {userId: $userId})-[r:OFFERS]->(s:Skill {skillId: $skillId}) DELETE r";
        } else if ("WANTED".equalsIgnoreCase(type)) {
            cypher = "MATCH (m:Member {userId: $userId})-[r:WANTS]->(s:Skill {skillId: $skillId}) DELETE r";
        } else {
            cypher = "MATCH (m:Member {userId: $userId})-[r:OFFERS|WANTS]->(s:Skill {skillId: $skillId}) DELETE r";
        }

        neo4jClient.query(cypher)
            .bind(userId).to("userId")
            .bind(skillId).to("skillId")
            .run();
    }

    // =========================================================================
    // 3. Points d'extension prêts pour Feryel (exchange) & Malek (review)
    // =========================================================================

    /**
     * Prêt à être appelé par le consommateur exchange.completed (Feryel - exchange-service).
     */
    public void recordExchangeCompleted(String learnerId, String teacherId, Long skillId, String skillName, Long exchangeId) {
        String cypher = """
            MERGE (l:Member {userId: $learnerId})
            MERGE (t:Member {userId: $teacherId})
            MERGE (s:Skill {skillId: $skillId})
            ON CREATE SET s.name = $skillName
            MERGE (l)-[lr:LEARNED {exchangeId: $exchangeId}]->(s)
            SET lr.completedAt = datetime()
            MERGE (t)-[tr:TAUGHT {exchangeId: $exchangeId}]->(s)
            SET tr.completedAt = datetime()
            """;

        neo4jClient.query(cypher)
            .bind(learnerId).to("learnerId")
            .bind(teacherId).to("teacherId")
            .bind(skillId).to("skillId")
            .bind(skillName != null ? skillName : "Skill #" + skillId).to("skillName")
            .bind(exchangeId != null ? exchangeId : 0L).to("exchangeId")
            .run();
    }

    /**
     * Prêt à être appelé par le consommateur review.created (Malek - review-service).
     */
    public void recordReviewCreated(String reviewerId, String ratedUserId, Long skillId, int score, Long exchangeId) {
        String cypher = """
            MERGE (r:Member {userId: $reviewerId})
            MERGE (t:Member {userId: $ratedUserId})
            MERGE (r)-[rt:RATED {exchangeId: $exchangeId}]->(t)
            SET rt.score = $score,
                rt.skillId = $skillId,
                rt.ratedAt = datetime()
            """;

        neo4jClient.query(cypher)
            .bind(reviewerId).to("reviewerId")
            .bind(ratedUserId).to("ratedUserId")
            .bind(skillId != null ? skillId : 0L).to("skillId")
            .bind(score).to("score")
            .bind(exchangeId != null ? exchangeId : 0L).to("exchangeId")
            .run();
    }

    private long asLong(Object val) {
        return (val instanceof Number n) ? n.longValue() : 0L;
    }
}

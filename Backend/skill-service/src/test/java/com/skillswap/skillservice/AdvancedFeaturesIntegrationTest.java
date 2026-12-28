package com.skillswap.skillservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillswap.skillservice.dto.EndorsementRequest;
import com.skillswap.skillservice.dto.SkillMergeRequest;
import com.skillswap.skillservice.dto.SkillPrerequisiteRequest;
import com.skillswap.skillservice.dto.SkillRequest;
import com.skillswap.skillservice.dto.UserSkillRequest;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.repository.SkillRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdvancedFeaturesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("GET /api/user-skills/swap-circles - Doit détecter les matchs directs (2-way) et cercles triangulaires (A → B → C → A)")
    void shouldDetectDirectAndTriangularSwapCircles() throws Exception {
        Skill springBoot = findSkill("Spring Boot");
        Skill docker = findSkill("Docker");
        Skill figma = findSkill("Figma UI/UX");

        // Cercle triangulaire : Amal (offre Spring, veut Figma) -> Molka (offre Docker, veut Spring) -> Feryel (offre Figma, veut Docker)
        declareSkill("amal-tri", springBoot.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        declareSkill("amal-tri", figma.getId(), SkillType.WANTED, SkillLevel.BEGINNER);

        declareSkill("molka-tri", docker.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        declareSkill("molka-tri", springBoot.getId(), SkillType.WANTED, SkillLevel.INTERMEDIATE);

        declareSkill("feryel-tri", figma.getId(), SkillType.OFFERED, SkillLevel.INTERMEDIATE);
        declareSkill("feryel-tri", docker.getId(), SkillType.WANTED, SkillLevel.BEGINNER);

        // Match direct mutuel (2-way) : Youssef offre Figma et veut Spring Boot
        declareSkill("youssef-direct", figma.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        declareSkill("youssef-direct", springBoot.getId(), SkillType.WANTED, SkillLevel.BEGINNER);

        mockMvc.perform(get("/api/user-skills/swap-circles")
                .with(userJwt("amal-tri")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId", is("amal-tri")))
            .andExpect(jsonPath("$.directMatchesCount", greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.triangularCirclesCount", greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.directMatches[0].circleType", is("DIRECT_2_WAY")))
            .andExpect(jsonPath("$.directMatches[0].hops", hasSize(2)))
            .andExpect(jsonPath("$.directMatches[0].compatibilityScore", greaterThan(60)))
            .andExpect(jsonPath("$.triangularCircles[0].circleType", is("TRIANGULAR_3_WAY")))
            .andExpect(jsonPath("$.triangularCircles[0].hops", hasSize(3)))
            .andExpect(jsonPath("$.triangularCircles[0].hops[0].fromUserId", is("amal-tri")))
            .andExpect(jsonPath("$.triangularCircles[0].hops[0].toUserId", is("molka-tri")))
            .andExpect(jsonPath("$.triangularCircles[0].hops[1].toUserId", is("feryel-tri")))
            .andExpect(jsonPath("$.triangularCircles[0].hops[2].toUserId", is("amal-tri")));

        // Simulation What-If en lecture seule : si un nouveau membre 'sim-user' n'a que Spring Boot (OFFERED)
        // et simule l'ajout de Figma UI/UX (WANTED), il doit prévoir au moins 2 nouveaux cercles sans rien persister.
        declareSkill("sim-user", springBoot.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        mockMvc.perform(get("/api/user-skills/swap-circles/simulate")
                .param("skillId", figma.getId().toString())
                .param("type", "WANTED")
                .param("level", "BEGINNER")
                .with(userJwt("sim-user")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.skillName", is("Figma UI/UX")))
            .andExpect(jsonPath("$.currentTotalCircles", is(0)))
            .andExpect(jsonPath("$.newlyUnlockedCount", greaterThanOrEqualTo(2)))
            .andExpect(jsonPath("$.bestNewCompatibilityScore", greaterThan(60)));

        // Vérifier que la simulation n'a rien enregistré en base (toujours 1 seule compétence pour sim-user)
        mockMvc.perform(get("/api/user-skills/me").with(userJwt("sim-user")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /api/skills/market-radar - Doit détecter une pénurie critique et suggérer un multiplicateur 1.5x")
    void shouldAnalyzeMarketRadarAndDetectCriticalShortage() throws Exception {
        Skill neo4j = findSkill("Neo4j & Graphes");

        // 2 apprenants recherchent Neo4j mais 0 mentor disponible -> PENURIE_CRITIQUE (1.5x)
        declareSkill("learner-neo-1", neo4j.getId(), SkillType.WANTED, SkillLevel.BEGINNER);
        declareSkill("learner-neo-2", neo4j.getId(), SkillType.WANTED, SkillLevel.INTERMEDIATE);

        mockMvc.perform(get("/api/skills/market-radar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.skills[0].tensionIndex", greaterThan(0.0)));

        mockMvc.perform(get("/api/skills/market-radar")
                .param("status", "PENURIE_CRITIQUE"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.criticalShortagesCount", greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.skills[*].skillName", hasItem("Neo4j & Graphes")))
            .andExpect(jsonPath("$.skills[?(@.skillName == 'Neo4j & Graphes')].marketStatus", hasItem("PENURIE_CRITIQUE")))
            .andExpect(jsonPath("$.skills[?(@.skillName == 'Neo4j & Graphes')].suggestedCreditMultiplier", hasItem(1.5)))
            .andExpect(jsonPath("$.skills[?(@.skillName == 'Neo4j & Graphes')].pedagogicalRarityScore", hasItem(100)))
            .andExpect(jsonPath("$.skills[?(@.skillName == 'Neo4j & Graphes')].pedagogicalRarityLabel", hasItem("Très rare")));
    }

    @Test
    @DisplayName("GET /api/skills/duplicates & POST /api/skills/merge (ADMIN) - Détection et fusion propre des doublons")
    void shouldDetectAndMergeDuplicateSkills() throws Exception {
        Skill officialSpring = findSkill("Spring Boot");
        var adminJwt = jwt()
            .jwt(j -> j.subject("admin-merge-1"))
            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // 1. Créer un doublon lexical "SpringBoot"
        String createdJson = mockMvc.perform(post("/api/skills")
                .with(adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new SkillRequest("SpringBoot", "Doublon sans espace", officialSpring.getCategory().getId())
                )))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long duplicateSkillId = objectMapper.readTree(createdJson).get("id").asLong();

        // Déclarer un UserSkill sur le doublon
        declareSkill("user-on-dup", duplicateSkillId, SkillType.OFFERED, SkillLevel.EXPERT);

        // 2. Non-ADMIN interdit sur /duplicates (403)
        mockMvc.perform(get("/api/skills/duplicates").with(userJwt("simple-user")))
            .andExpect(status().isForbidden());

        // 3. ADMIN détecte "SpringBoot" <-> "Spring Boot" avec 100% de similarité
        mockMvc.perform(get("/api/skills/duplicates").with(adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].sourceSkillName", hasItem("SpringBoot")))
            .andExpect(jsonPath("$[?(@.sourceSkillName == 'SpringBoot')].targetSkillName", hasItem("Spring Boot")))
            .andExpect(jsonPath("$[?(@.sourceSkillName == 'SpringBoot')].similarityScore", hasItem(100)));

        // 4. ADMIN fusionne SpringBoot -> Spring Boot (réaffecte le UserSkill + supprime SpringBoot)
        mockMvc.perform(post("/api/skills/merge")
                .with(adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SkillMergeRequest(duplicateSkillId, officialSpring.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sourceSkillName", is("SpringBoot")))
            .andExpect(jsonPath("$.targetSkillName", is("Spring Boot")))
            .andExpect(jsonPath("$.reassignedUserSkills", is(1)));

        // 5. La compétence doublon n'existe plus (404)
        mockMvc.perform(get("/api/skills/{id}", duplicateSkillId))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST/GET/DELETE endorsements & top-mentors - Règles métier et évolution dynamique du badge Mentor")
    void shouldManagePeerEndorsementsAndMentorBadges() throws Exception {
        Skill angular = findSkill("Angular");

        Long mentorOfferId = declareSkill("mentor-amal", angular.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        declareSkill("mentor-zero-endorse", angular.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        Long wantedId = declareSkill("learner-sami", angular.getId(), SkillType.WANTED, SkillLevel.BEGINNER);

        // 1. Auto-endorsement interdit (400 Bad Request)
        mockMvc.perform(post("/api/user-skills/{id}/endorse", mentorOfferId)
                .with(userJwt("mentor-amal"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new EndorsementRequest("Auto test"))))
            .andExpect(status().isBadRequest());

        // 2. Endorsement sur une compétence WANTED interdit (400 Bad Request)
        mockMvc.perform(post("/api/user-skills/{id}/endorse", wantedId)
                .with(userJwt("mentor-amal")))
            .andExpect(status().isBadRequest());

        // 3. Premier endorsement -> CONFIRME (count = 1)
        mockMvc.perform(post("/api/user-skills/{id}/endorse", mentorOfferId)
                .with(userJwt("peer-1"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new EndorsementRequest("Super explication sur Angular !"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.endorsementCount", is(1)))
            .andExpect(jsonPath("$.mentorBadge", is("CONFIRME")))
            .andExpect(jsonPath("$.endorsedByMe", is(true)));

        // 4. Doublon par le même pair -> 409 Conflict
        mockMvc.perform(post("/api/user-skills/{id}/endorse", mentorOfferId)
                .with(userJwt("peer-1")))
            .andExpect(status().isConflict());

        // 5. 2e et 3e endorsements -> passage automatique au badge MENTOR_VERIFIE (count = 3)
        mockMvc.perform(post("/api/user-skills/{id}/endorse", mentorOfferId).with(userJwt("peer-2")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.endorsementCount", is(2)))
            .andExpect(jsonPath("$.mentorBadge", is("CONFIRME")));

        mockMvc.perform(post("/api/user-skills/{id}/endorse", mentorOfferId).with(userJwt("peer-3")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.endorsementCount", is(3)))
            .andExpect(jsonPath("$.mentorBadge", is("MENTOR_VERIFIE")))
            .andExpect(jsonPath("$.mentorBadgeLabel", is("Mentor Vérifié")));

        // 6. Vérifier le classement Top Mentors pour Angular (décroissant par endorsements + endorsedByMe)
        mockMvc.perform(get("/api/user-skills/top-mentors")
                .param("skillId", angular.getId().toString())
                .with(userJwt("peer-1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].mentorUserId", is("mentor-amal")))
            .andExpect(jsonPath("$[0].endorsementCount", is(3)))
            .andExpect(jsonPath("$[0].mentorBadge", is("MENTOR_VERIFIE")))
            .andExpect(jsonPath("$[0].endorsedByMe", is(true)))
            .andExpect(jsonPath("$[1].mentorUserId", is("mentor-zero-endorse")))
            .andExpect(jsonPath("$[1].endorsementCount", is(0)))
            .andExpect(jsonPath("$[1].endorsedByMe", is(false)));

        // 2.5 Vérifier que GET /api/user-skills renvoie bien endorsedByMe=true pour peer-1
        mockMvc.perform(get("/api/user-skills")
                .param("skillId", angular.getId().toString())
                .param("type", "OFFERED")
                .with(userJwt("peer-1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[?(@.userId == 'mentor-amal')].endorsedByMe", hasItem(true)))
            .andExpect(jsonPath("$.content[?(@.userId == 'mentor-zero-endorse')].endorsedByMe", hasItem(false)));

        // 7. Retrait d'un endorsement -> 204 No Content et retour à count = 2 (CONFIRME)
        mockMvc.perform(delete("/api/user-skills/{id}/endorse", mentorOfferId).with(userJwt("peer-3")))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/user-skills/{id}/endorsements", mentorOfferId).with(userJwt("peer-3")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.endorsementCount", is(2)))
            .andExpect(jsonPath("$.mentorBadge", is("CONFIRME")))
            .andExpect(jsonPath("$.endorsedByMe", is(false)));
    }

    @Test
    @DisplayName("DELETE /api/skills/{id} référencée -> 409 Conflict & Enum JSON invalide -> 400 Bad Request")
    void shouldReturnClean409And400InsteadOf500() throws Exception {
        Skill springBoot = findSkill("Spring Boot");
        var adminJwt = jwt()
            .jwt(j -> j.subject("admin-guard"))
            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // Créer un UserSkill sur Spring Boot -> la suppression de la compétence doit renvoyer 409 (pas 500)
        declareSkill("member-ref-check", springBoot.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        mockMvc.perform(delete("/api/skills/{id}", springBoot.getId()).with(adminJwt))
            .andExpect(status().isConflict());

        // Envoyer une valeur d'enum invalide ("ADVANCED") -> 400 Bad Request (pas 500)
        String badJson = "{\"skillId\":" + springBoot.getId() + ",\"type\":\"OFFERED\",\"level\":\"ADVANCED\"}";
        mockMvc.perform(post("/api/user-skills")
                .with(userJwt("member-bad-enum"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(badJson))
            .andExpect(status().isBadRequest());

        // Paramètre obligatoire manquant ou mauvais type -> 400 Bad Request (pas 500)
        mockMvc.perform(get("/api/user-skills/members").with(userJwt("member-ref-check")))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/skills/not-a-number").with(userJwt("member-ref-check")))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET/POST/DELETE /api/skills/{id}/path & prerequisites - Parcours pédagogique, personnalisation et détection de cycles")
    void shouldManageSkillPathAndPreventCycles() throws Exception {
        Skill ml = findSkill("Machine Learning");
        Skill python = findSkill("Python Data Science");
        Skill angular = findSkill("Angular");
        Skill react = findSkill("React");
        var adminJwt = jwt()
            .jwt(j -> j.subject("admin-path"))
            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        // 1. Lecture publique du parcours de Machine Learning -> Python Data Science prérequis initialisé
        mockMvc.perform(get("/api/skills/{id}/path", ml.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.skillName", is("Machine Learning")))
            .andExpect(jsonPath("$.totalPrerequisites", greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.prerequisites[*].skillName", hasItem("Python Data Science")))
            .andExpect(jsonPath("$.readinessPercent", is(0)));

        // 2. Lecture connectée après avoir déclaré Python Data Science en OFFERED -> 100% prêt
        declareSkill("learner-path-ready", python.getId(), SkillType.OFFERED, SkillLevel.EXPERT);
        mockMvc.perform(get("/api/skills/{id}/path", ml.getId())
                .with(userJwt("learner-path-ready")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.masteredPrerequisites", is(1)))
            .andExpect(jsonPath("$.readinessPercent", is(100)))
            .andExpect(jsonPath("$.prerequisites[?(@.skillName == 'Python Data Science')].alreadyMastered", hasItem(true)));

        // 3. Python Data Science doit lister Machine Learning dans nextSkills
        mockMvc.perform(get("/api/skills/{id}/path", python.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nextSkills[*].skillName", hasItem("Machine Learning")));

        // 4. Non-ADMIN interdit sur POST prerequisites (403)
        mockMvc.perform(post("/api/skills/{id}/prerequisites", react.getId())
                .with(userJwt("simple-user"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SkillPrerequisiteRequest(angular.getId(), "Test", false))))
            .andExpect(status().isForbidden());

        // 5. Détection de cycle : ajouter Machine Learning comme prérequis de Python Data Science -> 400
        mockMvc.perform(post("/api/skills/{id}/prerequisites", python.getId())
                .with(adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SkillPrerequisiteRequest(ml.getId(), "Cycle interdit", false))))
            .andExpect(status().isBadRequest());

        // 6. Ajout valide par ADMIN puis suppression
        mockMvc.perform(post("/api/skills/{id}/prerequisites", react.getId())
                .with(adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new SkillPrerequisiteRequest(angular.getId(), "Composants web", false))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.prerequisites[*].skillName", hasItem("Angular")));

        mockMvc.perform(delete("/api/skills/{id}/prerequisites/{prereqId}", react.getId(), angular.getId())
                .with(adminJwt))
            .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("GET /api/user-skills/me/stale & PATCH /api/user-skills/{id}/refresh - Détection d'offres inactives et actualisation")
    void shouldDetectStaleOffersAndRefreshAvailability() throws Exception {
        Skill docker = findSkill("Docker");
        Skill figma = findSkill("Figma UI/UX");
        var adminJwt = jwt()
            .jwt(j -> j.subject("admin-stale"))
            .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        Long offeredId = declareSkill("mentor-stale-1", docker.getId(), SkillType.OFFERED, SkillLevel.INTERMEDIATE);
        Long wantedId = declareSkill("mentor-stale-1", figma.getId(), SkillType.WANTED, SkillLevel.BEGINNER);

        // Vieillir l'offre de 120 jours directement en base pour simuler une offre « fantôme »
        Instant oldDate = Instant.now().minus(120, ChronoUnit.DAYS);
        entityManager.createQuery("UPDATE UserSkill us SET us.updatedAt = :oldDate WHERE us.id = :id")
            .setParameter("oldDate", oldDate)
            .setParameter("id", offeredId)
            .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        // 1. Rapport personnel : 1 offre STALE détectée (seuil 90 jours)
        mockMvc.perform(get("/api/user-skills/me/stale")
                .param("days", "90")
                .with(userJwt("mentor-stale-1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.thresholdDays", is(90)))
            .andExpect(jsonPath("$.totalActiveOffered", is(1)))
            .andExpect(jsonPath("$.staleCount", is(1)))
            .andExpect(jsonPath("$.offers[0].userSkillId", is(offeredId.intValue())))
            .andExpect(jsonPath("$.offers[0].freshnessStatus", is("STALE")))
            .andExpect(jsonPath("$.offers[0].daysSinceUpdate", greaterThanOrEqualTo(119)));

        // 2. Rapport global ADMIN : 403 pour USER, 200 pour ADMIN
        mockMvc.perform(get("/api/skills/stale-offers").param("days", "90").with(userJwt("mentor-stale-1")))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/skills/stale-offers").param("days", "90").with(adminJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.staleCount", greaterThanOrEqualTo(1)));

        // 3. Rafraîchir une compétence WANTED est interdit (400)
        mockMvc.perform(patch("/api/user-skills/{id}/refresh", wantedId).with(userJwt("mentor-stale-1")))
            .andExpect(status().isBadRequest());

        // 4. Confirmer la disponibilité de l'offre -> redevient FRESH immédiatement
        mockMvc.perform(patch("/api/user-skills/{id}/refresh", offeredId).with(userJwt("mentor-stale-1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id", is(offeredId.intValue())));

        mockMvc.perform(get("/api/user-skills/me/stale")
                .param("days", "90")
                .with(userJwt("mentor-stale-1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.staleCount", is(0)))
            .andExpect(jsonPath("$.freshCount", is(1)))
            .andExpect(jsonPath("$.offers[0].freshnessStatus", is("FRESH")));
    }

    private Skill findSkill(String name) {
        return skillRepository.findByNameIgnoreCase(name)
            .orElseThrow(() -> new IllegalStateException("Compétence introuvable : " + name));
    }

    private Long declareSkill(String userId, Long skillId, SkillType type, SkillLevel level) throws Exception {
        UserSkillRequest req = new UserSkillRequest(skillId, type, level, "Test avancé " + userId);
        String body = mockMvc.perform(post("/api/user-skills")
                .with(userJwt(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor userJwt(String userId) {
        return jwt()
            .jwt(j -> j.subject(userId))
            .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }
}

package tn.esprit.exchangeservice.Repositories;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.exchangeservice.Entities.Participant;

import java.time.Instant;
import java.util.List;

public interface ParticipantRepository extends Repository<Participant, String> {

    /** Une seule requête, sûre en cas d'appels simultanés ; un JWT plus ancien n'écrase pas un nom plus récent. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO participants (keycloak_id, first_name, last_name, updated_at)
            VALUES (:keycloakId, :firstName, :lastName, :issuedAt)
            ON CONFLICT (keycloak_id) DO UPDATE
            SET first_name = EXCLUDED.first_name,
                last_name = EXCLUDED.last_name,
                updated_at = EXCLUDED.updated_at
            WHERE participants.updated_at < EXCLUDED.updated_at
            """)
    void record(
            @Param("keycloakId") String keycloakId,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("issuedAt") Instant issuedAt
    );

    /** Partenaires connus des échanges de l'utilisateur, sans doublon. */
    @Transactional(readOnly = true)
    @Query("""
            SELECT p FROM Participant p
            WHERE p.keycloakId IN (
                SELECT e.receiverKeycloakId FROM Exchange e WHERE e.requesterKeycloakId = :userId
            )
            OR p.keycloakId IN (
                SELECT e.requesterKeycloakId FROM Exchange e WHERE e.receiverKeycloakId = :userId
            )
            """)
    List<Participant> findPartnersOf(@Param("userId") String userId);
}

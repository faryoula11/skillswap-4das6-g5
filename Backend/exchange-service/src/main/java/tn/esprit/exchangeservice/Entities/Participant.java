package tn.esprit.exchangeservice.Entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Copie locale du nom d'un membre, lue dans son JWT. Keycloak reste la référence.
 * En lecture seule : seul ParticipantRepository.record écrit dans cette table (voir sql/V002).
 */
@Entity
@Table(name = "participants")
public class Participant {

    @Id
    @Column(name = "keycloak_id")
    private String keycloakId;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    /** Date d'émission du JWT dont vient le nom. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Participant() {
    }

    public Participant(String keycloakId, String firstName, String lastName, Instant updatedAt) {
        this.keycloakId = keycloakId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.updatedAt = updatedAt;
    }

    public String getKeycloakId() {
        return keycloakId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

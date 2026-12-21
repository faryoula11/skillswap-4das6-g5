package tn.esprit.exchangeservice.Services;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import tn.esprit.exchangeservice.Repositories.ParticipantRepository;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ParticipantServiceTest {

    private static final Instant ISSUED_AT = Instant.parse("2026-12-20T10:00:00Z");

    private final ParticipantRepository repository = mock(ParticipantRepository.class);
    private final ParticipantService service = new ParticipantService(repository);

    @Test
    void writesOnlyWhenTheNameIsNewOrChanged() {
        service.record(jwt("Lina", "Ben Ali"));
        service.record(jwt("Lina", "Ben Ali"));
        verify(repository, times(1)).record("learner", "Lina", "Ben Ali", ISSUED_AT);

        service.record(jwt(" Lina ", "Trabelsi"));
        verify(repository).record("learner", "Lina", "Trabelsi", ISSUED_AT);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void keepsTheKnownNameWhenTheTokenHasNone() {
        service.record(jwt(null, null));
        service.record(jwt(" ", ""));
        verifyNoInteractions(repository);
    }

    @Test
    void neverStoresAnEmailAddress() {
        service.record(jwt("lina@example.com", "Ben Ali"));
        verify(repository).record("learner", null, "Ben Ali", ISSUED_AT);

        service.record(jwt("lina@example.com", null));
        verifyNoMoreInteractions(repository);
    }

    @Test
    void aFailureIsIgnoredThenRetried() {
        doThrow(new IllegalStateException("base indisponible")).doNothing()
                .when(repository).record(any(), any(), any(), any());

        assertDoesNotThrow(() -> service.record(jwt("Lina", "Ben Ali")));
        service.record(jwt("Lina", "Ben Ali"));
        verify(repository, times(2)).record("learner", "Lina", "Ben Ali", ISSUED_AT);
    }

    private Jwt jwt(String firstName, String lastName) {
        return Jwt.withTokenValue("token").header("alg", "none").subject("learner").issuedAt(ISSUED_AT)
                .claim("preferred_username", "lina@example.com").claim("email", "lina@example.com")
                .claims(claims -> {
                    if (firstName != null) claims.put("given_name", firstName);
                    if (lastName != null) claims.put("family_name", lastName);
                })
                .build();
    }
}

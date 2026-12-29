package tn.esprit.exchangeservice.Services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import tn.esprit.exchangeservice.Repositories.ParticipantRepository;
import tn.esprit.exchangeservice.dto.PartnerResponse;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ParticipantService {

    private static final Logger log = LoggerFactory.getLogger(ParticipantService.class);

    private static final int MAX_CACHED = 1_000;
    private static final int MAX_NAME_LENGTH = 255;

    private record Name(String first, String last) {}

    private final ParticipantRepository repository;

    /** Derniers noms enregistrés : évite une écriture à chaque requête d'un même membre. */
    private final Map<String, Name> recorded = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Name> eldest) {
                    return size() > MAX_CACHED;
                }
            }
    );

    public ParticipantService(ParticipantRepository repository) {
        this.repository = repository;
    }

    /** Retient le nom porté par un JWT déjà validé. N'échoue jamais : un nom manquant ne bloque pas la requête. */
    public void record(Jwt jwt) {

        String userId = jwt.getSubject();
        Name name = new Name(
                nameClaim(jwt, "given_name"),
                nameClaim(jwt, "family_name")
        );

        // Sans nom dans le JWT, celui déjà connu est conservé
        if (userId == null || jwt.getIssuedAt() == null
                || (name.first() == null && name.last() == null)
                || name.equals(recorded.get(userId))) {
            return;
        }

        try {
            repository.record(userId, name.first(), name.last(), jwt.getIssuedAt());
            recorded.put(userId, name);

        } catch (RuntimeException e) {
            // Ni le nom ni l'identifiant ne sont journalisés
            log.warn("Nom d'un participant non enregistré : {}", e.getClass().getSimpleName());
        }
    }

    public List<PartnerResponse> getPartners(String userId) {
        return repository.findPartnersOf(userId)
                .stream()
                .map(PartnerResponse::of)
                .toList();
    }

    /** Une adresse e-mail saisie à la place d'un nom n'est pas retenue. */
    private static String nameClaim(Jwt jwt, String claim) {

        if (!(jwt.getClaims().get(claim) instanceof String value)) {
            return null;
        }

        String name = value.strip();
        return name.isEmpty() || name.contains("@") || name.length() > MAX_NAME_LENGTH
                ? null
                : name;
    }
}

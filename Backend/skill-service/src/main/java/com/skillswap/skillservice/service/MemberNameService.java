package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.MemberNameResponse;
import com.skillswap.skillservice.model.MemberName;
import com.skillswap.skillservice.repository.MemberNameRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Annuaire des noms des membres : enregistrés depuis le JWT, lus par identifiant. */
@Service
public class MemberNameService {

    private static final Logger log = LoggerFactory.getLogger(MemberNameService.class);
    private static final int MAX_NAME_LENGTH = 120;
    /** Au plus 100 noms par requête de lecture. */
    public static final int MAX_IDS = 100;

    private final MemberNameRepository repository;
    /** Dernier nom enregistré pour chaque membre : évite une écriture à chaque requête. */
    private final Map<String, String> recorded = new ConcurrentHashMap<>();

    public MemberNameService(MemberNameRepository repository) {
        this.repository = repository;
    }

    /** Retient le nom porté par un JWT déjà validé. N'échoue jamais : un nom manquant ne bloque pas la requête. */
    public void record(Jwt jwt) {
        String userId = jwt.getSubject();
        String name = displayName(jwt);
        if (userId == null || userId.isBlank() || name == null || name.equals(recorded.get(userId))) {
            return;
        }
        try {
            repository.save(new MemberName(userId.trim(), name));
            recorded.put(userId, name);
        } catch (RuntimeException e) {
            log.warn("Nom d'un membre non enregistré : {}", e.getClass().getSimpleName());
        }
    }

    public List<MemberNameResponse> findNames(Collection<String> userIds) {
        List<String> ids = userIds.stream().filter(id -> id != null && !id.isBlank()).distinct().limit(MAX_IDS).toList();
        return repository.findAllById(ids).stream()
                .map(m -> new MemberNameResponse(m.getUserId(), m.getDisplayName()))
                .toList();
    }

    private static String displayName(Jwt jwt) {
        for (String claim : List.of("name", "preferred_username")) {
            if (jwt.getClaims().get(claim) instanceof String value && !value.isBlank() && !value.contains("@")) {
                String trimmed = value.trim();
                return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
            }
        }
        return null;
    }
}

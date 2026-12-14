package tn.esprit.skillswap.learning.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.skillswap.learning.dto.BadgeRequest;
import tn.esprit.skillswap.learning.dto.BadgeResponse;
import tn.esprit.skillswap.learning.dto.UserBadgeResponse;
import tn.esprit.skillswap.learning.exception.DuplicateResourceException;
import tn.esprit.skillswap.learning.exception.ForbiddenException;
import tn.esprit.skillswap.learning.exception.ResourceNotFoundException;
import tn.esprit.skillswap.learning.model.Badge;
import tn.esprit.skillswap.learning.repository.BadgeRepository;
import tn.esprit.skillswap.learning.repository.UserBadgeRepository;

import java.util.List;

/** Catalogue des badges (ecriture reservee a l'ADMIN) et badges obtenus par un apprenant. */
@Service
public class BadgeService {

    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;

    public BadgeService(BadgeRepository badges, UserBadgeRepository userBadges) {
        this.badges = badges;
        this.userBadges = userBadges;
    }

    @Transactional(readOnly = true)
    public List<BadgeResponse> list() {
        return badges.findAllByOrderByMinScoreAsc().stream().map(Mappers::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BadgeResponse get(Long id) {
        return Mappers.toResponse(find(id));
    }

    @Transactional
    public BadgeResponse create(BadgeRequest request, boolean admin) {
        requireAdmin(admin);
        if (badges.existsByCode(request.code())) {
            throw new DuplicateResourceException("code", "Un badge avec ce code existe deja");
        }
        Badge badge = new Badge(request.code(), request.name().trim(), request.description(), request.minScore());
        return Mappers.toResponse(badges.save(badge));
    }

    @Transactional
    public BadgeResponse update(Long id, BadgeRequest request, boolean admin) {
        requireAdmin(admin);
        Badge badge = find(id);
        if (badges.existsByCodeAndIdNot(request.code(), id)) {
            throw new DuplicateResourceException("code", "Un badge avec ce code existe deja");
        }
        badge.setCode(request.code());
        badge.setName(request.name().trim());
        badge.setDescription(request.description());
        badge.setMinScore(request.minScore());
        return Mappers.toResponse(badge);
    }

    @Transactional
    public void delete(Long id, boolean admin) {
        requireAdmin(admin);
        badges.delete(find(id));
    }

    @Transactional(readOnly = true)
    public List<UserBadgeResponse> myBadges(String learnerId) {
        return userBadges.findByLearnerIdOrderByAwardedAtDesc(learnerId).stream().map(Mappers::toResponse).toList();
    }

    private Badge find(Long id) {
        return badges.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Badge " + id + " introuvable"));
    }

    private void requireAdmin(boolean admin) {
        if (!admin) {
            throw new ForbiddenException("Action reservee au role ADMIN.");
        }
    }
}

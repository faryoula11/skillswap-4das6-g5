package tn.esprit.exchangeservice.dto;

import java.util.List;

/** Page d'offres renvoyée par Skill Service (champs utilisés ici). */
public record SkillOfferPage(List<SkillOffer> content) {

    public record SkillOffer(
            String userId,
            Long skillId,
            String type,
            boolean active
    ) {}

    public boolean hasActiveOffer(String teacherId, Long skillId) {
        return content != null && content.stream().anyMatch(offer ->
                offer.active()
                        && "OFFERED".equals(offer.type())
                        && teacherId.equals(offer.userId())
                        && skillId.equals(offer.skillId())
        );
    }
}

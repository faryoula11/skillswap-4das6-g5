package tn.esprit.skillswap.learning.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.skillswap.learning.dto.ProgressResponse;
import tn.esprit.skillswap.learning.repository.ProgressRepository;

import java.util.List;

/** Suivi de la progression de chaque apprenant (une ligne par competence). */
@Service
public class ProgressService {

    private final ProgressRepository progress;

    public ProgressService(ProgressRepository progress) {
        this.progress = progress;
    }

    @Transactional(readOnly = true)
    public List<ProgressResponse> myProgress(String learnerId) {
        return progress.findByLearnerIdOrderBySkillIdAsc(learnerId).stream().map(Mappers::toResponse).toList();
    }
}

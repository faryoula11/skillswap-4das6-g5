package tn.esprit.skillswap.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.Certificate;
import tn.esprit.skillswap.learning.model.CertificateStatus;

import java.util.List;
import java.util.Optional;

public interface CertificateRepository extends JpaRepository<Certificate, Long> {

    Optional<Certificate> findByCode(String code);

    boolean existsByCode(String code);

    long countByStatus(CertificateStatus status);

    boolean existsByLearnerIdAndSkillIdAndStatus(String learnerId, Long skillId, CertificateStatus status);

    List<Certificate> findByLearnerIdAndSkillIdAndStatus(String learnerId, Long skillId, CertificateStatus status);

    List<Certificate> findByLearnerIdOrderByIssuedAtDesc(String learnerId);

    List<Certificate> findAllByOrderByIssuedAtDesc();
}

package tn.esprit.skillswap.learning.model;

/** Un certificat est valide tant qu'il n'est pas revoque (par un ADMIN ou quand la competence est retiree). */
public enum CertificateStatus {
    VALID,
    REVOKED
}

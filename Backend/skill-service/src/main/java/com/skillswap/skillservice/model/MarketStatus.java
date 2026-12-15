package com.skillswap.skillservice.model;

/**
 * Statut économique d'une compétence sur le marché SkillSwap,
 * calculé à partir du ratio Demande (WANTED) / Offre (OFFERED).
 */
public enum MarketStatus {
    PENURIE_CRITIQUE,
    HAUTE_DEMANDE,
    EQUILIBRE,
    SATURE,
    INACTIF
}

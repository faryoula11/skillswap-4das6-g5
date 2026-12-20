from pydantic import BaseModel, Field


class RecommendedSkillResponse(BaseModel):
    skillId: int = Field(description="Identifiant de la compétence")
    skillName: str = Field(description="Nom de la compétence")
    similarPeersCount: int = Field(description="Nombre de membres similaires ayant appris/maîtrisé cette compétence")
    availableMentorsCount: int = Field(description="Nombre de mentors offrant actuellement cette compétence")
    reason: str = Field(description="Explication lisible de la recommandation")


class RecommendedTeacherResponse(BaseModel):
    userId: str = Field(description="Identifiant Keycloak (sub) du mentor")
    skillId: int = Field(description="Identifiant de la compétence")
    skillName: str = Field(description="Nom de la compétence")
    level: str = Field(description="Niveau déclaré par le mentor (BEGINNER, INTERMEDIATE, EXPERT)")
    averageRating: float = Field(description="Note moyenne reçue via les avis (RATED)")
    completedExchanges: int = Field(description="Nombre d'échanges enseignés (TAUGHT)")


class GraphStatsResponse(BaseModel):
    totalMembers: int = Field(description="Nombre total de nœuds Member")
    totalSkills: int = Field(description="Nombre total de nœuds Skill")
    totalOffersRelations: int = Field(description="Nombre de relations OFFERS (skill-service)")
    totalWantsRelations: int = Field(description="Nombre de relations WANTS (skill-service)")
    totalLearnedRelations: int = Field(description="Nombre de relations LEARNED (exchange-service)")
    totalRatedRelations: int = Field(description="Nombre de relations RATED (review-service)")

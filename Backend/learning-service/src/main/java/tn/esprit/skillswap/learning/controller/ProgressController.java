package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.skillswap.learning.dto.ProgressResponse;
import tn.esprit.skillswap.learning.service.ProgressService;
import tn.esprit.skillswap.learning.util.Auth;

import java.util.List;

@RestController
@RequestMapping("/api/progress")
@Tag(name = "Progression", description = "Suivi de la progression de l'apprenant par competence")
public class ProgressController {

    private final ProgressService service;

    public ProgressController(ProgressService service) {
        this.service = service;
    }

    /** 200, 401 - Ma progression : une ligne par competence (meilleur score, tentatives, validation). */
    @GetMapping("/me")
    public List<ProgressResponse> mine(@RequestHeader(Auth.USER_ID) String userId) {
        return service.myProgress(userId);
    }
}

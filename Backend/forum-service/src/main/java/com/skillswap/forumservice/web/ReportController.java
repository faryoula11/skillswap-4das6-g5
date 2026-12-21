package com.skillswap.forumservice.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.skillswap.forumservice.dto.PageResponse;
import com.skillswap.forumservice.dto.ReportDecisionRequest;
import com.skillswap.forumservice.dto.ReportRequest;
import com.skillswap.forumservice.dto.ReportResponse;
import com.skillswap.forumservice.entity.ReportStatus;
import com.skillswap.forumservice.security.CurrentUserProvider;
import com.skillswap.forumservice.service.ForumService;

@RestController
@RequestMapping("/api/forum")
@Tag(name = "Modération", description = "Signalements et décisions de l'administrateur")
public class ReportController {

    private final ForumService forumService;
    private final CurrentUserProvider currentUser;

    public ReportController(ForumService forumService, CurrentUserProvider currentUser) {
        this.forumService = forumService;
        this.currentUser = currentUser;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Signaler un sujet ou une réponse")
    public ReportResponse report(@Valid @RequestBody ReportRequest request) {
        return forumService.report(request, currentUser.require());
    }

    @GetMapping("/admin/reports")
    @Operation(summary = "Lister les signalements (ADMIN)")
    public PageResponse<ReportResponse> list(@RequestParam(required = false) ReportStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return forumService.listReports(status, page, size, currentUser.require());
    }

    @PatchMapping("/admin/reports/{id}")
    @Operation(summary = "Traiter un signalement (ADMIN)", description = "accepted=true et removeContent=true suppriment le contenu signalé.")
    public ReportResponse decide(@PathVariable Long id, @Valid @RequestBody ReportDecisionRequest decision) {
        return forumService.decideReport(id, decision, currentUser.require());
    }
}

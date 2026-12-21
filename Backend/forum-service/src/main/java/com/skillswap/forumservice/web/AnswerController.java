package com.skillswap.forumservice.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.skillswap.forumservice.dto.AnswerRequest;
import com.skillswap.forumservice.dto.AnswerResponse;
import com.skillswap.forumservice.dto.VoteRequest;
import com.skillswap.forumservice.security.CurrentUserProvider;
import com.skillswap.forumservice.service.ForumService;

@RestController
@RequestMapping("/api/forum/answers")
@Tag(name = "Réponses", description = "Modifier, supprimer, voter, choisir la meilleure réponse")
public class AnswerController {

    private final ForumService forumService;
    private final CurrentUserProvider currentUser;

    public AnswerController(ForumService forumService, CurrentUserProvider currentUser) {
        this.forumService = forumService;
        this.currentUser = currentUser;
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier ma réponse")
    public AnswerResponse update(@PathVariable Long id, @Valid @RequestBody AnswerRequest request) {
        return forumService.updateAnswer(id, request, currentUser.require());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une réponse (auteur ou ADMIN)")
    public void delete(@PathVariable Long id) {
        forumService.deleteAnswer(id, currentUser.require());
    }

    @PatchMapping("/{id}/accept")
    @Operation(summary = "Choisir la meilleure réponse (auteur du sujet)", description = "Publie forum.answer.accepted.")
    public AnswerResponse accept(@PathVariable Long id) {
        return forumService.acceptAnswer(id, currentUser.require());
    }

    @PutMapping("/{id}/vote")
    @Operation(summary = "Voter pour une réponse (+1 ou -1)", description = "Un seul vote par membre : voter à nouveau remplace le vote.")
    public AnswerResponse vote(@PathVariable Long id, @Valid @RequestBody VoteRequest request) {
        return forumService.vote(id, request.value(), currentUser.require());
    }

    @DeleteMapping("/{id}/vote")
    @Operation(summary = "Retirer mon vote")
    public AnswerResponse removeVote(@PathVariable Long id) {
        return forumService.removeVote(id, currentUser.require());
    }
}

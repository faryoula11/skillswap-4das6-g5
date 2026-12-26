package com.skillswap.skillservice.controller;

import com.skillswap.skillservice.dto.MemberNameResponse;
import com.skillswap.skillservice.service.MemberNameService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user-skills/members")
@Tag(name = "Membres", description = "Noms affichés des membres (au lieu de leurs identifiants Keycloak)")
public class MemberNameController {

    private final MemberNameService memberNames;

    public MemberNameController(MemberNameService memberNames) {
        this.memberNames = memberNames;
    }

    @GetMapping
    @Operation(summary = "Noms affichés de plusieurs membres",
            description = "ids : identifiants Keycloak séparés par des virgules (100 au plus). Les membres inconnus sont absents de la réponse.")
    public List<MemberNameResponse> names(@RequestParam List<String> ids) {
        return memberNames.findNames(ids);
    }
}

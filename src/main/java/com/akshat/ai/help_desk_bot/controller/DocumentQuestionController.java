package com.akshat.ai.help_desk_bot.controller;

import com.akshat.ai.help_desk_bot.dto.DocumentEscalationResponse;
import com.akshat.ai.help_desk_bot.dto.DocumentQuestionRequest;
import com.akshat.ai.help_desk_bot.dto.DocumentQuestionResponse;
import com.akshat.ai.help_desk_bot.security.JwtUserContext;
import com.akshat.ai.help_desk_bot.service.DocumentQuestionEscalationService;
import com.akshat.ai.help_desk_bot.service.DocumentQuestionService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/knowledge")
@SecurityRequirement(name = "bearerAuth")
public class DocumentQuestionController {

    private final DocumentQuestionService questionService;
    private final DocumentQuestionEscalationService escalationService;
    private final JwtUserContext jwtUserContext;

    public DocumentQuestionController(
            DocumentQuestionService questionService,
            DocumentQuestionEscalationService escalationService,
            JwtUserContext jwtUserContext
    ) {
        this.questionService = questionService;
        this.escalationService = escalationService;
        this.jwtUserContext = jwtUserContext;
    }

    @PostMapping("/questions")
    public DocumentQuestionResponse ask(
            @Valid @RequestBody DocumentQuestionRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return questionService.ask(request.question(), jwtUserContext.getGoogleSubject(jwt));
    }

    @PostMapping("/questions/{questionId}/escalate")
    public DocumentEscalationResponse escalate(
            @PathVariable String questionId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return escalationService.escalate(
                questionId,
                jwtUserContext.getGoogleSubject(jwt),
                jwtUserContext.getUsername(jwt),
                jwtUserContext.getEmail(jwt)
        );
    }
}

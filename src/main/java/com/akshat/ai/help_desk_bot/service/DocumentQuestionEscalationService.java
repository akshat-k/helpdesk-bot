package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.dto.DocumentEscalationResponse;
import com.akshat.ai.help_desk_bot.dto.DocumentSource;
import com.akshat.ai.help_desk_bot.dto.TicketRequest;
import com.akshat.ai.help_desk_bot.entity.SharedDocumentQuestion;
import com.akshat.ai.help_desk_bot.entity.Ticket;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentQuestionRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class DocumentQuestionEscalationService {

    private static final int MAX_TICKET_TITLE_LENGTH = 255;

    private final SharedDocumentQuestionRepository questions;
    private final HelpDeskService helpDeskService;
    private final ObjectMapper objectMapper;

    public DocumentQuestionEscalationService(
            SharedDocumentQuestionRepository questions,
            HelpDeskService helpDeskService,
            ObjectMapper objectMapper
    ) {
        this.questions = questions;
        this.helpDeskService = helpDeskService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public DocumentEscalationResponse escalate(
            String questionId,
            String ownerSubject,
            String username,
            String email
    ) {
        SharedDocumentQuestion question = questions.findByIdAndOwnerSubjectForUpdate(questionId, ownerSubject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
        if (question.getEscalatedTicketId() != null) {
            return new DocumentEscalationResponse(question.getEscalatedTicketId(), "ALREADY_CREATED");
        }

        List<DocumentSource> sources = parseSources(question.getSourcesJson());
        String sourceSummary = sources.stream()
                .map(source -> "- " + source.fileName() + " (page " + source.pageNumber() + ")")
                .collect(Collectors.joining("\n"));
        String description = "Question:\n" + question.getQuestion()
                + "\n\nDocument assistant answer:\n" + question.getAnswer()
                + "\n\nReferenced sources:\n" + (sourceSummary.isBlank() ? "None" : sourceSummary);
        String title = "Knowledge base support: " + question.getQuestion().trim();
        if (title.length() > MAX_TICKET_TITLE_LENGTH) {
            title = title.substring(0, MAX_TICKET_TITLE_LENGTH);
        }

        Ticket ticket = helpDeskService.createTicket(
                TicketRequest.builder().title(title).description(description).build(),
                ownerSubject,
                username,
                email
        );
        question.setEscalatedTicketId(ticket.getId());
        questions.save(question);
        return new DocumentEscalationResponse(ticket.getId(), ticket.getStatus().name());
    }

    private List<DocumentSource> parseSources(String sourcesJson) {
        try {
            return objectMapper.readValue(sourcesJson, new TypeReference<>() {
            });
        } catch (Exception failure) {
            throw new IllegalStateException("Stored document citations are invalid", failure);
        }
    }
}

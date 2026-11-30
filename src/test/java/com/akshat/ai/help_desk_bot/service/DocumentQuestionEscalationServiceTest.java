package com.akshat.ai.help_desk_bot.service;

import com.akshat.ai.help_desk_bot.entity.SharedDocumentQuestion;
import com.akshat.ai.help_desk_bot.repository.SharedDocumentQuestionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentQuestionEscalationServiceTest {

    @Test
    void repeatedEscalationReturnsExistingTicketWithoutCreatingAnother() {
        SharedDocumentQuestionRepository questions = mock(SharedDocumentQuestionRepository.class);
        HelpDeskService helpDeskService = mock(HelpDeskService.class);
        DocumentQuestionEscalationService service =
                new DocumentQuestionEscalationService(questions, helpDeskService, new ObjectMapper());
        SharedDocumentQuestion question = new SharedDocumentQuestion();
        question.setEscalatedTicketId(42L);
        when(questions.findByIdAndOwnerSubjectForUpdate("question-1", "owner"))
                .thenReturn(Optional.of(question));

        var response = service.escalate("question-1", "owner", "user", "user@example.com");

        assertEquals(42L, response.ticketId());
        assertEquals("ALREADY_CREATED", response.status());
        verify(helpDeskService, never()).createTicket(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void preventsEscalatingAnotherUsersQuestion() {
        SharedDocumentQuestionRepository questions = mock(SharedDocumentQuestionRepository.class);
        DocumentQuestionEscalationService service = new DocumentQuestionEscalationService(
                questions,
                mock(HelpDeskService.class),
                new ObjectMapper()
        );
        when(questions.findByIdAndOwnerSubjectForUpdate("question-1", "other-owner"))
                .thenReturn(Optional.empty());

        ResponseStatusException failure = assertThrows(
                ResponseStatusException.class,
                () -> service.escalate("question-1", "other-owner", "user", "user@example.com")
        );

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
    }
}

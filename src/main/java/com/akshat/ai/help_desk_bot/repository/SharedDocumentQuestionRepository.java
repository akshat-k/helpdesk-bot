package com.akshat.ai.help_desk_bot.repository;

import com.akshat.ai.help_desk_bot.entity.SharedDocumentQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;

public interface SharedDocumentQuestionRepository extends JpaRepository<SharedDocumentQuestion, String> {

    Optional<SharedDocumentQuestion> findByIdAndOwnerSubject(String id, String ownerSubject);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from SharedDocumentQuestion q where q.id = :id and q.ownerSubject = :ownerSubject")
    Optional<SharedDocumentQuestion> findByIdAndOwnerSubjectForUpdate(
            @Param("id") String id,
            @Param("ownerSubject") String ownerSubject
    );
}

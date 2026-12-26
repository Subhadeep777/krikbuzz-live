package com.krikbuzz.live.repository;

import com.krikbuzz.live.entity.ChatMessage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatMessageRepository
        extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage>
    findTop50ByMatch_IdOrderByIdDesc(Long matchId);
}

package com.mygit.backend.repository;

import com.mygit.backend.model.User;
import com.mygit.backend.model.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserSessionRepository extends JpaRepository<UserSession, Long> {
    List<UserSession> findByUserAndRevokedFalseOrderByLastActiveAtDesc(User user);
    Optional<UserSession> findBySessionId(String sessionId);
    Optional<UserSession> findByIdAndUser(Long id, User user);
}

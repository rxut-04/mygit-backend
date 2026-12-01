package com.mygit.backend.repository;

import com.mygit.backend.model.RepoEnvVar;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RepoEnvVarRepository extends JpaRepository<RepoEnvVar, Long> {
    List<RepoEnvVar> findByRepositoryIdOrderByEnvKeyAsc(Long repositoryId);
    Optional<RepoEnvVar> findByRepositoryIdAndEnvKey(Long repositoryId, String envKey);
    long countByRepositoryId(Long repositoryId);
}

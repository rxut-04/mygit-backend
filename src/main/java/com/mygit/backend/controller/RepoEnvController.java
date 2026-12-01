package com.mygit.backend.controller;

import com.mygit.backend.model.RepoEnvVar;
import com.mygit.backend.model.Repository;
import com.mygit.backend.repository.RepoEnvVarRepository;
import com.mygit.backend.security.CustomUser;
import com.mygit.backend.service.RepositoryLookupService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.regex.Pattern;

@RestController
public class RepoEnvController {

    private static final Pattern VALID_KEY = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");
    private static final int MAX_ENV_VARS_PER_REPO = 100;

    @Autowired
    private RepositoryLookupService repoLookup;

    @Autowired
    private RepoEnvVarRepository envVars;

    private Repository resolveOwnedRepo(String name, String owner, CustomUser principal) {
        if (principal == null) return null;
        Repository repo = repoLookup.resolve(name, owner, principal);
        if (repo == null || !repo.getOwner().getId().equals(principal.getId())) {
            return null;
        }
        return repo;
    }

    private static Map<String, Object> toDto(RepoEnvVar v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getId());
        m.put("key", v.getEnvKey());
        m.put("value", v.getEnvValue());
        m.put("secret", v.isSecret());
        m.put("updatedAt", v.getUpdatedAt());
        return m;
    }

    @Transactional(readOnly = true)
    @GetMapping(value = {
            "/api/repos/{name}/env",
            "/api/repos/{owner}/{name}/env"
    }, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> listEnvVars(
            @PathVariable String name,
            @PathVariable(required = false) String owner,
            @AuthenticationPrincipal CustomUser principal
    ) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Authentication required"));
        }
        Repository repo = resolveOwnedRepo(name, owner, principal);
        if (repo == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Only repository owner can access environment variables"));
        }
        List<Map<String, Object>> list = envVars.findByRepositoryIdOrderByEnvKeyAsc(repo.getId())
                .stream()
                .map(RepoEnvController::toDto)
                .toList();
        return ResponseEntity.ok(list);
    }

    @Transactional
    @PutMapping(value = {
            "/api/repos/{name}/env",
            "/api/repos/{owner}/{name}/env"
    }, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> upsertEnvVars(
            @PathVariable String name,
            @PathVariable(required = false) String owner,
            @AuthenticationPrincipal CustomUser principal,
            @RequestBody Map<String, Object> body
    ) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Authentication required"));
        }
        Repository repo = resolveOwnedRepo(name, owner, principal);
        if (repo == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Only repository owner can modify environment variables"));
        }

        Map<String, String> incoming = new LinkedHashMap<>();
        boolean defaultSecret = body != null && body.get("secret") instanceof Boolean b ? b : true;

        if (body != null && body.get("envText") instanceof String envText && !envText.isBlank()) {
            for (String rawLine : envText.split("\\R")) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("export ")) line = line.substring(7).trim();
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if ((v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2)
                        || (v.startsWith("'") && v.endsWith("'") && v.length() >= 2)) {
                    v = v.substring(1, v.length() - 1);
                }
                if (!VALID_KEY.matcher(k).matches()) {
                    return ResponseEntity.badRequest().body(Map.of("error", "Invalid environment variable key: " + k));
                }
                incoming.put(k, v);
            }
        } else if (body != null && body.get("key") instanceof String rawKey) {
            String k = rawKey.trim();
            String v = body.get("value") != null ? String.valueOf(body.get("value")) : "";
            if (!VALID_KEY.matcher(k).matches()) {
                return ResponseEntity.badRequest().body(Map.of("error", "Key must match [A-Za-z_][A-Za-z0-9_]*"));
            }
            incoming.put(k, v);
        }

        if (incoming.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No valid KEY=VALUE pairs provided"));
        }

        long existingCount = envVars.countByRepositoryId(repo.getId());
        for (Map.Entry<String, String> entry : incoming.entrySet()) {
            String k = entry.getKey();
            String v = entry.getValue();
            if (v.length() > 4096) {
                return ResponseEntity.badRequest().body(Map.of("error", "Value too long for key: " + k));
            }
            RepoEnvVar record = envVars.findByRepositoryIdAndEnvKey(repo.getId(), k).orElse(null);
            if (record == null) {
                if (existingCount >= MAX_ENV_VARS_PER_REPO) {
                    return ResponseEntity.badRequest().body(Map.of("error", "Maximum " + MAX_ENV_VARS_PER_REPO + " environment variables per repository"));
                }
                record = new RepoEnvVar();
                record.setRepository(repo);
                record.setEnvKey(k);
                existingCount++;
            }
            record.setEnvValue(v);
            record.setSecret(defaultSecret);
            envVars.save(record);
        }

        List<Map<String, Object>> list = envVars.findByRepositoryIdOrderByEnvKeyAsc(repo.getId())
                .stream()
                .map(RepoEnvController::toDto)
                .toList();
        return ResponseEntity.ok(list);
    }

    @Transactional
    @DeleteMapping(value = {
            "/api/repos/{name}/env/{key}",
            "/api/repos/{owner}/{name}/env/{key}"
    }, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> deleteEnvVar(
            @PathVariable String name,
            @PathVariable(required = false) String owner,
            @PathVariable String key,
            @AuthenticationPrincipal CustomUser principal
    ) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Authentication required"));
        }
        Repository repo = resolveOwnedRepo(name, owner, principal);
        if (repo == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Only repository owner can delete environment variables"));
        }
        RepoEnvVar existing = envVars.findByRepositoryIdAndEnvKey(repo.getId(), key.trim()).orElse(null);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Environment variable not found"));
        }
        envVars.delete(existing);
        return ResponseEntity.ok(Map.of("deleted", true, "key", existing.getEnvKey()));
    }
}

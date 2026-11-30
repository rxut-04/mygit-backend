package com.mygit.backend.controller;

import com.mygit.backend.model.Repository;
import com.mygit.backend.model.RepositoryCommit;
import com.mygit.backend.model.User;
import com.mygit.backend.repository.RepositoryCommitRepository;
import com.mygit.backend.repository.RepositoryRepository;
import com.mygit.backend.repository.RepositoryStarRepository;
import com.mygit.backend.repository.UserRepository;
import com.mygit.backend.security.CustomUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;

@RestController
public class UserController {

    @Autowired
    private UserRepository users;

    @Autowired
    private RepositoryCommitRepository repoCommits;

    @Autowired
    private RepositoryRepository repos;

    @Autowired
    private RepositoryStarRepository stars;

    /**
     * Get contribution activity for a user (or authenticated user).
     */
    @Transactional(readOnly = true)
    @GetMapping(value = {
            "/api/users/{username}/contributions",
            "/api/user/contributions"
    }, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> getContributions(
            @PathVariable(required = false) String username,
            @RequestParam(required = false) String tz,
            @AuthenticationPrincipal CustomUser principal
    ) {
        User targetUser = null;
        if (username != null && !username.isBlank()) {
            targetUser = users.findByUsername(username).orElse(null);
        }
        if (targetUser == null && principal != null) {
            targetUser = users.findById(principal.getId()).orElse(null);
        }

        ZoneId zone = ZoneOffset.UTC;
        if (tz != null && !tz.isBlank()) {
            try {
                zone = ZoneId.of(tz.trim());
            } catch (Exception ignored) {}
        }

        LocalDateTime sinceUtc = LocalDateTime.now(ZoneOffset.UTC).minusDays(366);
        List<RepositoryCommit> commits = targetUser != null
                ? repoCommits.findByOwnerIdSince(targetUser.getId(), sinceUtc)
                : List.of();

        Map<String, Integer> daily = new TreeMap<>();
        int total = 0;
        for (RepositoryCommit c : commits) {
            LocalDateTime ts = c.getAuthoredAt();
            if (ts == null) continue;
            String day = ts.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate().toString();
            daily.merge(day, 1, Integer::sum);
            total++;
        }

        // Calculate accurate consecutive-day currentStreak and longestStreak in the user's timezone
        int currentStreak = 0;
        int longestStreak = 0;
        int tempStreak = 0;

        LocalDate today = LocalDate.now(zone);
        LocalDate check = daily.containsKey(today.toString()) ? today : today.minusDays(1);
        while (daily.containsKey(check.toString())) {
            currentStreak++;
            check = check.minusDays(1);
        }

        LocalDate prevDay = null;
        for (Map.Entry<String, Integer> entry : daily.entrySet()) {
            if (entry.getValue() <= 0) continue;
            LocalDate currDay = LocalDate.parse(entry.getKey());
            if (prevDay != null && prevDay.plusDays(1).equals(currDay)) {
                tempStreak++;
            } else {
                tempStreak = 1;
            }
            if (tempStreak > longestStreak) longestStreak = tempStreak;
            prevDay = currDay;
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("username", targetUser != null ? targetUser.getUsername() : "");
        resp.put("totalCommits", total);
        resp.put("currentStreak", currentStreak);
        resp.put("longestStreak", Math.max(longestStreak, currentStreak));
        resp.put("daily", daily);

        return ResponseEntity.ok(resp);
    }

    /**
     * Global developer leaderboard across all registered users.
     */
    @Transactional(readOnly = true)
    @GetMapping(value = "/api/leaderboard", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> getLeaderboard() {
        List<User> allUsers = users.findAll();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime sinceYear = now.minusDays(365);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (User u : allUsers) {
            List<Repository> userRepos = repos.findByOwnerId(u.getId());
            int reposCount = userRepos.size();
            long publicReposCount = userRepos.stream().filter(r -> !r.isPrivate()).count();
            long starsCount = stars.countStarsEarnedByOwnerId(u.getId());
            List<RepositoryCommit> commits = repoCommits.findByOwnerIdSince(u.getId(), sinceYear);
            int commitsCount = commits.size();

            // 8 weekly buckets for sparkline + recent 14d vs prior 14d momentum %
            int[] buckets = new int[8];
            int recent14 = 0;
            int prior14 = 0;
            for (RepositoryCommit c : commits) {
                LocalDateTime ts = c.getAuthoredAt();
                if (ts == null) continue;
                long daysAgo = Math.max(0, java.time.Duration.between(ts, now).toDays());
                if (daysAgo < 14) recent14++;
                else if (daysAgo < 28) prior14++;
                if (daysAgo < 56) {
                    int idx = 7 - (int) (daysAgo / 7);
                    if (idx >= 0 && idx < 8) buckets[idx]++;
                }
            }
            double trend = prior14 == 0
                    ? (recent14 > 0 ? Math.min(99.0, recent14 * 12.5) : 0.0)
                    : Math.round(((recent14 - prior14) * 100.0 / prior14) * 100.0) / 100.0;

            long score = commitsCount * 10L + starsCount * 5L + reposCount * 3L;
            List<Integer> points = new ArrayList<>(8);
            for (int b : buckets) points.add(b);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("username", u.getUsername());
            row.put("fullName", u.getFullName() != null ? u.getFullName() : u.getUsername());
            row.put("reposCount", reposCount);
            row.put("publicReposCount", publicReposCount);
            row.put("commitsCount", commitsCount);
            row.put("starsCount", starsCount);
            row.put("score", score);
            row.put("trend", trend);
            row.put("points", points);
            rows.add(row);
        }

        rows.sort((a, b) -> {
            int cmp = Long.compare(((Number) b.get("score")).longValue(), ((Number) a.get("score")).longValue());
            if (cmp != 0) return cmp;
            cmp = Integer.compare(((Number) b.get("commitsCount")).intValue(), ((Number) a.get("commitsCount")).intValue());
            if (cmp != 0) return cmp;
            return String.valueOf(a.get("username")).compareToIgnoreCase(String.valueOf(b.get("username")));
        });

        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).put("rank", i + 1);
        }

        return ResponseEntity.ok(rows);
    }
}

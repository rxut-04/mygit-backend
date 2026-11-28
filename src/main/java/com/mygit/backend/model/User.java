package com.mygit.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_user_email", columnList = "email", unique = true),
    @Index(name = "idx_user_username", columnList = "username", unique = true)
})
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(length = 120)
    private String fullName;

    @Column(length = 500)
    private String bio;

    @Column(length = 120)
    private String location;

    @Column(length = 255)
    private String website;

    @Column(columnDefinition = "boolean default true")
    private Boolean emailOnPr = true;

    @Column(columnDefinition = "boolean default true")
    private Boolean emailOnMention = true;

    @Column(columnDefinition = "boolean default false")
    private Boolean weeklyDigest = false;

    @Column(length = 1000)
    private String pinnedRepos;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public User() {
    }

    public User(String username, String email, String passwordHash) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getWebsite() {
        return website;
    }

    public void setWebsite(String website) {
        this.website = website;
    }

    public boolean isEmailOnPr() {
        return emailOnPr == null || emailOnPr;
    }

    public void setEmailOnPr(boolean emailOnPr) {
        this.emailOnPr = emailOnPr;
    }

    public boolean isEmailOnMention() {
        return emailOnMention == null || emailOnMention;
    }

    public void setEmailOnMention(boolean emailOnMention) {
        this.emailOnMention = emailOnMention;
    }

    public boolean isWeeklyDigest() {
        return Boolean.TRUE.equals(weeklyDigest);
    }

    public void setWeeklyDigest(boolean weeklyDigest) {
        this.weeklyDigest = weeklyDigest;
    }

    public String getPinnedRepos() {
        return pinnedRepos;
    }

    public void setPinnedRepos(String pinnedRepos) {
        this.pinnedRepos = pinnedRepos;
    }
}

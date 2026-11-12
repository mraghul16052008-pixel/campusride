package com.campusride.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class IdentityStore {
    private final UserRepository users;
    public IdentityStore(UserRepository users) { this.users = users; }
    public record Account(UUID id, UUID collegeId, String email, String passwordHash, long sessionVersion, String name, String studentNumber) {}
    private Account account(UserRepository.ActiveAccount a) {
        return new Account(a.getId(),a.getCollegeId(),a.getEmail(),a.getPasswordHash(),a.getSessionVersion(),a.getName(),a.getStudentNumber());
    }
    public Optional<Account> byEmail(String email) { return users.activeByEmail(email).map(this::account); }
    public Optional<Account> byId(UUID id) { return users.activeById(id).map(this::account); }
}

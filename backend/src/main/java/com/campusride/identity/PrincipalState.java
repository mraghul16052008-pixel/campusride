package com.campusride.identity;
import java.io.Serializable;
import java.util.UUID;
public record PrincipalState(UUID userId, long sessionVersion) implements Serializable {}

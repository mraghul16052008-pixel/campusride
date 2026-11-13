package com.campusride.staff;
import java.io.Serializable;
import java.util.UUID;
public record StaffPrincipal(UUID staffId, long sessionVersion) implements Serializable {}

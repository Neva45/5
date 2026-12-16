package com.edu.enrollment.security;

public record AuthPrincipal(Long userId, String role) {
    public boolean isAdmin()   { return "ADMIN".equalsIgnoreCase(role); }
    public boolean isTeacher() { return "TEACHER".equalsIgnoreCase(role); }
    public boolean isStudent() { return "STUDENT".equalsIgnoreCase(role); }
}

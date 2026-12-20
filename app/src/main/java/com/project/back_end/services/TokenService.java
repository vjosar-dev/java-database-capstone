package com.project.back_end.services;

import com.project.back_end.repo.AdminRepository;
import com.project.back_end.repo.DoctorRepository;
import com.project.back_end.repo.PatientRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

// 1. Spring-managed component, injectable into services and controllers.
@Component
public class TokenService {

    private static final long SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000;

    private final AdminRepository adminRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;

    // Secret from application.properties (jwt.secret). Must be at least 32 characters.
    @Value("${jwt.secret}")
    private String secret;

    // 2. Constructor injection of the repositories used to check users exist
    public TokenService(AdminRepository adminRepository,
                        DoctorRepository doctorRepository,
                        PatientRepository patientRepository) {
        this.adminRepository = adminRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
    }

    // 3. HMAC-SHA key built from the configured secret, used to sign and verify tokens.
    public SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // 4. Create a token whose subject is the user's identifier
    //    (username for Admin, email for Doctor and Patient), valid for 7 days.
    public String generateToken(String identifier) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + SEVEN_DAYS_MS);

        return Jwts.builder()
                .subject(identifier)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(getSigningKey())
                .compact();
    }

    // 5. Verify the token's signature and expiry, then return its subject.
    //    Throws an exception if the token is invalid, tampered with or expired.
    public String extractIdentifier(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }

    // Same as extractIdentifier; kept because the template comments call it extractEmail.
    public String extractEmail(String token) {
        return extractIdentifier(token);
    }

    // 6. true if the token is valid AND belongs to an existing user of the given role.
    public boolean validateToken(String token, String user) {
        try {
            String identifier = extractIdentifier(token);
            if (identifier == null || user == null) {
                return false;
            }

            switch (user.toLowerCase()) {
                case "admin":
                    return adminRepository.findByUsername(identifier) != null;
                case "doctor":
                    return doctorRepository.findByEmail(identifier) != null;
                case "patient":
                    return patientRepository.findByEmail(identifier) != null;
                default:
                    return false;
            }
        } catch (Exception e) {
            // Invalid signature, expired token, malformed token, etc.
            return false;
        }
    }
}
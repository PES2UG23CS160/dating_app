package com.unfold;

import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class Api {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final Connections connections; private final Auth auth;
    Api(JdbcTemplate db, PasswordEncoder passwords, JwtEncoder tokens, Connections connections, Auth auth) {
        this.db = db; this.passwords = passwords; this.tokens = tokens; this.connections=connections; this.auth=auth;
    }
    record Credentials(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(min=10,max=72) String password) {}
    record Profile(@NotBlank @Size(max=40) String name, String username, @NotNull @Past LocalDate birthDate,
        @NotBlank @Size(max=80) String city, @Pattern(regexp="Woman|Man|Nonbinary") @NotNull String gender,
        @Pattern(regexp="Everyone|Woman|Man|Nonbinary") @NotNull String interestedIn,
        @Min(18) @Max(100) int minAge, @Min(18) @Max(100) int maxAge,
        @NotBlank @Size(max=500) String bio, @NotBlank @Size(max=240) String prompt,
        @NotBlank @Size(max=200) String interests, @NotBlank @Size(max=1000) String photoUrl) {}
    record Decision(@NotNull Boolean liked) {}
    @GetMapping("/health") Map<String,String> health() { db.queryForObject("SELECT 1", Integer.class); return Map.of("status","ok"); }
    private long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    @GetMapping("/me") Map<String,Object> me(@AuthenticationPrincipal Jwt jwt) {
        var profiles = db.queryForList("SELECT * FROM profiles WHERE user_id=?",id(jwt));
        return Map.of("id",id(jwt),"admin",auth.admin(id(jwt)),"account",db.queryForMap("SELECT verified,paused,demo_pool FROM accounts WHERE id=?",id(jwt)),"consented",Boolean.TRUE.equals(db.queryForObject("SELECT consent_version IS NOT NULL FROM accounts WHERE id=?",Boolean.class,id(jwt))),"profile",profiles.isEmpty() ? Map.of() : profiles.getFirst());
    }
    @PutMapping("/me/profile") @Transactional Map<String,Object> save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Profile p) {
        db.queryForList("SELECT id FROM accounts WHERE id=? FOR UPDATE",id(jwt));
        connections.consent(id(jwt));
        ContactGuard.check(p.name(),p.bio(),p.prompt(),p.interests());
        if(auth.pilot()&&!p.city().strip().equalsIgnoreCase("Bengaluru"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"This pilot is for Bengaluru residents");
        if (Period.between(p.birthDate(),LocalDate.now()).getYears() < 18 || Period.between(p.birthDate(),LocalDate.now()).getYears() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unfold is for adults aged 18–100");
        if (p.minAge() > p.maxAge()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Minimum age must not exceed maximum age");
        String username;
        if (p.username() == null || p.username().strip().isEmpty()) {
            var existing = db.queryForList("SELECT username FROM profiles WHERE user_id=?", id(jwt));
            if (!existing.isEmpty()) {
                username = (String) existing.getFirst().get("username");
            } else {
                String slug = p.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
                if (slug.length() > 14) slug = slug.substring(0, 14);
                if (slug.isEmpty()) slug = "user";
                username = slug + "_" + id(jwt);
                if (username.length() < 3) username = "user_" + id(jwt);
            }
        } else {
            username = p.username().strip().replaceFirst("^@+", "").toLowerCase(Locale.ROOT);
            if (!username.matches("^[a-z0-9_]{3,24}$"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Username must be 3–24 characters using lowercase letters, numbers, or underscores");
        }
        if(p.photoUrl().startsWith("/api/photos/")&&!p.photoUrl().equals("/api/photos/"+id(jwt)))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Use your own photo");
        if(auth.pilot()&&!p.photoUrl().isBlank()&&!p.photoUrl().equals("/api/photos/"+id(jwt)))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Upload your photo using the photo control");
        if (!p.photoUrl().startsWith("/api/photos/") && !p.photoUrl().isBlank() && !p.photoUrl().matches("https://[^\\s]+"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Photo URL must use HTTPS");
        try {
            db.update("""
                INSERT INTO profiles(user_id,username,name,birth_date,city,gender,interested_in,min_age,max_age,bio,prompt,interests,photo_url)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(user_id) DO UPDATE SET
                username=EXCLUDED.username,name=EXCLUDED.name,birth_date=EXCLUDED.birth_date,city=EXCLUDED.city,gender=EXCLUDED.gender,
                interested_in=EXCLUDED.interested_in,min_age=EXCLUDED.min_age,max_age=EXCLUDED.max_age,
                bio=EXCLUDED.bio,prompt=EXCLUDED.prompt,interests=EXCLUDED.interests,photo_url=EXCLUDED.photo_url
                """,id(jwt),username,p.name().strip(),p.birthDate(),p.city().strip(),p.gender(),p.interestedIn(),p.minAge(),p.maxAge(),p.bio().strip(),p.prompt().strip(),p.interests().strip(),p.photoUrl().strip());
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"That username is already taken");
        }
        return me(jwt);
    }
}

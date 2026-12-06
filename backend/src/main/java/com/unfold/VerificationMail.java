package com.unfold;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service
class VerificationMail {
 final JavaMailSender mail;final String origin;
 @Value("${SMTP_FROM:hello@unfold.example}") String sender;
 VerificationMail(JavaMailSender mail,@Value("${unfold.origin}")String origin){this.mail=mail;this.origin=origin;}
 void recovery(String email,UUID token){var message=new SimpleMailMessage();message.setFrom(sender);message.setTo(email);message.setSubject("Reset your Unfold password");message.setText("Open within 15 minutes: "+origin+"/?recovery="+token);mail.send(message);}
 void send(String email,UUID token){var message=new SimpleMailMessage();message.setFrom(sender);message.setTo(email);message.setSubject("Verify your Unfold email");message.setText("Verify your email within one hour: "+origin+"/?verify="+token);mail.send(message);}
}
@RestController
class Verification {
 final JdbcTemplate db;Verification(JdbcTemplate db){this.db=db;}
 @PostMapping("/api/auth/verify") @Transactional Map<String,Boolean> verify(@RequestBody Map<String,UUID> body){var rows=db.queryForList("DELETE FROM verification WHERE token=? AND expires_at>now() RETURNING user_id",body.get("token"));if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Verification link is invalid or expired");db.update("UPDATE accounts SET verified=true WHERE id=?",rows.getFirst().get("user_id"));return Map.of("ok",true);}
}

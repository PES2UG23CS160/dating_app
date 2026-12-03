package com.unfold;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api") @Transactional
class ContentModeration {
 final JdbcTemplate db;final Auth auth;
 ContentModeration(JdbcTemplate db,Auth auth){this.db=db;this.auth=auth;}
 @PostMapping("/invitations/{id}/report") Map<String,Boolean> report(@AuthenticationPrincipal Jwt j,@PathVariable long id,@RequestBody Map<String,String> body){String reason=body.getOrDefault("reason","").strip();if(reason.isEmpty()||reason.length()>1000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);var i=db.queryForMap("SELECT * FROM list_invitations WHERE id=?",id);long u=Long.parseLong(j.getSubject());if(db.queryForObject("SELECT count(*) FROM reports WHERE reporter=? AND created_at>now()-interval '1 hour'",Integer.class,u)>=5)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);db.update("INSERT INTO reports(reporter,target,reason,evidence,invitation) VALUES (?,?,?,?,?)",u,i.get("author"),reason,i.get("description"),id);return Map.of("ok",true);}
 @PostMapping("/admin/reports/{id}/hide") Map<String,Boolean> hide(@AuthenticationPrincipal Jwt j,@PathVariable long id){long u=Long.parseLong(j.getSubject());auth.requireAdmin(u);var r=db.queryForMap("SELECT * FROM reports WHERE id=?",id);db.update("UPDATE list_invitations SET status='hidden',description='[Hidden by moderator]' WHERE id=?",r.get("invitation"));db.update("UPDATE list_replies SET status='closed' WHERE invitation=? AND status='pending'",r.get("invitation"));db.update("UPDATE reports SET status='resolved' WHERE id=?",id);db.update("INSERT INTO audit(actor,action,target) VALUES (?,'hide_content',?)",u,Long.toString(id));return Map.of("ok",true);}
}

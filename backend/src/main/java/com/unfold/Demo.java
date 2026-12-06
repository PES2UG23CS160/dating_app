package com.unfold;
import java.time.LocalDate;
import java.util.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController @RequestMapping("/api") @Transactional
class Demo {
 final JdbcTemplate db; final Auth auth;
 final Seeds seeds;
 Demo(JdbcTemplate db,Auth auth,Seeds seeds){this.seeds=seeds;this.db=db;this.auth=auth;}
 @org.springframework.beans.factory.annotation.Value("${unfold.business-demo:false}") boolean businessDemo;
 @PostMapping("/auth/demo/business/{role}") Map<String,Object> business(@PathVariable String role,HttpServletResponse response){
  if(!auth.demo()||!businessDemo||!List.of("partner","demo_admin").contains(role))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  db.execute("SELECT pg_advisory_xact_lock(991827)");
  long id=db.queryForObject("INSERT INTO accounts(email,demo_pool,verified) VALUES (?,true,true) ON CONFLICT(email) DO UPDATE SET email=excluded.email WHERE accounts.demo_pool RETURNING id",Long.class,role+"@demo.unfold.invalid");
  db.update("INSERT INTO commercial_roles VALUES (?,?) ON CONFLICT DO NOTHING",id,role);
  if(role.equals("partner"))db.update("UPDATE experience_providers SET owner=? WHERE name='Paper Fig Studio' AND owner IS NULL",id);
  return auth.issue(id,response);
 }
 @PostMapping("/auth/demo/{name}") Map<String,Object> login(@PathVariable String name,HttpServletResponse response){if(!auth.demo()||!List.of("Ananya","Dev").contains(name))throw new ResponseStatusException(HttpStatus.NOT_FOUND);db.execute("SELECT pg_advisory_xact_lock(991827)");for(String n:List.of("Ananya","Dev")){String email=n.toLowerCase()+"@demo.unfold.invalid";var existing=db.queryForList("SELECT id FROM accounts WHERE email=? AND demo_pool",email);if(existing.isEmpty()){boolean a=n.equals("Ananya");long id=db.queryForObject("INSERT INTO accounts(email,demo_pool,verified,consent_version) VALUES (?,true,true,'pilot-v1') RETURNING id",Long.class,email);db.update("INSERT INTO profiles(user_id,username,name,birth_date,city,gender,interested_in,min_age,max_age,bio,prompt,interests,photo_url) VALUES (?,?,?,?,'Bengaluru',?,?,22,32,?,'A rainy evening walk','Music, food',?)",id,n.toLowerCase(),n,LocalDate.now().minusYears(a?24:26).minusDays(10),a?"Woman":"Man",a?"Man":"Woman",a?"Architect, window-seat enthusiast, and collector of songs that feel like home.":"I cook without recipes and always have a song for the way home.",a?"/images/ananya.jpg":"/images/dev.jpg");}}db.update("UPDATE profiles SET username=lower(name),photo_url=CASE WHEN name='Ananya' THEN '/images/ananya.jpg' ELSE '/images/dev.jpg' END WHERE user_id IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");long id=db.queryForObject("SELECT id FROM accounts WHERE email=? AND demo_pool",Long.class,name.toLowerCase()+"@demo.unfold.invalid");String mockPhone=seeds.digest("demo-phone",name);if(db.update("INSERT INTO oneid VALUES (?,?,'',now(),0,true) ON CONFLICT DO NOTHING",id,mockPhone)>0)seeds.welcome(id,name.toLowerCase()+"@demo.unfold.invalid",mockPhone);return auth.issue(id,response);}
 @PostMapping("/demo/reset") Map<String,Boolean> reset(@AuthenticationPrincipal Jwt jwt){long u=Long.parseLong(jwt.getSubject());if(!auth.demo()||!Boolean.TRUE.equals(db.queryForObject("SELECT demo_pool FROM accounts WHERE id=?",Boolean.class,u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN);db.queryForList("SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid') ORDER BY id FOR UPDATE");db.update("DELETE FROM list_invitations WHERE author IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");db.update("DELETE FROM conversations WHERE low_id IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid')) AND high_id IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");db.update("DELETE FROM blocks WHERE actor IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid')) AND target IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");db.update("DELETE FROM reports WHERE reporter IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid')) AND target IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");db.update("UPDATE profiles SET username=lower(name),interested_in=CASE WHEN name='Ananya' THEN 'Man' ELSE 'Woman' END,min_age=22,max_age=32,city='Bengaluru',photo_url=CASE WHEN name='Ananya' THEN '/images/ananya.jpg' ELSE '/images/dev.jpg' END WHERE user_id IN (SELECT id FROM accounts WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid'))");db.update("UPDATE accounts SET paused=false,suspended=false WHERE demo_pool AND email IN ('ananya@demo.unfold.invalid','dev@demo.unfold.invalid')");return Map.of("ok",true);}
}

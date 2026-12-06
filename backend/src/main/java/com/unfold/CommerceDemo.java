package com.unfold;

import java.util.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @Transactional
class CommerceDemo {
    final Auth auth;final JdbcTemplate db;final Seeds seeds;
    CommerceDemo(Auth auth,JdbcTemplate db,Seeds seeds){this.auth=auth;this.db=db;this.seeds=seeds;}
    long member(String name,String gender,int used){
        String email=name.toLowerCase(Locale.ROOT)+"@demo.unfold.invalid";
        var rows=db.queryForList("SELECT id FROM accounts WHERE email=? AND demo_pool",email);
        if(!rows.isEmpty())return (long)rows.getFirst().get("id");
        long id=db.queryForObject("INSERT INTO accounts(email,verified,demo_pool,consent_version) VALUES (?,true,true,'pilot-v1') RETURNING id",Long.class,email);
        db.update("""
            INSERT INTO profiles(user_id,username,name,birth_date,city,gender,interested_in,min_age,max_age,bio,prompt,interests)
            VALUES (?,?,?,current_date-interval '36 years','Bengaluru',?,'Everyone',34,40,'I like making things with other people.','An afternoon in the studio','Art, books')
            """,id,"studio_"+name.toLowerCase(Locale.ROOT),name,gender);
        String phone=seeds.digest("demo-phone",name);
        db.update("INSERT INTO oneid(owner,phone_digest,challenge,expires_at,verified) VALUES (?,?,'',now(),true)",id,phone);
        seeds.welcome(id,email,phone);
        if(used>0)seeds.spend(seeds.wallet(id),used,"Demo feature usage","fixture/"+name,List.of("promotional"));
        return id;
    }
    @PostMapping("/api/auth/demo/dates/{name}") Map<String,Object> login(@PathVariable String name,HttpServletResponse response){
        if(!auth.demo()||!List.of("Ira","Nikhil","Fern").contains(name))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        db.execute("SELECT pg_advisory_xact_lock(991827)");
        long ira=member("Ira","Woman",70),nikhil=member("Nikhil","Man",500),fern=member("Fern","Nonbinary",0);
        var rows=db.queryForList("INSERT INTO conversations(low_id,high_id,unlocked) VALUES (least(?,?),greatest(?,?),true) ON CONFLICT DO NOTHING RETURNING id",ira,nikhil,ira,nikhil);
        if(!rows.isEmpty()){
            long inv=db.queryForObject("INSERT INTO list_invitations(author,theme,description,status) VALUES (?,'books','Six books to swap on a Sunday','matched') RETURNING id",Long.class,ira);
            long reply=db.queryForObject("INSERT INTO list_replies(invitation,respondent,item,status) VALUES (?,?,'A Room with a View','accepted') RETURNING id",Long.class,inv,nikhil);
            long list=db.queryForObject("INSERT INTO shared_lists(invitation,reply,conversation) VALUES (?,?,?) RETURNING id",Long.class,inv,reply,rows.getFirst().get("id"));
            db.update("INSERT INTO list_entries VALUES (?,1,?,'A Room with a View','',?),(?,2,?,'The Blue Umbrella','',?)",list,nikhil,UUID.randomUUID(),list,ira,UUID.randomUUID());
        }
        return auth.issue(switch(name){case "Ira"->ira;case "Fern"->fern;default->nikhil;},response);
    }
}

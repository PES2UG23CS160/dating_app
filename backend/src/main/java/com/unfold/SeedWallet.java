package com.unfold;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/seeds") @Transactional
class SeedWallet {
    final JdbcTemplate db;
    final Seeds seeds;
    final Auth auth;
    final PaymentProvider payments;final MobileVerificationProvider mobile;
    SeedWallet(JdbcTemplate db,Seeds seeds,Auth auth,PaymentProvider payments,MobileVerificationProvider mobile){this.payments=payments;this.mobile=mobile;this.db=db;this.seeds=seeds;this.auth=auth;}
    long user(Jwt j){return Long.parseLong(j.getSubject());}
    void simulation(){if(!auth.demo())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Simulation is available only in local demo mode");}
    @GetMapping Map<String,Object> overview(@AuthenticationPrincipal Jwt j){
        long u=user(j), w=seeds.wallet(u);
        var rows=db.queryForList("SELECT kind,sum(remaining) AS amount FROM seed_balances WHERE wallet=? AND (expires_at IS NULL OR expires_at>now()) GROUP BY kind",w);
        var balances=new HashMap<String,Integer>();
        rows.forEach(r->balances.put((String)r.get("kind"),((Number)r.get("amount")).intValue()));
        db.update("INSERT INTO referral_codes VALUES (?,?) ON CONFLICT DO NOTHING",u,UUID.randomUUID());
        var out=new HashMap<String,Object>();
        out.put("referral",db.queryForObject("SELECT code FROM referral_codes WHERE owner=?",UUID.class,u));
        out.put("balances",balances);
        out.put("advanced",db.queryForObject("SELECT EXISTS(SELECT FROM discovery_access WHERE owner=?)",Boolean.class,u));
        out.put("referralPolicy",db.queryForMap("SELECT * FROM referral_policy"));
        out.put("verified",db.queryForObject("SELECT EXISTS(SELECT FROM oneid WHERE owner=? AND verified)",Boolean.class,u));
        out.put("livenessAt",db.queryForList("SELECT mock_liveness_at FROM oneid WHERE owner=? AND mock_liveness_at IS NOT NULL",u).stream().findFirst().map(m->m.get("mock_liveness_at")).orElse(null));
        out.put("reviewStatus",db.queryForList("SELECT status FROM verification_reviews WHERE owner=?",u).stream().findFirst().map(m->m.get("status")).orElse(null));
        out.put("prices",db.query("SELECT feature,seeds FROM feature_prices",rs->{var m=new HashMap<String,Integer>();while(rs.next())m.put(rs.getString(1),rs.getInt(2));return m;}));
        out.put("packages",db.queryForList("SELECT * FROM recharge_packages ORDER BY paise"));
        out.put("history",db.queryForList("SELECT reason,reference,sum(delta) AS amount,max(created_at) AS time FROM seed_entries JOIN seed_lots ON lot=seed_lots.id WHERE wallet=? GROUP BY reason,reference ORDER BY time DESC LIMIT 60",w));
        out.put("lots",db.queryForList("SELECT kind,remaining,expires_at FROM seed_balances WHERE wallet=? AND expires_at>now() AND remaining>0 ORDER BY expires_at",w));
        out.put("consumed",db.queryForObject("SELECT coalesce(-sum(delta),0) FROM seed_entries JOIN seed_lots ON lot=seed_lots.id WHERE wallet=? AND reason IN ('invitation','shared_list','conversation','activity','Demo feature usage','itinerary','advanced_discovery','DateLab discount','DateLab reversal')",Long.class,w));
        out.put("orders",db.queryForList("SELECT id,seeds,paise,status FROM recharge_orders WHERE wallet=? ORDER BY created_at DESC LIMIT 30",w));
        out.put("saved",db.queryForObject("SELECT coalesce(sum(savings),0) FROM date_bookings WHERE payer=? AND status IN ('confirmed','completed')",Long.class,u));
        out.put("simulated",auth.demo());
        return out;
    }
    record Phone(@NotBlank @Size(max=30) String phone){}
    record Code(@Pattern(regexp="[0-9]{6}") @NotNull String code){}
    @PostMapping("/challenge") Map<String,String> challenge(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Phone body){
        simulation();
        long u=user(j);
        db.queryForMap("SELECT email FROM accounts JOIN profiles ON user_id=id WHERE id=? AND verified AND NOT suspended AND birth_date<=current_date-interval '18 years' FOR UPDATE",u);
        String phone=body.phone().replaceAll("[ ()-]","");
        if(!phone.matches("\\+[1-9][0-9]{7,14}"))throw Seeds.conflict("Include the country code, for example +91.");
        var challenge=mobile.issue(u,phone);
        if(db.update("""
            INSERT INTO oneid VALUES (?,?,?,now()+interval '5 minutes',0,false)
            ON CONFLICT(owner) DO UPDATE SET phone_digest=excluded.phone_digest,challenge=excluded.challenge,
            expires_at=excluded.expires_at,attempts=0 WHERE NOT oneid.verified AND oneid.expires_at<now()+interval '4 minutes'
            """,u,seeds.digest("phone",phone),challenge.verifier())==0)throw Seeds.conflict("Already verified or a code was issued in the last minute.");
        return Map.of("demoCode",challenge.demoCode());
    }
    @PostMapping("/verify") Map<String,Object> verify(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Code body){
        simulation();
        long u=user(j);
        var account=db.queryForMap("SELECT email FROM accounts JOIN profiles ON user_id=id WHERE id=? AND verified AND NOT suspended FOR UPDATE",u);
        var rows=db.queryForList("UPDATE oneid SET attempts=attempts+1 WHERE owner=? AND NOT verified AND expires_at>now() AND attempts<5 RETURNING *",u);
        if(rows.isEmpty()||!mobile.matches(u,body.code(),(String)rows.getFirst().get("challenge")))return Map.of("verified",false,"message","Code incorrect or expired.");
        String phone=(String)rows.getFirst().get("phone_digest");
        db.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",phone);
        if(db.queryForObject("SELECT EXISTS(SELECT FROM oneid WHERE phone_digest=? AND verified)",Boolean.class,phone)){db.update("INSERT INTO risk_events(owner,reason) VALUES (?,'Previously verified mobile')",u);return Map.of("verified",false,"message","This number is already verified on an account.");}
        db.update("UPDATE oneid SET verified=true,challenge='' WHERE owner=?",u);
        boolean granted=seeds.welcome(u,(String)account.get("email"),phone);
        db.update("UPDATE oneid SET eligible=? WHERE owner=?",granted,u);
        if(!granted)db.update("INSERT INTO risk_events(owner,reason) VALUES (?,'Previous welcome claim')",u);
        return Map.of("verified",true,"message",granted?"500 welcome Seeds added.":"Verified. Welcome reward previously claimed.");
    }
    record LivenessConsent(boolean consent){}
    @PostMapping("/mock-liveness") void mockLiveness(@AuthenticationPrincipal Jwt j,@RequestBody LivenessConsent c){
        simulation();if(!c.consent())throw Seeds.conflict("Explicit consent is required for this simulation.");
        if(db.update("UPDATE oneid SET mock_liveness_at=now() WHERE owner=? AND verified",user(j))!=1)throw Seeds.conflict("Complete mobile verification first.");
    }
    record Order(@NotNull UUID requestId,@NotBlank String pack){}
    @PostMapping("/orders") Map<String,Object> order(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Order body){
        simulation();
        long w=seeds.wallet(user(j));
        var pack=db.queryForMap("SELECT * FROM recharge_packages WHERE name=?",body.pack());
        var result=db.queryForMap("""
            INSERT INTO recharge_orders(id,wallet,request_id,seeds,paise) VALUES (?,?,?,?,?)
            ON CONFLICT(wallet,request_id) DO UPDATE SET request_id=excluded.request_id RETURNING id,seeds,paise,status
            """,UUID.randomUUID(),w,body.requestId(),pack.get("seeds"),pack.get("paise"));
        if(!result.get("seeds").equals(pack.get("seeds"))||!result.get("paise").equals(pack.get("paise")))throw Seeds.conflict("This order identifier already belongs to another package.");
        return result;
    }
    record Receipt(@NotNull UUID id,boolean success,@NotNull String signature){}
    Receipt receipt(UUID id,boolean success,int paise){
        return new Receipt(id,success,payments.signature(id,paise,success));
    }
    void settle(Receipt event){
        var order=db.queryForMap("SELECT * FROM recharge_orders WHERE id=? FOR UPDATE",event.id());
        if(!payments.verify(event.id(),(int)order.get("paise"),event.success(),event.signature()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        db.update("INSERT INTO payment_events(order_id,event_type) VALUES (?,?) ON CONFLICT DO NOTHING",event.id(),event.success()?"success":"failure");
        if(!order.get("status").equals("pending"))return;
        Long lot=event.success()?seeds.credit(((Number)order.get("wallet")).longValue(),"purchased",(int)order.get("seeds"),"Recharge",event.id().toString()):null;
        db.update("UPDATE recharge_orders SET status=?,lot=? WHERE id=?",event.success()?"paid":"failed",lot,event.id());
    }
    @PostMapping("/orders/{id}/simulate") void simulate(@AuthenticationPrincipal Jwt j,@PathVariable UUID id,@RequestParam boolean success){
        simulation();
        long w=seeds.wallet(user(j));
        int amount=db.queryForObject("SELECT paise FROM recharge_orders WHERE wallet=? AND id=?",Integer.class,w,id);
        settle(receipt(id,success,amount));
    }
    @PostMapping("/events") void event(@Valid @RequestBody Receipt event){simulation();settle(event);}
    @PostMapping("/orders/{id}/refund") void refund(@AuthenticationPrincipal Jwt j,@PathVariable UUID id){
        simulation();
        long w=seeds.wallet(user(j));
        var order=db.queryForMap("SELECT * FROM recharge_orders WHERE wallet=? AND id=? FOR UPDATE",w,id);
        if("refunded".equals(order.get("status")))return;
        if(!"paid".equals(order.get("status"))||!order.get("seeds").equals(db.queryForObject("SELECT remaining FROM seed_balances WHERE id=?",Integer.class,order.get("lot"))))throw Seeds.conflict("Only a fully unused recharge can be refunded.");
        seeds.entry(((Number)order.get("lot")).longValue(),-(int)order.get("seeds"),"Recharge refund","refund/"+id);
        db.update("UPDATE recharge_orders SET status='refunded' WHERE id=?",id);
    }
}

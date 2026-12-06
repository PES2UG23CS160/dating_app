package com.unfold;
import java.util.*;
import java.time.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController @RequestMapping("/api/business") @Transactional
class Operations {
    final JdbcTemplate db;final Auth auth;final Seeds seeds;final DateLab dates;
    Operations(JdbcTemplate db,Auth auth,Seeds seeds,DateLab dates){this.db=db;this.auth=auth;this.seeds=seeds;this.dates=dates;}
    long user(Jwt j){return Long.parseLong(j.getSubject());}
    String role(long u){
        if(auth.admin(u))return "admin";
        return db.queryForObject("SELECT coalesce((SELECT role FROM commercial_roles WHERE owner=?),'member')",String.class,u);
    }
    void admin(long u){if(!List.of("admin","demo_admin").contains(role(u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    long partner(long u){if(!"partner".equals(role(u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return db.queryForObject("SELECT id FROM experience_providers WHERE owner=?",Long.class,u);}
    void audit(long u,String action,String target){db.update("INSERT INTO audit(actor,action,target) VALUES (?,?,?)",u,action,target);}
    @GetMapping("/role") Map<String,String> role(@AuthenticationPrincipal Jwt j){return Map.of("role",role(user(j)));}
    @GetMapping("/admin") Map<String,Object> dashboard(@AuthenticationPrincipal Jwt j){
        admin(user(j));
        return Map.ofEntries(
        Map.entry("accounts",db.queryForMap("SELECT count(*) AS registered,count(*) FILTER(WHERE verified) AS email_verified,(SELECT count(*) FROM oneid WHERE verified) AS mobile_verified FROM accounts")),
        Map.entry("wallet",db.queryForMap("""
            SELECT (SELECT coalesce(sum(delta),0) FROM seed_entries WHERE reason='Welcome reward') AS welcome_issued,
            (SELECT coalesce(sum(remaining),0) FROM seed_balances WHERE expires_at IS NULL OR expires_at>now()) AS outstanding,
            (SELECT coalesce(sum(seeds),0) FROM recharge_orders WHERE status='paid') AS purchased,
            (SELECT coalesce(sum(paise),0) FROM recharge_orders WHERE status='paid') AS recharge_receipts_paise,
            (SELECT coalesce(sum(paise),0) FROM recharge_orders WHERE status='refunded') AS recharge_refunds_paise,
            (SELECT coalesce(sum(paise),0) FROM booking_payments WHERE status='refunded') AS booking_refunds_paise
            """)),
        Map.entry("bookings",db.queryForMap("""
            SELECT coalesce(sum(price),0) AS gross_value_paise,coalesce(sum(price-payout),0) AS commissions_paise,
            coalesce(sum(promotional*100),0) AS promotions_paise,coalesce(sum(payout),0) AS partner_payout_paise,
            coalesce(sum(fees),0) AS processing_paise,coalesce(sum(price-promotional*100-payout-fees),0) AS contribution_paise
            FROM date_bookings WHERE status IN ('completed','confirmed')
            """)),
        Map.entry("features",db.queryForList("SELECT feature,seeds,count(DISTINCT reference) AS uses FROM feature_prices LEFT JOIN seed_entries ON reason=feature GROUP BY feature,seeds ORDER BY uses DESC")),
        Map.entry("campaigns",db.queryForList("""
            SELECT c.*,count(impressed_at) AS impressions,count(clicked_at) AS clicks,count(b.id) AS bookings,
            coalesce(sum(CASE WHEN clicked_at IS NOT NULL THEN click_paise ELSE 0 END),0) AS revenue_paise
            FROM ad_campaigns c LEFT JOIN ad_events a ON a.campaign=c.id LEFT JOIN date_bookings b ON b.id=a.booking AND b.status IN ('confirmed','completed') GROUP BY c.id
            """)),
        Map.entry("rules",db.queryForMap("SELECT * FROM discount_rules")),
        Map.entry("listings",db.queryForList("SELECT id,title,published FROM experiences ORDER BY id")),
        Map.entry("packages",db.queryForList("SELECT * FROM recharge_packages ORDER BY paise")),
        Map.entry("risk",db.queryForList("SELECT reason,count(*) AS count FROM risk_events GROUP BY reason")),
        Map.entry("recentRisk",db.queryForList("SELECT owner,reason,created_at FROM risk_events ORDER BY created_at DESC LIMIT 20")),
        Map.entry("reviews",db.queryForList("SELECT * FROM verification_reviews WHERE status='requested'")));
    }
    record Price(@Min(0) @Max(10000) int seeds){}
    @PostMapping("/prices/{feature}") void price(@AuthenticationPrincipal Jwt j,@PathVariable String feature,@Valid @RequestBody Price body){admin(user(j));db.update("UPDATE feature_prices SET seeds=? WHERE feature=?",body.seeds(),feature);audit(user(j),"feature_price",feature);}
    record Rules(@Min(1) @Max(3650) int promoDays,@Min(0) int partnerAllowance,@Min(0) @Max(100) int percent,@Min(0) int minimum,@Min(0) int contribution,@Min(0) int fees){}
    @PostMapping("/rules") void rules(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Rules r){admin(user(j));db.update("UPDATE discount_rules SET percent=?,minimum=?,contribution=?,fees=?,promo_days=?,partner_allowance=?",r.percent(),r.minimum(),r.contribution(),r.fees(),r.promoDays(),r.partnerAllowance());audit(user(j),"discount_rules","1");}
    record Pack(@Min(1) @Max(10000) int seeds,@Min(1) @Max(1000000) int paise){}
    @PostMapping("/packages/{name}") void pack(@AuthenticationPrincipal Jwt j,@PathVariable String name,@Valid @RequestBody Pack p){admin(user(j));db.update("UPDATE recharge_packages SET seeds=?,paise=? WHERE name=?",p.seeds(),p.paise(),name);audit(user(j),"recharge_package",name);}
    @PostMapping("/publish/{id}") void publish(@AuthenticationPrincipal Jwt j,@PathVariable long id,@RequestParam boolean enabled){admin(user(j));db.update("UPDATE experiences SET published=? WHERE id=?",enabled,id);audit(user(j),"listing_publication",Long.toString(id));}
    @GetMapping("/partner") Map<String,Object> inventory(@AuthenticationPrincipal Jwt j){
        long p=partner(user(j));
        return Map.of("listings",db.queryForList("SELECT id,title,category,description,location,minutes,price,payout,listing_limit,published,accessible FROM experiences WHERE provider=? ORDER BY id",p),
        "bookings",db.queryForList("SELECT b.id,b.status,b.payout,s.starts_at,e.title FROM date_bookings b JOIN experience_slots s ON s.id=b.slot JOIN experiences e ON e.id=s.experience WHERE e.provider=? AND b.status IN ('confirmed','completed') ORDER BY starts_at",p),
        "slots",db.queryForList("SELECT s.id,e.title,s.starts_at FROM experience_slots s JOIN experiences e ON s.experience=e.id WHERE provider=? AND deadline>now() ORDER BY starts_at",p),
        "requests",db.queryForList("SELECT id,category,location,budget,preferred,requirements FROM reverse_requests WHERE preferred>=current_date"),
        "groupOffers",db.queryForList("SELECT g.id,g.experience,e.title,g.threshold,g.price,g.deadline FROM group_offers g JOIN experiences e ON e.id=g.experience WHERE e.provider=? AND g.deadline>now() ORDER BY g.deadline",p),
        "settled",db.queryForObject("SELECT coalesce(sum(b.payout),0) FROM date_bookings b JOIN experience_slots s ON s.id=b.slot JOIN experiences e ON e.id=s.experience WHERE e.provider=? AND status='completed'",Long.class,p));
    }
    record Listing(@NotBlank @Size(max=100) String title,@NotBlank @Size(max=60) String category,@NotBlank @Size(max=80) String location,@NotBlank @Size(max=500) String description,@Min(10) int minutes,@Min(100) @Max(10000000) int price,@Min(0) int payout,@Min(0) int limit,boolean accessible){}
    @PostMapping("/listings") void listing(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Listing l){
        long p=partner(user(j));if(l.payout()>l.price())throw Seeds.conflict("Payout exceeds listing price.");
        db.update("INSERT INTO experiences(provider,title,category,location,description,minutes,price,payout,listing_limit,accessible) VALUES (?,?,?,?,?,?,?,?,?,?)",p,l.title(),l.category(),l.location(),l.description(),l.minutes(),l.price(),l.payout(),l.limit(),l.accessible());
    }
    record Slot(@NotNull @Future Instant starts,@NotNull @Future Instant deadline,@Min(1) @Max(500) int capacity,Integer dropPrice){}
    @PostMapping("/listings/{id}/slots") void slot(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Slot s){
        var e=db.queryForMap("SELECT price,payout FROM experiences WHERE id=? AND provider=?",id,partner(user(j)));
        if(s.deadline().isAfter(s.starts())||s.dropPrice()!=null&&(s.dropPrice()<(int)e.get("payout")||s.dropPrice()>=(int)e.get("price")))throw Seeds.conflict("Check the booking deadline and Drop price.");
        db.update("INSERT INTO experience_slots(experience,starts_at,capacity,drop_price,deadline) VALUES (?,?,?,?,?)",id,java.sql.Timestamp.from(s.starts()),s.capacity(),s.dropPrice(),java.sql.Timestamp.from(s.deadline()));
    }
    @PostMapping("/redeem/{ticket}") void redeem(@AuthenticationPrincipal Jwt j,@PathVariable UUID ticket){
        long provider=partner(user(j));
        if(db.update("UPDATE date_bookings b SET status='completed' FROM experience_slots s JOIN experiences e ON e.id=s.experience WHERE b.slot=s.id AND b.redemption=? AND e.provider=? AND b.status='confirmed' AND s.starts_at<=now()",ticket,provider)!=1)throw Seeds.conflict("Ticket unavailable, already redeemed, or visit has not started.");
        var b=db.queryForMap("SELECT id,payer FROM date_bookings WHERE redemption=?",ticket);
        if(b.get("payer")==null)return;
        var pool=db.queryForList("UPDATE partner_reward_pools SET issued=issued+per_visit WHERE provider=? AND per_visit>0 AND budget-issued>=per_visit RETURNING per_visit",provider);
        if(pool.isEmpty())return;
        long lot=seeds.credit(seeds.wallet((long)b.get("payer")),"partner",(int)pool.getFirst().get("per_visit"),"Partner visit reward","visit/"+b.get("id"));
        db.update("UPDATE seed_lots SET funding_provider=? WHERE id=?",provider,lot);
        db.update("INSERT INTO partner_rewards VALUES (?,?)",b.get("id"),lot);
    }
    record Campaign(long experience,@NotBlank @Size(max=100) String title,@NotNull Instant starts,@NotNull Instant ends,@Min(1) @Max(10) int frequency,@Min(0) @Max(100000) int clickPaise){}
    @PostMapping("/campaigns") void campaign(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Campaign c){
        admin(user(j));if(!c.ends().isAfter(c.starts()))throw Seeds.conflict("End must follow start.");
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM experiences WHERE id=? AND published)",Boolean.class,c.experience())))throw Seeds.conflict("Choose a published experience.");
        db.update("INSERT INTO ad_campaigns(experience,title,starts_at,ends_at,frequency,click_paise) VALUES (?,?,?,?,?,?)",c.experience(),c.title(),java.sql.Timestamp.from(c.starts()),java.sql.Timestamp.from(c.ends()),c.frequency(),c.clickPaise());
        db.update("DELETE FROM sponsorship_requests WHERE experience=?",c.experience());
        audit(user(j),"campaign_created",c.title());
    }
    @PostMapping("/placement") Map<String,Object> placement(@AuthenticationPrincipal Jwt j){
        long w=seeds.wallet(user(j));
        var rows=db.queryForList("""
            SELECT c.id,c.experience,c.title FROM ad_campaigns c JOIN experiences e ON e.id=c.experience WHERE c.enabled AND e.published
            AND now() BETWEEN starts_at AND ends_at AND (SELECT count(*) FROM ad_events v WHERE v.campaign=c.id AND v.wallet=? AND shown_at>now()-interval '1 day')<frequency ORDER BY c.id LIMIT 1
            """,w);
        if(rows.isEmpty())return Map.of();var r=rows.getFirst();UUID token=UUID.randomUUID();
        db.update("INSERT INTO ad_events(id,campaign,wallet) VALUES (?,?,?)",token,r.get("id"),w);r.put("token",token);return r;
    }
    @PostMapping("/placement/{token}/{event}") void event(@AuthenticationPrincipal Jwt j,@PathVariable UUID token,@PathVariable String event){
        long w=seeds.wallet(user(j));
        if("impression".equals(event))db.update("UPDATE ad_events SET impressed_at=now() WHERE id=? AND wallet=? AND impressed_at IS NULL AND shown_at>now()-interval '1 day'",token,w);
        else if("click".equals(event))db.update("UPDATE ad_events SET clicked_at=now() WHERE id=? AND wallet=? AND impressed_at IS NOT NULL AND clicked_at IS NULL AND shown_at>now()-interval '1 day'",token,w);
    }
}

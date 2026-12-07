package com.unfold;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/business") @Transactional
class BusinessManagement {
    final JdbcTemplate db;final Operations ops;final DateLab dates;
    BusinessManagement(JdbcTemplate db,Operations ops,DateLab dates){this.db=db;this.ops=ops;this.dates=dates;}
    @GetMapping("/commercial-metrics") Map<String,Object> metrics(@AuthenticationPrincipal Jwt j){
        ops.admin(ops.user(j));
        return Map.of("providers",db.queryForList("SELECT p.id,p.name,coalesce(f.budget,0) AS budget,coalesce(f.per_visit,0) AS per_visit,coalesce(f.issued,0) AS issued FROM experience_providers p LEFT JOIN partner_reward_pools f ON f.provider=p.id"),"sources",db.queryForList("SELECT campaign,count(*) AS signups,count(o.owner) FILTER(WHERE o.verified) AS verified,count(*) FILTER(WHERE EXISTS(SELECT FROM date_bookings b WHERE b.payer=a.owner AND status IN ('confirmed','completed'))) AS converted FROM acquisition_sources a LEFT JOIN oneid o ON o.owner=a.owner GROUP BY campaign"),
        "sponsorship",db.queryForList("SELECT e.id,e.title,p.name FROM sponsorship_requests r JOIN experiences e ON e.id=r.experience JOIN experience_providers p ON p.id=r.provider"),
        "referrals",db.queryForMap("SELECT count(*) AS referred,count(*) FILTER(WHERE rewarded) AS activated FROM referrals"),
        "referralPolicy",db.queryForMap("SELECT * FROM referral_policy"));
    }
    record ReferralRule(@Min(0) @Max(100) int seeds,@Min(0) @Max(100) int maximum){}
    @PostMapping("/referral-policy") void policy(@AuthenticationPrincipal Jwt j,@Valid @RequestBody ReferralRule r){ops.admin(ops.user(j));db.update("UPDATE referral_policy SET seeds=?,maximum=?",r.seeds(),r.maximum());ops.audit(ops.user(j),"referral_policy","1");}
    @PostMapping("/campaigns/{id}") void enable(@AuthenticationPrincipal Jwt j,@PathVariable long id,@RequestParam boolean enabled){ops.admin(ops.user(j));db.update("UPDATE ad_campaigns SET enabled=? WHERE id=?",enabled,id);ops.audit(ops.user(j),"campaign_enabled",Long.toString(id));}
    @PostMapping("/listings/{id}/edit") void edit(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Operations.Listing l){
        long p=ops.partner(ops.user(j));if(l.payout()>l.price())throw Seeds.conflict("Payout exceeds listing price.");
        db.update("UPDATE experiences SET title=?,category=?,location=?,description=?,minutes=?,price=?,payout=?,listing_limit=?,accessible=?,published=false WHERE id=? AND provider=?",l.title(),l.category(),l.location(),l.description(),l.minutes(),l.price(),l.payout(),l.limit(),l.accessible(),id,p);
        db.update("DELETE FROM price_comparisons WHERE experience IN (SELECT id FROM experiences WHERE id=? AND provider=?)",id,p);
    }
    record Funding(@Min(0) @Max(1000000) int budget,@Min(0) @Max(500) int perVisit){}
    @PostMapping("/funding/{provider}") void funding(@AuthenticationPrincipal Jwt j,@PathVariable long provider,@Valid @RequestBody Funding f){
        ops.admin(ops.user(j));if(db.update("INSERT INTO partner_reward_pools(provider,budget,per_visit) VALUES (?,?,?) ON CONFLICT(provider) DO UPDATE SET budget=excluded.budget,per_visit=excluded.per_visit WHERE partner_reward_pools.issued<=excluded.budget",provider,f.budget(),f.perVisit())==0)throw Seeds.conflict("Budget cannot fall below credits already issued.");
        ops.audit(ops.user(j),"simulated_partner_funding",Long.toString(provider));
    }
    record Comparison(@Min(100) int price,@NotBlank @Size(max=500) String source,@NotBlank @Size(max=300) String details){}
    @PostMapping("/listings/{id}/comparison") void comparison(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Comparison c){
        ops.admin(ops.user(j));db.update("INSERT INTO price_comparisons VALUES (?,?,?,?,now()) ON CONFLICT(experience) DO UPDATE SET reference_price=excluded.reference_price,source=excluded.source,package_details=excluded.package_details,verified_at=now()",id,c.price(),c.source(),c.details());ops.audit(ops.user(j),"verify_comparison",Long.toString(id));
    }
    record Application(@NotBlank @Size(max=80) String studio){}
    @PostMapping("/apply") void apply(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Application b){
        db.update("INSERT INTO partner_applications(owner,studio) SELECT id,? FROM accounts WHERE id=? AND verified ON CONFLICT(owner) DO NOTHING",b.studio(),ops.user(j));
    }
    @GetMapping("/applications") List<Map<String,Object>> applications(@AuthenticationPrincipal Jwt j){ops.admin(ops.user(j));return db.queryForList("SELECT owner,studio FROM partner_applications WHERE status='pending'");}
    @PostMapping("/applications/{owner}") void approve(@AuthenticationPrincipal Jwt j,@PathVariable long owner){
        ops.admin(ops.user(j));var a=db.queryForMap("UPDATE partner_applications SET status='approved' WHERE owner=? AND status='pending' RETURNING studio",owner);
        db.update("INSERT INTO experience_providers(name,owner) VALUES (?,?)",a.get("studio"),owner);
        db.update("INSERT INTO commercial_roles VALUES (?,'partner')",owner);ops.audit(ops.user(j),"approve_partner",Long.toString(owner));
    }
    @PostMapping("/review") void requestReview(@AuthenticationPrincipal Jwt j){db.update("INSERT INTO verification_reviews(owner,status) VALUES (?,'requested') ON CONFLICT DO NOTHING",ops.user(j));}
    @PostMapping("/review/{owner}") void reviewed(@AuthenticationPrincipal Jwt j,@PathVariable long owner){ops.admin(ops.user(j));db.update("UPDATE verification_reviews SET status='reviewed',updated_at=now() WHERE owner=?",owner);ops.audit(ops.user(j),"verification_review",Long.toString(owner));}
    @PostMapping("/listings/{id}/sponsor") void sponsor(@AuthenticationPrincipal Jwt j,@PathVariable long id){
        db.update("INSERT INTO sponsorship_requests SELECT provider,id FROM experiences WHERE id=? AND provider=? ON CONFLICT DO NOTHING",id,ops.partner(ops.user(j)));
    }
    @PostMapping("/groups/{id}/cancel") void cancelGroup(@AuthenticationPrincipal Jwt j,@PathVariable long id){
        long provider=ops.partner(ops.user(j));
        var group=db.queryForMap("SELECT g.state FROM group_offers g JOIN experiences e ON e.id=g.experience WHERE g.id=? AND e.provider=? FOR UPDATE OF g",id,provider);
        if(List.of("cancelled","expired").contains(group.get("state")))return;
        if(db.queryForObject("SELECT EXISTS(SELECT FROM date_bookings b JOIN experience_slots s ON s.id=b.slot WHERE group_offer=? AND b.status IN ('completed','confirmed') AND s.starts_at<=now())",Boolean.class,id))throw Seeds.conflict("A visit has started. Manage remaining bookings individually.");
        dates.reverseGroup(id,"cancelled");ops.audit(ops.user(j),"cancel_group",Long.toString(id));
    }
    @PostMapping("/bookings/{id}/cancel") void cancel(@AuthenticationPrincipal Jwt j,@PathVariable UUID id){
        db.queryForMap("SELECT b.id FROM date_bookings b JOIN experience_slots s ON s.id=b.slot JOIN experiences e ON e.id=s.experience WHERE b.id=? AND e.provider=? AND b.status='confirmed' FOR UPDATE OF b",id,ops.partner(ops.user(j)));
        dates.reverse(id,"cancelled");ops.audit(ops.user(j),"provider_cancel",id.toString());
    }
    @PostMapping("/listings/{id}/image") void image(@AuthenticationPrincipal Jwt j,@PathVariable long id,@RequestParam MultipartFile file) throws java.io.IOException {
        long provider=ops.partner(ops.user(j));db.queryForMap("SELECT id FROM experiences WHERE provider=? AND id=?",provider,id);
        try(var stream=javax.imageio.ImageIO.createImageInputStream(file.getInputStream())){
            var readers=javax.imageio.ImageIO.getImageReaders(stream);if(!readers.hasNext())throw Seeds.conflict("Choose a JPEG or PNG.");
            var reader=readers.next();try{
                reader.setInput(stream);if(!List.of("jpeg","png").contains(reader.getFormatName().toLowerCase(Locale.ROOT))||(long)reader.getWidth(0)*reader.getHeight(0)>6000000)throw Seeds.conflict("Choose a JPEG or PNG under six megapixels.");
                var output=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(reader.read(0),"png",output);
                db.update("UPDATE experiences SET image=?,image_type='image/png' WHERE id=?",output.toByteArray(),id);
            }finally{reader.dispose();}
        }
    }
    @GetMapping("/listings/{id}/image") ResponseEntity<byte[]> image(@PathVariable long id){
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(db.queryForObject("SELECT image FROM experiences WHERE id=? AND published AND image IS NOT NULL",byte[].class,id));
    }
}

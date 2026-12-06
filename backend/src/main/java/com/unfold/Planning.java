package com.unfold;
import java.time.LocalDate;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/planning") @Transactional
class Planning {
    final Operations ops;final Connections guard;final JdbcTemplate db;
    Planning(Operations ops,Connections guard,JdbcTemplate db){this.ops=ops;this.guard=guard;this.db=db;}
    record Preference(@Size(max=60) String category,@Min(0) int budget,@Size(max=80) String area,LocalDate day,boolean stepFree,@Min(0) @Max(23) Integer hourStart,@Min(0) @Max(23) Integer hourEnd,@Min(0) Integer travelKm,boolean publicOnly,@Size(max=80) String activity){}
    @PostMapping("/{conversation}/preferences") void preference(@AuthenticationPrincipal Jwt j,@PathVariable long conversation,@Valid @RequestBody Preference p){
        long u=ops.user(j);guard.conversation(conversation,u);
        if(p.hourStart()!=null&&p.hourEnd()!=null&&p.hourEnd()<p.hourStart())throw Seeds.conflict("End hour must follow start hour.");
        db.update("""
            INSERT INTO date_preferences(conversation,owner,category,budget,area,day,step_free,hour_start,hour_end,travel_km,public_only,activity)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(conversation,owner) DO UPDATE SET category=excluded.category,budget=excluded.budget,
            area=excluded.area,day=excluded.day,step_free=excluded.step_free,hour_start=excluded.hour_start,hour_end=excluded.hour_end,
            travel_km=excluded.travel_km,public_only=excluded.public_only,activity=excluded.activity
            """,conversation,u,p.category(),p.budget(),p.area(),p.day(),p.stepFree(),p.hourStart(),p.hourEnd(),p.travelKm(),p.publicOnly(),Objects.toString(p.activity(),""));
    }
    @GetMapping("/{conversation}/recommendations") List<Map<String,Object>> recommended(@AuthenticationPrincipal Jwt j,@PathVariable long conversation){
        guard.conversation(conversation,ops.user(j));
        return db.queryForList("""
            SELECT e.id,e.title FROM experiences e WHERE published AND (SELECT count(*) FROM date_preferences WHERE conversation=?)=2
            AND NOT EXISTS(SELECT FROM date_preferences p WHERE p.conversation=? AND ((budget>0 AND e.price>budget) OR
            (p.category<>'' AND lower(p.category)<>lower(e.category)) OR (area<>'' AND lower(area)<>lower(e.location))
            OR (step_free AND NOT e.accessible) OR (public_only AND NOT e.public_venue)
            OR (travel_km IS NOT NULL AND (e.distance_km IS NULL OR travel_km<e.distance_km))
            OR (activity<>'' AND position(lower(activity) in lower(e.title||' '||e.description||' '||e.category))=0)))
            AND EXISTS(SELECT FROM experience_slots s WHERE s.experience=e.id AND s.deadline>now() AND s.release_at<=now() AND NOT EXISTS(
            SELECT FROM date_preferences p WHERE p.conversation=? AND ((p.day IS NOT NULL AND p.day<>(s.starts_at AT TIME ZONE 'Asia/Kolkata')::date) OR extract(hour from s.starts_at AT TIME ZONE 'Asia/Kolkata') NOT BETWEEN coalesce(hour_start,0) AND coalesce(hour_end,23))))
            ORDER BY e.price LIMIT 10
            """,conversation,conversation,conversation);
    }
    record Request(@NotBlank @Size(max=60) String category,@NotBlank @Size(max=80) String location,@Min(100) int budget,@FutureOrPresent @NotNull LocalDate preferred,@Size(max=300) String requirements){}
    @PostMapping("/requests") void request(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Request r){
        ContactGuard.check(r.requirements(),r.location(),r.category());db.update("INSERT INTO reverse_requests(owner,category,location,budget,preferred,requirements) VALUES (?,?,?,?,?,?)",ops.user(j),r.category(),r.location(),r.budget(),r.preferred(),r.requirements());
    }
    @GetMapping("/requests") List<Map<String,Object>> requests(@AuthenticationPrincipal Jwt j){
        var rows=db.queryForList("SELECT * FROM reverse_requests WHERE owner=? ORDER BY id DESC",ops.user(j));
        for(var r:rows)r.put("offers",db.queryForList("SELECT b.price,b.inclusions,s.id AS slot,s.experience,e.title,s.starts_at,e.location,p.name FROM provider_bids b JOIN experience_slots s ON s.id=b.slot JOIN experiences e ON e.id=s.experience JOIN experience_providers p ON p.id=b.provider WHERE b.request=? ORDER BY b.price",r.get("id")));return rows;
    }
    record Bid(long slot,@Min(100) int price,@Size(max=200) @NotBlank String inclusions){}
    @PostMapping("/requests/{id}/bid") void bid(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Bid b){
        long p=ops.partner(ops.user(j));if(db.update("""
            INSERT INTO provider_bids SELECT r.id,?,s.id,?,? FROM reverse_requests r,experience_slots s JOIN experiences e ON e.id=s.experience
            WHERE r.id=? AND s.id=? AND e.provider=? AND s.deadline>now() AND s.release_at<=now() AND r.preferred=(s.starts_at AT TIME ZONE 'Asia/Kolkata')::date
            ON CONFLICT(request,provider) DO UPDATE SET slot=excluded.slot,price=excluded.price,inclusions=excluded.inclusions
            """,p,b.price(),b.inclusions(),id,b.slot(),p)==0)throw Seeds.conflict("Choose your available slot on the requested date.");
    }
    record Group(long experience,@Min(2) int threshold,@Min(100) int price,@NotNull @Future java.time.Instant deadline){}
    @PostMapping("/groups") void group(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Group g){
        if(db.update("INSERT INTO group_offers(experience,threshold,price,deadline) SELECT id,?,?,? FROM experiences WHERE id=? AND provider=? AND price>? AND payout<=?",g.threshold(),g.price(),java.sql.Timestamp.from(g.deadline()),g.experience(),ops.partner(ops.user(j)),g.price(),g.price())==0)throw Seeds.conflict("Choose a discount between payout and exclusive price.");
    }
    @GetMapping("/groups") List<Map<String,Object>> groups(@AuthenticationPrincipal Jwt j,@RequestParam(required=false) Long conversation){
        long u=ops.user(j);
        if(conversation==null){
            return db.queryForList("""
            SELECT g.*,e.title,(SELECT count(*) FROM (SELECT conversation FROM group_commitments c JOIN conversations v ON v.id=c.conversation WHERE c.offer=g.id AND NOT v.closed GROUP BY conversation HAVING count(*)=2) pairs) AS pairs
            FROM group_offers g JOIN experiences e ON e.id=g.experience WHERE e.published AND deadline>now() ORDER BY deadline
            """);
        }
        guard.conversation(conversation,u);
        return db.queryForList("""
        SELECT g.*,e.title,(SELECT count(*) FROM (SELECT conversation FROM group_commitments c JOIN conversations v ON v.id=c.conversation WHERE c.offer=g.id AND NOT v.closed GROUP BY conversation HAVING count(*)=2) pairs) AS pairs,
        EXISTS(SELECT FROM group_commitments WHERE offer=g.id AND conversation=? AND owner=?) AS committed
        FROM group_offers g JOIN experiences e ON e.id=g.experience WHERE e.published AND deadline>now() ORDER BY deadline
        """,conversation,u);
    }
    @PostMapping("/groups/{id}/{conversation}") void commit(@AuthenticationPrincipal Jwt j,@PathVariable long id,@PathVariable long conversation){
        long u=ops.user(j);guard.conversation(conversation,u);db.update("INSERT INTO group_commitments SELECT id,?,? FROM group_offers WHERE id=? AND deadline>now() ON CONFLICT DO NOTHING",conversation,u,id);
    }
}

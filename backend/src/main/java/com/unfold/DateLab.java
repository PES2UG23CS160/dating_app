package com.unfold;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/datelab") @Transactional
class DateLab {
    final JdbcTemplate db;final Connections connections;final Seeds seeds;final SeedWallet gateway;
    DateLab(JdbcTemplate db,Connections connections,Seeds seeds,SeedWallet gateway){this.db=db;this.connections=connections;this.seeds=seeds;this.gateway=gateway;}
    @org.springframework.beans.factory.annotation.Value("${unfold.purchased-booking:false}") boolean purchasedEnabled;
    long who(Jwt j){return Long.parseLong(j.getSubject());}
    @GetMapping List<Map<String,Object>> catalog(){
        return db.queryForList("""
            SELECT e.id,e.title,e.category,e.location,e.distance_km,e.public_venue,e.minutes,e.price,(SELECT min(coalesce(s.drop_price,e.price)) FROM experience_slots s WHERE s.experience=e.id AND s.deadline>now() AND s.release_at<=now() AND %s>0) AS from_price,e.description,e.listing_limit,e.accessible,e.image IS NOT NULL AS has_image,pc.reference_price,pc.source,pc.package_details,pc.verified_at,p.name AS studio,(SELECT avg(r.stars) FROM booking_reviews r JOIN date_bookings b ON b.id=r.booking
            JOIN experience_slots s ON s.id=b.slot WHERE s.experience=e.id) AS rating,(SELECT count(*) FROM booking_reviews r JOIN date_bookings b ON b.id=r.booking JOIN experience_slots s ON s.id=b.slot WHERE s.experience=e.id) AS review_count
            FROM experiences e JOIN experience_providers p ON p.id=e.provider LEFT JOIN price_comparisons pc ON pc.experience=e.id WHERE published ORDER BY price
            """.formatted(STOCK));
    }
    static final String STOCK="s.capacity-(SELECT count(*) FROM date_bookings b WHERE b.slot=s.id AND (b.status IN ('confirmed','completed') OR (b.status IN ('pending','group_pending') AND b.expires_at>now())))";
    @GetMapping("/available") List<Long> available(@RequestParam java.time.LocalDate day){
        return db.queryForList("SELECT DISTINCT s.experience FROM experience_slots s JOIN experiences e ON e.id=s.experience WHERE e.published AND s.release_at<=now() AND s.deadline>now() AND (s.starts_at AT TIME ZONE 'Asia/Kolkata')::date=? AND "+STOCK+">0",Long.class,day);
    }
    @GetMapping("/{experience}/slots") List<Map<String,Object>> slots(@PathVariable long experience){
        return db.queryForList("SELECT s.*,"+STOCK+" AS available,coalesce(s.drop_price,e.price) AS price FROM experience_slots s JOIN experiences e ON e.id=s.experience WHERE e.published AND s.experience=? AND s.deadline>now() AND s.release_at<=now() ORDER BY starts_at",experience);
    }
    @PostMapping("/{experience}/interest/{conversation}") Map<String,Object> like(@AuthenticationPrincipal Jwt j,@PathVariable long experience,@PathVariable long conversation){
        connections.conversation(conversation,who(j));
        db.update("INSERT INTO date_interest VALUES (?,?,?) ON CONFLICT DO NOTHING",conversation,who(j),experience);
        return Map.of("mutual",mutual(conversation,experience));
    }
    boolean mutual(long c,long e){return db.queryForObject("SELECT count(*)=2 FROM date_interest WHERE conversation=? AND experience=?",Boolean.class,c,e);}
    static int cap(int price,int payout,int fees,int margin,int percent,int minimum,int limit,int balance){
        if(price<minimum)return 0;
        return Math.max(0,Math.min(Math.min(limit,balance),(int)Math.min((long)price*percent/10000,((long)price-payout-fees-margin)/100)));
    }
    Map<String,Object> quote(long user,long slot,Long conversation){
        long w=seeds.wallet(user);
        var row=db.queryForMap("SELECT s.experience,e.provider,coalesce(s.drop_price,e.price) AS price,e.payout,e.listing_limit,r.* FROM experience_slots s JOIN experiences e ON e.id=s.experience CROSS JOIN discount_rules r WHERE s.id=? AND s.deadline>now() AND s.release_at<=now() AND e.published FOR UPDATE OF s,e",slot);
        if(conversation!=null){
            // The pair already holds its connection lock. Only their eligible terms can lower the price.
            var terms=db.queryForList("""
                SELECT * FROM (
                 SELECT g.price,'Group Unlock' AS label,g.id AS offer_id,g.threshold,g.deadline FROM group_offers g
                 JOIN experience_slots s ON s.experience=g.experience WHERE s.id=? AND g.deadline<s.starts_at
                 AND g.deadline>now() AND g.state IN ('collecting','unlocked')
                 AND (SELECT count(*) FROM group_commitments WHERE offer=g.id AND conversation=?)=2
                 UNION ALL
                 SELECT b.price,'Provider offer',NULL,NULL,NULL FROM provider_bids b JOIN reverse_requests r ON r.id=b.request
                 WHERE b.slot=? AND r.owner=? AND r.preferred>=current_date
                ) terms WHERE price>=? AND price<? ORDER BY price,offer_id NULLS FIRST LIMIT 1
                """,slot,conversation,slot,user,row.get("payout"),row.get("price"));
            if(!terms.isEmpty()){
                var term=terms.getFirst();
                row.put("price",term.get("price"));row.put("offer",term.get("label"));
                row.put("groupId",term.get("offer_id"));row.put("threshold",term.get("threshold"));row.put("deadline",term.get("deadline"));
            }
        }
        var balances=new HashMap<String,Integer>();
        db.queryForList("SELECT kind,sum(remaining) AS amount FROM seed_balances WHERE wallet=? AND (expires_at IS NULL OR expires_at>now()) GROUP BY kind",w).forEach(b->balances.put((String)b.get("kind"),((Number)b.get("amount")).intValue()));
        int price=(int)row.get("price"),minimum=(int)row.get("minimum");
        int limit=price<minimum?0:Math.min((int)row.get("listing_limit"),price/100);
        int promotional=cap(price,(int)row.get("payout"),(int)row.get("fees"),(int)row.get("contribution"),(int)row.get("percent"),minimum,limit,balances.getOrDefault("promotional",0));
        int funded=db.queryForObject("SELECT coalesce(sum(remaining),0) FROM seed_balances b JOIN seed_lots l USING(id) WHERE b.wallet=? AND l.funding_provider=? AND b.kind='partner' AND (b.expires_at IS NULL OR b.expires_at>now())",Integer.class,w,row.get("provider"));
        int partner=Math.min(limit-promotional,Math.min((int)row.get("partner_allowance"),funded));
        int purchased=purchasedEnabled?Math.min(limit-promotional-partner,balances.getOrDefault("purchased",0)):0;
        row.put("maximum",promotional+partner+purchased);row.put("promoCap",promotional);row.put("partnerCap",partner);
        return row;
    }
    @GetMapping("/quote/{slot}") Map<String,Object> preview(@AuthenticationPrincipal Jwt j,@PathVariable long slot,@RequestParam(required=false) Long conversation){if(conversation!=null)connections.conversation(conversation,who(j));var q=quote(who(j),slot,conversation);var result=new HashMap<String,Object>();for(String key:List.of("price","maximum","threshold","deadline","groupId"))if(q.get(key)!=null)result.put(key,q.get(key));result.put("offer",q.getOrDefault("offer","Unfold exclusive"));return result;}
    record Proposal(long conversation,long slot,@Min(0) int seeds,boolean split,int quotedPrice,Long groupId){}
    @PostMapping("/proposals") UUID propose(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Proposal p){
        gateway.simulation();long u=who(j);var c=connections.conversation(p.conversation(),u);
        if(p.groupId()!=null)db.queryForMap("SELECT id FROM group_offers WHERE id=? AND state IN ('collecting','unlocked') AND deadline>now() FOR UPDATE",p.groupId());
        var q=quote(u,p.slot(),p.conversation());
        if(!Objects.equals(q.get("groupId"),p.groupId()))throw Seeds.conflict("Review the current offer and refund terms.");

        if(!mutual(p.conversation(),((Number)q.get("experience")).longValue()))throw Seeds.conflict("Both people must select this experience first.");
        if(p.seeds()>(int)q.get("maximum")||p.quotedPrice()!=(int)q.get("price"))throw Seeds.conflict("Refresh your checkout quote.");
        var existing=db.queryForList("SELECT id FROM date_bookings WHERE conversation=? AND slot=? AND status IN ('pending','confirmed','proposed','group_pending','completed')",p.conversation(),p.slot());
        if(!existing.isEmpty())return (UUID)existing.getFirst().get("id");
        if(p.groupId()!=null&&db.queryForObject("SELECT EXISTS(SELECT FROM date_bookings WHERE group_offer=? AND conversation=? AND status IN ('proposed','pending','group_pending','confirmed','completed'))",Boolean.class,p.groupId(),p.conversation()))throw Seeds.conflict("Your pair already has a booking for this group offer.");
        UUID id=UUID.randomUUID();
        db.update("""
            INSERT INTO date_bookings(id,conversation,payer,guest,slot,price,payout,fees,seeds,payable,savings,split,status,expires_at,redemption)
            SELECT ?,?,?,?,?,?,?,?,?,?,?,?,'proposed',least(deadline,now()+interval '1 day'),? FROM experience_slots WHERE id=?
            """,id,p.conversation(),u,connections.other(c,u),p.slot(),q.get("price"),q.get("payout"),q.get("fees"),p.seeds(),p.quotedPrice()-p.seeds()*100,p.seeds()*100,p.split(),UUID.randomUUID(),p.slot());
        int promo=Math.min(p.seeds(),(int)q.get("promoCap"));
        int partner=Math.min(p.seeds()-promo,(int)q.get("partnerCap"));
        db.update("UPDATE date_bookings SET promotional=?,partner_funded=?,purchased=?,group_offer=?,expires_at=least(expires_at,(SELECT deadline FROM group_offers WHERE id=?)) WHERE id=?",promo,partner,p.seeds()-promo-partner,p.groupId(),p.groupId(),id);
        db.update("UPDATE date_bookings SET savings=savings+greatest(0,coalesce((SELECT reference_price FROM price_comparisons WHERE experience=? AND verified_at>now()-interval '30 days'),price)-price) WHERE id=?",q.get("experience"),id);
        return id;
    }
    Map<String,Object> booking(UUID id,long user){
        db.queryForList("SELECT g.id FROM group_offers g JOIN date_bookings b ON b.group_offer=g.id WHERE b.id=? AND (b.payer=? OR b.guest=?) FOR UPDATE OF g",id,user,user);
        return db.queryForMap("SELECT * FROM date_bookings WHERE id=? AND (payer=? OR guest=?) FOR UPDATE",id,user,user);
    }
    @PostMapping("/bookings/{id}/confirm") void confirm(@AuthenticationPrincipal Jwt j,@PathVariable UUID id){
        long u=who(j);
        var first=db.queryForMap("SELECT conversation FROM date_bookings WHERE id=? AND guest=?",id,u);
        connections.conversation(((Number)first.get("conversation")).longValue(),u);
        var b=booking(id,u);
        if(!"proposed".equals(b.get("status")))return;
        db.queryForMap("SELECT id FROM experience_slots WHERE id=? AND deadline>now() AND release_at<=now() FOR UPDATE",b.get("slot"));
        // Read stock again after acquiring the row lock to see a concurrent commit.
        if(db.queryForObject("SELECT "+STOCK+" FROM experience_slots s WHERE s.id=?",Long.class,b.get("slot"))<1)throw Seeds.conflict("This slot is full.");
        if(db.update("UPDATE date_bookings SET status='pending',expires_at=least(expires_at,now()+interval '15 minutes') WHERE id=? AND expires_at>now()",id)==0)throw Seeds.conflict("Proposal expired.");
    }
    @PostMapping("/bookings/{id}/pay") void pay(@AuthenticationPrincipal Jwt j,@PathVariable UUID id,@RequestParam(defaultValue="true") boolean success){
        gateway.simulation();long u=who(j);
        var first=db.queryForMap("SELECT conversation FROM date_bookings WHERE id=? AND (payer=? OR guest=?)",id,u,u);
        if(first.get("conversation")==null)throw Seeds.conflict("Connection ended.");
        connections.conversation(((Number)first.get("conversation")).longValue(),u);
        var b=booking(id,u);
        if(List.of("group_pending","confirmed").contains(b.get("status")))return;
        if(!"pending".equals(b.get("status"))||!db.queryForObject("SELECT expires_at>now() FROM date_bookings WHERE id=?",Boolean.class,id))throw Seeds.conflict("Reservation unavailable.");
        long payer=(long)b.get("payer");boolean split=(boolean)b.get("split");
        if(!split&&u!=payer)throw Seeds.conflict("The proposer selected full payment.");
        if(!success){reverse(id,"cancelled");return;}
        int payable=(int)b.get("payable"),amount=split?(u==payer?(payable+1)/2:payable/2):payable;
        db.update("INSERT INTO booking_payments VALUES (?,?,?,'paid') ON CONFLICT DO NOTHING",id,seeds.wallet(u),amount);
        if(db.queryForObject("SELECT count(*) FROM booking_payments WHERE booking=?",Integer.class,id)==(split?2:1)){
            var q=quote(payer,(long)b.get("slot"),(Long)b.get("conversation"));
            if(!Objects.equals(b.get("group_offer"),q.get("groupId"))||(int)b.get("seeds")>(int)q.get("maximum")||!q.get("price").equals(b.get("price"))||!q.get("payout").equals(b.get("payout"))||!q.get("fees").equals(b.get("fees")))throw Seeds.conflict("Checkout changed. Cancel this reservation and request a new quote.");
            if((int)b.get("promotional")>(int)q.get("promoCap")||(int)b.get("partner_funded")>(int)q.get("partnerCap")||((int)b.get("purchased")>0&&!purchasedEnabled))throw Seeds.conflict("Eligible Seed balances changed. Request a new quote.");
            long wallet=seeds.wallet(payer);
            seeds.spend(wallet,(int)b.get("promotional"),"DateLab discount",id.toString(),List.of("promotional"));
            seeds.spend(wallet,(int)b.get("partner_funded"),"DateLab discount",id.toString(),List.of("partner"),(long)q.get("provider"));
            seeds.spend(wallet,(int)b.get("purchased"),"DateLab discount",id.toString(),List.of("purchased"));
            Long group=(Long)b.get("group_offer");
            if(group==null)db.update("UPDATE date_bookings SET status='confirmed' WHERE id=?",id);
            else {
                db.update("UPDATE date_bookings SET status='group_pending',expires_at=(SELECT deadline FROM group_offers WHERE id=?) WHERE id=?",group,id);
                db.update("UPDATE group_offers SET state='unlocked' WHERE id=? AND state='collecting' AND threshold<=(SELECT pairs FROM group_progress WHERE id=?)",group,group);
                db.update("UPDATE date_bookings SET status='confirmed' WHERE group_offer=? AND status='group_pending' AND EXISTS(SELECT FROM group_offers WHERE id=? AND state='unlocked')",group,group);
            }
            db.update("UPDATE ad_events SET booking=? WHERE id=(SELECT a.id FROM ad_events a JOIN ad_campaigns c ON a.campaign=c.id WHERE a.wallet=? AND c.experience=? AND a.booking IS NULL AND clicked_at>now()-interval '7 days' ORDER BY clicked_at DESC LIMIT 1)",id,seeds.wallet(payer),q.get("experience"));
        }
    }
    void reverse(UUID id,String status){
        db.update("UPDATE booking_payments SET status='refunded' WHERE booking=?",id);
        db.update("INSERT INTO seed_entries(lot,delta,reason,reference) SELECT lot,-delta,'DateLab reversal',? FROM seed_entries WHERE reference=? AND reason='DateLab discount' ON CONFLICT DO NOTHING","cancel/"+id,id.toString());
        db.update("UPDATE date_bookings SET status=? WHERE id=?",status,id);
    }
    @PostMapping("/bookings/{id}/cancel") void cancel(@AuthenticationPrincipal Jwt j,@PathVariable UUID id){
        var b=booking(id,who(j));
        if(List.of("cancelled","expired").contains(b.get("status")))return;
        if("completed".equals(b.get("status"))||!db.queryForObject("SELECT starts_at>now() FROM experience_slots WHERE id=?",Boolean.class,b.get("slot")))throw Seeds.conflict("Free cancellation ends when the experience starts.");
        reverse(id,"cancelled");
    }
    void reverseGroup(long group,String state){
        // Caller holds the offer lock before locking its outstanding bookings.
        for(UUID id:db.queryForList("SELECT id FROM date_bookings WHERE group_offer=? AND status IN ('proposed','pending','group_pending','confirmed') ORDER BY id FOR UPDATE",UUID.class,group))reverse(id,state);
        db.update("UPDATE group_offers SET state=? WHERE id=?",state,group);
    }
    @Scheduled(fixedDelay=30000) void expire(){
        for(long group:db.queryForList("SELECT id FROM group_offers WHERE state='collecting' AND deadline<=now() ORDER BY id FOR UPDATE SKIP LOCKED",Long.class))reverseGroup(group,"expired");
        for(UUID id:db.queryForList("SELECT id FROM date_bookings WHERE status IN ('pending','proposed') AND expires_at<=now() FOR UPDATE SKIP LOCKED",UUID.class))reverse(id,"expired");
    }
    @GetMapping("/bookings") List<Map<String,Object>> history(@AuthenticationPrincipal Jwt j){
        return db.queryForList("""
            SELECT b.id,b.group_offer,g.threshold AS group_threshold,g.deadline AS group_deadline,b.payer,b.guest,b.status,b.split,b.payable,b.seeds,b.price,b.savings,b.expires_at,s.starts_at,e.id AS experience,e.title,(SELECT plan FROM date_itineraries WHERE booking=b.id) AS itinerary,
            CASE WHEN b.status='confirmed' THEN b.redemption END AS ticket,
            EXISTS(SELECT FROM booking_payments bp JOIN wallets w ON bp.owner=w.id WHERE bp.booking=b.id AND w.owner=? AND bp.status='paid') AS paid
            FROM date_bookings b LEFT JOIN group_offers g ON g.id=b.group_offer JOIN experience_slots s ON s.id=b.slot JOIN experiences e ON e.id=s.experience
            WHERE b.payer=? OR b.guest=? ORDER BY b.created_at DESC
            """,who(j),who(j),who(j));
    }
    @PostMapping("/bookings/{id}/itinerary") Map<String,String> itinerary(@AuthenticationPrincipal Jwt j,@PathVariable UUID id,@RequestParam int acceptedSeeds){
        long u=who(j);var b=booking(id,u);
        if(!"confirmed".equals(b.get("status")))throw Seeds.conflict("Confirm your booking first.");
        var rows=db.queryForList("SELECT plan FROM date_itineraries WHERE booking=?",id);
        if(!rows.isEmpty())return Map.of("plan",(String)rows.getFirst().get("plan"));
        var e=db.queryForMap("SELECT e.title,e.location,e.minutes,to_char(s.starts_at AT TIME ZONE 'Asia/Kolkata','DD Mon HH24:MI') AS time FROM experience_slots s JOIN experiences e ON e.id=s.experience WHERE s.id=?",b.get("slot"));
        String plan="Meet in "+e.get("location")+" 15 minutes before your start. At "+e.get("time")+" IST, begin "+e.get("title")+". Allow "+e.get("minutes")+" minutes for the experience. Afterwards, each pick one moment to add to your shared list.";
        seeds.charge(u,"itinerary","itinerary/"+id,acceptedSeeds);
        db.update("INSERT INTO date_itineraries VALUES (?,?)",id,plan);return Map.of("plan",plan);
    }
    @PostMapping("/bookings/{id}/review") void review(@AuthenticationPrincipal Jwt j,@PathVariable UUID id,@RequestParam int stars){
        if(stars<1||stars>5||!"completed".equals(booking(id,who(j)).get("status")))throw Seeds.conflict("Completed visits can be rated from one to five.");
        db.update("INSERT INTO booking_reviews VALUES (?,?,?) ON CONFLICT(booking,owner) DO UPDATE SET stars=excluded.stars",id,who(j),stars);
    }
}

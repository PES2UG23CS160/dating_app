package com.unfold;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/lists") @Transactional
class Lists {
 final JdbcTemplate db; final Connections guard;
 final Seeds seeds;
 Lists(JdbcTemplate db,Connections guard, Seeds seeds){this.seeds=seeds;this.db=db;this.guard=guard;}
 long who(Jwt j){return Long.parseLong(j.getSubject());}
 void fail(String s){throw new ResponseStatusException(HttpStatus.CONFLICT,s);}
 void ready(long u){if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM accounts a JOIN profiles p ON p.user_id=a.id WHERE a.id=? AND a.verified AND NOT a.suspended AND NOT a.paused AND a.consent_version IS NOT NULL AND lower(p.city)='bengaluru')",Boolean.class,u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Verify email, opt in, complete your Bengaluru profile and resume discovery first");}
 static final String FIT="""
 SELECT EXISTS(SELECT 1 FROM profiles a JOIN accounts aa ON aa.id=a.user_id JOIN profiles b ON b.user_id=? JOIN accounts bb ON bb.id=b.user_id
 WHERE a.user_id=? AND a.user_id<>b.user_id AND aa.demo_pool=bb.demo_pool AND aa.verified AND bb.verified AND aa.consent_version IS NOT NULL AND bb.consent_version IS NOT NULL AND NOT aa.paused AND NOT bb.paused AND NOT aa.suspended AND NOT bb.suspended
 AND lower(a.city)='bengaluru' AND lower(b.city)='bengaluru'
 AND (a.interested_in='Everyone' OR a.interested_in=b.gender) AND (b.interested_in='Everyone' OR b.interested_in=a.gender)
 AND extract(year from age(a.birth_date)) BETWEEN b.min_age AND b.max_age AND extract(year from age(b.birth_date)) BETWEEN a.min_age AND a.max_age
 AND NOT EXISTS(SELECT 1 FROM blocks WHERE (actor=a.user_id AND target=b.user_id) OR (actor=b.user_id AND target=a.user_id))
 AND NOT EXISTS(SELECT 1 FROM conversations WHERE low_id=least(a.user_id,b.user_id) AND high_id=greatest(a.user_id,b.user_id)))
 """;
 void fit(long a,long b){if(!Boolean.TRUE.equals(db.queryForObject(FIT,Boolean.class,b,a)))fail("You are no longer eligible to connect");}
 Map<String,Object> person(long id){return db.queryForMap("SELECT user_id AS id,username,name,extract(year from age(birth_date))::int AS age,city,bio,photo_url FROM profiles WHERE user_id=?",id);}
 record Invitation(@Pattern(regexp="music|food|quiet|books|movies|games") @NotNull String theme,@NotBlank @Size(max=240) String description,UUID clientId,Integer acceptedSeeds){}
 record Entry(@NotBlank @Size(max=160) String item,@NotNull @Size(max=500) String note,@NotNull UUID clientId,Integer acceptedSeeds){}
 @GetMapping("/search") List<Map<String,Object>> search(@AuthenticationPrincipal Jwt j,@RequestParam(defaultValue="") String q){
  long u=who(j);ready(u);
  String needle=q.strip().replaceFirst("^@+","").toLowerCase(Locale.ROOT);
  if(needle.length()<2||needle.length()>40)return List.of();
  var people=db.queryForList("""
   SELECT p.user_id AS id,p.username,p.name,extract(year from age(p.birth_date))::int AS age,p.city,p.bio,p.photo_url
   FROM profiles p
   JOIN accounts aa ON aa.id=p.user_id
   JOIN profiles b ON b.user_id=?
   JOIN accounts bb ON bb.id=b.user_id
   WHERE p.user_id<>b.user_id
     AND (position(? in p.username)>0 OR position(? in lower(p.name))>0)
     AND aa.demo_pool=bb.demo_pool
     AND aa.verified AND bb.verified
     AND aa.consent_version IS NOT NULL AND bb.consent_version IS NOT NULL
     AND NOT aa.paused AND NOT bb.paused AND NOT aa.suspended AND NOT bb.suspended
     AND lower(p.city)='bengaluru' AND lower(b.city)='bengaluru'
     AND (p.interested_in='Everyone' OR p.interested_in=b.gender)
     AND (b.interested_in='Everyone' OR b.interested_in=p.gender)
     AND extract(year from age(p.birth_date)) BETWEEN b.min_age AND b.max_age
     AND extract(year from age(b.birth_date)) BETWEEN p.min_age AND p.max_age
     AND NOT EXISTS(SELECT 1 FROM blocks WHERE (actor=p.user_id AND target=b.user_id) OR (actor=b.user_id AND target=p.user_id))
     AND NOT EXISTS(SELECT 1 FROM conversations WHERE low_id=least(p.user_id,b.user_id) AND high_id=greatest(p.user_id,b.user_id))
   ORDER BY (p.username=?) DESC,(position(? in p.username)=1) DESC,p.username ASC
   LIMIT 15
   """,u,needle,needle,needle,needle);
  for(var row:people){
   long authorId=((Number)row.get("id")).longValue();
   var invs=db.queryForList("SELECT i.*,EXISTS(SELECT 1 FROM list_replies r WHERE r.invitation=i.id AND r.respondent=?) AS replied FROM list_invitations i WHERE i.author=? AND i.status='open'",u,authorId);
   if(!invs.isEmpty())row.put("invitation",invs.getFirst());
  }
  return people;
 }
 @GetMapping("/discover") List<Map<String,Object>> discover(@AuthenticationPrincipal Jwt j){long u=who(j);ready(u);var result=new ArrayList<Map<String,Object>>();for(var i:db.queryForList("SELECT i.* FROM list_invitations i LEFT JOIN invitation_seen s ON s.invitation=i.id AND s.viewer=? WHERE i.status='open' AND i.author<>? AND NOT EXISTS(SELECT 1 FROM list_replies r WHERE r.invitation=i.id AND r.respondent=?) ORDER BY s.viewer NULLS FIRST,i.created_at DESC",u,u,u)){long a=((Number)i.get("author")).longValue();if(Boolean.TRUE.equals(db.queryForObject(FIT,Boolean.class,a,u))){i.put("person",person(a));result.add(i);if(result.size()==30)break;}}return result;}
 @PostMapping("/advanced") void advanced(@AuthenticationPrincipal Jwt j,@RequestParam int acceptedSeeds){
  long u=who(j);ready(u);if(db.update("INSERT INTO discovery_access VALUES (?) ON CONFLICT DO NOTHING",u)==1)seeds.charge(u,"advanced_discovery","filters/"+u,acceptedSeeds);
 }
 @GetMapping("/advanced") List<Map<String,Object>> advanced(@AuthenticationPrincipal Jwt j,@RequestParam int minAge,@RequestParam int maxAge,@RequestParam(defaultValue="") String theme){
  if(minAge<18||maxAge>100||minAge>maxAge)throw Seeds.conflict("Choose an age range from 18 to 100.");
  if(!db.queryForObject("SELECT EXISTS(SELECT FROM discovery_access WHERE owner=?)",Boolean.class,who(j)))throw Seeds.conflict("Unlock advanced discovery first.");
  return discover(j).stream().filter(i->{var person=(Map<?,?>)i.get("person");int age=(int)person.get("age");return age>=minAge&&age<=maxAge&&(theme.isBlank()||theme.equals(i.get("theme")));}).toList();
 }
 @PostMapping("/invitations/{id}/seen") void seen(@AuthenticationPrincipal Jwt j,@PathVariable long id){db.update("INSERT INTO invitation_seen VALUES (?,?) ON CONFLICT DO NOTHING",who(j),id);}
 @PostMapping("/invitations") Map<String,Object> create(@AuthenticationPrincipal Jwt j,@Valid @RequestBody Invitation i){long u=who(j);db.queryForList("SELECT id FROM accounts WHERE id=? FOR UPDATE",u);ready(u);ContactGuard.check(i.description());if(guard.auth.demo()){if(i.clientId()==null)throw Seeds.conflict("Refresh the invitation form.");var old=db.queryForList("SELECT * FROM list_invitations WHERE author=? AND request_id=?",u,i.clientId());if(!old.isEmpty()){var prior=old.getFirst();if(!prior.get("theme").equals(i.theme())||!prior.get("description").equals(i.description().strip()))fail("Retry identifier already used");return prior;}seeds.charge(u,"invitation","invitation/"+i.clientId(),i.acceptedSeeds());}if(db.queryForObject("SELECT count(*) FROM list_invitations WHERE author=? AND status='open'",Integer.class,u)>0)fail("Close your current invitation first");return db.queryForMap("INSERT INTO list_invitations(author,theme,description,request_id) VALUES (?,?,?,?) RETURNING *",u,i.theme(),i.description().strip(),i.clientId());}
 @GetMapping("/mine") Map<String,Object> mine(@AuthenticationPrincipal Jwt j){long u=who(j);var invitations=db.queryForList("SELECT * FROM list_invitations WHERE author=? ORDER BY id DESC",u);for(var i:invitations){var replies=db.queryForList("SELECT * FROM list_replies WHERE invitation=? AND status='pending'",i.get("id"));for(var r:replies)r.put("person",person(((Number)r.get("respondent")).longValue()));i.put("replies",replies);}return Map.of("invitations",invitations,"replies",db.queryForList("SELECT r.*,i.description FROM list_replies r JOIN list_invitations i ON i.id=r.invitation WHERE respondent=? ORDER BY r.id DESC",u));}
 @PostMapping("/invitations/{id}/close") void close(@AuthenticationPrincipal Jwt j,@PathVariable long id){var rows=db.queryForList("SELECT * FROM list_invitations WHERE id=? AND author=? FOR UPDATE",id,who(j));if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);db.update("UPDATE list_invitations SET status='closed' WHERE id=? AND status='open'",id);db.update("UPDATE list_replies SET status='closed' WHERE invitation=? AND status='pending'",id);}
 @PostMapping("/invitations/{id}/reply") Map<String,Object> reply(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Entry e){ContactGuard.check(e.item(),e.note());long u=who(j);var i=db.queryForMap("SELECT * FROM list_invitations WHERE id=?",id);long a=((Number)i.get("author")).longValue();guard.pair(u,a);fit(u,a);i=db.queryForMap("SELECT * FROM list_invitations WHERE id=? FOR UPDATE",id);if(!i.get("status").equals("open"))fail("Invitation is closed");var old=db.queryForList("SELECT * FROM list_replies WHERE invitation=? AND respondent=?",id,u);if(!old.isEmpty()){var r=old.getFirst();if(!r.get("item").equals(e.item().strip())||!r.get("note").equals(e.note().strip()))fail("You already responded");return r;}return db.queryForMap("INSERT INTO list_replies(invitation,respondent,item,note) VALUES (?,?,?,?) RETURNING *",id,u,e.item().strip(),e.note().strip());}
 @PostMapping("/replies/{id}/withdraw") void withdraw(@AuthenticationPrincipal Jwt j,@PathVariable long id){if(db.update("UPDATE list_replies SET status='withdrawn' WHERE id=? AND respondent=? AND status='pending'",id,who(j))!=1)fail("Reply is no longer pending");}
 @PostMapping("/replies/{id}/pass") void pass(@AuthenticationPrincipal Jwt j,@PathVariable long id){db.update("UPDATE list_replies SET status='passed' WHERE id=? AND status='pending' AND invitation IN (SELECT id FROM list_invitations WHERE author=?)",id,who(j));}
 @PostMapping("/replies/{id}/accept") Map<String,Object> accept(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Entry e){ContactGuard.check(e.item(),e.note());long u=who(j);var r=db.queryForMap("SELECT * FROM list_replies WHERE id=?",id);long other=((Number)r.get("respondent")).longValue();guard.pair(u,other);var i=db.queryForMap("SELECT * FROM list_invitations WHERE id=? FOR UPDATE",r.get("invitation"));if(((Number)i.get("author")).longValue()!=u)throw new ResponseStatusException(HttpStatus.NOT_FOUND);r=db.queryForMap("SELECT * FROM list_replies WHERE id=? FOR UPDATE",id);var old=db.queryForList("SELECT s.* FROM shared_lists s JOIN list_entries e ON e.list_id=s.id AND e.position=2 WHERE s.reply=? AND e.client_id=? AND e.item=? AND e.note=?",id,e.clientId(),e.item().strip(),e.note().strip());if(!old.isEmpty())return old.getFirst();fit(u,other);if(!i.get("status").equals("open")||!r.get("status").equals("pending"))fail("Invitation or reply is no longer open");if(guard.auth.demo())seeds.charge(u,"shared_list","match/"+id,e.acceptedSeeds());long c=db.queryForObject("INSERT INTO conversations(low_id,high_id,unlocked) VALUES (least(?,?),greatest(?,?),?) RETURNING id",Long.class,u,other,u,other,!guard.auth.demo());var s=db.queryForMap("INSERT INTO shared_lists(invitation,reply,conversation) VALUES (?,?,?) RETURNING *",i.get("id"),id,c);db.update("INSERT INTO list_entries VALUES (?,1,?,?,?,?)",s.get("id"),other,r.get("item"),r.get("note"),UUID.randomUUID());db.update("INSERT INTO list_entries VALUES (?,2,?,?,?,?)",s.get("id"),u,e.item().strip(),e.note().strip(),e.clientId());db.update("UPDATE list_invitations SET status='matched' WHERE id=?",i.get("id"));db.update("UPDATE list_replies SET status=CASE WHEN id=? THEN 'accepted' ELSE 'closed' END WHERE invitation=? AND status='pending'",id,i.get("id"));seeds.activateReferral(u);seeds.activateReferral(other);return s;}
 @GetMapping Map<String,Object> all(@AuthenticationPrincipal Jwt j){long u=who(j);var rows=db.queryForList("SELECT s.*,c.closed,i.description,i.theme,CASE WHEN c.low_id=? THEN c.high_id ELSE c.low_id END AS other,CASE WHEN c.closed THEN NULL ELSE last_message.body END AS last_message,CASE WHEN c.closed THEN NULL ELSE last_message.sender END AS last_sender,CASE WHEN c.closed THEN NULL ELSE last_message.created_at END AS last_message_at,CASE WHEN c.closed THEN 0 ELSE (SELECT count(*) FROM messages m WHERE m.conversation_id=c.id AND m.sender<>? AND m.id>COALESCE(cr.last_read_message_id,0)) END AS unread_count FROM shared_lists s JOIN conversations c ON c.id=s.conversation JOIN list_invitations i ON i.id=s.invitation LEFT JOIN conversation_reads cr ON cr.conversation_id=c.id AND cr.user_id=? LEFT JOIN LATERAL (SELECT sender,body,created_at FROM messages WHERE conversation_id=c.id ORDER BY id DESC LIMIT 1) last_message ON true WHERE c.low_id=? OR c.high_id=? ORDER BY s.id DESC",u,u,u,u,u);for(var r:rows)r.put("person",person(((Number)r.get("other")).longValue()));return Map.of("lists",rows);}
 Map<String,Object> access(long id,long u){var s=db.queryForMap("SELECT s.*,c.unlocked,(SELECT count(*)=2 FROM contact_consents WHERE conversation=c.id) AS sharing,EXISTS(SELECT FROM contact_consents WHERE conversation=c.id AND owner=?) AS consented,i.description,i.theme FROM shared_lists s JOIN conversations c ON c.id=s.conversation JOIN list_invitations i ON i.id=s.invitation WHERE s.id=?",u,id);guard.conversation(((Number)s.get("conversation")).longValue(),u);return s;}
 @GetMapping("/{id}") Map<String,Object> get(@AuthenticationPrincipal Jwt j,@PathVariable long id){var s=access(id,who(j));s.put("entries",db.queryForList("SELECT e.*,p.name FROM list_entries e JOIN profiles p ON p.user_id=e.author WHERE list_id=? ORDER BY position",id));return s;}
 @PostMapping("/{id}/entries") Map<String,Object> add(@AuthenticationPrincipal Jwt j,@PathVariable long id,@Valid @RequestBody Entry e){long u=who(j);if(!Boolean.TRUE.equals(access(id,u).get("sharing")))ContactGuard.check(e.item(),e.note());var old=db.queryForList("SELECT * FROM list_entries WHERE list_id=? AND client_id=?",id,e.clientId());if(!old.isEmpty()){var o=old.getFirst();if(((Number)o.get("author")).longValue()!=u||!o.get("item").equals(e.item().strip())||!o.get("note").equals(e.note().strip()))fail("Retry identifier already used");return get(j,id);}var last=db.queryForMap("SELECT * FROM list_entries WHERE list_id=? ORDER BY position DESC LIMIT 1",id);int pos=((Number)last.get("position")).intValue();if(pos==6||((Number)last.get("author")).longValue()==u)fail("Wait for your partner’s turn; lists hold six items");db.update("INSERT INTO list_entries VALUES (?,?,?,?,?,?)",id,pos+1,u,e.item().strip(),e.note().strip(),e.clientId());return get(j,id);}
 @PostMapping("/pause") void pause(@AuthenticationPrincipal Jwt j,@RequestBody Map<String,Boolean> body){db.queryForList("SELECT id FROM accounts WHERE id=? FOR UPDATE",who(j));db.update("UPDATE accounts SET paused=? WHERE id=?",Boolean.TRUE.equals(body.get("paused")),who(j));}
}

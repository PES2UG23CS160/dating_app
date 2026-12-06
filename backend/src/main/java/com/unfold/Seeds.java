package com.unfold;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service @Transactional
class Seeds {
    final JdbcTemplate db;
    final String secret;
    Seeds(JdbcTemplate db,@Value("${unfold.identity-secret}") String secret){this.db=db;this.secret=secret;}
    static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
    String digest(String domain,String value){
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((domain+"|"+value).getBytes(StandardCharsets.UTF_8)));
        } catch(GeneralSecurityException e){throw new IllegalStateException(e);}
    }
    long wallet(long user){
        db.update("INSERT INTO wallets(owner) VALUES (?) ON CONFLICT DO NOTHING",user);
        return db.queryForObject("SELECT id FROM wallets WHERE owner=? FOR UPDATE",Long.class,user);
    }
    long credit(long wallet,String kind,int amount,String reason,String reference){
        long lot=db.queryForObject("INSERT INTO seed_lots(wallet,kind,expires_at) VALUES (?,?,CASE WHEN ?='promotional' THEN now()+(SELECT promo_days FROM discount_rules)*interval '1 day' END) RETURNING id",Long.class,wallet,kind,kind);
        entry(lot,amount,reason,reference);
        return lot;
    }
    void entry(long lot,int delta,String reason,String reference){
        db.update("INSERT INTO seed_entries(lot,delta,reason,reference) VALUES (?,?,?,?)",lot,delta,reason,reference);
    }
    boolean welcome(long user,String email,String phoneDigest){
        long wallet=wallet(user);
        if(db.update("INSERT INTO welcome_claims(email_digest,phone_digest) VALUES (?,?) ON CONFLICT DO NOTHING",digest("email",email.strip().toLowerCase(Locale.ROOT)),phoneDigest)==0)return false;
        credit(wallet,"promotional",500,"Welcome reward","welcome");
        return true;
    }
    void activateReferral(long invitee){
        var rows=db.queryForList("SELECT inviter FROM referrals JOIN oneid ON owner=invitee WHERE invitee=? AND eligible AND NOT rewarded AND inviter IS NOT NULL FOR UPDATE OF referrals",invitee);
        if(rows.isEmpty())return;
        long inviter=(long)rows.getFirst().get("inviter");
        long w=wallet(inviter);
        var policy=db.queryForMap("SELECT * FROM referral_policy");
        if(!db.queryForObject("SELECT EXISTS(SELECT FROM oneid WHERE owner=? AND verified)",Boolean.class,inviter))return;
        if(db.queryForObject("SELECT count(*) FROM seed_entries JOIN seed_lots ON lot=seed_lots.id WHERE wallet=? AND reason='Verified referral'",Integer.class,w)>=(int)policy.get("maximum")||(int)policy.get("seeds")==0)return;
        credit(w,"promotional",(int)policy.get("seeds"),"Verified referral","referral/"+invitee);
        db.update("UPDATE referrals SET rewarded=true WHERE invitee=?",invitee);
    }
    int price(String feature){return db.queryForObject("SELECT seeds FROM feature_prices WHERE feature=?",Integer.class,feature);}
    void charge(long user,String feature,String reference,Integer accepted){
        int cost=price(feature);
        if(accepted==null||cost!=accepted)throw conflict("Review the current "+cost+" Seed price and confirm.");
        spend(wallet(user),cost,feature,reference,List.of("promotional","partner","purchased"));
    }
    void spend(long wallet,int cost,String reason,String reference,List<String> kinds){
        spend(wallet,cost,reason,reference,kinds,null);
    }
    void spend(long wallet,int cost,String reason,String reference,List<String> kinds,Long provider){
        int left=cost;
        for(var lot:db.queryForList("SELECT b.*,l.funding_provider FROM seed_balances b JOIN seed_lots l USING(id) WHERE b.wallet=? AND remaining>0 AND (b.expires_at IS NULL OR b.expires_at>now()) ORDER BY b.expires_at NULLS LAST,id",wallet)){
            if(left==0)break;
            if(!kinds.contains(lot.get("kind"))||(provider!=null&&!provider.equals(lot.get("funding_provider"))))continue;
            int take=Math.min(left,((Number)lot.get("remaining")).intValue());
            entry(((Number)lot.get("id")).longValue(),-take,reason,reference);
            left-=take;
        }
        if(left>0)throw conflict("You have "+(cost-left)+" eligible Seeds. "+cost+" Seeds are required. Open your wallet to recharge.");
    }
}

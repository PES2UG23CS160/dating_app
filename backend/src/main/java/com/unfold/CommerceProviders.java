package com.unfold;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Adapters receive only the information needed for the test transaction or challenge.
interface PaymentProvider {
    String signature(UUID order,int paise,boolean paid);
    boolean verify(UUID order,int paise,boolean paid,String signature);
}
@Component
class SimulatedPayments implements PaymentProvider {
    final Seeds seeds;
    SimulatedPayments(Seeds seeds){this.seeds=seeds;}
    public String signature(UUID order,int paise,boolean paid){return seeds.digest("simulated-payment",order+"/"+paise+"/"+paid);}
    public boolean verify(UUID order,int paise,boolean paid,String signature){
        return MessageDigest.isEqual(signature(order,paise,paid).getBytes(StandardCharsets.US_ASCII),signature.getBytes(StandardCharsets.US_ASCII));
    }
}
interface MobileVerificationProvider {
    record Challenge(String verifier,String demoCode){}
    Challenge issue(long account,String phone);
    boolean matches(long account,String code,String verifier);
}
@Component
class SimulatedMobileVerification implements MobileVerificationProvider {
    final SecureRandom random=new SecureRandom();final Seeds seeds;
    SimulatedMobileVerification(Seeds seeds){this.seeds=seeds;}
    public Challenge issue(long account,String phone){
        String code="%06d".formatted(random.nextInt(1000000));
        return new Challenge(seeds.digest("otp",account+"/"+code),code);
    }
    public boolean matches(long account,String code,String verifier){return seeds.digest("otp",account+"/"+code).equals(verifier);}
}

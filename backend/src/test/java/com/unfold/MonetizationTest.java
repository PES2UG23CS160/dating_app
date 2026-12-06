package com.unfold;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MonetizationTest {
    @Test void discountsRespectEveryBoundInWholeRupees(){
        assertEquals(100,DateLab.cap(130000,110000,5000,5000,10,30000,500,500));
        assertEquals(130,DateLab.cap(130000,100000,2000,1000,10,30000,500,500));
        assertEquals(3,DateLab.cap(130000,100000,2000,1000,10,30000,3,500));
        assertEquals(7,DateLab.cap(130000,100000,2000,1000,10,30000,500,7));
        assertEquals(0,DateLab.cap(15000,10000,0,0,10,30000,500,500));
        assertEquals(0,DateLab.cap(30000,29500,1000,100,10,30000,500,500));
        assertEquals(1,DateLab.cap(30000,29801,0,0,10,30000,500,500));
        assertEquals(0,DateLab.cap(50000,48000,2000,3000,10,30000,500,500));
        assertEquals(0,DateLab.cap(50000,20000,2000,3000,10,30000,0,500));
        assertEquals(0,DateLab.cap(50000,20000,2000,3000,10,30000,500,0));
    }
    @Test void contactFormatsAndLegitimateTitles(){
        for(String restricted:new String[]{"Me @forestfox","reach a [at] mail [dot] com","wa.me/123","nine eight seven six five four three two one zero","9 8-7 6.5 4 3 2 1 0","+91 98765 43210","https://instagram.com/forest","https://linkedin.com/in/forest","https://discord.gg/forest","Snapchat: littlefern","ig: forest.fox","tg=quietrain","danny at gmail dot com","m y n a m e @ g m a i l . c o m"})assertTrue(ContactGuard.restricted(restricted),restricted);
        for(String allowed:new String[]{"The 39 Steps","One Hundred Years of Solitude","1984","2001: A Space Odyssey","https://open.spotify.com/track/3abc5def","https://open.spotify.com/track/3abc5def?si=123456789012345","Room 101, at 7 pm","Let's meet at 7 pm","https://open.spotify.com/track/123456789012345"})assertFalse(ContactGuard.restricted(allowed),allowed);
    }
}

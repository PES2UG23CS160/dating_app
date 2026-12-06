package com.unfold;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class ContactGuard {
    private static final Pattern ADDRESS=Pattern.compile("[a-z0-9._%+-]+\\s*(?:@|\\[at\\]|\\(at\\))\\s*[a-z0-9-]+\\s*(?:\\.|\\[dot\\]|\\(dot\\))\\s*[a-z]{2,}");
    private static final Pattern SPELLED_WORDS_EMAIL=Pattern.compile("\\b[a-z0-9._%+-]+\\s+at\\s+[a-z0-9-]+\\s+dot\\s+(?:com|in|org|net|co|io|me|edu|gov|uk)\\b");
    private static final Pattern HANDLE=Pattern.compile("(?<![\\w@])@[a-z0-9_][a-z0-9._]{1,}|(?:instagram|snapchat|telegram|insta|whatsapp)\\s*(?:handle|username|id|is|:|=)\\s*[:@=]?\\s*[a-z0-9._]{2,}|\\b(?:ig|sc|tg)\\s*(?:handle|username|id|:|=)\\s*[:@=]?\\s*[a-z0-9._]{2,}");
    private static final Pattern LINK=Pattern.compile("(?:instagram\\.com|snapchat\\.com|t\\.me|wa\\.me|whatsapp\\.com|facebook\\.com|fb\\.com|x\\.com|twitter\\.com|tiktok\\.com|linkedin\\.com|threads\\.net|discord\\.gg|discord\\.com|signal\\.me)/");
    private static final Pattern WORD=Pattern.compile("\\b(zero|one|two|three|four|five|six|seven|eight|nine)\\b");
    private static final Pattern PHONE=Pattern.compile("(?<![0-9])(?:[0-9][\\s.()_+-]{0,4}){9,14}[0-9](?![0-9])");
    private static final Pattern ACTIVITY_LINK=Pattern.compile("https?://(?:open\\.spotify\\.com/(?:track|album|playlist)/[a-z0-9]+|(?:www\\.)?goodreads\\.com/book/show/[a-z0-9._-]+)(?:\\?[a-z0-9_=&%-]*)?(?=[\\s#]|$)");
    private static final Pattern SPELLED_EMAIL=Pattern.compile("(?:[a-z0-9][ ._-]*+){2,32}\\s*(?:@|\\(at\\)|\\[at\\])\\s*(?:[a-z0-9][ _-]*+){2,32}\\s*(?:\\.|\\(dot\\)|\\[dot\\])\\s*[a-z](?:\\s*[a-z]){1,5}\\b");
    private static final Pattern NAMED_HANDLE=Pattern.compile("\\b(?:instagram|snapchat|telegram|insta|whatsapp)\\s*(?:handle|username|id)?\\s*(?:is|:|=)\\s*@?\\s*[a-z0-9._]{2,}");
    static boolean restricted(String raw){
        if(raw==null||raw.isBlank())return false;
        String text=Normalizer.normalize(raw,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\p{Cf}","");
        text=ACTIVITY_LINK.matcher(text).replaceAll(" ");
        return SPELLED_EMAIL.matcher(text).find()||SPELLED_WORDS_EMAIL.matcher(text).find()||NAMED_HANDLE.matcher(text).find()||ADDRESS.matcher(text).find()||HANDLE.matcher(text).find()||LINK.matcher(text.replaceAll("\\s","")).find()||PHONE.matcher(WORD.matcher(text).replaceAll("0")).find();
    }
    static void check(String... fields){
        for(String field:fields)if(restricted(field))throw Seeds.conflict("Edit the contact details before sending. Connected people can enable contact sharing together.");
    }
}

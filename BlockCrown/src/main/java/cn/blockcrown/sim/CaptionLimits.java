package cn.blockcrown.sim;

import java.util.function.Consumer;

/** FriendlyByteBuf checks String.length(), including both halves of a surrogate pair.
 * Keep the limits shared between the encoder, decoder and offline script checks. */
public final class CaptionLimits {
    public static final int TITLE=96, WORDS=512;
    private CaptionLimits(){}

    public static boolean fits(String title,String words){
        return title.length()<=TITLE&&words.length()<=WORDS;
    }

    /** Oversize answers bypass the short-lived overlay. Keep every character
     * in the old chapter transcript form; each component fits even when its
     * JSON serializer escapes every UTF-16 unit. */
    public static void transcript(String title,String words,Consumer<String> send){
        String text=title+"：“"+words+"”";
        for(int i=0;i<text.length();){
            int end=i+Math.min(4096,text.length()-i);
            if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            send.accept(text.substring(i,end));
            i=end;
        }
    }
}

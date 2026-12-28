package cn.blockcrown;

import cn.blockcrown.client.CheckCaptionPages;
import cn.blockcrown.sim.Audience;
import cn.blockcrown.sim.CaptionLimits;
import cn.blockcrown.sim.Dominion;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import net.minecraft.network.FriendlyByteBuf;

/** Standalone Forge compile-classpath test. Uses the actual network codec
 * without registering the channel or starting the game. */
public final class CheckReplies {
    private static int checks;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    private static int size(int n){
        int size=1;
        while((n&~127)!=0){size++;n>>>=7;}
        return size;
    }
    private static int bytes(String text){
        int bytes=text.getBytes(StandardCharsets.UTF_8).length;
        return bytes+size(bytes);
    }
    private static void roundTrip(int id,String who,String line){
        var r=new Net.Reply(id,who,line);
        var queue=new ArrayList<Net.Reply>();
        r.route(queue::add,s->{throw new AssertionError("unexpected transcript");});
        check(queue.size()==1&&queue.get(0).equals(r),"one packet");
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try{
            r.write(b);
            check(b.readableBytes()==size(id)+bytes(who)+bytes(line),"unexpected padding");
            check(Net.Reply.read(b).equals(r)&&b.readableBytes()==0,"codec round trip");
        }finally{b.release();}
    }
    private static void overflow(int id,String who,String line){
        var r=new Net.Reply(id,who,line);
        var chat=new ArrayList<String>();
        r.route(packet->{throw new AssertionError("unexpected oversize packet");},chat::add);
        if(id!=0&&who.isEmpty()){
            check(chat.isEmpty(),"cancellation must not repeat an oversize response");
            return;
        }
        String printed=String.join("",chat);
        check(printed.equals(who+"：“"+line+"”"),"transcript lost or reordered text");
        for(String piece:chat){
            check(piece.length()<=4096,"unbounded chat component");
            check(!Character.isHighSurrogate(piece.charAt(piece.length()-1))&&
                !Character.isLowSurrogate(piece.charAt(0)),"cut surrogate");
        }
        if(CaptionLimits.fits(who,line))return;
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try{
            try{r.write(b);throw new AssertionError("unbounded encoder");}
            catch(EncoderException expected){checks++;}
            b.clear();
            b.writeVarInt(id);b.writeUtf(who);b.writeUtf(line);
            try{Net.Reply.read(b);throw new AssertionError("unbounded decoder");}
            catch(DecoderException expected){checks++;}
        }finally{b.release();}
    }
    public static void main(String[] args){
        check(Net.PROTOCOL.equals("12")&&CaptionLimits.WORDS==512&&CaptionLimits.TITLE==96,"reply ABI");
        String name=Dominion.LORDS[1],reply=Audience.recollection(1);
        String full=name.repeat(96).substring(0,96);
        String words=reply.repeat(512/reply.length()+1).substring(0,512);
        String supplementary="\ud83d\udc0e";
        for(int id:new int[]{0,1,127,128,70000}){
            roundTrip(id,name,reply);
            roundTrip(id,full,words);
            roundTrip(id,supplementary.repeat(48),supplementary.repeat(256));
            roundTrip(id,full.substring(0,49),words.substring(0,121));
            roundTrip(id,name,"");
            overflow(id,full+"x",reply);
            overflow(id,name,words+"x");
            overflow(id,supplementary.repeat(48)+"x",reply);
            overflow(id,name,supplementary.repeat(256)+"x");
        }
        roundTrip(77,"",words);
        overflow(77,"",words+"x");
        overflow(0,"",reply);
        overflow(77,name,words.repeat(4));
        // Place the first half of a surrogate pair exactly on the chat boundary.
        overflow(0,name,"-".repeat(4095-name.length()-2)+supplementary+words.repeat(12));
        System.out.println("REPLY_CODEC_OK checks="+checks+" protocol="+Net.PROTOCOL);
        CheckCaptionPages.verify(name,words,full,supplementary);
    }
}

package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.Motion;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** One spoken reply to the player. Ambient conversations stay on the street. */
final class FieldReply {
    private static final int GOLD=0xffffd486, CREAM=0xfffff0d6;
    private static FieldReply current;
    private final Soldier speaker;
    private final String name,words;
    private final int[] syllables;
    private final int start,until;
    private boolean quiet;
    private List<String> rows=List.of();
    private Font type;
    private int span,boxHeight,titleWidth,indent,textWidth,perPage;
    private int[] turns;
    private boolean book,large;
    private float scale;
    private Signature signature;
    private String title;

    /** Most names need one fixed label. A long title can use the whole first
     * row or turn in place. Keep the speech column fixed across those turns. */
    record Signature(List<String> parts,int width,int indent,int lines){
        String at(int elapsed,int ticks){
            int index=elapsed<=0?0:(int)((long)elapsed*parts.size()/ticks);
            return parts.get(Math.min(index,parts.size()-1));
        }
    }
    static Signature signature(String name,int available,int height,boolean single,ToIntFunction<String> measure){
        int half=available/2,full=measure.applyAsInt(name);
        boolean inline=height==22||height==32&&!single&&full<=half;
        int room=inline?available-Math.min(72,half):available;
        List<String> parts=full<=room?List.of(name):CaptionPages.wrap(name,room,measure);
        int width=full;
        if(parts.size()>1){
            width=0;
            for(String part:parts)width=Math.max(width,measure.applyAsInt(part));
        }
        return new Signature(parts,width,inline?width+9:0,height==42||height==32&&inline?2:1);
    }

    private FieldReply(Soldier speaker,Net.Reply reply,int now){
        this.speaker=speaker;
        this.name=reply.name();
        this.words=reply.words();
        syllables=words.codePoints().toArray();
        start=now;
        // Preserve the timing of a greeting. Longer replies need time for every page.
        until=now+Civic.replyTicks(words);
        quiet=Soldier.speechMotion(speaker.houseId(),words)==Motion.COMFORT;
    }
    static void receive(Net.Reply reply){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||!mc.level.dimension().location().equals(FieldNames.MARCHES)
            ||!(mc.level.getEntity(reply.actorId()) instanceof Soldier s)||!s.isAlive()
            ||s.distanceToSqr(mc.player)>12*12||reply.words().isBlank())return;
        if(reply.name().isEmpty()){
            // A different actor (or his next line) might already own the subtitle.
            if(speaking(s)&&current.words.equals(reply.words()))clear();
            return;
        }
        current=new FieldReply(s,reply,mc.player.tickCount);
        FieldNames.clear();
    }
    static boolean speaking(Soldier s){return current!=null&&current.speaker==s;}
    static int lip(Soldier s){
        if(!speaking(s)||s.face()==27&&s.gesture()==Motion.CALM)return -1;
        var player=Minecraft.getInstance().player;
        if(player==null)return -1;
        // A seated envoy can still be speaking long after the hand hits
        // the table. Only the emphatic pauses belong to that short gesture.
        int posture=s.envoyPosture();
        boolean emphasis=posture==1&&s.gesture()==Motion.CRAFT;
        int elapsed=emphasis?(int)s.gestureTime(s.tickCount):0;
        int span=Motion.duration(Motion.CRAFT);
        if(emphasis&&elapsed<span&&(elapsed<4||elapsed>=span-5))return VisagePaint.CONCERN;
        int rest=posture==2?VisagePaint.FIGHT:
                current.quiet||posture==1?VisagePaint.CONCERN:VisagePaint.REST;
        int t=Math.max(0,player.tickCount-current.start),i=t/3;
        if(posture>0&&t<4||t%3==2)return rest;
        int ch=syllable(current.syllables,i);
        if(ch<0)return rest;
        return current.quiet||posture>0?VisagePaint.SOFT_REPLY:(ch+i)%3==0?VisagePaint.VOWEL:VisagePaint.SPEAK;
    }
    // Match Civic.replyTicks and page timing even for supplementary CJK characters.
    static int syllable(int[] points,int i){
        if(i>=points.length)return -1;
        int ch=points[i];
        return Character.isWhitespace(ch)||"，。！？：、；… “”".indexOf(ch)>=0?-1:ch;
    }
    static boolean heard(int actorId,String words){
        return current!=null&&current.speaker.getId()==actorId&&current.words.equals(words);
    }
    static void clear(){
        if(current==null)return;
        current=null;
        FieldNames.clear();
    }
    static void tick(Minecraft mc){
        if(current==null)return;
        var s=current.speaker;
        if(mc.player==null||mc.level!=s.level()||!mc.player.isAlive()||mc.player.isSpectator()
            ||mc.player.tickCount>=current.until||!s.isAlive()||s.distanceToSqr(mc.player)>12*12
            ||mc.level.getEntity(s.getId())!=s)clear();
        if(current==null)return;
        // The vanilla idle horse waits before aligning its shoulders with
        // the replicated heading. Ease a parked messenger's mount into that
        // orientation immediately. Never steer a moving or rideable horse.
        if(s.occupation()==5&&s.isNoAi()&&s.isNoGravity()&&s.getVehicle() instanceof Horse horse&&
                horse.isNoAi()&&horse.isNoGravity()){
            float yaw=horse.getYRot();
            float turn=Math.abs(Mth.wrapDegrees(s.getYHeadRot()-yaw));
            if(turn>=49&&turn<=73){
                float body=Mth.approachDegrees(horse.yBodyRot,yaw,18);
                horse.setYBodyRot(body);
                s.setYBodyRot(body);
            }
        }
        if(!current.quiet&&s.gesture()==Motion.COMFORT){
            // Reply and entity data can cross in transit. Only latch a
            // response delivered with this line, not an earlier gesture.
            float age=s.gestureTime(s.tickCount);
            if(age<Motion.duration(Motion.COMFORT)&&age<=mc.player.tickCount-current.start+2)current.quiet=true;
        }
    }
    static void render(GuiGraphics g){
        if(current==null)return;
        var mc=Minecraft.getInstance();
        if(mc.options.hideGui||mc.options.renderDebug||mc.screen!=null||mc.player==null
            ||mc.level!=current.speaker.level()||mc.player.isSpectator())return;
        current.draw(mc,g);
    }

    /** A short box can share its first row with the name. The following row
     * gets the full width. Reflow only when the window, typeface or line count changes. */
    private void layout(Font font,int available,int height,boolean enlarge){
        if(type==font&&book==CampaignType.book()&&span==available&&boxHeight==height&&large==enlarge)return;
        type=font;book=CampaignType.book();span=available;boxHeight=height;large=enlarge;
        int natural=CampaignType.width(font,words);
        boolean single=natural<=available&&words.indexOf('\n')<0&&words.indexOf('\r')<0;
        signature=signature(name,available,height,single,s->CampaignType.width(font,s));
        perPage=signature.lines();
        titleWidth=signature.width();
        indent=signature.indent();
        scale=height==42&&large&&single&&natural*1.5f<=available?1.5f:1;
        var text=compose(words,available,signature,scale,until-start,
            s->CampaignType.width(font,s),(s,limit)->CampaignType.crop(font,s,limit));
        rows=text.rows();
        turns=text.turns();
        textWidth=text.width();
    }

    record Text(List<String> rows,int[] turns,int width){}
    static Text compose(String words,int available,Signature signature,float scale,int ticks,
                        ToIntFunction<String> measure,BiFunction<String,Integer,String> crop){
        var rows=new ArrayList<String>();
        int perPage=signature.lines(),indent=signature.indent(),textWidth=signature.width();
        for(String paragraph:words.split("\\R")){
            while(!paragraph.isEmpty()){
                int prefix=rows.size()%perPage==0?indent:0;
                String row=crop.apply(paragraph,available-prefix);
                int first=Character.charCount(paragraph.codePointAt(0));
                if(!row.isEmpty()&&row.length()<paragraph.length()&&
                    Character.isHighSurrogate(row.charAt(row.length()-1))&&
                    Character.isLowSurrogate(paragraph.charAt(row.length())))row=row.substring(0,row.length()-1);
                if(row.isEmpty())row=paragraph.substring(0,first);
                while(row.length()>first&&row.length()<paragraph.length()&&
                     ("，。？！：、；’”）〕」》".indexOf(paragraph.codePointAt(row.length()))>=0||
                      "‘“（〔「《".indexOf(row.codePointBefore(row.length()))>=0))
                    row=row.substring(0,row.offsetByCodePoints(row.length(),-1));
                rows.add(row);
                textWidth=Math.max(textWidth,prefix+(int)Math.ceil(measure.applyAsInt(row)*scale));
                paragraph=paragraph.substring(row.length());
            }
        }
        // A short final line should not take half the time away from a full first page.
        int pages=(rows.size()+perPage-1)/perPage;
        int[] turns=pages<2?null:new int[pages-1];
        if(turns!=null){
            int total=6*pages;
            for(String row:rows)total+=row.codePointCount(0,row.length());
            int elapsed=0;
            for(int i=0;i<turns.length;i++){
                elapsed+=6;
                for(int j=0;j<perPage;j++){
                    String row=rows.get(i*perPage+j);
                    elapsed+=row.codePointCount(0,row.length());
                }
                turns[i]=ticks*elapsed/total;
            }
        }
        return new Text(rows,turns,textWidth);
    }

    private void draw(Minecraft mc,GuiGraphics g){
        int w=g.guiWidth(),h=g.guiHeight();
        // Forge stacks the selected item and action bar above the taller bank of hearts.
        int reserve=78;
        if(mc.gui instanceof ForgeGui hud)
            reserve=Math.max(reserve,Math.max(hud.leftHeight,hud.rightHeight)+19);
        int bottom=h-reserve,room=bottom-h/2-9;
        // Several banks of mount health can fill the space below the reticle.
        // The walking ribbon (including its task strip) ends at y=57.
        if(room<22){bottom=h/2-9;room=bottom-62;}
        if(room<22||w<128)return;
        int height=room>=42?42:room>=32?32:22;
        int inset=11,top=bottom-height;
        Font font=mc.font;
        layout(font,Math.min(464,w-12-inset-10),height,w>=448&&h>=324);
        if(rows.isEmpty())return;
        int age=mc.player.tickCount-start,page=0;
        while(turns!=null&&page<turns.length&&age>=turns[page])page++;
        int first=page*perPage;
        int width=Math.min(w-12,Math.max(height==42?182:148,inset+textWidth+10));
        int left=(w-width)/2,right=left+width,x=left+inset;
        g.fill(left+1,top+2,right+1,bottom+2,0x5821160d);
        g.fillGradient(left,top,right,bottom,0xf030251d,0xf21d1816);
        g.fill(left,top,right,top+1,0xd4bf965e);
        g.fill(left,bottom-1,right,bottom,0xd887653e);
        g.fill(left+3,top+4,left+5,bottom-4,0xffcba162);
        boolean two=rows.size()>1;
        int titleY=top+(height==32||height==42&&two?4:6);
        title=signature.at(age,until-start);
        CampaignType.draw(g,font,title,x,titleY,GOLD);
        if(indent==0&&x+titleWidth+14<right-10){
            int end=right-10,y=titleY+4;
            g.fill(x+titleWidth+6,y,end,y+1,0x886e5534);
            g.fill(end-2,y,end+1,y+1,0xffba905a);
            g.fill(end-1,y-1,end,y+2,0xffba905a);
        }
        int lineY=indent!=0?titleY:top+(height==32?18:two?16:scale>1?21:23);
        for(int i=first;i<Math.min(first+perPage,rows.size());i++){
            g.pose().pushPose();
            try{
                g.pose().translate(x+(i==first?indent:0),lineY,0);
                g.pose().scale(scale,scale,1);
                CampaignType.draw(g,font,rows.get(i),0,0,CREAM);
            }finally{g.pose().popPose();}
            lineY+=height==32?14:12;
        }
    }
}

package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Fencing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** One cue for a confirmed contact. The 10-tick field report never rewinds it.
 * Timing follows the level, including pause. No local hit detection. */
final class CombatCue {
    private static long start;
    private static int duration,kind,actor;
    private static String label;
    private static int color;
    private static void expire(){duration=0;kind=0;actor=-1;}
    static void clear(){expire();LoweredShield.clearContact();}
    static void receive(Net.Clash note){
        var mc=Minecraft.getInstance();
        if(mc.level==null||note.ticks()<1||note.ticks()>40||note.actorId()<=0)return;
        switch(note.kind()){
            case cn.blockcrown.sim.Exchange.BLOCKED->{LoweredShield.contact(mc,false);return;}
            case Fencing.READY,Fencing.OPEN->LoweredShield.contact(mc,note.kind()==Fencing.OPEN);
        }
        long now=mc.level.getGameTime();
        if(note.kind()==Fencing.CHECKED&&kind==Fencing.READY&&now-start<duration&&actor!=note.actorId())return;
        switch(note.kind()){
            case Fencing.READY->{label="架开，松盾还击";color=0xffa4ead1;}
            case Fencing.ANSWER->{label="还击命中";color=0xffffdd99;}
            case Fencing.OPEN->{label="盾被压下";color=0xffffa47e;}
            case Fencing.TURNED->{label="截住来刀，护援同袍";color=0xffc4dfae;}
            case Fencing.SAVED->{label="同袍替你截住了来刀";color=0xffb5dfce;}
            case Fencing.CHECKED->{label="对手挡住了";color=0xffeed9bb;}
            default->{return;}
        }
        kind=note.kind();actor=note.actorId();duration=note.ticks();start=now;
    }
    static boolean draw(GuiGraphics g,Minecraft mc,int x,int y,float partial){
        if(duration<=0)return false;
        float left=duration-(mc.level.getGameTime()-start)-partial;
        if(left<=0||left>duration+1){expire();return false;}
        if(kind==Fencing.READY){
            var foe=mc.level.getEntity(actor);
            if(foe==null||!foe.isAlive()){expire();return false;}
        }
        int width=CampaignType.width(mc.font,label);
        int a=x-width/2-6,b=a+width+12;
        int alpha=(int)(Math.min(1,left/3)*255);
        if(alpha<8)return false;
        g.fill(a,y,b,y+15,((alpha*4/5)<<24)|0x171711);
        CampaignType.draw(g,mc.font,label,a+6,y+2,(color&0xffffff)|(alpha<<24));
        if(kind==Fencing.READY||kind==Fencing.OPEN)
            g.fill(a,y+14,a+Math.round((b-a)*Math.min(1,left/duration)),y+15,color);
        return true;
    }
}

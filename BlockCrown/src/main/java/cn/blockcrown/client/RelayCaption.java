package cn.blockcrown.client;

import cn.blockcrown.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** One short reply per formation. Keep the player's aim, field order,
 * combat cues and hotbar clear even in a 320 by 240 scaled window. */
final class RelayCaption {
    private RelayCaption(){}
    private static final CaptionPages pages=new CaptionPages(true);

    static void receive(Net.Reply line){
        var player=Minecraft.getInstance().player;
        if(player!=null&&!line.name().isBlank())pages.receive(line,player.tickCount);
    }
    static boolean heard(String words){return pages.heard(words);}
    static void clear(){pages.clear();}
    static void draw(GuiGraphics g){
        var mc=Minecraft.getInstance();
        if(mc.player==null){clear();return;}
        int now=mc.player.tickCount;
        if(!pages.active(now)||mc.screen!=null||mc.options.hideGui||mc.options.renderDebug)return;
        var f=mc.font;
        var page=pages.frame(now,g.guiWidth(),g.guiHeight(),f,CampaignType.book(),s->CampaignType.width(f,s));
        if(page==null)return;
        int left=7,right=left+page.width()+pages.margin();
        int bottom=pages.bottom(g.guiHeight()),top=bottom-7-14*page.rows().size();
        g.fillGradient(left,top,right,bottom,0xde261f18,0xeb17120f);
        g.fill(left,top,left+2,bottom,0xffbc985b);
        int y=top+5;
        for(var row:page.rows()){
            CampaignType.draw(g,f,row.speaker(),left+8,y,0xffffcf81);
            CampaignType.draw(g,f,row.words(),left+8+row.indent(),y,0xffffefcd);
            y+=14;
        }
    }
}





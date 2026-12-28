package cn.blockcrown.client;

import cn.blockcrown.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** A question, answer and stage direction can arrive together. */
final class ChapterCaption {
    private static final CaptionPages pages=new CaptionPages(false);
    static void receive(Net.Reply reply){
        var player=Minecraft.getInstance().player;
        if(player!=null)pages.receive(reply,player.tickCount);
    }
    static void clear(){pages.clear();}
    static void draw(GuiGraphics g){
        var mc=Minecraft.getInstance();
        if(mc.player==null){clear();return;}
        int now=mc.player.tickCount;
        if(!pages.active(now)||mc.screen!=null||mc.options.hideGui||mc.options.renderDebug)return;
        var f=mc.font;
        var page=pages.frame(now,g.guiWidth(),g.guiHeight(),f,CampaignType.book(),s->CampaignType.width(f,s));
        if(page==null)return;
        int size=Math.max(144,page.width()+pages.margin());
        int h=14+14*page.rows().size(),left=(g.guiWidth()-size)/2,right=left+size;
        int bottom=pages.bottom(g.guiHeight()),top=bottom-h;
        g.fillGradient(left,top,right,bottom,0xe732261b,0xf316110d);
        g.fill(left,top,right,top+1,0xffb58c52);g.fill(left,bottom-1,right,bottom,0xff88643b);
        int y=top+9;
        for(var row:page.rows()){
            if(!row.speaker().isEmpty()){
                Heraldries.shine(g,left+8,y+4,2,0xffd4ae68);
                CampaignType.draw(g,f,row.speaker(),left+15,y,row.speaker().equals("你")?0xffaddcd2:0xffffcf81);
            }
            CampaignType.draw(g,f,row.words(),left+15+row.indent(),y,0xffffefcd);y+=14;
        }
    }
}



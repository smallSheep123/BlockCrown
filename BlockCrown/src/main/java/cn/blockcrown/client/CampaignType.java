package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * One client-session preference for the chart, all its ledgers and the field ribbon.
 * Leave the normal Minecraft typeface untouched. In particular, the default follows
 * the player's language, resource packs and Force Unicode Font setting.
 */
final class CampaignType {
    private static final Style BOOK=Style.EMPTY.withFont(BlockCrown.id("book"));
    private static boolean book;

    private CampaignType(){}
    static boolean book(){return book;}
    static void toggle(){book=!book;}
    static String current(){return book?"宋体":"MC 像素字";}
    static String other(){return book?"MC 像素字":"宋体";}
    static Component label(String s){
        var text=Component.literal(s);
        return book?text.withStyle(BOOK):text;
    }
    static int width(Font font,String s){
        return book?font.width(label(s)):font.width(s);
    }
    static String crop(Font font,String s,int width){
        if(width<=0)return "";
        return book?font.substrByWidth(label(s),width).getString():font.plainSubstrByWidth(s,width);
    }
    static String fit(Font font,String s,int width){
        if(width<=0)return "";
        if(width(font,s)<=width)return s;
        int tail=width(font,"…");
        if(width<tail)return crop(font,s,width);
        return crop(font,s,width-tail)+"…";
    }
    static void draw(GuiGraphics g,Font font,String s,int x,int y,int color){
        if(book)g.drawString(font,label(s),x,y,color,false);
        else g.drawString(font,s,x,y,color,false);
    }
}

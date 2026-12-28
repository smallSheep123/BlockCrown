package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.systems.RenderSystem;

/** Hand-cut atlas marks. The political owner drives the coat of arms, not the local culture. */
final class Heraldries {
    static final int RED=0xFF863D2B,BLUE=0xFF2F5363,GREEN=0xFF2B503A;
    private static final ResourceLocation SIGNS=BlockCrown.id("textures/gui/crests.png"),
        STOCK=BlockCrown.id("textures/gui/vellum.png");
    private static final int[] DYE={RED,BLUE,0xff405834,0xff613a54,0xff305672,0xff1a6059,0xff90551e,0xff7e2d25,0xff825826,0xff754622};
    static int color(int faction){return faction<0||faction>=DYE.length?0xff3a2d22:DYE[faction];}
    private static int index(int faction){return faction<0||faction>=DYE.length?DYE.length-1:faction;}
    static void shine(GuiGraphics g,int x,int y,int r,int color) {
        for(int i=-r;i<=r;i++){
            int w=r-Math.abs(i);g.fill(x-w,y+i,x+w+1,y+i+1,color);
        }
    }
    static void wood(GuiGraphics g,int x,int y,int w,int h){
        g.blit(STOCK,x,y,w,h,0,0,1024,126,1024,512);
    }
    static void vellum(GuiGraphics g,int x,int y,int w,int h){
        g.blit(STOCK,x,y,w,h,0,129,1024,383,1024,512);
    }
    static void stamp(GuiGraphics g,int col,int row,int x,int y,int size){
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        g.blit(SIGNS,x-size/2,y-size/2,size,size,col*128f,row*128f,128,128,1280,1024);
        RenderSystem.disableBlend();
    }
    static void compass(GuiGraphics g,int x,int y){ stamp(g,3,5,x,y,32); }
    static void shield(GuiGraphics g,int x,int y,int side,int size){
        if(side<0||side>=DYE.length)stamp(g,8,7,x,y,size);
        else stamp(g,side,4,x,y,size);
    }
    static void fort(GuiGraphics g,int x,int y,boolean town,int side,int size){
        stamp(g,index(side),town?0:1,x,y,size);
    }
    static void party(GuiGraphics g,int x,int y,int role,int side,int size){
        if(role<=1)stamp(g,Math.max(0,role),5,x,y,size);
        else stamp(g,index(side),role==2?3:2,x,y,size);
    }
    static void player(GuiGraphics g,int x,int y){
        g.fill(x-6,y+7,x+7,y+8,0xff39251c);g.fill(x-4,y+6,x+5,y+7,0xffffdc7a);
        stamp(g,2,5,x,y-2,21);
    }
}

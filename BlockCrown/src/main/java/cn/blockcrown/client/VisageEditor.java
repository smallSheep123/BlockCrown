package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Net;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Visage;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.ThreadLocalRandom;

/** Local fitting room. The campaign and the real player's equipment only change on save. */
final class VisageEditor {
    private static final int INK=0xFF3B2C20, GOLD=0xFFF4CC76, BRASS=0xFFC79B5C;
    private static final int IVORY=0xFFFFEEC8, MUTED=0xFF755438;
    private static final int ROWS=Visage.FIELDS+1;
    private static final String[] EXPRESSIONS={"平时","说话","皱眉","微笑","大笑","难过","疑惑","惊讶"};
    private final CampaignScreen book;
    private final int original;
    private int draft, preset=-1, cursor=-1, focus, expression;
    private int left,top,portraitWidth,portraitHeight,rowsX,right,step;
    private Soldier sitter;
    private float yaw;
    private boolean dragging;

    VisageEditor(CampaignScreen book,int code){
        this.book=book;
        original=code;
        preview(code);
    }

    private void preview(int code){
        draft=code;
        if(draft==0)expression=0;
        preset=-1;
        for(int i=0;i<Visage.PRESETS;i++){
            if(Visage.preset(i)==code){preset=i;break;}
        }
        if(preset>=0||code==0)cursor=preset;
        if(sitter!=null)sitter.visage(code);
    }

    private void change(int row,int delta){
        focus=row;
        if(row==0){
            int index=cursor<0?(delta>0?0:Visage.PRESETS-1):Math.floorMod(cursor+delta,Visage.PRESETS);
            preview(Visage.preset(index));
        }else{
            int field=row-1;
            int value=Math.floorMod(Visage.get(draft,field)+delta,Visage.count(field));
            preview(Visage.set(draft,field,value));
        }
    }

    private void save(){
        Net.send("visage",draft,0);
        book.closeEditor();
    }

    void key(int key,int mods){
        switch(key){
            case GLFW.GLFW_KEY_LEFT -> change(focus,-1);
            case GLFW.GLFW_KEY_RIGHT -> change(focus,1);
            case GLFW.GLFW_KEY_UP -> focus=Math.floorMod(focus-1,ROWS);
            case GLFW.GLFW_KEY_DOWN -> focus=(focus+1)%ROWS;
            case GLFW.GLFW_KEY_TAB -> focus=Math.floorMod(focus+((mods&GLFW.GLFW_MOD_SHIFT)!=0?-1:1),ROWS);
            case GLFW.GLFW_KEY_Q -> yaw-=30;
            case GLFW.GLFW_KEY_E -> yaw+=30;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> save();
        }
    }

    void drag(double dx){
        if(dragging)yaw+=(float)(dx*180/portraitWidth);
    }
    void release(){dragging=false;}
    void scroll(double x,double y,double delta){
        if(delta==0||step<=0||y<top)return;
        if(x>=left&&x<left+portraitWidth&&y<top+portraitHeight)yaw+=(float)delta*15;
        if(x>=rowsX&&x<right&&y<top+ROWS*step)change((int)(y-top)/step,delta>0?-1:1);
    }

    void draw(GuiGraphics g){
        int w=Math.min(506,book.width-12),h=Math.min(334,book.height-12);
        int x=(book.width-w)/2,y=(book.height-h)/2;
        step=(h-58)/ROWS;
        top=y+26;
        left=x+8;
        right=x+w-8;
        portraitWidth=(w-22)*42/100;
        rowsX=left+portraitWidth+6;
        int body=step*ROWS;
        portraitHeight=body-(step>=21?38:21);

        g.fill(x+3,y+3,x+w+3,y+h+3,0x7A130D08);
        g.fill(x,y,x+w,y+h,BRASS);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        g.fill(x+1,y+1,x+w-1,y+21,INK);
        Heraldries.shine(g,x+11,y+11,4,BRASS);
        Heraldries.shine(g,x+11,y+11,2,Heraldries.RED);
        book.text(g,"角色捏脸",x+21,y+6,GOLD);
        String hint=w>=395?"拖动头像旋转    滚轮切换选项":"拖动头像旋转";
        book.button(g,x+w-78,y+3,54,15,"F7 字体",false,null,book::toggleType);
        book.button(g,x+w-21,y+3,17,15,"×",false,null,book::closeEditor);

        portrait(g);
        if(step>=21){
            String state=draft==0?"原版皮肤":preset<0?"自定义面容":Visage.name(preset);
            book.middle(g,book.fit(state+(draft!=original?"（待保存）":""),portraitWidth),
                left+portraitWidth/2,top+portraitHeight+4,INK);
        }
        int turnY=top+body-17,turn=portraitWidth>=172?30:17,reset=turn==30?32:26;
        int faceX=left+turn+reset+6,faceW=portraitWidth-2*turn-reset-9;
        book.button(g,left,turnY,turn,17,turn==30?"左转":"<",false,null,()->yaw-=30);
        book.button(g,left+turn+3,turnY,reset,17,"正面",false,null,()->yaw=0);
        if(draft==0)book.middle(g,"原皮表情",faceX+faceW/2,turnY+4,MUTED);
        else book.button(g,faceX,turnY,faceW,17,"表情 "+EXPRESSIONS[expression],expression!=0,null,
            ()->expression=(expression+1)%EXPRESSIONS.length);
        if(book.over(faceX,turnY,faceW,17))hint=draft==0?"自定义面容可切换表情":"表情仅供预览";
        book.middle(g,book.fit(hint,w-180),x+w/2,y+6,IVORY);
        book.button(g,left+portraitWidth-turn,turnY,turn,17,turn==30?"右转":">",false,null,()->yaw+=30);
        for(int row=0;row<ROWS;row++)entry(g,row);

        int by=y+h-26;
        g.fill(x+1,by-4,x+w-1,by-3,BRASS);
        g.fill(x+1,by-3,x+w-1,y+h-1,INK);
        book.button(g,left,by,56,20,"恢复原皮",false,null,()->preview(0));
        book.button(g,left+60,by,56,20,"随机",false,null,
            ()->preview(Visage.random(ThreadLocalRandom.current().nextLong())));
        if(w>=385)book.middle(g,book.fit("仅在战役中生效",w-268),x+w/2,by+5,IVORY);
        book.button(g,right-118,by,52,20,"取消",false,null,book::closeEditor);
        book.button(g,right-62,by,62,20,"确认保存",true,null,this::save);
    }

    private void entry(GuiGraphics g,int row){
        int field=row-1,y=top+row*step,w=right-rowsX;
        int buttonWidth=w>=220?23:18;
        int first=rowsX+(w>=220?56:40),last=right-buttonWidth;
        boolean hovered=book.link(rowsX,y,w,step,()->change(row,1));
        if(row==0)g.fill(rowsX,y,right,y+step-1,0xFF4A3928);
        else if(hovered||focus==row)g.fill(rowsX,y,right,y+step-1,hovered?0x44BF8643:0x32AD7438);
        else if(row%2==0)g.fill(rowsX,y,right,y+step-1,0x10785B3C);
        if(row>0)g.fill(rowsX,y+step-1,right,y+step,0x39866336);
        if(focus==row)g.fill(rowsX,y+1,rowsX+2,y+step-2,row==0?GOLD:Heraldries.GREEN);
        int ty=y+(step-10)/2;
        String title=row==0?"预设":Visage.label(field);
        book.text(g,book.fit(title,first-rowsX-8),rowsX+6,ty,row==0?GOLD:INK);
        int index=row==0?preset:Visage.get(draft,field);
        int count=row==0?Visage.PRESETS:Visage.count(field);
        String name=draft==0?(row==0?"原版皮肤":"随原皮"):
            row==0?(preset<0?"自定义":Visage.name(preset)):Visage.option(field,index);
        String progress=draft==0||index<0?count+(row==0?" 套":" 种"):(index+1)+"/"+count;
        int a=first+buttonWidth+3,b=last-3;
        if(!progress.isEmpty()&&book.measure(name)+book.measure(progress)+5<=b-a){
            int numberX=b-book.measure(progress);
            book.text(g,progress,numberX,ty,row==0?GOLD:MUTED);
            b=numberX-5;
        }
        book.middle(g,book.fit(name,b-a),(a+b)/2,ty,row==0?IVORY:draft==0?MUTED:INK);
        arrow(g,first,y,buttonWidth,row,-1);
        arrow(g,last,y,buttonWidth,row,1);
    }

    private void arrow(GuiGraphics g,int x,int y,int width,int row,int direction){
        boolean hovered=book.link(x,y,width,step,()->change(row,direction));
        if(hovered)g.fill(x,y+1,x+width,y+step-2,row==0?0xFF775538:0x55975521);
        int cx=x+width/2,cy=y+(step-2)/2;
        int color=row==0?GOLD:hovered?Heraldries.RED:INK;
        for(int i=-3;i<=3;i++){
            int px=cx+direction*(1-Math.abs(i));
            g.fill(px,cy+i,px+2,cy+i+1,color);
        }
    }

    private void portrait(GuiGraphics g){
        int w=portraitWidth,h=portraitHeight;
        g.fill(left,top,left+w,top+h,0xFF805D39);
        g.fillGradient(left+1,top+1,left+w-1,top+h-1,0xFF1B2627,0xFF6F604C);
        book.link(left,top,w,h,()->dragging=true);
        if(sitter==null){
            var level=Minecraft.getInstance().level;
            if(level==null)return;
            sitter=BlockCrown.SOLDIER.get().create(level);
            if(sitter==null)return;
            sitter.setId(-16017);
            sitter.setNoAi(true);
            sitter.setNoGravity(true);
            sitter.visage(draft);
        }
        // Lock eyes and shoulders together for a full turn. The vanilla mouse
        // helper scales head and body yaw differently at large angles.
        float rotation=180+yaw%360;
        sitter.setYRot(rotation);
        sitter.yRotO=sitter.yBodyRotO=sitter.yBodyRot=sitter.yHeadRotO=sitter.yHeadRot=rotation;
        // The tallest topknot reaches 2.14 blocks and long braids end near 1.17.
        int scale=(int)Math.min((w-8)/.84,(h-4)/1.03);
        int feet=top+2+Math.round(2.17f*scale+(h-scale)*.25f);
        g.enableScissor(left+1,top+1,left+w-1,top+h-1);
        g.pose().pushPose();
        try{
            g.pose().translate(0,0,110);
            VisageLook.previewPose(sitter,switch(expression){
                case 1 -> Util.getMillis()/160%2==0?VisagePaint.SPEAK:VisagePaint.VOWEL;
                case 2 -> VisagePaint.FIGHT;
                case 3 -> VisagePaint.SMILE;
                case 4 -> VisagePaint.GRIN;
                case 5 -> VisagePaint.SAD;
                case 6 -> VisagePaint.QUESTION;
                case 7 -> VisagePaint.SURPRISE;
                default -> VisagePaint.REST;
            });
            InventoryScreen.renderEntityInInventory(g,left+w/2,feet,scale,
                new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),sitter);
        }finally{
            VisageLook.previewPose(sitter,VisagePaint.REST);
            g.pose().popPose();
            g.disableScissor();
        }
    }
}

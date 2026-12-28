package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import cn.blockcrown.Net.Field;
import cn.blockcrown.sim.Tourney;
import cn.blockcrown.sim.FieldSignals.Activity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RenderGuiEvent;
import static cn.blockcrown.Net.Field.*;

/** The ribbon sits above the sight line. Leave the hotbar, armour, horse health,
 * item name and the vanilla action bar free for immediate feedback. */
final class FieldHud {
    private static final int BRASS=0xffad8145, GOLD=0xffffd589, CREAM=0xffffedcb, LIGHT=0xffe2d2af;
    private final Field state;
    private final String place,clock,first,second,mission;
    private final boolean couched,duel,arena;
    private int expiry=-1;
    private static net.minecraft.client.KeyMapping emotes;
    private static boolean checked;
    private final Keys hints=new Keys();
    private Keys chart;

    // One measured cell per binding. The preferred break separates current orders
    // from actions. If a longer rebind would clip a key, break between actions instead.
    private static final class Keys {
        private static final int GAP=8;
        private static final class Cell {
            final String key,action;
            int pad,indent,width;
            Cell(String key,String action){this.key=key;this.action=action;}
            void measure(Font font){
                int text=key.isEmpty()?0:CampaignType.width(font,key);
                pad=text==0?0:Math.max(12,text+6);
                indent=(pad-text)/2;
                width=CampaignType.width(font,action)+(pad==0?0:pad+3);
            }
        }
        private final java.util.ArrayList<Cell> cells=new java.util.ArrayList<>(8);
        private int preferred,breakAt,span;
        private boolean book;
        private Font font;
        void label(String text){if(!text.isBlank())cells.add(new Cell("",text));}
        void add(String key,String action){cells.add(new Cell(key,action));}
        void add(char binding,String action){add(key(binding),action);}
        void section(){preferred=cells.size();}
        private int width(int a,int b){
            int n=0;
            for(int i=a;i<b;i++)n+=cells.get(i).width+(i==a?0:GAP);
            return n;
        }
        int measure(Font f){
            if(font!=f||book!=CampaignType.book()){
                font=f;book=CampaignType.book();
                for(var cell:cells)cell.measure(f);
                span=width(0,cells.size());
            }
            return span;
        }
        int lines(int room){
            breakAt=0;
            if(span<=room||cells.size()<2)return 1;
            int widest=Integer.MAX_VALUE;
            for(int i=1;i<cells.size();i++){
                int max=Math.max(width(0,i),width(i,cells.size()));
                if(max<widest||i==preferred&&max<=room){breakAt=i;widest=max;}
                if(i==preferred&&max<=room)break;
            }
            return 2;
        }
        void render(GuiGraphics g,int cx,int y,int room){
            draw(g,cx,y,room,0,breakAt==0?cells.size():breakAt);
            if(breakAt>0)draw(g,cx,y+13,room,breakAt,cells.size());
        }
        private void draw(GuiGraphics g,int cx,int y,int room,int from,int to){
            if(to<=from||room<=0)return;
            int full=width(from,to),slots=to-from-1;
            int trim=slots==0||full<=room?0:Math.min(4,(full-room+slots-1)/slots);
            full-=trim*slots;
            // Normally draw at native pixel size. A full set of long translated
            // modifier bindings can exceed both rows even on the last compact gap.
            int x=cx-full/2;
            if(full>room){
                g.pose().pushPose();
                g.pose().translate(cx,y+5,0);
                float fit=room/(float)full;
                g.pose().scale(fit,fit,1f);
                x=-full/2;y=-5;
            }
            for(int i=from;i<to;i++){
                var cell=cells.get(i);
                int start=x;
                if(cell.pad>0){
                    g.fill(x,y-1,x+cell.pad,y+10,0xff886332);
                    g.fill(x,y-1,x+cell.pad,y+9,0xff473422);
                    CampaignType.draw(g,font,cell.key,x+cell.indent,y,GOLD);
                    start+=cell.pad+3;
                }
                CampaignType.draw(g,font,cell.action,start,y,cell.pad==0?CREAM:LIGHT);
                x+=cell.width+GAP-trim;
            }
            if(full>room)g.pose().popPose();
        }
    }
    private static String name(net.minecraft.client.KeyMapping key){
        return key.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
    }
    private void walkingHints(){
        var options=Minecraft.getInstance().options;
        if(!checked){
            checked=true;
            for(var key:options.keyMappings)
                if("key.emotecraft.fastchoose".equals(key.getName())){emotes=key;break;}
        }
        hints.add(name(options.keyUse),"交谈或上马");
        if(emotes!=null&&!emotes.isUnbound())hints.add(name(emotes),"表情");
    }
    private static String bind(String task){
        // Replacing R before J would remap a rebound R a second time.
        StringBuilder line=null;
        int start=0;
        for(int i=0;i+1<task.length();i++){
            char ch=task.charAt(i);
            if((ch=='R'||ch=='J')&&task.charAt(i+1)==' '){
                if(line==null)line=new StringBuilder();
                line.append(task,start,i).append(key(ch));start=i+1;
            }
        }
        return line==null?task:line.append(task,start,task.length()).toString();
    }
    boolean travelling(){return state.mode()<FIELD;}
    boolean walking(){return state.mode()==WALK;}
    boolean storming(){return state.mode()==STORM;}
    boolean chapter(){return state.mode()==CHAPTER;}
    boolean darkRoom(){return chapter()&&state.controls().activity()==Activity.INTERIOR;}

    /** Keep a single short name in the existing ribbon. Five ticks of
     * persistence bridge a sword swing crossing the edge of a hitbox. */
    private Soldier focus;
    private String focusName;
    private int focusTick;
    private void aim(Minecraft mc){
        int now=mc.player.tickCount;
        if(mc.crosshairPickEntity instanceof Soldier s&&s.isAlive()&&s.hasCustomName()
            &&s.level()==mc.level&&mc.player.distanceToSqr(s)<36){
            if(s!=focus){
                focus=s;
                String name=net.minecraft.ChatFormatting.stripFormatting(s.getCustomName().getString());
                focusName=(s.friendly()?"友军 ":"敌军 ")+name;
            }
            focusTick=now;
        }else if(focus!=null&&(now<focusTick||now-focusTick>5||focus.isRemoved()
                ||!focus.isAlive()||focus.level()!=mc.level||mc.player.distanceToSqr(focus)>36)){
            focus=null;
            focusName=null;
        }
    }
    private void vitality(GuiGraphics g,int x,int y,int width){
        if(focus==null||focus.getMaxHealth()<=0)return;
        // Use the lower edge of the correct army's panel. No floating bars.
        int a=focus.friendly()?x+20:x+width-57,b=focus.friendly()?x+58:x+width-6;
        int length=Math.max(1,Math.min(b-a,Math.round((b-a)*focus.getHealth()/focus.getMaxHealth())));
        g.fill(a,y+16,b,y+18,0xcc180f0a);
        g.fill(a,y+16,a+length,y+17,focus.friendly()?0xff98dcc2:0xffffb783);
    }

    FieldHud(Field value,FieldHud previous){
        state=value;
        if(state.mode()>=FIELD&&previous!=null&&previous.state.mode()==state.mode()){
            focus=previous.focus;focusName=previous.focusName;focusTick=previous.focusTick;
        }
        place=state.place();
        var controls=state.controls();
        // Both ready and couched have a full gauge. The server owns the brief
        // attack window. Never restart a countdown on repeated HUD packets.
        couched=state.mode()==FIELD&&state.gauge()==100&&controls.braced();
        duel=state.mode()==FIELD&&controls.activity()==Activity.SHIELD;
        arena=state.mode()==FIELD&&controls.arena();
        mission=state.gauge()==cn.blockcrown.sim.NavalWatch.HELM_KEYS?NavalHud.controls(232):bind(state.task());
        clock=state.clock()==-2?"夜追":state.clock()<0?"潮汐":digits(state.clock()/60)+":"+digits(state.clock()%60);
        if(state.mode()<FIELD){
            Horizon.standard(state.place(),state.colors());
            first=state.mode()==SCOUT?"远眺":"随军";
            second="";
            chart=new Keys();chart.add('M',"舆图");
            if(state.mode()==SCOUT)hints.label("大队留在原处");else walkingHints();
        }else if(arena){
            boolean viewing=controls.activity()==Activity.WATCH;
            boolean done=controls.activity()==Activity.ENDED;
            first=viewing?Tourney.band(0):done?"裁判":"本人";
            second=state.order();
            if(controls.activity()==Activity.DUEL){
                var options=Minecraft.getInstance().options;
                hints.add(name(options.keyAttack),"出手");
                hints.add(name(options.keyUse),"举盾");
            }
            if(done)hints.label(mission);else hints.add('M',viewing?"离开看台":"弃赛");
        }else if(chapter()&&controls.visit()){
            first=state.order();second=state.enemies()>0?"守卫 "+state.enemies()+" 人":"同行";
            hints.add('R',"交互");hints.add('M',"找蓝旗");
        }else{
            first="我军 "+state.allies()+" 人";
            second=duel?"持盾教头":"敌军 "+state.enemies()+" 人";
            if(duel){hints.label(mission);hints.add('M',"收操");return;}
            boolean school=controls.activity()==Activity.DRILL;
            boolean able=controls.orders();
            boolean signal=controls.signal();
            boolean stopped=controls.paused();
            var player=Minecraft.getInstance().player;
            hints.label(state.unit()+(state.order().isEmpty()?"":"，"+state.order()));
            hints.add('H',"切队");
            if(signal&&!stopped&&player!=null&&!player.isPassenger())hints.add(name(Minecraft.getInstance().options.keyShift)+"+"+key('G'),"停手");
            hints.section();
            if(able){hints.add('G',stopped?"复令":"换令");hints.add('X',"冲锋");}
            if(chapter()){
                hints.add('R',"交互");hints.add('M',"找蓝旗");
            }else{
                if(able)hints.add('Z',"盾墙");
                if(signal){
                    boolean shooters=controls.shooters();
                    boolean pursuit=controls.pursuit();
                    hints.add('J',shooters?stopped?"单轮齐射":"集结/集射":stopped?"指地集结":pursuit?"再指撤令":"集结/截击");
                }
                hints.add('M',school?"收操":"撤退");
            }
        }
    }
    private static String key(char code){return ClientEvents.key(code);}
    private static String digits(int n){return n<10?"0"+n:""+n;}
    private static void center(GuiGraphics g,Font f,String line,int x,int y,int size,int color){
        String text=CampaignType.fit(f,line,size);
        CampaignType.draw(g,f,text,x-CampaignType.width(f,text)/2,y,color);
    }
    private static void backing(GuiGraphics g,int left,int top,int width,int height){
        g.fill(left+1,top+1,left+width+1,top+height+2,0x63231810);
        g.fill(left,top,left+width,top+height,BRASS);
        Heraldries.wood(g,left+1,top+1,width-2,height-2);
        g.fill(left+1,top+1,left+width-1,top+2,0x4bf3cf8c);
    }
    // Inward lance points distinguish the attack window even without colour.
    private static void lancePoints(GuiGraphics g,int left,int right,int y){
        g.fill(left,y,left+12,y+1,GOLD);
        g.fill(right-12,y,right,y+1,GOLD);
        for(int i=0;i<3;i++){
            g.fill(left+7+i,y-3+i,left+8+i,y+4-i,GOLD);
            g.fill(right-8-i,y-3+i,right-7-i,y+4-i,GOLD);
        }
    }
    void render(RenderGuiEvent.Post e){
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.options.hideGui||mc.options.renderDebug||mc.screen!=null||
            !mc.level.dimension().location().equals(BlockCrown.id("marches")))return;
        if(expiry<0)expiry=mc.player.tickCount+60;
        if(mc.player.tickCount>expiry)return;
        int w=e.getWindow().getGuiScaledWidth(),h=e.getWindow().getGuiScaledHeight();
        GuiGraphics g=e.getGuiGraphics();
        Font f=mc.font;
        if(state.mode()<FIELD){
            String pos="X "+mc.player.getBlockX()+"，Z "+mc.player.getBlockZ();
            boolean riding=mc.player.isPassenger()&&state.mode()==WALK;
            int split=Math.max(74,CampaignType.width(f,pos)+8);
            int x=6,y=6,keyWidth=Math.min(w/3,chart.measure(f)+4);
            int lower=split+(riding?CampaignType.width(f,"骑行中"):hints.measure(f))+12;
            int width=Math.min(w-12,Math.max(lower,Math.max(69,CampaignType.width(f,place))+keyWidth+90));
            int placeWidth=width-keyWidth-90;
            backing(g,x,y,width,20);
            if(state.colors()>=0)Heraldries.shield(g,x+12,y+10,state.colors(),18);
            else Heraldries.stamp(g,3,5,x+12,y+10,17);
            center(g,f,place,x+23+placeWidth/2,y+5,placeWidth,GOLD);
            center(g,f,first,x+38+placeWidth,y+5,30,CREAM);
            center(g,f,clock,x+70+placeWidth,y+5,34,LIGHT);
            chart.render(g,x+width-3-keyWidth/2,y+5,keyWidth);
            g.fill(x+3,y+20,x+width-3,y+35,0xc4221c16);
            split=Math.min(split,width-75);
            center(g,f,pos,x+3+split/2,y+22,split-5,LIGHT);
            int mid=x+split+(width-split)/2;
            if(riding)center(g,f,"骑行中",mid,y+22,width-split-7,CREAM);
            else hints.render(g,mid,y+22,width-split-7);
            if(!state.task().isBlank()){
                int size=Math.min(w-12,Math.max(width,CampaignType.width(f,mission)+18));
                g.fill(x+3,y+36,x+size-3,y+51,0xc4221c16);
                center(g,f,mission,x+size/2,y+38,size-12,GOLD);
            }
            return;
        }
        int minWidth=arena?Math.max(274,CampaignType.width(f,place)+175):
                chapter()?Math.max(282,CampaignType.width(f,mission)+20):Math.max(286,CampaignType.width(f,mission)+32);
        int width=Math.min(w-16,Math.max(minWidth,hints.measure(f)+12)),x=(w-width)/2,y=h<280?3:6,c=x+width/2;
        backing(g,x,y,width,21);
        int left=Math.max(61,Math.min(89,CampaignType.width(f,first)+26));
        int right=Math.max(61,Math.min(77,CampaignType.width(f,second)+10));
        g.fill(x+2,y+2,x+left,y+19,0xbb214c44);
        g.fill(x+width-right,y+2,x+width-2,y+19,chapter()&&state.controls().visit()&&state.enemies()==0?0xbb214c44:0xbb802d25);
        Heraldries.shield(g,x+12,y+10,state.colors(),18);
        center(g,f,first,x+21+(left-21)/2,y+5,left-24,CREAM);
        center(g,f,second,x+width-right/2,y+5,right-6,CREAM);
        aim(mc);
        boolean identify=focus!=null&&!duel&&!arena;
        int timeWidth=state.clock()<0?37:54;
        int labelWidth=width-left-right-timeWidth-8;
        center(g,f,identify?focusName:place,x+left+2+labelWidth/2,y+5,labelWidth,
            identify?(focus.friendly()?0xffb6ead3:0xffffbea0):GOLD);
        vitality(g,x,y,width);
        center(g,f,state.clock()<0?clock:"余 "+clock,x+width-right-2-timeWidth/2,y+5,timeWidth,state.clock()<30?0xffff9c75:CREAM);
        if(duel&&CombatCue.draw(g,mc,c,y+22,e.getPartialTick()))return;
        int extra=(hints.lines(width-12)-1)*13;
        g.fill(x+4,y+21,x+width-4,y+36+extra,0xf01e1915);
        hints.render(g,c,y+23,width-12);
        if(duel||arena&&state.controls().activity()==Activity.ENDED)return;
        y+=extra;
        if(state.gauge()<0&&CombatCue.draw(g,mc,c,y+38,e.getPartialTick()))return;
        if(state.gauge()>=0||!state.task().isEmpty()){
            int textWidth=CampaignType.width(f,mission);
            int span=Math.min(width-12,Math.max(178,textWidth+(couched?48:12)));
            g.fill(c-span/2,y+36,c+span/2,y+52,couched?0xf476291c:0xe8292018);
            if(couched&&span-textWidth>=44)lancePoints(g,c-span/2+6,c+span/2-6,y+43);
            center(g,f,mission,c,y+38,span-4,couched?CREAM:GOLD);
            if(state.gauge()>=0){
                int a=c-span/2,b=a+span;
                g.fill(a,y+51,b,y+54,0xff3b2119);
                int len=Math.max(0,Math.min(100,state.gauge()))*span/100;
                int fill=couched?0xffffbd5b:state.mode()==FIELD&&state.gauge()>=100?0xff91d7b3:0xffe6ae58;
                if(len>0)g.fill(a,y+51,a+len,y+53,fill);
            }
        }
        if(state.gauge()>=0)CombatCue.draw(g,mc,c,y+57,e.getPartialTick());
    }
}

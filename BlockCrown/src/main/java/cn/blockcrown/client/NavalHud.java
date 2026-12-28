package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.NavalShip;
import cn.blockcrown.Net;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.NavalSpeech;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import static java.lang.Math.*;

/** Two instruments beside the normal field HUD. They read the actual mounted
 * vessel, so a world switch, dismount or scene cleanup cannot leave stale data. */
public final class NavalHud {
    /** Keep this listener ahead of the ordinary context-action dispatch, so
     * pressing both controls on the same tick starts a sighted shot. */
    @Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
    public static final class Aim {
        private static int seat=-1,frames,flagship=-1,landed;
        private static boolean fire;
        private static boolean modifier(Minecraft mc){
            KeyMapping k=mc.options.keySprint;
            if(k.isUnbound())return false;
            if(!mc.options.toggleSprint().get())return k.isDown();
            // A sprint toggle left on before boarding is not an order
            // to spend a trade good. Require a physical press in this mode.
            var key=k.getKey();long window=mc.getWindow().getWindow();
            return switch(key.getType()){
                case KEYSYM->com.mojang.blaze3d.platform.InputConstants.isKeyDown(window,key.getValue());
                case MOUSE->org.lwjgl.glfw.GLFW.glfwGetMouseButton(window,key.getValue())==org.lwjgl.glfw.GLFW.GLFW_PRESS;
                default->false;
            };
        }
        @SubscribeEvent(priority=EventPriority.HIGH)
        public static void input(TickEvent.ClientTickEvent event){
            if(event.phase!=TickEvent.Phase.END)return;
            var mc=Minecraft.getInstance();
            // Only an entity ID survives the dismount. Never hold a level
            // or search a whole fleet to draw the short boarding plan.
            if(mc.player==null||mc.level==null)flagship=-1;
            else if(mc.player.getVehicle() instanceof NavalShip here&&here.kind()==NavalDuel.OWN){
                flagship=here.getId();landed=here.tickCount;
            }else if(flagship>=0&&!(mc.level.getEntity(flagship) instanceof NavalShip))flagship=-1;
            if(mc.player==null||!mc.hasSingleplayerServer()||
               !(mc.player.getVehicle() instanceof NavalShip n)||n.kind()!=NavalDuel.OWN||n.locked()||n.hauling()){
                seat=-1;frames=0;return;
            }
            if(seat!=n.getId()){seat=n.getId();frames=0;}
            if(mc.screen==null&&mc.options.keyJump.isDown()){
                boolean lit=modifier(mc);
                if(frames++%6==0||lit!=fire)Net.send("shipSight",1,lit?1:0);
                fire=lit;
            }else if(frames>0){frames=0;Net.send("shipSight",0,0);}
        }
    }
    private static String compact(String name){
        return name.replace("数字小键盘","KP").replace("小键盘 ","KP").replace("KEYPAD ","KP")
            .replace("NUMPAD ","KP").replace("MOUSE BUTTON ","鼠").replace("鼠标按键 ","鼠")
            .replace("LEFT SHIFT","L-SHIFT").replace("RIGHT SHIFT","R-SHIFT")
            .replace("LEFT CONTROL","L-CTRL").replace("RIGHT CONTROL","R-CTRL");
    }
    private static String key(KeyMapping binding){
        return compact(binding.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT));
    }
    static String controls(int room){
        var mc=Minecraft.getInstance();
        var options=mc.options;
        String sail=key(options.keyUp)+"/"+key(options.keyDown);
        String turn=key(options.keyLeft)+"/"+key(options.keyRight);
        String action=compact(ClientEvents.key('R'));
        String text=sail+" 张帆收帆，"+turn+" 转舵，"+action+" 射弩或接舷";
        if(CampaignType.width(mc.font,text)>room)text=sail+" 调帆，"+turn+" 转舵，"+action+" 射弩接舷";
        // The shot key already appears beside the reticle in play. If the
        // user bound several long chords, keep both steering pairs legible.
        if(CampaignType.width(mc.font,text)>room)text="调帆 "+sail+"，转舵 "+turn;
        return text;
    }
    private static final int GOLD=0xfff2cd83,HORN=0xfff9e5b9,JADE=0xff9cd4b4,RUST=0xffff9e79,BRONZE=0xffb49158;
    private static void frame(GuiGraphics g,int x,int y,int w,int h){
        g.fill(x+1,y+1,x+w+2,y+h+2,0x4a110e0a);
        g.fill(x,y,x+w,y+h,BRONZE);
        g.fillGradient(x+1,y+1,x+w-1,y+h-1,0xff283b3c,0xfa162629);
        g.fill(x+4,y+1,x+w-4,y+2,0x6affedb1);
    }
    private static void label(GuiGraphics g,Font f,String text,int x,int y,int room,int ink){
        CampaignType.draw(g,f,CampaignType.fit(f,text,room),x,y,ink);
    }
    private static void arrow(GuiGraphics g,int x,int y,int length,double yaw,int rgb){
        double dx=sin(yaw),dy=-cos(yaw);
        for(int i=1;i<=length;i++){
            int a=x+(int)round(dx*i),b=y+(int)round(dy*i);
            g.fill(a,b,a+1,b+1,rgb);
            if(i>=length-3){
                int side=length-i;
                for(int s=-1;s<=1;s+=2){
                    int u=a+(int)round(s*dy*side*.72),v=b-(int)round(s*dx*side*.72);
                    g.fill(u,v,u+1,v+1,rgb);
                }
            }
        }
    }
    private static void compass(GuiGraphics g,NavalShip n,int x,int y){
        for(int i=0;i<32;i++){
            int r=i%4==0?12:11;
            int a=x+(int)round(sin(i*PI/16)*r),b=y+(int)round(cos(i*PI/16)*r);
            // The arc is relative to the bow, never the third-person camera.
            boolean arc=abs(i-16)*11.25<NavalDuel.ARC;
            int dot=arc?2:1;
            g.fill(a,b,a+dot,b+dot,arc?GOLD:BRONZE);
        }
        double heading=toRadians(n.getYRot()-180);
        arrow(g,x,y,9,toRadians(n.windDegrees())-heading,JADE);
        arrow(g,x,y,10,toRadians(n.bearing()),RUST);
        Heraldries.shine(g,x,y,1,HORN);
        Heraldries.shine(g,x,y-13,1,GOLD);
    }
    private static void hp(GuiGraphics g,Font f,int x,int y,int w,String who,int value,int max,int ink){
        String score=value+"/"+max;
        if(CampaignType.width(f,who)+CampaignType.width(f,score+" 点")<=w-11)score+=" 点";
        int right=CampaignType.width(f,score);
        label(g,f,who,x+4,y,w-right-11,ink);
        label(g,f,score,x+w-5-right,y,right+1,HORN);
        g.fill(x+4,y+11,x+w-4,y+13,0xff130e0a);
        if(value>0)g.fill(x+4,y+11,x+4+(w-8)*value/max,y+13,value*3<max?RUST:ink);
    }
    private static void tiller(GuiGraphics g,NavalShip n,int x,int y,int width){
        int mid=x+width/2,span=width/2-7;
        int blade=mid+round(n.rudder()*span);
        g.fill(mid-span,y,mid+span+1,y+1,0xff667879);
        for(int mark=-2;mark<=2;mark++){
            int a=mid+mark*span/2;
            g.fill(a,y-1,a+1,y+2,mark==0?HORN:BRONZE);
        }
        g.fill(min(mid,blade),y,max(mid,blade)+1,y+1,GOLD);
        g.fill(blade-1,y-2,blade+2,y+2,abs(n.rudder())<.02?JADE:GOLD);
    }
    private static void reticle(GuiGraphics g,int cx,int cy,int ink){
        // Frame the vanilla crosshair without hiding the centre or changing
        // the camera FOV. Both the pitch and bearing still come from the rider.
        for(int sign:new int[]{-1,1}){
            int a=cx+sign*12;
            g.fill(a-1,cy-4,a+2,cy+5,0x9e20140d);
            g.fill(a,cy-3,a+1,cy+4,ink);
            g.fill(a+(sign<0?-4:0),cy,a+(sign<0?1:5),cy+1,ink);
        }
        g.fill(cx,cy-13,cx+1,cy-8,ink);
        g.fill(cx,cy+8,cx+1,cy+11,ink);
    }
    // Bow-relative arc. The pale hairline is the manual training angle,
    // while the diamond stays on the vessel regardless of camera direction.
    private static void arc(GuiGraphics g,NavalShip n,int x,int y,int width){
        int span=(width-14)/2,l=x-span,r=x+span;
        frame(g,l-6,y-6,2*span+13,13);
        g.fill(l,y,r+1,y+1,0xff805d46);
        int edge=span*NavalDuel.ARC/90;
        g.fill(x-edge,y,x+edge+1,y+1,GOLD);
        for(int sign:new int[]{-1,1}){
            g.fill(x+sign*edge,y-2,x+sign*edge+1,y+3,BRONZE);
            g.fill(x+sign*span,y-1,x+sign*span+1,y+2,BRONZE);
        }
        g.fill(x,y-3,x+1,y+4,HORN);
        if(n.aim()!=NavalWatch.AUTO){
            int mark=x+max(-90,min(90,n.traverse()))*span/90;
            g.fill(mark-1,y+2,mark+2,y+4,JADE);
        }
        int b=n.bearing(),a=x+max(-90,min(90,b))*span/90;
        int ink=n.board()?JADE:n.crossing()?GOLD:RUST;
        if(abs(b)>90){
            int sign=b<0?-1:1;
            for(int i=0;i<=3;i++)g.fill(a+sign*i,y-3+i,a+sign*i+1,y+4-i,ink);
        }else for(int i=-3;i<=3;i++)g.fill(a+i,y-3+abs(i),a+i+1,y+4-abs(i),ink);
    }
    private static void deck(GuiGraphics g,Minecraft mc,NavalShip n,int x,int y,int w,int right,int top){
        var f=mc.font;int aim=n.aim();
        String aid;
        boolean danger=n.heat()>0||n.exposed(),holdAim=false;
        if(danger)aid=key(mc.options.keyDown)+(n.heat()>0?" 收帆灭火":" 收帆避火星");
        else if(n.swimmers()>0){
            int b=n.swimmerBearing();
            String bearing=abs(b)<=5?"前":b<0?"左"+abs(b)+"°":"右"+b+"°";
            aid=n.swimmers()+" 人落水，"+bearing+" "+n.swimmerRange()+" 格";
            if(n.swimmerRange()<=6)aid="按住 "+key(mc.options.keyDown)+" 收帆救人";
        }else if(n.ignition()&&!n.board())aid=n.spent()?"火矢已用":n.supplied()?"火矢耗 1 份羊毛":"火矢缺 1 份羊毛";
        else if(aim!=NavalWatch.AUTO&&!n.spent()&&!mc.options.keySprint.isUnbound())
            aid=key(mc.options.keySprint)+" 火矢耗羊毛 1 份";
        else if(n.repair()>0)aid="堵漏 "+n.repair()+"%，开火会停";
        else if(n.canMend()&&n.castIn()>0)aid="先避钩，再堵漏";
        else if(n.canMend())aid="按住 "+key(mc.options.keyDown)+" 停船堵漏";
        else if(n.mended())aid="本战已堵漏";
        else if(aim!=NavalWatch.AUTO)aid="手瞄时预留提前量";
        else if(n.supplied()&&!mc.options.keySprint.isUnbound())aid=key(mc.options.keyJump)+" 手瞄 / 火矢";
        else {holdAim=true;aid="按住 "+key(mc.options.keyJump)+" 手瞄";}
        if(CampaignType.width(f,aid)>w-8){
            if(danger)aid="灭火 "+key(mc.options.keyDown);
            else if(n.ignition())aid=n.spent()?"火矢已用":n.supplied()?"火矢耗 1 份羊毛":"缺 1 份羊毛";
            else if(aim!=NavalWatch.AUTO&&!n.spent()&&n.swimmers()==0)aid="火矢 "+key(mc.options.keySprint);
            else if(n.swimmers()>0&&n.swimmerRange()<=6)aid="救人 "+key(mc.options.keyDown);
            else if(n.swimmers()>0)aid=n.swimmers()+"人落水，"+(abs(n.swimmerBearing())<=5?"前方":(n.swimmerBearing()<0?"左":"右")+abs(n.swimmerBearing())+"° ")+n.swimmerRange()+"格";
            else if(n.repair()==0&&n.canMend())aid="堵漏 "+key(mc.options.keyDown);
            else if(holdAim)aid="手瞄 "+key(mc.options.keyJump);
        }
        frame(g,x,y-19,w,17);
        label(g,f,aid,x+4,y-15,w-8,danger||n.swimmers()>0||n.ignition()&&!n.supplied()?RUST:n.repair()>0?JADE:GOLD);
        if(aim!=NavalWatch.AUTO&&mc.options.getCameraType().isFirstPerson())
            reticle(g,g.guiWidth()/2,g.guiHeight()/2,aim>NavalWatch.CANVAS?RUST:aim==NavalWatch.CANVAS?JADE:GOLD);
        if(n.swimmers()>0||n.enemyHeat()>0||n.torn()>0||n.crossed()||n.strike()!=0||n.rescued()>0||n.guardRows()>0||n.sweep()!=0){
            boolean spare=n.escorts()==2&&(n.wingHP(0)>0||n.wingHP(1)>0);
            if(n.swimmers()>0){
                String timer="约剩 "+n.rescueWindow()+" 秒";
                int span=CampaignType.width(f,timer);
                String help=n.rescueBoat()?"分艇接应":spare&&n.swimmerRange()>6?compact(ClientEvents.key('Z'))+" 派艇救人":"收帆救人";
                if(CampaignType.width(f,help)>w-14-span&&spare&&!n.rescueBoat()&&n.swimmerRange()>6)
                    help=compact(ClientEvents.key('Z'))+" 救人";
                frame(g,right,top-19,w,17);
                label(g,f,help,right+4,top-15,w-14-span,GOLD);
                label(g,f,timer,right+w-4-span,top-15,span,RUST);
                return;
            }
            String result=
                n.enemyHeat()>0?"敌船起火，耐久下降":
                n.blocked()?"护板挡箭，绕舷":n.crossed()?"侧击多伤 "+NavalDuel.RAKE+" 点":n.torn()>0?"敌帆受损 "+((n.torn()+19)/20)+" 秒":
                n.guardRows()>0?"绕开敌船首护板":n.sweep()!=0?"快艇绕向"+(n.sweep()<0?"左":"右")+"舷":
                n.strike()!=0?"命中船舷":"已救起 "+n.rescued()+" 人";
            frame(g,right,top-19,w,17);
            label(g,f,result,right+4,top-15,w-8,n.blocked()?RUST:GOLD);
        }
    }
    /** Own bow is up. The gold boards and white ladders use the same
     * local coordinates as the walkable plates and rescue tests. */
    private static void plan(GuiGraphics g,Minecraft mc,NavalShip n){
        var p=mc.player;
        int age=n.tickCount-Aim.landed,state=n.climb();
        if(age<0||age>120&&state==0||n.ended()||p.distanceToSqr(n)>1600)return;
        int joined=n.joined(),x=6,y=g.guiHeight()-120,w=143,a=x+32,b=y+31;
        double heading=toRadians(n.getYRot()),dx=p.getX()-n.getX(),dz=p.getZ()-n.getZ();
        double u=-cos(heading)*dx-sin(heading)*dz-joined*NavalDuel.BERTH*.5;
        double v=-sin(heading)*dx+cos(heading)*dz;
        frame(g,x,y,w,62);
        for(int sign=-1;sign<=1;sign+=2){
            int cx=a+sign*12;
            g.fill(cx-9,b-21,cx+9,b+22,sign==joined?0xff924631:0xff386c71);
            g.fill(cx-8,b-20,cx+8,b+21,sign==joined?0xff6b3126:0xff295259);
            if(sign!=joined)arrow(g,cx,b-15,7,0,GOLD);
            for(int end=-1;end<=1;end+=2){
                int ly=b+(int)round(NavalGangway.RUNG*3)*end;
                for(int side=-1;side<=1;side+=2){
                    int lx=cx+side*9;
                    g.fill(lx-1,ly-2,lx+1,ly+3,0xfff9f3d7);
                }
            }
            int mid=b+sign*16;
            g.fill(a-5,mid-4,a+5,mid+5,GOLD);
            for(int i=-1;i<=1;i++)g.fill(a-5,mid+i*3,a+5,mid+1+i*3,0xffad783d);
        }
        int px=a+(int)round(max(-24,min(24,u*3))),py=b-(int)round(max(-24,min(24,v*3)));
        double yaw=toRadians(p.getYRot()-n.getYRot());
        arrow(g,px,py,7,yaw,0xffffffff);
        g.fill(px-2,py-2,px+3,py+3,0xff141916);
        g.fill(px-1,py-1,px+2,py+2,0xffffffff);
        int tx=x+64,room=w-68;
        if(state>0){
            var r=NavalGangway.ladder(u,v);
            double gap=hypot(r.u()-u,r.v()-v);
            int turn=(int)round(toDegrees(NavalDuel.wrap(atan2(r.u()-u,r.v()-v)-yaw)));
            int rx=a+(int)round(3*r.u()),ry=b-(int)round(3*r.v());
            g.fill(rx-2,ry-3,rx+2,ry+3,age%10<6?GOLD:JADE);
            String way=gap<=1.06?"靠梯上浮":abs(turn)>148?"向后转":abs(turn)<14?"向前":(turn<0?"左转":"右转")+abs(turn)+"°";
            label(g,mc.font,"攀梯剩 "+(state+19)/20+" 秒",tx,y+8,room,RUST);
            label(g,mc.font,way,tx,y+25,room,HORN);
            label(g,mc.font,"超时扣 3 生命",tx,y+42,room,GOLD);
        }else{
            label(g,mc.font,state<0?(state==-1?"攀梯上船":"已被救起"):joined>0?"右舷搭板":"左舷搭板",tx,y+8,room,GOLD);
            label(g,mc.font,compact(ClientEvents.key('Z'))+" 盾墙",tx,y+25,room,HORN);
            label(g,mc.font,compact(ClientEvents.key('X'))+" 突击",tx,y+42,room,HORN);
        }
    }
    private static void cry(GuiGraphics g,Font f,NavalShip ship){
        var line=NavalSpeech.decode(ship.voice());
        if(line==null||ship.ended())return;
        String who=line.speaker+"：";
        int name=CampaignType.width(f,who),span=name+CampaignType.width(f,line.words);
        float size=min(1f,(g.guiWidth()-30f)/span);
        int w=(int)ceil(span*size)+16,x=(g.guiWidth()-w)/2,y=(g.guiHeight()<280?3:6)+69;
        frame(g,x,y,w,19);
        g.pose().pushPose();
        g.pose().translate(x+8,y+4,0);
        g.pose().scale(size,size,1);
        CampaignType.draw(g,f,who,0,0,line.hostile()?RUST:GOLD);
        CampaignType.draw(g,f,line.words,name,0,HORN);
        g.pose().popPose();
    }
    static void render(GuiGraphics g,Minecraft mc){
        if(mc.player==null||mc.level==null||mc.screen!=null||mc.options.hideGui||mc.options.renderDebug)return;
        if(Aim.flagship>=0&&mc.level.getEntity(Aim.flagship) instanceof NavalShip flagship&&flagship.kind()==NavalDuel.OWN)
            cry(g,mc.font,flagship);
        if(!(mc.player.getVehicle() instanceof NavalShip n)||n.kind()!=NavalDuel.OWN||n.locked()){
            if(Aim.flagship>=0&&mc.level.getEntity(Aim.flagship) instanceof NavalShip ship&&
                ship.kind()==NavalDuel.OWN&&ship.locked())plan(g,mc,ship);
            return;
        }
        Font font=mc.font;
        int w=g.guiWidth(),h=g.guiHeight();
        int x=6,y=h-104,bw=min(112,(w-68)/2),left=w-bw-6;
        frame(g,x,y,bw,53);
        compass(g,n,x+17,y+17);
        double tail=cos(toRadians(n.windDegrees()-n.getYRot()+180));
        String trim=tail<-.82?"顶风":tail<-.28?"逆风":tail>.67?"顺风":"横风";
        String wind="吹向"+Naval.direction(n.wind())+"，"+n.force()+"级"+trim;
        if(CampaignType.width(font,wind)>bw-37)wind="向"+Naval.direction(n.wind())+"，"+n.force()+"级"+trim;
        label(g,font,wind,x+34,y+3,bw-37,JADE);
        int speed=(n.speed()+2)/5;
        String pace="船速 "+speed/10+"."+speed%10+" 格/秒";
        label(g,font,"张帆 "+n.canvas()+"%",x+34,y+14,bw-37,HORN);
        label(g,font,pace,x+34,y+25,bw-37,HORN);
        int b=n.bearing();
        String course=n.ended()?(n.health()<=0?"我船沉没":n.enemyHP()<=0?"敌船沉没":"交战结束"):
            n.hauling()?"收索并舷":"敌船在"+(abs(b)<5?"前方":(b<0?"左":"右")+abs(b)+"°")+" "+n.range()+" 格";
        label(g,font,course,x+5,y+36,bw-9,RUST);
        tiller(g,n,x,y+48,bw);
        int count=n.convoy()?3:2,top=y-16*n.escorts();
        frame(g,left,top,bw,6+16*(count+n.escorts()));
        hp(g,font,left,top+4,bw,n.heavy()?"我方宽舷耐久":"我方快桨耐久",n.health(),n.maxHealth(),GOLD);
        hp(g,font,left,top+20,bw,n.enemyMax()==NavalDuel.enemyMax(true)?"敌方重弩耐久":"敌方快袭耐久",n.enemyHP(),n.enemyMax(),RUST);
        if(n.convoy())hp(g,font,left,top+36,bw,"商船耐久",n.merchantHP(),NavalDuel.FREIGHT,n.merchantHP()*2<NavalDuel.FREIGHT?RUST:JADE);
        for(int i=0;i<n.escorts();i++)hp(g,font,left,top+4+16*(count+i),bw,
            n.cutterNumber(i)==2?"二艇耐久":"一艇耐久",n.wingHP(i),cn.blockcrown.sim.NavalFleet.FRAME,GOLD);
        if(n.hauling()||n.ended())return;
        deck(g,mc,n,x,y,bw,left,top);
        String key=compact(ClientEvents.key('R'));
        String aim=switch(n.aim()){
            case NavalWatch.HULL->" 射舷";case NavalWatch.CANVAS->" 射帆";default->" 射弩";
        };
        int space=left-(x+bw)-8;
        String act;
        boolean showsReload=false;
        int traverse=n.traverse();
        if(n.board())act=key+" 接舷";
        else if(n.ignition()&&!n.supplied())act="松开 "+key(mc.options.keySprint);
        else if(n.screen()>=0)act=(n.screen()==NavalDuel.MERCHANT?"商船":"僚舰")+"挡弩，转舵";
        else if(n.fire())act=key+(n.ignition()?" 火矢":n.crossing()?" 侧击+"+NavalDuel.RAKE+"点":aim);
        else if(n.aim()==NavalWatch.OFF||abs(traverse)>NavalDuel.ARC){
            String adjust=(traverse<0?"左转":"右转")+max(1,abs(traverse)-NavalDuel.ARC)+"°";
            String steer=key(traverse<0?mc.options.keyLeft:mc.options.keyRight)+" "+adjust;
            act=CampaignType.width(font,steer)<=space-6?steer:adjust;
        }else if(n.range()>NavalDuel.RANGE)act="再近 "+(n.range()-(int)NavalDuel.RANGE)+" 格";
        else if(n.aim()==NavalWatch.LOW)act="抬高准星";
        else if(n.aim()==NavalWatch.HIGH)act="压低准星";
        else if(n.reload()>0){showsReload=true;act="装填 "+((n.reload()+19)/20)+" 秒";}
        else act=n.range()>=NavalDuel.RANGE?"再近 1 格":(b<0?"左转":"右转")+" 1°";
        if(CampaignType.width(font,act)>space-6&&act.startsWith(key+" "))
            act=act.substring(key.length()+1)+" "+key;
        int span=min(space,CampaignType.width(font,act)+14);
        // Leave the vanilla action bar free (mount and retreat messages).
        // 36px for action + warning, ending above the stock mount message.
        // Avoid the reticle as well when the HUD is at minimum resolution.
        int u=(w-span)/2,v=h<274?h-109:h-121;
        if(h>=310&&space>=102)arc(g,n,w/2,v-9,min(148,space));
        frame(g,u,v,span,18);
        String cropped=CampaignType.fit(font,act,span-6);
        CampaignType.draw(g,font,cropped,(w-CampaignType.width(font,cropped))/2,v+4,n.board()||n.fire()?GOLD:HORN);
        String warning=null;
        int ink=RUST;
        if(n.castIn()>0){
            String turn=n.peelRight()?"右":"左";
            String rudder=key(n.peelRight()?mc.options.keyRight:mc.options.keyLeft);
            warning="避钩 "+rudder+turn+"转";
            if(CampaignType.width(font,warning)>space-8)warning="避钩 "+turn+"转";
        }
        else if(n.heat()>0)warning=n.canvas()<14?"正在灭火":"我帆起火";
        else if(n.slipped()){warning="已避开敌钩";ink=JADE;}
        else if(n.exposed())warning="火星顺风";
        else if(n.sighted()>=0)warning=n.sighted()==NavalDuel.OWN?"被瞄准，转舵":n.sighted()==NavalDuel.MERCHANT?"敌弩瞄准商船":"敌弩瞄准僚舰";
        else if(n.incoming())warning="来矢，变向";
        else if(n.clearWater()){
            warning=compact(ClientEvents.key('M'))+"×2 保货撤";ink=JADE;
        }else if(n.shoal()){
            int a=n.toCentre();
            warning="回场 "+(abs(a)<8?"向前":(a<0?"左":"右")+abs(a)+"°");
        }else if(n.ready()){warning="动舵开战";ink=GOLD;}
        else if(n.ignition()&&n.supplied()&&!n.board()){warning="每战一发";ink=GOLD;}
        else if(n.enemyHeat()>0&&!n.board()){warning="下风避火";ink=RUST;}
        else if(!n.board()&&n.guardRows()>=6&&n.aim()==NavalWatch.AUTO){warning="绕舷瞄敌帆";ink=GOLD;}
        else if(n.leaving()&&!n.board()){warning="拉开至45格";ink=GOLD;}
        else if(n.reload()>0&&!showsReload&&!n.board()){
            warning="装填 "+((n.reload()+19)/20)+" 秒";ink=HORN;
        }
        if(warning!=null){
            int width=min(space,CampaignType.width(font,warning)+14);
            int a=(w-width)/2;
            frame(g,a,v+19,width,17);
            if(n.castIn()>0)g.fill(a+1,v+34,a+1+(width-2)*n.castIn()/NavalHooks.WINDOW,v+35,
                n.castIn()>NavalHooks.FLIGHT?GOLD:RUST);
            String line=CampaignType.fit(font,warning,width-6);
            CampaignType.draw(g,font,line,(w-CampaignType.width(font,line))/2,v+23,ink);
        }
    }
}

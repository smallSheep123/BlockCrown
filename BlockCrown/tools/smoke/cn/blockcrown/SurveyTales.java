package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.SurveyTowns.*;

/** Real right clicks, packets and dialogue buttons. The driver neither teleports the party
 * nor grants any item. Server-side observations only cross the thread boundary as snapshots. */
final class SurveyTales {
    private static volatile Campaign seen;
    private static volatile boolean busy;
    private static int step,age,ready,stopped;
    private static boolean posed,photo;
    private static int signalled,spoken,acknowledged,originalFov;
    private static int visible,blocked,sidestep,used,priorMotion,arrival;
    private static double originZ,actorZ;
    private static Campaign before;
    private record Stop(int phase,String scene,String line,int motion) {}
    private static final Stop FIRST=new Stop(Tales.OPEN,"first",SurveyVoices.first(),Motion.GREET);
    private static final Stop PARCEL=new Stop(Tales.ROAD,"parcel",SurveyVoices.parcel(),Motion.GREET);
    private static final Stop HEARING=new Stop(Tales.VERDICT,"hearing",SurveyVoices.hearing(),Motion.PONDER);
    private static final Stop ROAD=new Stop(Tales.FRIEND,"road",SurveyVoices.dayOfVerdict(),Motion.GREET);
    private static final Stop REUNION=new Stop(Tales.FRIEND,"reunion",SurveyVoices.echo(),Motion.GREET);
    private static final String WOUNDED=SurveyCopy.text("Courtesy","剪子给我，那边还有伤兵没换药。");
    private static void inspect(Minecraft mc){
        if(busy)return;
        busy=true;
        drive(mc,p->{seen=Net.read(Net.SNAPSHOT.toJson(CampaignData.get(p).state));busy=false;});
    }
    private static void move(){trace("tales step "+(++step));age=ready=0;}
    /** Use the bounds the book actually drew. Verify the person behind every returned page. */
    private record Book(int x,int w,int h,int bottom) {
        boolean small(){return h<195||w<380;}
        int card(){return Math.min((int)(w*.32),h-(small()?72:114));}
        int stepHeight(){return small()?16:h<230?20:24;}
    }
    private static Book page(CampaignScreen b){
        var book=read(b,"people");
        check(read(b,"tab").equals(read("CampaignScreen","PEOPLE"))&&!(boolean)read(book,"index")
              &&!(boolean)read(book,"nobles")&&(int)read(book,"id")==0,"wrong person on page "+step);
        int h=(int)read(book,"h");
        return new Book((int)read(book,"x"),(int)read(book,"w"),h,(int)read(book,"y")+h-8);
    }
    private static void choose(CampaignScreen b,int left){answer(b,left);move();}
    static void answer(CampaignScreen b,int left){
        Book layout=page(b);
        int dy=layout.stepHeight(),start=layout.x+23+layout.card();
        check(b.mouseClicked((start+layout.x+layout.w-11)/2,layout.bottom-dy*left+dy/2,0),"dialogue choice");
    }
    private static void depart(CampaignScreen b){
        Book layout=page(b);
        int button=layout.small()?(layout.card()-1)/2:layout.card();
        check(b.mouseClicked(layout.x+10+button/2,layout.bottom-(layout.small()?7:9),0),"journey button");
        move();
    }
    private static Soldier find(Minecraft mc){
        var list=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(24),s->s.face()==24&&s.occupation()==6);
        if(list.isEmpty())return null;
        check(list.size()==1,"duplicate companion");return list.get(0);
    }
    /** Send the same gesture that a wheel selection sends. Assert a remembered line before
     * opening the conversation. Cross-check against literal dialogue, not the reply generator. */
    private static boolean salute(Minecraft mc,Soldier actor,Stop stop,int t) {
        if(signalled==0){
            if(t<44)return false;
            signalled=t;visible=0;
            priorMotion=actor.motionStart;
            before=seen;
            originalFov=mc.options.fov().get();
            mc.options.fov().set(45);
            check(seen.tales.links[0].phase==stop.phase,"wrong story phase at "+stop.scene);
            if(stop==ROAD){
                var link=seen.tales.links[0];
                check(link.day==seen.day()&&link.outcome==Tales.PUBLIC&&seen.tales.with(0),
                    "missing same-day invitation");
            }
            Net.send("greet",Courtesy.SALUTE,0);
            return false;
        }
        if(spoken==0){
            String expected=stop==ROAD&&seen.company.injured(seen)>0?WOUNDED:stop.line;
            if(ClientEvents.heard(actor.getId(),expected)&&actor.gesture()==stop.motion
                    &&actor.motionStart!=priorMotion&&actor.gestureTime(actor.tickCount)<Motion.duration(stop.motion)){
                spoken=t;
                acknowledged++;
                trace("TALES_SALUTE scene="+stop.scene+" actor="+actor.getId()+" motion="+actor.gesture()+" text="+expected+
                    " injured="+seen.company.injured(seen)+" silver="+seen.gold+" fame="+seen.renown);
            }else if(t-signalled>85){
                check(false,"no matching greeting at "+step+" expecting "+expected);
                spoken=t;
            }
            return false;
        }
        if(!photo&&t-spoken>=10){
            check(t-spoken<30,"reply took too long to frame");
            capture("tales-"+stop.scene+"-salute");
            photo=true;
        }
        return t-spoken>=24;
    }
    private static void halt(Minecraft mc){
        mc.options.keyUp.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyDown.setDown(false);
    }
    /** Long reins and followers can pass between us. Walk round them and wait
     * for a stable actual crosshair target before signalling and before using the mouse. */
    private static boolean lineUp(Minecraft mc,Soldier actor,int t){
        var p=mc.player;
        double gap=p.distanceTo(actor);
        boolean pointed=mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==actor&&p.hasLineOfSight(actor);
        halt(mc);
        if(t<23)return false;
        if(sidestep>0){
            --sidestep;
            if(blocked%3==0)mc.options.keyDown.setDown(true);
            else if(blocked%3==1)mc.options.keyLeft.setDown(true);
            else mc.options.keyRight.setDown(true);
            return false;
        }
        if(gap>2.53){
            visible=0;
            mc.options.keyUp.setDown(true);
            return false;
        }
        if(t<39)return false;
        if(!pointed){
            visible=0;
            if(t%4==0){
                trace("TALES_STEP_ASIDE id="+actor.getId()+" blocked="+mc.hitResult+" at="+gap);
                blocked++;
                sidestep=blocked%3==0?4:blocked%3==1?7:13;
            }
            return false;
        }
        return ++visible>=6;
    }
    private static void approach(Minecraft mc,Stop stop){
        if(!live(mc))return;
        var p=mc.player;var actor=find(mc);
        if(actor==null){halt(mc);return;}
        double dx=actor.getX()-p.getX(),dz=actor.getZ()-p.getZ(),dy=p.getEyeY()-(actor.getY()+1.14);
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
        int t=++ready;
        // The saddle horse is parked beside the town spawn. Walk down the lane and
        // let the companion catch up so the rider and the horse no longer block the reply.
        if(stop==PARCEL){
            if(t==1){originZ=p.getZ();actorZ=actor.getZ();}
            if(arrival==0){
                look(mc,0,3);
                halt(mc);
                if(t<12)return;
                if(t<77&&p.getZ()-originZ<10){
                    mc.options.keyUp.setDown(true);return;
                }
                arrival=t;
            }
            if(t-arrival<26){halt(mc);return;}
            if(t-arrival==26)trace("TALES_WALK advance="+(p.getZ()-originZ)+" companion="+(actor.getZ()-actorZ));
        }
        if(stop==FIRST&&signalled==0&&actor.gesture()==Motion.GREET&&actor.gestureTime(actor.tickCount)<34)posed=true;
        if(stop==FIRST&&t==18)capture("sleeve");
        if(signalled==0){
            if(lineUp(mc,actor,t))salute(mc,actor,stop,t);
            return;
        }
        halt(mc);
        if(!salute(mc,actor,stop,t)||!lineUp(mc,actor,t))return;
        if(!(mc.hitResult instanceof EntityHitResult hit)||hit.getEntity()!=actor||!p.hasLineOfSight(actor))return;
        var use=mc.options.keyUse;
        check(!use.isUnbound(),"use key unbound");
        trace("TALES_USE scene="+stop.scene+" key="+use.saveString()+" target="+hit.getEntity().getId()+
            " distance="+p.distanceTo(actor)+" sidesteps="+blocked);
        if(stop==FIRST||stop==ROAD)capture(stop==ROAD?"on-the-road":"first-meeting");
        if(stop==FIRST)check(posed,"greeting sync");
        mc.options.fov().set(originalFov);
        visible=blocked=sidestep=signalled=spoken=0;
        photo=false;
        used++;KeyMapping.click(use.getKey());move();
    }
    static void reunion(Campaign saved){
        check(step==16&&used==4&&acknowledged==4&&before==null,"invalid reunion");
        seen=saved;
        Net.send("enter",0,0);
        move();
    }
    static void tick(Minecraft mc){
        if(step==16){SurveyFirstMarch.tick(mc);return;}
        age++;
        if(age>720){
            capture("tales-stall");trace("TALES_TIMEOUT "+step+" "+(seen==null?"":seen.message+" "+seen.here+" phase="+seen.tales.links[0].phase+" trust="+seen.tales.links[0].trust));
            halt(mc);
            if(signalled!=0)mc.options.fov().set(originalFov);
            mc.stop();return;
        }
        Stop stop=switch(step){case 1->FIRST;case 4->PARCEL;case 10->HEARING;case 14->ROAD;case 17->REUNION;default->null;};
        if(stop!=null){approach(mc,stop);return;}
        if(!(mc.screen instanceof CampaignScreen chart))return;
        if(age%4==0||seen==null)inspect(mc);
        if(seen==null||++ready<13)return;
        var c=seen;
        if(before!=null){
            if(c==before)return;
            check(c.gold==before.gold&&c.renown==before.renown&&c.cargo[3]==before.cargo[3]
                &&c.tales.links[0].phase==before.tales.links[0].phase
                &&c.tales.links[0].trust==before.tales.links[0].trust,"greeting changed the campaign at "+step);
            page(chart);
            trace("TALES_OPENED id=0 step="+step+" phase="+c.tales.links[0].phase);
            before=null;
        }
        switch(step){
            case 0->{Net.send("enter",0,0);move();}
            case 2->{capture("red-thread");choose(chart,2);}
            case 3->{
                if(c.tales.active!=0||c.tales.links[0].phase!=Tales.ROAD)return;
                Net.send("enter",0,0);move();
            }
            case 5->{
                if(c.tales.active!=0)return;
                capture("entrusted");Net.send("buy",3,3);Net.send("speed",4,0);move();
            }
            case 6->{
                if(c.cargo[3]!=3||c.speed!=4)return;
                depart(chart);
            }
            case 7->{
                if(age==16)capture("travel-task");
                if(!c.paused||age-stopped<12)return;
                if(c.encounter>=0){Net.send("auto",0,0);stopped=age;return;}
                if(c.resumeX>=0){Net.send("resume",c.resumeX,c.resumeY);stopped=age;return;}
                if(c.here!=10)return;
                chart.keyPressed(GLFW.GLFW_KEY_P,0,0);move();
            }
            case 8->{capture("testimony");choose(chart,2);}
            case 9->{
                if(c.tales.links[0].phase!=Tales.VERDICT)return;
                Net.send("enter",0,0);move();
            }
            case 11->{
                if(c.tales.links[0].phase!=Tales.VERDICT)return;
                check(c.cargo[3]==0,"missing delivery");capture("verdict");choose(chart,2);
            }
            case 12->{
                if(c.tales.links[0].phase!=Tales.FRIEND)return;
                if(c.tales.with(0)){move();return;}
                capture("comrade");choose(chart,1);
            }
            case 13->{
                if(!c.tales.with(0))return;
                Net.send("enter",0,0);move();
            }
            case 15->{
                check(acknowledged==4&&used==4,"four story greetings and clicks");
                check(c.tales.with(0)&&c.tales.links[0].trust>=3&&c.tales.links[0].outcome==Tales.PUBLIC,"lost memory");
                capture("road-talk");
                trace("TALES_END errors="+errors+" hired="+c.tales.companion+" silver="+c.gold+" fame="+c.renown+" appeal="+c.tales.links[0].trust);
                move();
                if(!"thread".equals(System.getProperty("blockcrown.survey")))Survey.complete(mc);
            }
            case 18->{
                var note=Aftermath.journal(c,0);
                check(acknowledged==5&&used==5&&c.tales.with(0)&&c.tales.waiting()<0,"lost comrade");
                check(note!=null&&note.quote().equals(REUNION.line)&&c.tales.links[0].trust==8&&
                    c.career.annals==0&&c.roll.battles==2&&c.career.missions==2&&c.battles==2,"lost thread");
                capture("thread-reunion");
                trace("THREAD_END errors="+errors+" patrols=2 field=1 auto=1 gestures="+acknowledged+
                    " meetings="+used+" memory="+(note==null?"-":note.quote()));
                Survey.complete(mc);
            }
        }
    }
}

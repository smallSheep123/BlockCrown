package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.SurveyTowns.*;

/** Disposable echoes world. Stage the prior journey and two encounters, then use live
 * auto-combat, the rendered book, visible gestures and actual first-person right clicks. */
final class SurveyAftermath {
    private static int step,age,patient,stable,fov,signal,reply,priorMotion,heard,uses,revision,paid,stale;
    private static boolean shot,resting;
    private static final String ASK=SurveyVoices.ask();
    private static final String THANKS=SurveyVoices.thanks();
    private static final String ECHO=SurveyVoices.echo();
    private static String wave;

    private static void advance(){trace("ECHOES_STEP "+(++step));age=stable=0;}
    private static void arrange(ServerPlayer player,boolean first){
        Campaign c=CampaignData.get(player).state;
        if(!"echoes".equals(System.getProperty("blockcrown.survey"))||c.seed!=143748L||
                c.battles!=(first?0:1)||c.encounter>=0||first&&c.here!=0)
            throw new IllegalStateException("requires a fresh echoes survey");
        if(first){
            // SurveyTales covers walking this route. Here even the precondition is built
            // with the original story tickets, real market stock and normal recruits.
            var link=c.tales.links[0];
            c.command("hire",3,0);c.command("buy",3,4);
            c.command("talk",0,Tales.token(link,Tales.VILLAGE));
            var site=Realm.PLACES[Roadfolk.ALL[0].refuge()];
            c.setFoot(site.bx(),site.bz(),true);
            for(int code:new int[]{Tales.PROOF,Tales.PUBLIC,Tales.INVITE})
                c.command("talk",0,Tales.token(link,code));
            c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
            check(c.tales.with(0)&&link.outcome==Tales.PUBLIC&&c.count()==6&&c.cargo[3]==1,
                    "echoes original quest fixture");
        }
        int id=first?4:5;
        var band=c.parties.get(id);
        band.x=c.x;band.y=c.y;band.count=first?6:2;
        c.meet(id);
        check(c.encounter==id,"echoes encounter");
        Net.sendView(player,c,0);
    }
    private static Object page(CampaignScreen b){
        Object book=read(b,"people");
        check(read(b,"tab").equals(read("CampaignScreen","PEOPLE"))&&!(boolean)read(book,"index")
                &&!(boolean)read(book,"nobles")&&(int)read(book,"id")==0,"echoes wrong book at "+step);
        return book;
    }
    private static void choose(CampaignScreen b,Campaign c,int code){
        Object book=page(b);
        int x=(int)read(book,"x"),y=(int)read(book,"y"),w=(int)read(book,"w"),h=(int)read(book,"h");
        boolean small=h<195||w<380;
        int pitch=small?16:h<230?20:24,card=Math.min((int)(w*.32),h-(small?72:114));
        var options=c.tales.scene(c,0).options();
        for(int i=0;i<options.length;i++)if(options[i].code()==code){
            check(options[i].available(),"echoes disabled "+options[i].blocked());
            int px=(x+23+card+x+w-11)/2,py=y+h-8-pitch*(options.length-i)+pitch/2;
            check(b.mouseClicked(px,py,0),"echoes no button "+code);
            trace("ECHOES_CHOOSE code="+code+" label="+options[i].label()+" revision="+c.tales.links[0].revision);
            advance();return;
        }
        throw new AssertionError("echoes missing choice "+code);
    }
    private static void halt(Minecraft mc){
        mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
    }
    private static void street(Minecraft mc){
        if(!live(mc))return;
        var p=mc.player;
        halt(mc);
        var people=mc.level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(20),
                s->s.isAlive()&&s.occupation()==6&&s.face()==24);
        if(people.isEmpty())return;
        check(people.size()==1,"duplicate Sang He");
        var s=people.get(0);
        double dx=s.getX()-p.getX(),dz=s.getZ()-p.getZ(),dy=p.getEyeY()-s.getY()-1.35;
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
        boolean pointed=mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==s&&p.hasLineOfSight(s);
        if(signal==0||reply!=0&&age-reply>=23){
            double d=p.distanceTo(s);
            if(age<20)return;
            if(d>2.52){stable=0;mc.options.keyUp.setDown(true);return;}
            if(d<1.35){stable=0;mc.options.keyDown.setDown(true);return;}
            if(!pointed){
                stable=0;
                if(age>32&&age%18<6)(age%54<18?mc.options.keyRight:mc.options.keyLeft).setDown(true);
                return;
            }
            if(++stable<6)return;
        }
        if(signal==0){
            if(age<40)return;
            mc.options.fov().set(46);
            signal=age;priorMotion=s.motionStart;stable=0;
            Net.send("greet",heard==2?Courtesy.WAVE:Courtesy.SALUTE,0);return;
        }
        if(reply==0){
            int motion=heard==0?Motion.COMFORT:Motion.GREET;
            String words=heard==0?ASK:heard==1?ECHO:wave;
            if(!ClientEvents.heard(s.getId(),words)||s.gesture()!=motion||s.motionStart==priorMotion||
                    s.gestureTime(s.tickCount)>=Motion.duration(motion))return;
            reply=age;heard++;
            trace("ECHOES_HEARD actor="+s.getId()+" motion="+motion+" words="+words);return;
        }
        if(!shot&&age-reply>=12){
            capture(heard==1?"echoes-ask":heard==2?"echoes-return":"echoes-thread");
            shot=true;
        }
        if(heard==2){
            // Let the real server cooldown expire before waving for the original memory.
            if(age-signal>=70){signal=reply=stable=0;shot=false;}
            return;
        }
        if(age-reply<23||!pointed||stable<6)return;
        var use=mc.options.keyUse;
        check(!use.isUnbound(),"use key unbound");
        trace("ECHOES_USE target="+s.getId()+" gap="+p.distanceTo(s));
        mc.options.fov().set(fov);
        signal=reply=0;shot=false;uses++;
        KeyMapping.click(use.getKey());advance();
    }
    static void tick(Minecraft mc){
        if(++age>(step==9?2650:650)){
            trace("ECHOES_TIMEOUT step="+step+" heard="+heard+" uses="+uses+" screen="+mc.screen);
            if(fov>0)mc.options.fov().set(fov);
            halt(mc);capture("echoes-stall");mc.stop();return;
        }
        if(step==6||step==12){street(mc);return;}
        if(!(mc.screen instanceof CampaignScreen chart)||age<14)return;
        if(((java.util.List<?>)read(chart,"actions")).isEmpty())return;
        Campaign c=(Campaign)read(chart,"c");
        var link=c.tales.links[0];var a=link.aftermath;
        switch(step){
            case 0->{fov=mc.options.fov().get();drive(mc,p->arrange(p,true));advance();}
            case 1,10->{if(c.encounter>=0){Net.send("auto",0,0);advance();}}
            case 2->{
                if(c.battles!=1||a==null)return;
                check(a.won&&a.injured==1&&a.dead==0&&c.company.injured(c)==1&&c.tales.waiting()==0,
                    "echoes first settlement");
                patient=c.company.injured(c)-c.company.injured();
                trace("ECHOES_REPORT "+a.summary()+" trust="+link.trust);
                capture("echoes-report");
                chart.keyPressed(GLFW.GLFW_KEY_P,0,0);
                check(!chart.mouseClicked(10,90,0)&&!chart.mouseScrolled(10,90,1),"input reached the old panel");
                advance();
            }
            case 3->{
                if(c.tales.waiting()!=0)return;
                var scene=c.tales.scene(c,0);
                check(scene.title().equals(SurveyVoices.title())&&scene.speech().endsWith(SurveyVoices.question()),"echoes book or question");
                capture("echoes-book");choose(chart,c,Tales.LATER);
            }
            case 4->{
                if(a==null||!a.deferred)return;
                check(c.tales.pending(0)&&c.tales.waiting()<0&&c.cargo[3]==1&&link.trust==7,"echoes deferral");
                capture("echoes-wait");choose(chart,c,Tales.LATER);
            }
            case 5->{
                if(c.tales.waiting()!=0)return;
                revision=link.revision;paid=c.gold;
                Net.send("enter",0,0);advance();
            }
            case 7->{
                if(c.tales.waiting()!=0)return;
                check(link.revision==revision&&c.gold==paid&&c.cargo[3]==1&&link.trust==7,"salute committed choice");
                stale=Tales.token(link,Tales.AID);
                choose(chart,c,Tales.AID);
            }
            case 8->{
                if(a==null||a.choice!=Tales.AID)return;
                page(chart);
                check(link.trust==8&&link.revision==revision+1&&c.cargo[3]==0&&c.gold==paid&&
                    c.tales.scene(c,0).speech().equals(THANKS),"echoes payment or reply");
                capture("echoes-stitch");
                Net.send("talk",0,stale);Net.send("treat",0,0);advance();
            }
            case 9->{
                if(age%250==0)trace("ECHOES_CAMP day="+c.day()+" waiting="+c.waitUntil+" hurt="+c.company.injured(c)+" paused="+c.paused);
                if(!resting){
                    if(c.company.injured()>0)return;
                    check(c.count()==6-patient&&c.gold==paid-9*(1-patient)&&c.cargo[3]==0&&link.trust==8&&link.revision==revision+1,
                        "echoes stale choice or missing patient");
                    resting=true;
                }
                if(c.company.injured(c)>0){
                    if(c.paused&&age%30==0){Net.send("speed",4,0);Net.send("wait",24,0);}
                    return;
                }
                if(!c.paused)return;
                check(c.count()==6,"injured soldier never returned");
                drive(mc,p->arrange(p,false));advance();
            }
            case 11->{
                if(c.battles!=2||a==null||a.echoed<0)return;
                check(a.injured==1&&c.company.injured(c)==0&&c.tales.waiting()<0&&c.message.contains(ECHO),"missing echo");
                check(link.outcome==Tales.PUBLIC&&c.tales.with(0),"lost verdict before wave");
                wave=link.day==c.day()?SurveyVoices.dayOfVerdict():SurveyVoices.remembered();
                Net.send("enter",0,0);advance();
            }
            case 13->{
                page(chart);
                check(heard==3&&uses==2&&c.tales.with(0)&&link.outcome==Tales.PUBLIC&&link.trust==8+patient&&
                    link.revision==revision+1+patient&&c.cargo[3]==0&&c.tales.scene(c,0).speech().contains(ECHO),
                    "echoes last conversation");
                trace("ECHOES_END errors="+errors+" battles="+c.battles+" heard="+heard+" uses="+uses+
                    " trust="+link.trust+" wool="+c.cargo[3]+" old="+link.outcome+" new="+a.choice);
                advance();Survey.complete(mc);
            }
        }
    }
}

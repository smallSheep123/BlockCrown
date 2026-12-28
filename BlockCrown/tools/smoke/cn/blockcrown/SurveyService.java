package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.MusterRoll;
import cn.blockcrown.sim.Tales;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.glfw.GLFW;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.check;
import static cn.blockcrown.SurveyTowns.drive;

/** A recruit steps out of the ranks to see the camp, returns to the same formation
 * and presses Space to march. Only the commander's starting orders are staged. */
final class SurveyService {
    private static int phase,age,walking;
    private static volatile boolean prepared,inside,campChecked,returned,pending,marched;
    private static boolean signed,ordered;
    private static int id,clock,until,support,ticket;
    private static double x,y,entryX,entryZ;
    private static void nextPhase(){phase++;age=0;}
    private static void arrange(ServerPlayer p){
        Campaign c=CampaignData.get(p).state;
        if(!"service".equals(System.getProperty("blockcrown.survey"))||c.seed!=143748L||c.here!=0)
            throw new IllegalStateException("requires a fresh service survey");
        var party=Dominion.lord(c,1);
        id=c.parties.indexOf(party);
        var home=c.sites.get(0);var aim=c.sites.get(10);
        party.x=c.x;party.y=c.y;party.camp=-1;party.destination=10;
        party.path=Terrain.route(c.seed,home.x,home.y,aim.x,aim.y);
        party.readyAt=c.time+4;party.rethink=c.time+100;
        check(!party.path.isEmpty()&&party.count>0&&party.faction==home.faction,"company not ready");
        x=c.x;y=c.y;
        ticket=Tales.token(c.tales.links[0],Tales.VILLAGE);
        prepared=true;
    }
    private static void enlistment(ServerPlayer p){
        var c=CampaignData.get(p).state;
        clock=c.time;until=c.tales.until;support=c.career.support(c);
        check(c.career.attached==id&&support>0&&c.career.rank==1&&c.paused,"recruit did not join");
        check(c.tales.active==0&&until>clock,"missing road petition");
        trace("SERVICE_JOIN company="+c.parties.get(id).name+" rank="+c.career.rank+" support="+support+" time="+clock);
        inside=true;
    }
    private static void formation(ServerPlayer p,boolean inCamp){
        var c=CampaignData.get(p).state;
        var party=c.parties.get(id);
        boolean fixed=c.x==x&&c.y==y&&c.here==0&&party.x==x&&party.y==y;
        boolean same=c.career.attached==id&&c.career.support(c)==support&&c.tales.active==0&&c.tales.until==until;
        boolean field=p.level().dimension()==Battle.DIM;
        check(fixed&&same&&c.paused&&c.time==clock,"camp advanced time, position or assignment");
        check(field==inCamp&&p.getPersistentData().contains(Battle.BACKUP)==inCamp,"field restoration");
        if(inCamp){
            var list=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(29));
            long companions=list.stream().filter(s->s.face()==24&&s.occupation()==6).count();
            long officers=list.stream().filter(s->s.face()==8+party.hero).count();
            double walked=Math.hypot(p.getX()-entryX,p.getZ()-entryZ);
            check(walked>=4&&companions==1&&officers==1,"camp actors or walking");
            trace("SERVICE_CAMP walked="+walked+" fixed="+fixed+" attached="+same+" companions="+companions+" officers="+officers);
            campChecked=true;
        }else{
            trace("SERVICE_RETURN fixed="+fixed+" attached="+same+" time="+c.time);
            returned=true;
        }
    }
    private static void follow(ServerPlayer p){
        var c=CampaignData.get(p).state;
        var party=c.parties.get(id);
        if(c.time>clock&&Math.hypot(c.x-x,c.y-y)>2.5){
            boolean same=c.career.attached==id&&c.x==party.x&&c.y==party.y;
            check(same&&c.career.support(c)>0&&c.tales.active==0&&c.tales.until==until,"not following same company");
            trace("SERVICE_MARCH time="+c.time+" attached="+same+" x="+c.x+" y="+c.y);
            marched=true;
        }
        pending=false;
    }
    static void tick(Minecraft mc){
        if(++age>480){
            mc.options.keyUp.setDown(false);
            trace("SERVICE_TIMEOUT phase="+phase);
            capture("service-stall");mc.stop();return;
        }
        if(phase==0&&age>=20&&mc.screen instanceof CampaignScreen){
            drive(mc,SurveyService::arrange);nextPhase();return;
        }
        if(phase==1&&prepared){
            Net.send("talk",0,ticket);
            Net.send("oath",0,0);
            nextPhase();return;
        }
        if(phase==2&&mc.screen instanceof CampaignScreen map){
            var c=(Campaign)SurveyFaces.read(map,"c");
            if(!signed){
                var form=Council.page(c,MusterRoll.OATH);
                if(form==null||form.options().length==0)return;
                var name=form.options()[0];
                check(name.available()&&(name.packet()&31)==1,"cannot sign muster roll");
                Net.send("council",MusterRoll.OATH,name.packet());signed=true;
                return;
            }
            if(!ordered){
                if(c.career.rank!=1)return;
                Net.send("enrol",id,0);
                Net.send("pause",0,0);
                ordered=true;return;
            }
            if(!c.paused||c.career.attached!=id)return;
            drive(mc,SurveyService::enlistment);nextPhase();return;
        }
        if(phase==3&&inside){
            Net.send("enter",0,0);nextPhase();return;
        }
        if(phase==4&&live(mc)){
            var p=mc.player;
            if(walking++==0){entryX=p.getX();entryZ=p.getZ();}
            double distance=Math.hypot(p.getX()-entryX,p.getZ()-entryZ);
            boolean moving=walking>12&&walking<82&&distance<8.6;
            mc.options.keyUp.setDown(moving);
            if(moving||walking<=12)look(mc,180,0);
            else look(mc,(float)-Math.toDegrees(Math.atan2(entryX-p.getX(),entryZ-p.getZ())),-4);
            if(walking==114)capture("service-camp");
            // Span the normal on-foot world update at 144 ticks.
            if(walking==175)drive(mc,q->formation(q,true));
            if(campChecked){
                Net.send("open",0,0);
                nextPhase();
            }
            return;
        }
        if(!(mc.screen instanceof CampaignScreen chart))return;
        if(phase==5&&age>=12){
            drive(mc,p->formation(p,false));nextPhase();return;
        }
        if(phase==6&&returned){
            chart.keyPressed(GLFW.GLFW_KEY_SPACE,0,0);
            nextPhase();return;
        }
        if(phase==7){
            if(marched){
                chart.keyPressed(GLFW.GLFW_KEY_F,0,0);nextPhase();return;
            }
            if(!pending&&age%5==0){pending=true;drive(mc,SurveyService::follow);}
            return;
        }
        if(phase==8){
            if(age==13)capture("service-march");
            if(age>=27){
                trace("SERVICE_END errors="+SurveyTowns.errors);
                Survey.complete(mc);
            }
        }
    }
}

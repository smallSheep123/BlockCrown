package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Servery, ferry office and burnt inn. The scene owns every temporary prop
 * and actor until the chapter receipt is committed or discarded. */
abstract class ErrandOperation extends ChapterScene {
    final ErrandHouse yard;
    final ChapterPatrol patrol;
    final List<Soldier> guests=new ArrayList<>();
    final List<Display.BlockDisplay> doors=new ArrayList<>();
    final int site,side;
    Vec3 door,landing,exit,window,slot;
    int bar,beginning,seconds,conclusion=RUNNING,closeAt,locked;
    String task="";
    boolean entered,discovered,closing;
    private Vec3 anchor;
    private int handle=-1;
    ErrandOperation(Context ctx){
        super(ctx);site=mission.site;side=c.sites.get(site).faction;
        yard=new ErrandHouse(ctx);patrol=new ChapterPatrol(this);
    }
    static ErrandOperation create(Context ctx){
        return switch(ctx.c().mission.chapter.code){
            case LEDGER,INK->new FerryBooks(ctx);
            case INN->new BirchInn(ctx);
            case KEYS,LOFT->new KeyHouse(ctx);
            default->throw new IllegalArgumentException("No such errand");
        };
    }
    @Override final FieldPlan layout(int x,int z){return yard.entrance();}
    @Override final void start(Vec3 entry){
        door=yard.at(0,0);landing=yard.at(0,3);
        exit=yard.pass?yard.at(17,-4):yard.at(0,-20);
        window=yard.at(2,10);slot=yard.at(-5,7);
        arrange();
    }
    abstract void arrange();
    abstract void advance();
    abstract void interact();
    abstract void leave(boolean down);
    long sun(){
        return switch(ch.code){
            case LOFT->18000L;
            case LEDGER->Math.floorMod(c.sunTicks(),24000L);
            default->c.sunTicks();
        };
    }
    final Soldier civilian(int job,Vec3 p,String name){
        int serial=guests.size()+1;
        Soldier actor=speaker(Terrain.hash(c.seed,site,serial)%8,side,p,name);
        actor.visage(Visage.local(c.seed,site,job,serial,false));
        actor.occupation(job);
        actor.setYRot(90);actor.setYHeadRot(90);
        guests.add(actor);
        return actor;
    }
    final void show(Soldier actor,String line){
        actor.getLookControl().setLookAt(hero,35,30);
        actor.motion(Motion.PONDER);
        String who=net.minecraft.ChatFormatting.stripFormatting(actor.getName().getString());
        caption(who,line);
    }
    final void caption(String title,String line){
        // The field HUD is gone on a withdrawal. Only those last words go
        // to chat. Printing scene subtitles twice would cover the next reply.
        if(closing)hero.displayClientMessage(Component.literal("§6"+title+"  §f"+line),false);
        else Net.caption(hero,title,line);
    }
    final void note(String line){caption("旁白",line);}
    final void cue(String line){
        hero.displayClientMessage(Component.literal(line),true);
    }
    final void guide(Vec3 p,String tag,String text){
        target(p,tag);task=text;
    }
    final void pose(Soldier s,Vec3 p,float yaw){
        s.getNavigation().stop();s.moveTo(p.x,p.y,p.z,yaw,0);s.setYHeadRot(yaw);s.yBodyRot=yaw;
    }
    final void move(Vec3 at,float yaw){
        hero.stopRiding();hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        hero.connection.teleport(at.x,at.y,at.z,yaw,0);
    }
    final void guard(int index,Vec3... route){
        Soldier s=enemy(1,index,ch.foes);
        pose(s,route[0],90);
        patrol.add(s,route);
    }
    final void closeDoor(){
        if(!doors.isEmpty())return;
        Vec3 gate=yard.fixed(0,.6);
        doors.add(marks.strip(gate,SPRUCE_PLANKS,.12,2.62,.9));
        doors.add(marks.strip(gate.add(-.08,1.24,0),DARK_OAK_LOG,.16,.19,1.22));
        doors.add(marks.strip(gate.add(-.23,1.11,0),IRON_BLOCK,.15,.27,.26));
    }
    final void openDoor(){
        for(var d:doors)d.discard();
        doors.clear();
    }
    final void keepOut(){
        Vec3 p=hero.position();
        if(!entered&&yard.depth(p)>=1&&yard.depth(p)<=8&&Math.abs(yard.side(p))<=3&&Math.abs(p.y-yard.y)<3)
            move(door,-90);
    }
    final boolean working(int id,Vec3 p,double radius,int ticks,boolean still){
        if(!held||!near(p,radius)||now<locked){
            reset();return false;
        }
        if(id!=handle||anchor==null||still&&hero.distanceToSqr(anchor)>.025){
            handle=id;anchor=hero.position();beginning=0;
        }
        bar=Math.min(100,++beginning*100/ticks);
        if(beginning<ticks)return false;
        reset();locked=now+8;return true;
    }
    final void reset(){anchor=null;bar=0;handle=-1;beginning=0;}
    final boolean detected(){
        if(alarm)return true;
        patrol.light(hero.getMainHandItem().is(Items.TORCH)||hero.getOffhandItem().is(Items.TORCH));
        if(!discovered&&!patrol.play())return false;
        alarm=true;reset();seconds=now+(ch.code==LEDGER?900:1200);
        limit=seconds;openDoor();return true;
    }
    void attack(){if(ch.code==LEDGER||ch.code==LOFT)discovered=true;}
    @Override float damage(LivingEntity actor,DamageSource source,float value){
        if(actor instanceof Soldier s){
            if(source.getEntity()==hero)attack();
            if(ch.code!=LOFT||!men.contains(s))return 0;
        }
        return value;
    }
    final void sound(SoundEvent sound){hero.playSound(sound,.72f,.96f);}
    final void end(int outcome,int delay){
        if(conclusion!=RUNNING)return;
        conclusion=outcome;closeAt=now+delay;
        limit=closeAt+4;reset();focus=null;task="即将离场";
    }
    @Override final boolean press(){
        if(now>=locked&&conclusion==RUNNING)interact();
        return true;
    }
    @Override final int play(int enemies){
        if(conclusion==RUNNING)advance();
        if(companion!=null&&now%5==0)companion.getLookControl().setLookAt(hero,30,25);
        return conclusion!=RUNNING&&now>=closeAt?conclusion:RUNNING;
    }
    @Override final int timeout(){return conclusion==RUNNING?FieldMission.FAILURE:conclusion;}
    @Override final int gauge(){return bar==0?-1:bar;}
    @Override final String hint(){
        return task+(bar==0?"":" "+bar+"%")+FieldOperation.bearing(hero,focus);
    }
    @Override final boolean guide(Soldier s){
        if(conclusion!=RUNNING){battle.disengage(s);s.getNavigation().stop();return true;}
        return patrol.walk(s);
    }
    @Override void cleanup(){
        for(Soldier s:guests)s.discard();
        guests.clear();patrol.clear();
    }
}

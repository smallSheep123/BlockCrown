package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Live actors and timing for one chapter. This object is never serialized.
 * The scene works on a detached receipt. Only Battle.settle can post it. */
abstract class ChapterScene {
    record Context(Battle battle,ServerPlayer hero,Campaign c,FieldGround ground,
                   List<Soldier> men,FieldMarks marks){}
    static final int RUNNING=-10;
    final Battle battle;
    final ServerPlayer hero;
    final Campaign c;
    final FieldGround ground;
    final ServerLevel level;
    final List<Soldier> men;
    final FieldMarks marks;
    final FieldMission mission;
    final ChapterBattle ch;
    FieldPlan plan;
    int now,progress,stage,extra,dead,flags,limit=20*60*12;
    boolean held,routed,reinforcementsRouted,alarm,breached;
    boolean routing(Soldier s){
        if(s.friendly())return false;
        return ch.code==ChapterBattle.IRON&&s.file>=ch.foes?reinforcementsRouted:routed;
    }
    Soldier companion;
    Vec3 focus;
    String label="";
    ChapterScene(Context ctx){
        battle=ctx.battle;hero=ctx.hero;c=ctx.c;ground=ctx.ground;level=ground.level;
        men=ctx.men;marks=ctx.marks;mission=c.mission;
        ch=mission.chapter.copy();progress=ch.progress;
    }

    abstract FieldPlan layout(int bx,int bz);
    abstract void start(Vec3 entry);
    abstract int play(int enemies);
    boolean guide(Soldier s){return false;}
    LivingEntity preferred(Soldier s){return null;}
    float damage(LivingEntity victim,DamageSource source,float amount){return amount;}
    boolean press(){return false;}
    String hint(){return ch.goal()+FieldOperation.bearing(hero,focus);}
    int gauge(){return -1;}
    void cleanup(){}
    boolean repelled(Soldier s){return false;}
    boolean stand(Soldier s){return false;}
    boolean bash(Soldier s){return false;}
    boolean casualty(Soldier s){return s.getHealth()<=0;}
    int timeout(){return FieldMission.FAILURE;}
    int fallen(){
        int count=0;
        for(Soldier s:men)if(!s.friendly()&&casualty(s))count++;
        return count;
    }
    Soldier enemy(int role,int index,int total){return battle.deployOpponent(role,index,total);}
    Vec3 point(double side,double along){return ground.required(plan.bx(side,along),plan.bz(side,along));}
    void say(String text){hero.displayClientMessage(Component.literal(text),false);}
    void say(String who,String words){
        Net.caption(hero,who,words);
    }
    boolean near(Vec3 goal,double range){
        return goal!=null&&hero.distanceToSqr(goal)<range*range;
    }
    void target(Vec3 goal,String text){focus=goal;label=text;}
    Soldier speaker(int face,int side,Vec3 pos,String name){
        Soldier actor=BlockCrown.SOLDIER.get().create(level);
        if(actor==null)throw new IllegalStateException("Missing chapter actor");
        boolean noble=face>=8&&face<24;
        actor.uniform(noble?1:0,side,noble);actor.friendly(true);
        actor.occupation(noble?5:6);actor.identity(face);
        actor.setCustomName(Component.literal(name));actor.setCustomNameVisible(true);
        actor.setInvulnerable(true);actor.setPersistenceRequired();
        actor.moveTo(pos.x,pos.y,pos.z,plan.yaw(),0);
        if(!level.addFreshEntity(actor))throw new IllegalStateException("Chapter actor could not spawn");
        return actor;
    }
}

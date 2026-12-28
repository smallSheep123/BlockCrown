package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Hoarding;
import cn.blockcrown.sim.SiegeCalls;
import cn.blockcrown.sim.SiegeVoices;
import cn.blockcrown.sim.SiegeVoices.Cue;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Read live actors at the event, not the undamaged pre-battle roster.
 * No polling for speakers or delayed replays of suppressed reactions. */
final class SiegeVoiceField {
    private final Siege wall;
    final SiegeVoices script;
    private boolean above;
    SiegeVoices.Line last;
    SiegeVoiceField(Siege wall,Campaign c,int site){
        this.wall=wall;script=new SiegeVoices(c,wall.defending,site);
    }

    private void show(String name,String text){
        wall.hero.displayClientMessage(Component.literal(name+"：").withStyle(ChatFormatting.GOLD)
            .append(Component.literal(text).withStyle(ChatFormatting.WHITE)),false);
    }
    private void show(SiegeVoices.Line line){
        if(line==null)return;
        last=line;
        show(line.by(),line.words());
    }
    void equipment(SiegeCalls.Report call){
        script.report(wall.age,call);
        show(call.by(),call.words());
    }
    private boolean friend(Soldier s){
        return s!=null&&s.friendly()&&s.isAlive()&&s.level()==wall.level;
    }
    private boolean with(int id){
        for(Soldier s:wall.artillery.men)if(s.comrade()==id&&friend(s)&&!s.watchman)return true;
        return false;
    }
    void hand(SiegeArtillery.Gun gun){
        if(gun.own()&&gun.attended()&&friend(gun.crew))show(script.assist(wall.age));
    }
    void recruit(SiegeArtillery.Gun gun,Soldier s){
        if(gun.own()&&friend(s))show(script.relief(wall.age));
    }
    void broken(){if(!wall.defending)show(script.destroyed(wall.age));}
    void stones(){if(wall.defending)show(script.emptyBattery(wall.age,with(2)));}
    void pots(){if(!wall.defending)show(script.lastPot(wall.age,with(0)));}
    void fire(boolean sand,SiegeArtillery.Gun gun){
        show(script.ablaze(wall.age,sand,gun!=null&&gun.attended()&&friend(gun.crew)));
    }
    void around(Soldier s){
        if(friend(s))show(script.detour(wall.age,s.comrade()));
    }
    void guard(Soldier s,int flank){
        if(wall.defending&&friend(s))show(script.guard(wall.age,s.comrade(),flank>0));
    }
    void watch(){
        if(above||wall.defending||wall.ladders.raised==0||script.spent(Cue.LANDING))return;
        var p=wall.hero;
        if(p.onGround()&&!p.onClimbable()&&
                (wall.route.upstairs(p.position())||wall.ladders.stoneLip(p.position())))above=true;
    }
    void crest(Soldier s){
        if(script.spent(Cue.LANDING)||!s.isAlive()||!wall.attacking(s))return;
        boolean lookout=false;
        if(wall.defending){
            for(var guard:wall.artillery.men)if(friend(guard)&&guard.parapet&&
                guard.distanceToSqr(s)<=12*12&&wall.route.upstairs(guard.position())&&guard.hasLineOfSight(s)){
                lookout=true;break;
            }
        }else watch();
        show(script.landing(wall.age,s.comrade(),above,lookout));
    }
    void landed(StoneScatter scatter,Vec3 chute,boolean killed){
        if(wall.defending||script.spent(Cue.SCATTER))return;
        Soldier speaker=scatter.survivor();
        if(!friend(speaker))return;
        var hero=wall.hero;
        boolean inside=!hero.isAlive()||Math.abs(hero.getY()-wall.y)<4&&
            hero.position().subtract(chute).horizontalDistanceSqr()<=Hoarding.RADIUS*Hoarding.RADIUS;
        show(script.scatter(wall.age,speaker.comrade(),killed,inside));
    }
}

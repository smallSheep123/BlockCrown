package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.ChapterBattle;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Practice;
import cn.blockcrown.sim.PracticeGround;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Visage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.FieldMission.FAILURE;
import static cn.blockcrown.sim.FieldMission.SUCCESS;
import static net.minecraft.world.level.block.Blocks.*;

/** Two trials and the real encounters belonging to moving convoys. Cover,
 * landings and footwork are always on a surveyed surface. All temporary
 * details are transient actors and leave the underlying blocks untouched. */
final class TideOperation extends ChapterScene {
    static final int EBB=ChapterBattle.TIDE,SHIP=ChapterBattle.SHIP,HUNT=ChapterBattle.HART,SAIR=ChapterBattle.PRISONER;
    private static final AttributeModifier MUD=new AttributeModifier(
        UUID.fromString("474892d1-5b79-46ac-b3a4-6214de2bf762"),"BlockCrown wet sand",-.32,
        AttributeModifier.Operation.MULTIPLY_TOTAL);
    final TrailTickets tickets;
    private final List<SiegeCart> models=new ArrayList<>();
    private final List<Soldier> people=new ArrayList<>();
    TideShore shore;
    TideBeach beach;
    TideHunt hunt;
    Soldier prisoner,captor;
    Vec3 exit,flight;
    private final int[] strike=new int[64];
    private int hull=100,boarders,stolen,unstuck,release;
    private Vec3 previous;
    TideOperation(Context ctx){super(ctx);tickets=new TrailTickets(hero,level);flags=ch.flags;}

    @Override FieldPlan layout(int x,int z){
        switch(ch.code){
            case EBB->{
                var p=Realm.PLACES[mission.site];
                shore=TideShore.find(ground.atlas,p.bx(),p.bz(),false);
                beach=new TideBeach(this);
                return new FieldPlan(shore.x()-60,shore.bank(-60)-5,1,0,3,true);
            }
            case SHIP->{
                shore=TideShore.find(ground.atlas,Terrain.blockX(c.x),Terrain.blockZ(c.y),true);
                return new FieldPlan(shore.x()-9,shore.z(),1,0,5,true);
            }
            case HUNT->{
                hunt=new TideHunt(this);
                return hunt.layout();
            }
            case SAIR->{
                return PracticeGround.choose(ground.atlas,Terrain.blockX(c.x),Terrain.blockZ(c.y),Practice.VOLLEY);
            }
            default->throw new IllegalArgumentException("Unknown trial "+ch.code);
        }
    }
    SiegeCart model(int type,Vec3 pos,float yaw){
        SiegeCart actor=BlockCrown.RAM.get().create(level);
        actor.cargo(type);actor.setInvulnerable(true);actor.addTag(Battle.MOUNT);
        actor.moveTo(pos.x,pos.y,pos.z,yaw,0);
        if(!level.addFreshEntity(actor))throw new IllegalStateException("Could not place scene detail");
        models.add(actor);return actor;
    }
    Soldier actor(int face,int side,Vec3 pos,String name){
        Soldier s=speaker(face,side,pos,name);
        s.addTag(Battle.MOUNT);people.add(s);
        return s;
    }
    void muddy(boolean wet){
        var speed=hero.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed==null)return;
        if(wet&&!speed.hasModifier(MUD))speed.addTransientModifier(MUD);
        if(!wet&&speed.hasModifier(MUD))speed.removeModifier(MUD);
    }
    void sound(Vec3 p,net.minecraft.sounds.SoundEvent sound,float volume,float pitch){
        level.playSound(null,p.x,p.y,p.z,sound,SoundSource.PLAYERS,volume,pitch);
    }
    @Override void start(Vec3 entry){
        switch(ch.code){
            case EBB->beach.start(entry);
            case SHIP->board();
            case HUNT->hunt.start();
            case SAIR->ambush();
        }
        lease();
    }
    private void lease(){
        tickets.begin(hero);
        tickets.keep(new Vec3(plan.x(),hero.getY(),plan.z()));
        for(Soldier s:men)if(s.isAlive())tickets.keep(s.position());
        for(Soldier s:people)if(s.isAlive())tickets.keep(s.position());
        for(SiegeCart actor:models)if(actor.isAlive())tickets.keep(actor.position());
        if(companion!=null)tickets.keep(companion.position());
        if(beach!=null)beach.keep();
        if(hunt!=null)hunt.keep();
        tickets.refresh();
    }
    private Vec3 deck(int x,int z){
        return ground.required(shore.x()+x,shore.z()+Math.max(-shore.radius(),Math.min(shore.radius(),z)));
    }
    private void board(){
        limit=3600;
        Vec3 point=deck(0,0);
        model(SiegeCart.SHIP7+shore.radius()-3,point,0);
        int n=0;
        for(var s:men)if(s.friendly()){
            int x=-14+n%15*2,z=-1-n/15;
            battle.reposition(s,deck(x,z),0);
            n++;
        }
        // Three boarding planks lead across the real edge of the water.
        for(int x:new int[]{-12,0,12}){
            Vec3 p=deck(x,shore.radius());
            for(int j=-1;j<=1;j++)
                marks.beam(p.add(.66*j,.04,-.64),p.add(.66*j,0,5),SPRUCE_PLANKS,.62,.14);
        }
        target(deck(0,shore.radius()),"登船");
    }
    private void wave(){
        int count=(stage+1)*ch.foes/3;
        int zone=stage==0?0:stage==1?-12:12;
        int first=boarders;
        stage++;
        while(boarders<count){
            int i=boarders++,j=i-first;
            Soldier s=enemy(i%4==3?1:0,i,ch.foes);
            int lateral=zone+(j%5-2);
            Vec3 post=deck(lateral,shore.radius()-j/5);
            battle.reposition(s,post,180);
            s.station=deck(lateral,0);
            s.setCustomName(Component.literal(c.routes.raider()==3?"暮砧私掠船":"海寇"));
        }
        sound(deck(zone,shore.radius()),SoundEvents.WOODEN_TRAPDOOR_OPEN,.92f,.86f);
    }
    private int defend(){
        if(stage<3&&now>=1+stage*430)wave();
        int living=0;
        Soldier focus=null;
        for(var s:men)if(!s.friendly()&&s.isAlive()){
            living++;
            if(focus==null||s.distanceToSqr(hero)<focus.distanceToSqr(hero))focus=s;
        }
        if(hull<=0)return FAILURE;
        if(living==0){
            if(stage==3){progress=1;return SUCCESS;}
            if(now%55==0)wave();
            target(deck(stage==1?-12:12,shore.radius()),"登船");
        }else target(focus.position(),"登船");
        return RUNNING;
    }
    private boolean damageHull(Soldier s){
        if(s.station==null||s.hurtTime>0)return false;
        for(var friend:men)if(friend.friendly()&&friend.isAlive()&&friend.distanceToSqr(s)<8)return false;
        if(s.distanceToSqr(hero)<9)return false;
        int i=s.file%strike.length;
        if(s.distanceToSqr(s.station)>4){
            if(now>=s.repath){
                s.repath=now+12;s.getNavigation().moveTo(s.station.x,s.station.y,s.station.z,1.06);
            }
            return true;
        }
        s.getNavigation().stop();
        if(strike[i]==0||now>strike[i]+48){
            strike[i]=now;s.motion(Motion.CHOP);s.getLookControl().setLookAt(s.getX(),s.getY(),s.getZ()+1);
        }else if(now==strike[i]+Motion.delay(Motion.CHOP)){
            hull=Math.max(0,hull-3);sound(s.position(),SoundEvents.WOOD_BREAK,.55f,.76f);
        }
        return true;
    }
    private void ambush(){
        limit=1800;
        prisoner=actor(0,-1,point(1,1),"赛尔");
        prisoner.visage(Visage.random(c.seed+222));prisoner.occupation(0);prisoner.setShiftKeyDown(true);
        exit=point(0,49);flight=point(18,-37);
        marks.flag(exit,WHITE_WOOL);
        prisoner.setLeashedTo(hero,true);
        previous=prisoner.position();
        for(int i=0;i<ch.foes;i++){
            int side=i%2==0?-1:1;
            Soldier s=enemy(i%5==4?2:1,i,ch.foes);
            battle.reposition(s,point((15+i/6*2)*side,(i%6-2)*3),plan.yaw()-side*90);
            s.setCustomName(Component.literal("赛尔旧部"));
        }
        target(prisoner.position(),"赛尔的绳索");
    }
    private void loosen(){
        if(captor==null)return;
        captor=null;stolen=0;release=now+45;prisoner.getNavigation().stop();
        prisoner.dropLeash(false,false);
        if(near(prisoner.position(),8))prisoner.setLeashedTo(hero,true);
    }
    private int custody(){
        if(captor!=null&&(!captor.isAlive()||captor.hurtTime>0))loosen();
        int foes=0;
        for(Soldier s:men)if(!s.friendly()&&s.isAlive()){
            foes++;
            if(captor==null&&now>=release&&s.role!=2&&s.hurtTime==0&&s.distanceToSqr(prisoner)<4
                    &&s.hasLineOfSight(prisoner)){
                captor=s;prisoner.dropLeash(false,false);prisoner.setLeashedTo(s,true);
            }
        }
        if(foes==0||captor==null&&near(exit,5)&&prisoner.distanceToSqr(exit)<42){
            progress=1;return SUCCESS;
        }
        LivingEntity keeper=captor==null?hero:captor;
        double gap=keeper.distanceToSqr(prisoner);
        if(captor!=null){
            if(hero.distanceToSqr(prisoner)>900){if(++stolen>=200)return FAILURE;}
            else stolen=0;
        }
        if(gap>42&&prisoner.isLeashed())prisoner.dropLeash(false,false);
        else if(gap<24&&!prisoner.isLeashed())prisoner.setLeashedTo(keeper,true);
        if(gap>4&&now%7==0){
            prisoner.getNavigation().moveTo(keeper,1.22);
            if(previous.distanceToSqr(prisoner.position())<.05)unstuck+=7;else unstuck=0;
            previous=prisoner.position();
            if(unstuck>=100){
                Vec3 d=keeper.position().subtract(previous).normalize().scale(2.4);
                Vec3 goal=previous.add(d);
                Vec3 free=ground.nearest((int)Math.floor(goal.x),(int)Math.floor(goal.z),2,true);
                if(free!=null)prisoner.getNavigation().moveTo(free.x,free.y,free.z,1.15);
                unstuck=0;
            }
        }
        target(prisoner.position(),captor==null?"赛尔的绳索":"赛尔被劫");
        return RUNNING;
    }
    @Override int play(int enemies){
        if(now%18==0)lease();
        return switch(ch.code){
            case EBB->beach.play();
            case HUNT->hunt.play();
            case SHIP->defend();
            default->custody();
        };
    }
    @Override boolean guide(Soldier s){
        if(s.friendly())return false;
        if(ch.code==SHIP)return damageHull(s);
        if(ch.code!=SAIR)return false;
        if(s==captor){
            if(s.distanceToSqr(prisoner)>23)s.getNavigation().stop();
            else if(now%10==0)s.getNavigation().moveTo(flight.x,flight.y,flight.z,1.17);
            return true;
        }
        if(captor==null&&s.file%3==0&&s.role!=2&&s.hurtTime==0&&s.distanceToSqr(prisoner)>3.2){
            if(now%11==0)s.getNavigation().moveTo(prisoner,1.18);
            return true;
        }
        return false;
    }
    @Override boolean press(){
        if(beach!=null)return beach.press();
        if(hunt!=null)return hunt.press();
        if(captor!=null&&near(prisoner.position(),3)){loosen();return true;}
        return false;
    }
    @Override float damage(LivingEntity victim,DamageSource source,float amount){
        if(victim==prisoner||victim==companion||people.contains(victim))return 0;
        if(victim==captor&&amount>0)loosen();
        return amount;
    }
    @Override int timeout(){
        if(beach!=null)return beach.flood();
        if(hunt!=null)return hunt.timeout();
        if(ch.code==SHIP&&hull>0||ch.code==SAIR&&stolen<200){progress=1;return SUCCESS;}
        return FAILURE;
    }
    private String toward(Vec3 place){
        String course=FieldOperation.bearing(hero,place).strip();
        return course.isEmpty()?"":"，"+course;
    }
    @Override String hint(){
        // CHAPTER already assigns the rebound action key its own HUD control row.
        if(beach!=null)return beach.hint()+toward(focus);
        if(hunt!=null)return hunt.hint()+toward(focus);
        if(ch.code==SHIP)return "商船耐久 "+hull+"/100 点，敌军登船 "+stage+"/3 波"+toward(focus);
        return captor==null?"护送赛尔到白旗"+toward(exit):
            "靠近赛尔解绳，还剩 "+((200-stolen+19)/20)+" 秒"+toward(prisoner.position());
    }
    @Override int gauge(){
        if(beach!=null)return -1;
        if(hunt!=null)return hunt.gauge();
        return ch.code==SHIP?hull:stolen>0?stolen/2:-1;
    }
    @Override void cleanup(){
        muddy(false);
        if(prisoner!=null)prisoner.dropLeash(false,false);
        for(Soldier s:people)s.discard();
        for(SiegeCart item:models)item.discard();
        tickets.clear();
    }
}

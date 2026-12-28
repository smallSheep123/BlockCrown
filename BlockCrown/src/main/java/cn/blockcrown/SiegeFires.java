package cn.blockcrown;

import cn.blockcrown.sim.Entrenchment.Fire;
import cn.blockcrown.sim.Motion;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import java.util.ArrayList;

/** A pot can foul a machine. No vanilla fire, no block mutation, no new
 * entity. Jobs exist only after the first hit on real campaign equipment. */
final class SiegeFires {
    private final Siege wall;
    private final ArrayList<FireJob> fires=new ArrayList<>(3);
    int ignited,extinguished,ruined,interrupted;
    SiegeFires(Siege wall){this.wall=wall;}
    private void note(String message){wall.hero.displayClientMessage(Component.literal(message),true);}
    private final class FireJob {
        final Fire fire=new Fire();
        final SiegeCart cart;
        final SiegeArtillery.Gun gun;
        final boolean outside;
        LivingEntity worker;
        int next;
        FireJob(SiegeCart cart,SiegeArtillery.Gun gun){
            this.cart=cart;this.gun=gun;
            outside=gun==null||gun.outside;
        }
        boolean own(){return outside!=wall.defending;}
        String name(){return gun==null?"撞车":"投石车";}
        void light(){
            if(!fire.hot()){
                next=wall.age+31;ignited++;
                if(own()){
                    // The player may be looking straight at another burning
                    // engine. Mark the friendly one when it is out of reach.
                    boolean local=near(wall.hero);
                    String where=local?"":"，距你 "+(int)Math.ceil(wall.hero.distanceTo(cart))+" 格";
                    note("§c"+(local?"":"己方")+name()+"起火"+where+(fire.sand()?"，近车 R 扑救":"，沙土已用尽"));
                    wall.voices.fire(fire.sand(),gun);
                }
            }
            fire.light(wall.age);
        }
        boolean near(LivingEntity e){
            return e.isAlive()&&e.level()==wall.level&&e.distanceToSqr(cart)<16&&
                    Math.abs(e.getY()-cart.getY())<2.2&&
                    wall.artillery.missiles.clear(e.getEyePosition(),cart.position().add(0,1.15,0));
        }
        boolean fit(Soldier s){
            return wall.attacking(s)==outside&&wall.free(s)&&s.impactAt<0&&s.hurtTime==0&&
                    !wall.ladders.carrier(s)&&!wall.battle.signalled(s)&&near(s)&&
                    !wall.artillery.missiles.oil.across(outside,s.position(),s.position())&&
                    !wall.contested(s,wall.artillery.men,3.35);
        }
        Soldier crew(){
            if(gun!=null)return gun.crew!=null&&fit(gun.crew)?gun.crew:null;
            for(Soldier s:wall.artillery.men)if(s.role!=2&&!wall.artillery.operator(s)&&
                    !wall.artillery.crewing(s)&&fit(s))return s;
            return null;
        }
        void begin(LivingEntity e){
            if(!fire.start(wall.age))return;
            if(e instanceof Soldier s){
                wall.battle.disengage(s);s.getNavigation().stop();
                if(s.isUsingItem())s.stopUsingItem();
                s.getLookControl().setLookAt(cart,60,30);s.motion(Motion.CRAFT);
            }
            worker=e;e.swing(InteractionHand.MAIN_HAND,true);
        }
        void abandon(){
            if(worker==wall.hero)note("扑救中断，沙土未耗");
            if(worker instanceof Soldier s&&s.isAlive()&&s.gesture()==Motion.CRAFT)s.motion(Motion.CALM);
            interrupted++;fire.stop();worker=null;next=wall.age+13;
        }
        void apply(){
            boolean ok=worker instanceof Soldier s?fit(s):near(worker)&&worker.hurtTime==0&&!worker.isUsingItem();
            if(!ok){abandon();return;}
            if(!fire.finish(wall.age))return;
            wall.level.playSound(null,cart.blockPosition(),SoundEvents.FIRE_EXTINGUISH,SoundSource.BLOCKS,1.3f,.84f);
            wall.level.sendParticles(ParticleTypes.CLOUD,cart.getX(),cart.getY()+1.4,cart.getZ(),16,.56,.4,.58,.021);
            if(own())note("§6"+name()+"火已扑灭");
            worker=null;extinguished++;
        }
        void tick(){
            if(!fire.hot())return;
            if(worker!=null)apply();
            int damage=fire.tick(wall.age);
            if(!fire.hot()){worker=null;return;}
            if(damage>0){
                if(gun==null)wall.strikeRam(damage);else gun.hurt(damage);
                if(!cart.isAlive()){worker=null;ruined++;return;}
            }
            if(wall.age%5==0){
                boolean close=wall.hero.distanceToSqr(cart)<20.25;
                wall.level.sendParticles(ParticleTypes.FLAME,cart.getX(),cart.getY()+1.38,cart.getZ(),
                    close?3:9,.49,close?.12:.28,.52,close?.008:.021);
                wall.level.sendParticles(close?ParticleTypes.SMOKE:ParticleTypes.LARGE_SMOKE,
                    cart.getX(),cart.getY()+1.65,cart.getZ(),close?2:4,.29,.13,.33,.015);
            }
            if(wall.age<next||!fire.canRescue(wall.age))return;
            next=wall.age+16;
            if(own()&&near(wall.hero))return;
            if(gun!=null&&gun.crew==null&&gun.relief.runner!=null){next=wall.age+2;return;}
            Soldier s=crew();
            if(s!=null)begin(s);
        }
    }
    void light(SiegeCart cart,SiegeArtillery.Gun gun){
        if(cart==null||!cart.isAlive())return;
        for(var f:fires)if(f.cart==cart){f.light();return;}
        var fire=new FireJob(cart,gun);fires.add(fire);fire.light();
    }
    boolean needsRelief(SiegeCart cart){
        for(var f:fires)if(f.cart==cart)return f.fire.canRescue(wall.age);
        return false;
    }
    boolean stalled(SiegeCart cart){
        for(int i=0;i<fires.size();i++){
            FireJob f=fires.get(i);
            if(f.cart==cart)return f.fire.hot();
        }
        return false;
    }
    boolean working(Soldier s){
        for(int i=0;i<fires.size();i++)if(fires.get(i).worker==s)return true;
        return false;
    }
    private FireJob local(){
        for(int i=0;i<fires.size();i++){
            FireJob f=fires.get(i);
            if(f.own()&&f.fire.hot()&&f.cart.isAlive()&&(f.worker==wall.hero||f.near(wall.hero)))return f;
        }
        return null;
    }
    private int alarm;
    boolean alarmChanged(){
        if(alarm==0&&fires.isEmpty())return false;
        var f=local();
        int hot=f==null?0:f.worker==null?1:f.worker==wall.hero?2:3;
        if(hot==alarm)return false;
        alarm=hot;return true;
    }
    boolean press(){
        FireJob f=local();if(f==null)return false;
        if(!f.fire.sand()){note("沙土用尽，等火势减弱");return true;}
        if(f.worker==null)f.begin(wall.hero);
        return true;
    }
    String status(){
        FireJob f=local();
        if(f==null)return null;
        if(f.worker!=null)return (f.worker==wall.hero?"扑救":"机组扑救")+f.name()+"，进度 "+f.fire.progress(wall.age)+"%";
        int seconds=(f.fire.left(wall.age)+19)/20;
        return f.name()+"起火，"+(f.fire.sand()?"R 扑救":"沙土已用尽")+"。还会燃烧 "+seconds+" 秒";
    }
    int progress(){
        FireJob f=local();
        if(f==null||wall.hero.isShiftKeyDown()&&wall.artillery.pots.left()>0)return -1;
        if(f.fire.dousing())return f.fire.progress(wall.age);
        // When the operator has stepped back, the gauge is the time left
        // on the blaze. A loaded but burning engine is not ready to fire.
        return 100*f.fire.left(wall.age)/cn.blockcrown.sim.Entrenchment.BURN;
    }
    void tick(){
        for(int i=fires.size()-1;i>=0;i--){
            FireJob f=fires.get(i);
            if(f.cart.isAlive())f.tick();else fires.remove(i);
        }
    }
}

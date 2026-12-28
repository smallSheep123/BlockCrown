package cn.blockcrown;

import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.Survey.trace;

/** Player inputs and controlled contacts in Survey's disposable world only.
 * Never write a scene counter, alert flag, outcome, casualty or map receipt. */
final class SurveyTrail {
    private TrailOperation scene;
    private int phase,at,last=-1,progress=-1,slot;
    private boolean first,second,third;
    private Soldier actor;
    private void check(boolean b,String what){
        if(!b)throw new AssertionError("trail "+scene.ch.code+" @"+scene.now+" "+what);
    }
    void tick(TrailOperation op,int elapsed){
        if(scene==null){
            scene=op;
            check(elapsed==1&&Survey.scratch!=null&&op.hero.getServer().getWorldPath(LevelResource.ROOT)
                .toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch),"not a scratch session");
            trace("TRAIL_START id="+op.ch.code+" own="+op.ch.own+" opponents="+op.ch.foes+
                " x="+op.plan.x()+" z="+op.plan.z()+" target="+op.mission.site);
        }
        check(scene==op&&op.hero.level()==op.level&&op.hero.isAlive(),"wrong world or stale scene");
        check(elapsed<4450,"timeout "+op.hint());
        if(op.stage!=last||op.progress!=progress){
            last=op.stage;progress=op.progress;
            trace("TRAIL_STEP id="+op.ch.code+" elapsed="+elapsed+" stage="+last+" progress="+progress+
                " fallen="+op.fallen()+" extra="+op.extra+" alarm="+op.alarm+" "+op.hint());
        }
        op.hero.setHealth(op.hero.getMaxHealth());op.hero.getFoodData().setFoodLevel(20);
        switch(op.ch.code){
            case SNARE->snare(elapsed);
            case REINS->reins(elapsed);
            case WITNESS->witness(elapsed);
            case CONVOY->convoy(elapsed);
            case GRAIN->grain(elapsed);
            case IRON->iron(elapsed);
            default->throw new AssertionError("Unknown trail");
        }
    }
    private void move(Vec3 p,Vec3 look){
        var aim=look.subtract(p);
        float yaw=TrailRoad.yaw(aim);
        float pitch=(float)Math.toDegrees(Math.atan2(1.3-aim.y,Math.max(.1,aim.horizontalDistance())));
        var player=scene.hero;
        player.teleportTo(scene.level,p.x,p.y,p.z,yaw,pitch);
        player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
    }
    private void hold(int elapsed,boolean down){
        if(!down||elapsed%3==0)scene.battle.hold(down);
    }
    private void drop(Soldier s){
        if(!s.isAlive())return;
        s.stopUsingItem();s.invulnerableTime=0;
        s.hurt(scene.hero.damageSources().genericKill(),256);
    }
    private void repulse(){
        for(Soldier s:scene.guards)if(!scene.routing(s)&&s!=scene.quarry&&s.isAlive()
                &&scene.fallen()<scene.ch.breakAt())drop(s);
    }
    private void snare(int t){
        if(scene.quarry==null){check(t<1300,"no party at night");return;}
        var quarry=scene.quarry;
        check(quarry.isAlive(),"named casualty");
        if(!first){
            if(scene.stage!=2&&t<1480)return;
            first=true;at=t;
            move(scene.spot(2,0),quarry.position());
            quarry.hurt(scene.hero.damageSources().playerAttack(scene.hero),128);
            check(quarry.isAlive()&&quarry.getHealth()>=quarry.getMaxHealth()*.29,"lethal capture");
            for(Soldier s:scene.guards)if(s!=quarry)drop(s);
            trace("TRAIL_SNARE night="+t+" hp="+quarry.getHealth()+" stage="+scene.stage);
        }
        if(quarry.distanceToSqr(scene.hero)>6.5){
            Vec3 p=quarry.position();
            move(scene.ground.required((int)Math.floor(p.x)+1,(int)Math.floor(p.z)),p);
        }
        check(t-at<145,"binding did not complete");
        hold(t,true);
    }
    private void reins(int t){
        check(scene.mount!=null&&scene.mount.isAlive()&&scene.companion.isAlive(),"missing horse/leader");
        if(t%31==0){
            Vec3 direction=scene.mount.position().subtract(scene.companion.position()).multiply(1,0,1).normalize();
            Vec3 p=scene.mount.position().add(direction.scale(5)).add(-direction.z*3,0,direction.x*3);
            move(scene.ground.required((int)Math.floor(p.x),(int)Math.floor(p.z)),scene.mount.position());
        }
        if(scene.stage==1&&!first){
            actor=scene.guards.get(0);first=true;at=t;
            check(scene.guards.size()==(scene.ch.foes+1)/2,"wave I");
            scene.battle.reposition(actor,scene.mount.position().lerp(scene.companion.position(),.48),scene.plan.yaw());
            actor.setNoAi(true);
        }
        if(first&&!second){
            check(t-at<120,"rope contact missing");
            if(scene.stealing()<18)return;
            actor.stopUsingItem();actor.invulnerableTime=0;
            actor.hurt(scene.hero.damageSources().playerAttack(scene.hero),2);
            check(scene.stealing()==0,"steal not interrupted");
            trace("TRAIL_REINS first="+scene.guards.size()+" contact="+(t-at)+" interrupted=true");
            second=true;repulse();
        }
        if(!third&&scene.stage>=2){
            check(scene.guards.size()==scene.ch.foes&&second,"wave II");
            third=true;repulse();
            trace("TRAIL_REINS second="+scene.guards.size()+" fallen="+scene.fallen()+" threshold="+scene.ch.breakAt());
        }
        if(t>1850)check(scene.routed,"no rout after two waves");
    }
    private void witness(int t){
        if(t==52||t==92){
            int i=t==52?0:1;
            move(scene.spot(-1,i==0?-4:4),scene.gate(i));
            check(scene.press(),"cannot shut pen gate "+i);
        }
        if(t==125)move(scene.spot(-6,0),scene.herder.position());
        if(t<400)return;
        if(phase!=scene.stage){
            phase=scene.stage;at=t;
            trace("TRAIL_WITNESS wave="+phase+" actors="+scene.guards.size()+" retained="+scene.progress);
        }
        if(phase==1&&!first&&t-at>=24){
            first=true;actor=scene.guards.get(0);
            actor.setNoAi(true);scene.battle.reposition(actor,scene.spot(1,1),scene.plan.yaw());
        }
        if(phase==1&&t-at==36){
            check(scene.hint().contains("暂停"),"witness did not pause");second=true;
        }
        if(t-at>48&&!scene.routed)repulse();
        if(!third&&phase==3&&t-at>60){
            long bows=scene.guards.stream().filter(s->s.role==2).count();
            check(bows==2,"last wave has "+bows+" bows");
            trace("TRAIL_WITNESS paused="+second+" bows="+bows+" gates=2");third=true;
        }
        check(scene.herder.isAlive()&&t<2260,"witness lost");
    }
    private void convoy(int t){
        var group=scene.train;
        if(t==98)move(scene.spot(14,1),group.latch);
        if(t>=98&&!scene.breached){hold(t,true);check(t<970,"latch stuck");return;}
        if(!scene.breached)return;
        if(!first){
            first=true;hold(t,false);
            check(scene.alarm!=scene.ch.peaceful(scene.c),"wrong turn at the gate");
            trace("TRAIL_CONVOY breach="+t+" peaceful="+!scene.alarm+" gate="+group.latch);
            if(scene.alarm)repulse();
        }
        if(scene.ch.peaceful(scene.c))check(!scene.alarm&&scene.fallen()==0,"peace broken");
        if(t%43==0)for(var cart:group.carts)if(cart.active()){
            move(scene.spot(cart.d+4,2.5),cart.centre());break;
        }
        check(t<1800,"blocked gate");
    }
    private void take(int t,int max){
        var carts=scene.train.carts;
        while(slot<carts.length&&carts[slot].taken){
            hold(t,false);
            trace("TRAIL_CAPTURE id="+scene.ch.code+" t="+t+" number="+(slot+1)+" d="+carts[slot].d);
            slot++;
        }
        if(slot>=max||slot>=carts.length)return;
        var cart=carts[slot];
        check(!cart.lost,"missed wagon "+slot);
        if(!scene.near(cart.shaft(),2.8))move(scene.spot(cart.d+1.5,-2),cart.shaft());
        hold(t,true);
    }
    private void grain(int t){
        if(t==110){
            move(scene.spot(9,2),scene.train.log);
            check(scene.press(),"tree action rejected");
        }
        if(t==145)move(scene.spot(5,3),scene.train.carts[0].centre());
        if(t<1010)return;
        var cart=scene.train.carts[0];
        if(!first){
            first=true;
            check(cart.d>=6&&cart.d<7,"tree failed to hold lead wagon "+cart.d);
            var guard=scene.guards.get(0);
            guard.stopUsingItem();guard.hurt(scene.hero.damageSources().playerAttack(scene.hero),12);
            check(scene.alarm,"grain guards missed attack");
            repulse();
            trace("TRAIL_GRAIN tree=true train="+scene.train.carts.length+" lead="+cart.d);
        }
        if(scene.routed)take(t,4);
        check(t<1650,"grain capture");
    }
    private void iron(int t){
        if(t==140){
            move(scene.spot(-20,-4),scene.train.flank(0));
            check(scene.press(),"unable to choose side");
        }
        if(t>143)check(scene.alarm,"pass not engaged");
        if(!first&&scene.stage>=2){
            first=true;
            trace("TRAIL_IRON horn="+t+" stage="+scene.stage);
            repulse();at=t;
        }
        if(t>820)check(first,"no horn");
        if(!first||!scene.routed)return;
        // Leave a vehicle in the pass until the real relief force arrives.
        take(t,t<1700?1:t<2380?2:3);
        if(!second&&scene.extra>0){
            second=true;at=t;
            long cavalry=scene.guards.stream().filter(s->s.file>=scene.ch.foes&&s.role==3).count();
            check(cavalry==4&&scene.extra==12,"wrong relief complement");
            trace("TRAIL_IRON relief="+t+" riders="+cavalry+" progress="+scene.progress);
            move(scene.spot(-34,3),scene.spot(-46,0));
        }
        if(second&&!third&&t-at>55){
            third=true;
            int hits=0;
            for(Soldier s:scene.guards)if(s.file>=scene.ch.foes&&hits++<8)drop(s);
            move(scene.spot(56,3),scene.road.center(70));
        }
        if(third&&t>at+80)check(scene.reinforcementsRouted,"relief never routed");
    }
}

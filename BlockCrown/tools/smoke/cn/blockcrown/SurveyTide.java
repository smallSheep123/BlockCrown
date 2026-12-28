package cn.blockcrown;

import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.TideOperation.*;

/** Disposable-world actor driver. The live scene decides the success bits,
 * route, damage, loss of control, ship condition and all settlement values. */
final class SurveyTide {
    private TideOperation f;
    private int stage=-1,progress=-1,phase,start,waves,flags=-1;
    private TrailRoad approach;
    private int stride;
    private boolean contact;
    private void require(boolean ok,String info){
        if(!ok)throw new AssertionError("tide "+f.ch.code+" t="+f.now+" "+info);
    }
    void tick(TideOperation op,int elapsed){
        if(f==null){
            f=op;
            require(elapsed==1&&Survey.scratch!=null&&f.hero.getServer().getWorldPath(LevelResource.ROOT)
                .toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch),"not the scratch world");
            require(f.ground.atlas.seed==f.level.getSeed(),"different world and atlas");
            trace("TIDE_START id="+f.ch.code+" seed="+f.c.seed+" x="+op.plan.x()+" z="+op.plan.z()+
                " own="+f.ch.own+" foes="+f.ch.foes);
        }
        require(f==op&&f.hero.isAlive()&&f.hero.level()==f.level,"stale or lost session");
        require(elapsed<1160,"stuck "+f.hint());
        f.hero.setHealth(f.hero.getMaxHealth());
        if(stage!=f.stage||progress!=f.progress||flags!=f.flags){
            stage=f.stage;progress=f.progress;flags=f.flags;
            trace("TIDE_STEP id="+f.ch.code+" t="+elapsed+" stage="+stage+" progress="+progress+
                " flags="+flags+" fall="+f.fallen()+" "+f.hint());
        }
        switch(f.ch.code){
            case EBB->shore(elapsed);
            case HUNT->trail(elapsed);
            case SHIP->ship(elapsed);
            case SAIR->escort(elapsed);
            default->throw new AssertionError("Unexpected trial");
        }
    }
    private void to(Vec3 p,Vec3 look){
        var delta=look.subtract(p);
        float yaw=TrailRoad.yaw(delta);
        float pitch=(float)Math.toDegrees(Math.atan2(1.16-delta.y,Math.max(.1,delta.horizontalDistance())));
        f.hero.teleportTo(f.level,p.x,p.y,p.z,yaw,pitch);f.hero.setDeltaMovement(Vec3.ZERO);f.hero.fallDistance=0;
    }
    private void visit(Vec3 goal,int dx,int dz){
        Vec3 p=f.ground.required((int)Math.floor(goal.x)+dx,(int)Math.floor(goal.z)+dz);
        to(p,goal);
    }
    private void inspect(Vec3 p){
        visit(p,-1,0);require(f.press(),"unavailable "+f.label);
    }
    private void drop(Soldier s){
        if(!s.isAlive())return;
        s.stopUsingItem();s.invulnerableTime=0;
        s.hurt(f.hero.damageSources().genericKill(),180);
    }
    private void shore(int t){
        var beach=f.beach;
        if(t==1){
            require(Realm.PLACES[f.mission.site].name().equals("沉锚村"),"wrong origin");
            int wet=0;
            for(int i=-60;i<=60;i++)if(f.ground.atlas.column(f.shore.x()+i,f.shore.bank(i)+1).flooded())wet++;
            require(wet==121,"shore missing");
            trace("TIDE_BANK wet="+wet+" post="+beach.post+" hull="+beach.clues[0]);
        }
        if(t==75)inspect(beach.post);
        if(t==95){
            require(f.stage==1&&f.limit-f.now>4600,"no tidal window");
            int x=f.shore.x()+44,z=f.shore.bank(44)-4;
            to(f.ground.required(x,z),beach.clues[0]);
        }
        if(t==168)inspect(beach.clues[1]);
        if(t==212)inspect(beach.clues[0]);
        if(t==259)inspect(beach.clues[2]);
        if(t==315){
            require(f.flags==7&&f.progress==3&&!f.alarm,"wrong clue bits");
            trace("TIDE_RETURN clues="+f.flags+" late="+f.alarm);
            inspect(beach.post);
        }
    }
    private void trail(int t){
        if(t>=68&&f.stage==0&&t%32==4)inspect(f.focus);
        if(f.stage==1&&t%20==0)inspect(f.focus);
        if(f.stage==2&&t%24==0){
            require((f.flags&1)!=0&&f.gauge()==100,"unstable tracking");
            to(f.focus,f.hunt.herder.position());
        }
        if(f.stage==3){
            require((f.flags&3)==3,"carry did not complete");
            // Aim down the curved path. The chord across this seed's bend
            // passes within 1.4 m of a doe even if the player is crouching.
            if(start==0){
                start=t;approach=new TrailRoad(f.ground.atlas,f.mission.site,134,false);
                var trail=approach.at(f.ground,-60,0);
                require(f.near(trail,4),"unexpected clearing entrance");
                to(trail,approach.at(f.ground,-49,0).add(0,.8,0));
                trace("TIDE_HART start="+trail+" goal="+approach.at(f.ground,-21,0));
            }else if(t-start>60&&t%3==0){
                int d=Math.min(-21,-60+(++stride));
                Vec3 p=approach.at(f.ground,d,0);
                to(p,approach.at(f.ground,d+7,0).add(0,.8,0));
            }
            f.hero.setShiftKeyDown(true);
        }
        if(f.stage==4){
            f.hero.setShiftKeyDown(false);
            require(f.flags==7&&f.progress==3,"herd bolted");
            if(!contact){contact=true;trace("TIDE_HART track=5 carry=160 deer=6 flags="+f.flags);}
        }
    }
    private void ship(int t){
        if(t==1){
            long sailors=f.men.stream().filter(s->s.friendly()&&s.auxiliary).count();
            require(sailors==20,"wrong sailor roster "+sailors);
            int dx=f.shore.x()-Terrain.blockX(f.c.x),dz=f.shore.z()-Terrain.blockZ(f.c.y);
            for(int i=-17;i<=17;i++)for(int j=-f.shore.radius();j<=f.shore.radius();j++){
                int x=f.shore.x()+i,z=f.shore.z()+j;
                var deck=f.ground.exact(x,z,false);
                require(deck!=null&&deck.y==Terrain.SEA+2,"bad deck "+i+","+j);
            }
            trace("TIDE_DECK sailors="+sailors+" dx="+dx+" dz="+dz+" width="+(f.shore.radius()*2+1));
        }
        if(f.stage>waves){waves=f.stage;start=t;}
        if(t-start>78&&waves>0){
            require(f.gauge()>0,"hull sunk");
            if(waves==3&&!contact){
                contact=true;
                require(f.men.stream().filter(s->!s.friendly()).count()==f.ch.foes,"missing boarding party");
                trace("TIDE_SHIP boardings="+waves+" hull="+f.gauge()+" total="+f.ch.foes);
            }
            for(var s:f.men)if(!s.friendly())drop(s);
        }
    }
    private void escort(int t){
        require(f.prisoner!=null&&f.prisoner.isAlive(),"lost prisoner");
        // A friendly hit really does free the captive. Hold fire while isolating
        // the timed rescue, and keep the first raider who gets to the rope.
        if(t==1)f.battle.order(6);
        if(phase==0&&t>=60&&f.captor==null&&t%10==0){
            Soldier s=f.men.stream().filter(actor->!actor.friendly()&&actor.role==1&&actor.isAlive()&&actor.hurtTime==0)
                .findFirst().orElseThrow();
            f.battle.reposition(s,f.prisoner.position().add(1,0,0),f.plan.yaw());
        }
        if(phase==0&&t>=60&&f.captor!=null){
            phase=1;start=t;
            to(f.exit,f.prisoner.position());
            trace("TIDE_GRAB t="+t+" guard="+f.captor.file+" distance="+f.hero.distanceTo(f.prisoner));
        }else if(phase==1&&f.captor==null){
            trace("TIDE_RELEASE t="+t+" distance="+f.hero.distanceTo(f.prisoner));
            phase=0;
        }else if(phase==1&&t-start>=32&&f.gauge()>=10){
            require(f.gauge()>0&&f.gauge()<100,"no abduction clock "+f.gauge());
            trace("TIDE_RESCUE gauge="+f.gauge()+" distance="+f.hero.distanceTo(f.prisoner));
            visit(f.prisoner.position(),1,1);
            require(f.press()&&f.captor==null,"rope not freed");
            f.battle.order(0);
            phase=2;start=t;
        }else if(phase==2&&t-start>24){
            for(Soldier s:f.men)if(!s.friendly())drop(s);
            phase=3;trace("TIDE_SAIR prisoner=true escaped=false");
        }
        if(t>240)require(phase==3,"rescue stalled phase="+phase+" distance="+f.hero.distanceTo(f.prisoner)+" "+f.hint());
    }
}

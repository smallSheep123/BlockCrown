package cn.blockcrown;

import cn.blockcrown.sim.Terrain;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.Survey.trace;

/** Disposable-world controls. All evidence, light, time and suspicious
 * reactions come from the actual chapter, including interrupted questions. */
final class SurveyTrack {
    private TrackOperation f;
    private ItemStack shield;
    private int initial,breakAt=-1,preserved,stops;
    private boolean paused,heard,underRoof;
    private void require(boolean ok,String why){
        if(!ok)throw new AssertionError("track "+f.ch.code+" t="+f.now+" "+why);
    }
    void tick(TrackOperation op,int elapsed){
        if(f==null){
            f=op;
            require(elapsed==1&&Survey.scratch!=null&&f.hero.getServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch),"not disposable");
            require(f.level.getSeed()==f.ground.atlas.seed,"wrong atlas");
            initial=f.progress;
            shield=f.hero.getOffhandItem().copy();
            trace("NIGHT_START id="+f.ch.code+" x="+f.plan.x()+" z="+f.plan.z()+" site="+f.mission.site+
                " start="+initial+" sun="+f.sun());
        }
        require(op==f&&f.hero.level()==f.level&&f.hero.isAlive(),"session ended");
        require(elapsed<2600,"blocked "+f.hint());
        f.hero.setHealth(f.hero.getMaxHealth());
        if(f.watch!=null)watch(f.watch,elapsed);
        else trail(elapsed);
    }
    private void move(Vec3 p,Vec3 look){
        Vec3 delta=look.subtract(p);
        float pitch=(float)Math.toDegrees(Math.atan2(1.59-delta.y,Math.max(.1,delta.horizontalDistance())));
        f.hero.teleportTo(f.level,p.x,p.y,p.z,TrailRoad.yaw(delta),pitch);
        f.hero.setDeltaMovement(Vec3.ZERO);f.hero.fallDistance=0;
    }
    private void view(Vec3 v,double behind){
        Vec3 p=f.ground.required((int)Math.floor(v.x-behind*f.plan.dx()),(int)Math.floor(v.z-behind*f.plan.dz()));
        move(p,v);
    }
    private void examine(Vec3 v){
        view(v,1);f.battle.bash();
    }
    private void trail(int t){
        if(t==12){
            f.battle.bash();
            require(f.hero.getOffhandItem().is(Items.LANTERN)&&(f.flags&1)!=0,"no light");
        }
        if(t==27)view(f.hoof,4);
        if(t==43)examine(f.hoof);
        if(t==59){
            require(f.progress==1&&f.herd!=null&&f.hoof.distanceToSqr(f.herd)>12,"fork");
            view(f.junction,4);
        }
        if(t==94){
            examine(f.herd);
            require(f.progress==1&&f.extra==8&&f.sun()==16000,"wrong trail not charged");
        }
        if(t==114)examine(f.hoof);
        if(t==137){
            require(f.progress==2&&f.extra==8,"recovery");
            f.battle.bash();
            require(ItemStack.matches(f.hero.getOffhandItem(),shield),"shield changed");
            boolean expected=Terrain.hash(f.c.seed,f.ch.code,f.mission.site)%100<70;
            require(f.men.size()==(expected?f.ch.foes:0)&&((f.flags&2)!=0)==expected,"patrol draw");
            trace("NIGHT_FORK penalty="+(f.extra-7)+" patrol="+f.men.size()+" shield=true");
        }
        if(t==154)examine(f.hoof);
        if(t==171&&!f.men.isEmpty()){
            var s=f.men.get(0);
            view(s.position().add(0,1,0),2);
            s.stopUsingItem();s.invulnerableTime=0;
            s.hurt(f.hero.damageSources().playerAttack(f.hero),4);
        }
        if(t==199)for(Soldier s:f.men)if(s.isAlive()){
            s.stopUsingItem();s.invulnerableTime=0;
            s.hurt(f.hero.damageSources().genericKill(),180);
        }
        if(t==217){
            require(f.men.isEmpty()||f.fallen()==f.ch.foes&&(f.flags&4)!=0,"missing badge");
            trace("NIGHT_FIGHT flags="+f.flags+" fallen="+f.fallen()+" alarm="+f.alarm);
        }
        if(t==224||t==251||t==274||t==297)examine(f.hoof);
        if(t==309){
            require(f.progress==7&&f.stage==1&&f.extra==8&&f.sun()==22000,"trail hours");
            view(f.saddle,3);
        }
        if(t==338)examine(f.saddle);
        if(t==358){
            require(f.stage==2,"saddle not examined");view(f.trace,3);
            trace("NIGHT_EVIDENCE saddle="+f.saddle+" marks="+f.trace+" hours="+f.extra);
        }
        if(t==379)examine(f.trace);
        require(t<405,"night trail did not end");
    }
    private void cover(WatchPost w){
        f.battle.hold(false);
        if(!underRoof)move(w.shed,w.door.add(0,1.3,0));
        underRoof=true;
    }
    private void ask(WatchPost w){
        if(underRoof||!w.close())move(w.door,w.inside.add(0,1.42,0));
        underRoof=false;
        require(w.close(),"blocked doorway "+w.door+" to "+w.inside);
        f.battle.hold(true);
    }
    private void watch(WatchPost w,int t){
        require(f.men.size()==(w.moved?0:3)&&!f.alarm,"wrong or alerted patrol");
        if(t==1)trace("NIGHT_GATE from="+f.hero.position()+" door="+w.door+" witness="+w.inside+
            " cover="+w.shed+" guards="+f.men.size());
        if(t<35)return;
        f.hero.setShiftKeyDown(true);
        if(w.moved){ask(w);return;}
        if(t%200==0){
            var places=new StringBuilder();
            for(var s:f.men)if(!s.friendly())places.append(' ').append(Math.round(s.getX()-w.door.x))
                .append(',').append(Math.round(s.getZ()-w.door.z));
            trace("NIGHT_PATROL t="+t+" steps="+w.waiting()+" wary="+f.patrol.suspicious()+
                " progress="+f.progress+" spoken="+w.spoken+" guards="+places);
        }
        if(w.waiting()&&!heard){
            heard=true;
            trace("NIGHT_FOOTSTEPS t="+t+" progress="+f.progress+" spoken="+w.spoken);
        }
        if(!paused&&w.spoken>=34){
            breakAt=t;preserved=w.spoken;paused=true;
            trace("NIGHT_SHELTER t="+t+" held="+preserved);
        }
        if(breakAt>=0){
            require(w.spoken==preserved,"partial speech changed in cover");
            if(t-breakAt<65){cover(w);return;}
            breakAt=-1;
        }
        // Observation includes a real patrol pass. A quick interview may
        // otherwise finish before the guards round the tower in deep snow.
        if(w.waiting()||f.patrol.suspicious()||!heard&&w.spoken>=160&&f.progress==2){
            if(!underRoof)stops++;
            cover(w);return;
        }
        if(w.spoken>=199&&f.progress==2){
            require(paused&&heard,"patrol did not pass the gate");
            trace("NIGHT_QUESTIONS initial="+initial+" stops="+stops+" interruption="+preserved+" final="+t);
        }
        ask(w);
    }
}

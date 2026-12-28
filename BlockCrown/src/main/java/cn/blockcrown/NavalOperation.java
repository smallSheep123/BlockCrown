package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Fencing;
import cn.blockcrown.sim.NavalBow;
import cn.blockcrown.sim.NavalCrew;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalSpeech;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalHooks;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/**
 * The ordinary field owns the backup, the roster and all combat actors.
 * This controller owns only the transient ships, bolts and deck surfaces.
 * It cannot place, break, replace or drop blocks in the campaign dimension.
 */
final class NavalOperation {
    private static final TicketType<Integer> WATCH=TicketType.create("blockcrown_naval_watch",Integer::compare,60);
    private final Set<ChunkPos> held=new HashSet<>(),needed=new HashSet<>();
    private final Battle battle;
    private final ServerPlayer captain;
    private final ServerLevel level;
    private final Campaign campaign;
    private final FieldGround ground;
    private final List<Soldier> crew;
    private final List<NavalShip> objects=new ArrayList<>();
    // Credit belongs to the person who pulled the winch at release, even
    // if another hand has to take command while the bolt is still in flight.
    private record Bolt(NavalShip body,LivingEntity shooter){}
    private final Map<Volley,Bolt> shots=new IdentityHashMap<>();
    private final Soldier[] gunners=new Soldier[SHIPS];
    private final NavalShip[] ships=new NavalShip[SHIPS];
    private final int[] sinking=new int[SHIPS];
    private final Map<Soldier,Integer> seats=new IdentityHashMap<>();
    private final Vec3[] masts=new Vec3[2];
    private final Map<Soldier,Integer> castaways=new IdentityHashMap<>();
    private final Set<Soldier> rescued=new HashSet<>();
    private final Map<LivingEntity,Integer> swimmers=new IdentityHashMap<>();
    private int ladderUntil;
    private Soldier caulker,mate;
    private record Line(Soldier man,int tender,int rope,double x,double z,double toX,double toZ){}
    private List<Line> lines;
    private int patients;
    private static final int HAUL_IN=40;
    private final NavalDuel duel;
    private final NavalSpeech voices=new NavalSpeech();
    private final NavalCrew manifest;
    private final boolean convoy;
    private double x,z;
    private int ashore,finish,wave,warmup;
    private NavalGangway deck;
    private record Crossing(int start,int lane,boolean committed){}
    private final Map<Soldier,Vec3> wall=new IdentityHashMap<>();
    private int wallAt=-1,wallMask,blockedLanes;
    private final Map<Soldier,Crossing> crossings=new IdentityHashMap<>();
    private final NavalBow firingLane=new NavalBow();
    private static final class BowStep {
        Vec3 target;
        int until,retry,order,shots,tries;
    }
    private final Map<Soldier,BowStep> sideSteps=new IdentityHashMap<>();
    private boolean requested,underway,manifestSent;
    private int refresh;
    private static final double TOP=NavalShip.WATER+NavalShip.DECK;

    NavalOperation(Battle battle,ServerPlayer captain,Campaign c,FieldGround ground,List<Soldier> men){
        this.battle=battle;this.captain=captain;campaign=c;this.ground=ground;
        level=ground.level;crew=men;duel=new NavalDuel(c);convoy=c.naval.protecting();
        manifest=new NavalCrew(c);
    }
    Vec3 station(boolean ally,int file){
        var berth=manifest.station(duel,ally,file);
        return new Vec3(x+berth.x(),TOP,z+berth.z());
    }
    FieldPlan layout(int u,int v){
        int cell=campaign.naval.reliefCell(campaign);
        if(cell>=0){u=Terrain.blockX(cell%Terrain.W);v=Terrain.blockZ(cell/Terrain.W);}
        x=u+.5;z=v+.5;
        // A narrow formation deploys mounted roster seats as dismounted men.
        return new FieldPlan(u,v,duel.own.dx(),duel.own.dz(),4,true);
    }
    // A crew can occupy a different chunk from its moving hull. In particular
    // the first transfer to the Marches can briefly unload the far vessel
    // before the captain is registered in the new dimension. Keep only cells
    // occupied by hulls and passengers, refreshing before the next crossing.
    private void tickets(){
        needed.clear();
        for(int i=0;i<duel.size();i++){
            if(i==MERCHANT&&!convoy||ships[i]!=null&&ships[i].isRemoved())continue;
            Hull h=duel.hull(i);
            double cx=x+h.x(),cz=z+h.z();
            double radius=i==MERCHANT?2.5:i>=CUTTER?5.75:9.45;
            int loX=(int)floor(cx-radius)>>4,hiX=(int)floor(cx+radius)>>4;
            int loZ=(int)floor(cz-radius)>>4,hiZ=(int)floor(cz+radius)>>4;
            for(int a=loX;a<=hiX;a++)for(int b=loZ;b<=hiZ;b++)needed.add(new ChunkPos(a,b));
        }
        // Keep live overboard roster actors loaded even after their wreck
        // has disappeared. No search through entities outside the encounter.
        for(Soldier s:castaways.keySet())if(s.isAlive())needed.add(s.chunkPosition());
        var source=level.getChunkSource();
        int owner=captain.getId();
        for(var p:needed)source.addRegionTicket(WATCH,p,2,owner);
        for(var p:held)if(!needed.contains(p))source.removeRegionTicket(WATCH,p,2,owner);
        held.clear();held.addAll(needed);
    }
    Vec3 entry(){
        tickets();
        // Ordinary fields look for dry spawn squares. Never require one at sea.
        for(int i=0;i<duel.size();i++){
            if(i==MERCHANT&&!convoy)continue;
            Hull h=duel.hull(i);
            BlockPos p=BlockPos.containing(x+h.x(),Terrain.SEA,z+h.z());
            if(!ground.atlas.column(p.getX(),p.getZ()).flooded()||!level.getFluidState(p).is(FluidTags.WATER))
                throw new IllegalStateException("No sea at encounter "+p);
        }
        return new Vec3(x+duel.own.x(),TOP+.36,z+duel.own.z());
    }
    private NavalShip create(int kind){
        NavalShip e=BlockCrown.SHIP.get().create(level);
        if(e==null)throw new IllegalStateException("Ship allocation failed");
        int side=kind==OWN||kind>=CUTTER&&kind<SHIPS?campaign.gear.color:
            kind==MERCHANT?campaign.sites.get(campaign.naval.merchantOrigin()).faction:-1;
        var fleet=campaign.naval.fleet;
        boolean broad=kind==RAIDER?duel.raiderHeavy():kind==OWN&&campaign.naval.boat()==2;
        e.rig(kind,side,broad,convoy,duel.escorts(),fleet.bow(),fleet.belt());
        objects.add(e);
        return e;
    }
    private void show(NavalShip e){
        if(!level.addFreshEntity(e))throw new IllegalStateException("Ship spawn failed");
    }
    void deploy(){
        int foes=campaign.mission.forecast(campaign);
        int styles=0;
        for(int i=0;i<foes;i++){
            Soldier sailor=battle.deployOpponent(i%4==2?2:i%3==0?1:0,i,foes);
            if(sailor==null||sailor.side()>=0||sailor.occupation()!=0||sailor.unitClass()==2||
                sailor.captain()||sailor.face()>=8)continue;
            // Keep the bow leader and archers. On the first deck watch
            // rotate duplicate coats without changing any Visage or kit.
            int face=sailor.face(),style=face%3;
            if(i>0&&styles!=7&&(styles&1<<style)!=0){
                int next=(style+1)%3;
                if((styles&1<<next)!=0)next=(next+1)%3;
                int variant=face-style+next;
                sailor.identity(variant<8?variant:variant-3);
                style=next;
            }
            styles|=1<<style;
        }
        for(int i=0;i<duel.size();i++){
            if(i==MERCHANT&&!convoy)continue;
            var ship=ships[i]=create(i);
            ship.place(duel,x,z,true);show(ship);
        }
        aboard(captain,ships[OWN]);
        int position=0;
        for(Soldier sailor:crew){
            int id=RAIDER;
            if(sailor.friendly()){
                if(sailor.role!=manifest.role(position)||sailor.rosterId<=0)
                    throw new IllegalStateException("Naval watch does not match roster");
                id=manifest.vessel(position++);
            }
            seats.put(sailor,id);aboard(sailor,ships[id]);
        }
        if(position!=campaign.mission.allowed(campaign))throw new IllegalStateException("Incomplete naval detachment");
    }
    private void aboard(LivingEntity actor,NavalShip ship){
        if(actor.getVehicle()==ship)return;
        actor.stopRiding();actor.fallDistance=0;actor.setDeltaMovement(Vec3.ZERO);
        if(actor==captain){
            Vec3 seat=ship.station(NavalWatch.EYE_SIDE,-NavalWatch.EYE_AFT);
            captain.connection.teleport(seat.x,seat.y+ship.helmHeight(),seat.z,ship.getYRot(),3);
        }else{
            actor.setYRot(ship.getYRot());actor.setXRot(0);
            actor.setYHeadRot(ship.getYRot());actor.setYBodyRot(ship.getYRot());
        }
        if(!actor.startRiding(ship,true))throw new IllegalStateException("Could not seat naval participant");
        ship.positionRider(actor);
    }
    private void sound(Entity source,SoundEvent sound,float volume,float pitch){
        level.playSound(null,source.blockPosition(),sound,SoundSource.NEUTRAL,volume,pitch);
    }
    private void wood(Vec3 pos){
        level.sendParticles(ParticleTypes.CRIT,pos.x,pos.y+.3,pos.z,14,.57,.52,.57,.13);
        level.sendParticles(ParticleTypes.POOF,pos.x,pos.y+.28,pos.z,6,.34,.36,.34,.05);
    }
    private void launch(Volley v){
        NavalShip bolt=create(NavalShip.BOLT);
        shots.put(v,new Bolt(bolt,v.source()==OWN?captain:gunners[v.source()]));
        if(duel.fire.lit(v))bolt.kindle();
        bolt.moveTo(x+v.x(),TOP+v.height(0),z+v.z(),(float)toDegrees(atan2(v.x()-v.aimX(),v.aimZ()-v.z())),0);
        show(bolt);
        sound(bolt,SoundEvents.CROSSBOW_SHOOT,2.6f,.57f);
        sound(bolt,SoundEvents.PISTON_EXTEND,1.1f,.75f);
    }
    private void shieldBolt(Signal event){
        Volley v=event.shot();
        Bolt shot=shots.remove(v);
        if(shot==null)return;
        NavalShip bolt=shot.body();
        double t=event.fraction();
        Vec3 hit=new Vec3(x+v.x(t),TOP+v.height(t),z+v.z(t));
        bolt.setPos(hit.x,hit.y,hit.z);
        level.sendParticles(ParticleTypes.CRIT,hit.x,hit.y,hit.z,16,.24,.24,.24,.14);
        level.sendParticles(ParticleTypes.POOF,hit.x,hit.y,hit.z,4,.19,.22,.18,.05);
        sound(bolt,SoundEvents.SHIELD_BLOCK,3.2f,.64f);
        sound(bolt,SoundEvents.WOOD_HIT,2.4f,.72f);
        bolt.discard();objects.remove(bolt);
    }
    private void impact(Signal event){
        Volley v=event.shot();
        int target=event.ship();
        boolean hit=event.kind()==Event.HIT;
        Bolt shot=shots.remove(v);
        if(shot==null)return;
        NavalShip bolt=shot.body();
        double t=hit?event.fraction():1;
        boolean severed=hit&&v.aim()==NavalWatch.CANVAS;
        // A guarding hull may take a shot amidships, high in its rig
        // or not at all. Never project a canvas hit onto men on deck.
        Vec3 p=new Vec3(x+v.x(t),hit?TOP+(severed||v.target()!=target?v.height(t):0):NavalShip.WATER,z+v.z(t));
        bolt.setPos(p.x,p.y,p.z);
        if(hit&&duel.fire.lit(v)){
            sound(bolt,SoundEvents.FIRECHARGE_USE,2.4f,.82f);
            level.sendParticles(ParticleTypes.FLAME,p.x,p.y+.22,p.z,24,.46,.45,.46,.066);
        }
        if(severed){
            level.sendParticles(ParticleTypes.POOF,p.x,p.y,p.z,24,.76,.5,.48,.04);
            sound(bolt,SoundEvents.WOOL_BREAK,3.6f,.71f);
            sound(bolt,SoundEvents.CHAIN_BREAK,1.9f,1.3f);
        }else if(hit){
            wood(p);sound(bolt,SoundEvents.WOOD_BREAK,3.2f,.68f);
            sound(bolt,SoundEvents.SHIELD_BREAK,1.4f,.51f);
            // A heavy bolt can also wound the nearest exposed crew member
            // where it actually struck. Player arrows still use real hitboxes.
            Soldier victim=null;
            double near=2.45*2.45;
            if(!event.rigging()&&!duel.fire.lit(v))for(Soldier s:crew)if(s.isAlive()&&s.getVehicle()==ships[target]){
                double d=s.distanceToSqr(p);
                if(d<near){near=d;victim=s;}
            }
            if(victim!=null){
                victim.hurt(bolt.damageSources().thrown(bolt,shot.shooter()),v.source()>=CUTTER?3:5);
            }
        }else{
            level.sendParticles(ParticleTypes.SPLASH,p.x,p.y,p.z,30,.52,.32,.52,.18);
            sound(bolt,SoundEvents.GENERIC_SPLASH,1.7f,.78f);
        }
        bolt.discard();objects.remove(bolt);
    }
    private void missiles(){
        for(var slot:shots.entrySet()){
            var shot=slot.getKey();
            var bolt=slot.getValue().body();
            double f=min(1,(duel.now()-shot.launched())/(double)shot.flight());
            double y=TOP+shot.height(f);
            double dh=y-bolt.getY();
            bolt.setXRot((float)-toDegrees(atan2(dh,1.73)));
            bolt.setPos(x+shot.x(f),y,z+shot.z(f));
            if(bolt.heat()>0)level.sendParticles(ParticleTypes.FLAME,bolt.getX(),y,bolt.getZ(),3,.06,.07,.06,.012);
            else if((duel.now()&1)==0)level.sendParticles(ParticleTypes.CRIT,bolt.getX(),y,bolt.getZ(),1,.03,.03,.03,.002);
        }
    }
    private void lock(){
        deck=new NavalGangway(ships[OWN].getX(),ships[OWN].getZ(),ships[RAIDER].getX(),ships[RAIDER].getZ());
        for(int i=0;i<16;i++){
            var plate=deck.plate(i);
            NavalShip floor=create(NavalShip.FLOOR);
            floor.floor(plate.flags());
            floor.moveTo(plate.x(),TOP,plate.z(),0,0);
            show(floor);
        }
        for(int i=0;i<2;i++){
            Vec3 at=masts[i]=ships[i].station(0,.72);
            NavalShip post=create(NavalShip.POST);
            post.moveTo(at.x,TOP,at.z,0,0);show(post);
        }
        // Allow the static collision grid to reach the integrated client
        // before releasing any passenger onto it.
        ashore=duel.now()+6;
        sound(ships[OWN],SoundEvents.WOOD_PLACE,1.25f,.58f);
        sound(ships[RAIDER],SoundEvents.ARMOR_EQUIP_CHAIN,1.6f,.81f);
    }
    private void release(LivingEntity actor){
        Vec3 at=actor.position();
        actor.stopRiding();
        if(actor==captain)captain.connection.teleport(at.x,TOP+.04,at.z,captain.getYRot(),captain.getXRot());
        else{
            actor.moveTo(at.x,TOP+.04,at.z,actor.getYRot(),0);
            if(actor instanceof Soldier s){
                s.station=actor.position();s.repath=0;
                if(s.archery!=null)s.archery.cancel(s);
            }
        }
        actor.fallDistance=0;actor.setDeltaMovement(Vec3.ZERO);
    }
    private boolean onDeck(){return ashore>0&&duel.now()>=ashore;}
    /** Falling between the two fighting decks is not a cutter wreck.
     * A living combatant can reach the rope ladder by swimming. No rescue
     * seat, campaign wound or casualty is created by the act of climbing. */
    private boolean recover(LivingEntity actor){
        if(!actor.isAlive()||duel.ended()||actor.isPassenger())return false;
        boolean player=actor==captain;
        Integer first=swimmers.get(actor);
        if(first==null){
            if(actor.getY()>TOP-.68){
                if(player&&duel.now()>=ladderUntil)ships[OWN].ladder(0);
                return false;
            }
            swimmers.put(actor,first=duel.now());
            if(actor instanceof Soldier s){
                crossings.remove(s);sideSteps.remove(s);s.getNavigation().stop();s.stopUsingItem();
                if(s.archery!=null)s.archery.cancel(s);
            }
            sound(actor,SoundEvents.GENERIC_SPLASH,.8f,.91f);
        }
        int age=duel.now()-first;
        double u=deck.u(actor.getX(),actor.getZ()),v=deck.v(actor.getX(),actor.getZ());
        var ladder=NavalGangway.ladder(u,v);
        double x=deck.x(ladder.u(),ladder.v()),z=deck.z(ladder.u(),ladder.v());
        actor.fallDistance=0;
        boolean onDeck=actor.getY()>=TOP-.08&&NavalGangway.covered(u,v);
        boolean early=age<NavalGangway.CLIMB;
        boolean grip=age>=6&&ladder.within(u,v)&&actor.getY()>=NavalShip.WATER-1.6;
        if(!onDeck&&early&&!grip){
            if(player){
                ships[OWN].ladder(NavalGangway.CLIMB-age);
                if(age%8==0)level.sendParticles(ParticleTypes.SPLASH,x,NavalShip.WATER,z,5,.13,.16,.13,.04);
            }else if(actor.hurtTime<5){
                // Stroke along the surface instead of pathfinding along the seabed.
                double dx=x-actor.getX(),dz=z-actor.getZ(),d=hypot(dx,dz),rate=.162/max(.65,d);
                double rise=max(-.15,min(.15,(NavalShip.WATER-.65-actor.getY())*.38));
                actor.setDeltaMovement(dx*rate,rise,dz*rate);
            }
            return true;
        }
        swimmers.remove(actor);
        if(!onDeck){
            x=deck.x(ladder.deck(),ladder.v());z=deck.z(ladder.deck(),ladder.v());
            if(player)captain.connection.teleport(x,TOP+.04,z,captain.getYRot(),captain.getXRot());
            else actor.moveTo(x,TOP+.04,z,actor.getYRot(),0);
            actor.setDeltaMovement(Vec3.ZERO);
            sound(actor,SoundEvents.LADDER_STEP,1.3f,.76f);
            if(!early)actor.hurt(actor.damageSources().drown(),3);
        }
        if(player){
            ships[OWN].ladder(early||onDeck?-1:-2);
            ladderUntil=duel.now()+28;
        }
        return true;
    }
    /** Reserves fill a gap when somebody goes down. Sort only when the
     * roster or order actually changes. No parking, teleporting or snapping
     * actors to the gunwale; every guard walks to a real deck square. */
    private void posts(int now){
        if(wallAt==now)return;
        wallAt=now;blockedLanes=0;
        int eligible=0;
        for(Soldier s:crew)if(s.friendly()&&s.isAlive()&&seats.get(s)==OWN&&
            battle.fieldOrder(s)==2&&s.getOffhandItem().is(Items.SHIELD)){
            eligible|=1<<s.file;
            if(s.isBlocking()){
                int lane=NavalGangway.screened(deck.u(s.getX(),s.getZ()),deck.v(s.getX(),s.getZ()));
                if(lane!=0)blockedLanes|=lane<0?1:2;
            }
        }
        if(wallMask==eligible)return;
        for(Soldier s:wall.keySet())if((eligible&1<<s.file)==0&&s.isUsingItem()&&s.getUseItem().is(Items.SHIELD))
            s.stopUsingItem();
        wall.clear();wallMask=eligible;
        if(eligible==0)return;
        var hands=new ArrayList<Soldier>();
        for(Soldier s:crew)if(s.friendly()&&(eligible&1<<s.file)!=0)hands.add(s);
        hands.sort(java.util.Comparator.comparingDouble(s->deck.v(s.getX(),s.getZ())));
        int half=hands.size()/2;
        if((hands.size()&1)!=0&&deck.v(hands.get(half).getX(),hands.get(half).getZ())<0)half++;
        for(int i=0;i<hands.size();i++){
            var p=i<half?NavalGangway.station(-1,half-1-i,half):
                NavalGangway.station(1,i-half,hands.size()-half);
            wall.put(hands.get(i),new Vec3(deck.x(p.u(),p.v()),TOP,deck.z(p.u(),p.v())));
        }
    }
    private double distance(Soldier s,LivingEntity other){
        double d=s.distanceToSqr(other);
        // A swordsman need not admire the archer across open water while
        // another foe is already standing on this deck beside him.
        return onDeck()&&d<12&&(s.archery==null||s.archery.sidearm())&&!through(s,other)?d+12:d;
    }
    private boolean behindMast(Soldier s,LivingEntity foe){
        return duel.mastBetween(s.getX()-x,s.getZ()-z,foe.getX()-x,foe.getZ()-z);
    }
    private double priority(Soldier s,LivingEntity foe,int now,boolean bow){
        double d=distance(s,foe);
        if(!bow||d<=TroopKit.BOW_NEAR*TroopKit.BOW_NEAR)return d;
        int range=TroopKit.bowRange(false);
        if(d>=range*range)return d+1600;
        // Counter a nocked bow on either rail while there is room to draw.
        // Finishing a clear draw and dealing with an immediate threat come first.
        boolean firing=foe.isUsingItem()&&foe.getUseItem().is(Items.BOW)||
            foe instanceof Soldier peer&&peer.archery!=null&&!peer.archery.sidearm()&&peer.archery.releases>0&&
            peer.nextStrike+5>=now;
        boolean shield=foe.isBlocking()&&foe.getLookAngle().dot(s.position().subtract(foe.position()))>0;
        boolean separated=onDeck()&&!s.isPassenger()&&!foe.isPassenger()&&
            deck.u(s.getX(),s.getZ())*deck.u(foe.getX(),foe.getZ())<0;
        double rank=NavalCrew.bowMark(d,firing,shield,separated);
        double cost=s.archery.score(foe,rank,d,now);
        return behindMast(s,foe)?cost+800:cost;
    }
    private LivingEntity opponent(Soldier s,int now,boolean bow){
        LivingEntity best=!s.friendly()&&captain.isAlive()?captain:null;
        double score=best==null?Double.POSITIVE_INFINITY:priority(s,best,now,bow);
        // The gangway joins two hulls, not the escort craft. Sword arms
        // stay on those decks. An archer can return fire across open water.
        for(Soldier foe:crew)if(foe.isAlive()&&!castaways.containsKey(foe)&&foe.friendly()!=s.friendly()&&
            (bow||!onDeck()||seats.get(foe)<CUTTER)){
            double cost=priority(s,foe,now,bow);
            if(cost<score){score=cost;best=foe;}
        }
        return best;
    }
    private boolean through(Soldier s,LivingEntity target){
        double u=deck.u(s.getX(),s.getZ()),v=deck.v(s.getX(),s.getZ());
        double a=deck.u(target.getX(),target.getZ()),b=deck.v(target.getX(),target.getZ());
        return u*a>0||NavalGangway.direct(u,v,a,b);
    }
    /** Choose once at the gunwale. A crowded approach or a covering
     * bowman makes the other passage useful. The moving strike target is
     * still chosen by the normal melee code, and guard orders still hold. */
    private Vec3 crossing(Soldier s,Vec3 goal){
        double u=deck.u(s.getX(),s.getZ()),v=deck.v(s.getX(),s.getZ());
        double a=deck.u(goal.x,goal.z),b=deck.v(goal.x,goal.z);
        Crossing trip=crossings.get(s);
        if(trip!=null&&(trip.start*u< -1.4||trip.start*a>1.2||u*a>0&&abs(u)>=1.3)){
            crossings.remove(s);trip=null;
        }
        // A raider can rethink an approach once when shields come up.
        // He must do it before stepping onto a plank, not halfway across.
        boolean guarded=!s.friendly()&&u>1.45&&blockedLanes!=0;
        if(trip==null||guarded&&!trip.committed){
            if(u*a>0||abs(u-a)<.01)return goal;
            int start=u>0?1:-1;
            int low=guarded&&(blockedLanes&1)!=0?4:0,high=guarded&&(blockedLanes&2)!=0?4:0;
            for(Soldier other:crew){
                if(other==s||!other.isAlive()||seats.get(other)>=CUTTER)continue;
                if(other.friendly()==s.friendly()){
                    Crossing line=crossings.get(other);
                    if(line!=null&&line.start==start){
                        if(line.lane<0)low++;else high++;
                    }
                }else if(other.archery!=null&&!other.archery.sidearm()&&
                    deck.u(other.getX(),other.getZ())*start<0){
                    double cover=deck.v(other.getX(),other.getZ());
                    if(cover< -2)low++;else if(cover>2)high++;
                }
            }
            int lane=NavalGangway.choose(u,v,a,b,low,high,s.file);
            trip=new Crossing(start,lane,guarded);
            crossings.put(s,trip);
        }
        var point=NavalGangway.next(u,v,trip.start,trip.lane,s.file);
        return new Vec3(deck.x(point.u(),point.v()),TOP,deck.z(point.u(),point.v()));
    }
    private Vec3 roundMast(Soldier s,Vec3 dest){
        double dx=dest.x-s.getX(),dz=dest.z-s.getZ(),distance=hypot(dx,dz);
        if(distance<.1)return dest;
        dx/=distance;dz/=distance;
        Vec3 detour=dest;
        double nearest=distance;
        for(Vec3 mast:masts){
            if(mast==null)continue;
            double x=mast.x-s.getX(),z=mast.z-s.getZ(),ahead=x*dx+z*dz,cross=x*dz-z*dx;
            if(ahead<=0||ahead>=nearest||abs(cross)>.78)continue;
            double side=cross>0?-1.05:1.05;
            nearest=ahead;
            detour=mast.add(side*dz,0,-side*dx);
        }
        return detour;
    }
    /** Occupants are the existing tracked combatants. The normal field roster
     * handles their death or survival exactly once, even on an early retreat. */
    private void splash(Soldier s){
        if(castaways.containsKey(s))return;
        var pos=s.position();
        s.stopRiding();s.stopUsingItem();s.getNavigation().stop();
        if(s.archery!=null)s.archery.cancel(s);
        s.moveTo(pos.x,NavalShip.WATER-.24,pos.z,s.getYRot(),0);s.setDeltaMovement(Vec3.ZERO);
        castaways.put(s,duel.now());sound(s,SoundEvents.GENERIC_SPLASH,.9f,.84f);
    }
    private void overboard(Soldier s){
        int now=duel.now();
        splash(s);
        s.fallDistance=0;
        double px=s.getX()-x,pz=s.getZ()-z;
        int boat=duel.phase()==Phase.SAIL&&NavalWatch.recoverable(duel.own,px,pz)?OWN:-1;
        for(int id=CUTTER;boat<0&&id<duel.size();id++)
            if(duel.alongside(id,px,pz)&&ships[id].getPassengers().size()<4)boat=id;
        if(boat>=0){
            aboard(s,ships[boat]);
            seats.put(s,boat);castaways.remove(s);rescued.add(s);
            s.setAirSupply(s.getMaxAirSupply());
            sound(s,SoundEvents.CHAIN_HIT,1.6f,1.24f);
            level.sendParticles(ParticleTypes.SPLASH,s.getX(),TOP,s.getZ(),10,.42,.34,.42,.045);
            return;
        }
        // Tread water beside the wreck. Damage starts after the initial
        // distress window; being in the water never grants a fresh body.
        int age=now-castaways.get(s);
        s.setDeltaMovement(0,max(-.055,min(.095,(NavalShip.WATER-.86-s.getY())*.32+.012)),0);
        s.getLookControl().setLookAt(captain,36,30);
        if(age%32==0){
            s.motion(Motion.SIGNAL);
            level.sendParticles(ParticleTypes.SPLASH,s.getX(),NavalShip.WATER,s.getZ(),10,.36,.18,.36,.08);
        }
        if(age>=72&&(age-72)%38==0)s.hurt(s.damageSources().drown(),4);
    }
    private void watch(){
        int waiting=0,bearing=0,seconds=0;
        double nearest=Double.POSITIVE_INFINITY;
        caulker=mate=null;
        duel.clearLines();
        for(Soldier s:crew)if(s.isAlive()&&s.friendly()){
            Integer since=castaways.get(s);
            if(since!=null){
                waiting++;
                double px=s.getX()-x,pz=s.getZ()-z;
                duel.distress(px,pz);
                double d=NavalWatch.reach(duel.own,px,pz);
                if(d>=nearest)continue;
                nearest=d;
                bearing=(int)round(toDegrees(wrap(atan2(px-duel.own.x(),duel.own.z()-pz)-duel.own.heading())));
                int healthTicks=72+(max(1,(int)ceil(s.getHealth()/4))-1)*38;
                int past=max(0,duel.now()-since);
                int until=past<72?72-past:38-(past-72)%38;
                seconds=(until+healthTicks-72+19)/20;
                continue;
            }
            if(s.getVehicle()!=ships[OWN]||s.hurtTime>0||s.isUsingItem()||s.getHealth()<=1)continue;
            if(caulker==null)caulker=s;else if(mate==null)mate=s;
        }
        ships[OWN].lifeline(waiting,rescued.size(),bearing,waiting==0?0:(int)ceil(nearest),seconds,
            duel.takingLines(CUTTER)||duel.takingLines(CUTTER+1));
        duel.fire.order(ships[OWN].fireOrder());
        duel.watch.inputs(ships[OWN].manual(),captain.getYRot(),captain.getXRot(),caulker==null?0:mate==null?1:2);
    }
    private boolean cutsOff(Soldier s,LivingEntity body,Vec3 at){
        if(body==s||!body.isAlive())return false;
        boolean allied=body==captain||body instanceof Soldier peer&&peer.friendly();
        return body.distanceToSqr(at)<.53||allied!=s.friendly()&&body.distanceToSqr(s)<11.56;
    }
    /** Stop on a new command, somebody walking into the space, a close
     * attack, a hit, or reaching the mark. Never rotate a nocked bow. */
    private boolean movingBow(Soldier s,int now){
        BowStep step=sideSteps.get(s);
        if(step==null||step.target==null)return false;
        Vec3 to=step.target;
        boolean go=now<step.until&&battle.standingOrder(s)==step.order&&!s.isUsingItem()&&
            s.hurtTime<4&&!s.archery.sidearm()&&s.distanceToSqr(to)>.074&&!cutsOff(s,captain,to);
        if(go)for(Soldier man:crew)if(cutsOff(s,man,to)){go=false;break;}
        if(!go){
            step.target=null;
            s.getMoveControl().setWantedPosition(s.getX(),TOP,s.getZ(),0);
            return false;
        }
        s.getMoveControl().setWantedPosition(to.x,TOP,to.z,.92);
        return true;
    }
    private void markBow(LivingEntity actor,boolean friendly){
        var bb=actor.getBoundingBox();
        firingLane.add(friendly,actor.getX()-x,actor.getZ()-z,bb.minY,bb.maxY,actor.getBbWidth()*.5);
    }
    /** Only consider a new lane before raising the bow. Use the unmodified
     * order, even if this soldier is momentarily intercepting a threat. */
    private boolean seekShot(Soldier s,LivingEntity foe,int id,int now,double range){
        if(s.isUsingItem()||s.hurtTime>0||now<s.nextStrike||range<18||!s.getMainHandItem().is(Items.BOW))return false;
        int order=battle.standingOrder(s);
        if(!NavalBow.free(order))return false;
        var step=sideSteps.computeIfAbsent(s,k->new BowStep());
        if(now<step.retry)return false;
        if(step.shots!=s.archery.releases){step.shots=s.archery.releases;step.tries=0;}
        if(step.tries>=2)return false;
        step.retry=now+15;
        firingLane.reset();
        if(captain.isAlive())markBow(captain,s.friendly());
        for(Soldier body:crew)if(body!=s&&body.isAlive())markBow(body,s.friendly()==body.friendly());
        var at=firingLane.choose(duel,id,order,s.file+step.tries,s.getX()-x,s.getZ()-z,s.getEyeY()-.1,
            foe.getX()-x,foe.getZ()-z,foe.getY(.60));
        if(at==null)return false;
        step.tries++;
        step.target=new Vec3(x+at.x(),TOP,z+at.z());
        step.until=now+12;step.retry=now+42;step.order=order;
        return movingBow(s,now);
    }
    /** Keep vanilla archery, shields, weapon timing and impact validation.
     * Pathfinding on water would send the crew swimming. Steer them towards
     * their posts or target directly on the continuous, level boarding deck. */
    boolean guide(Soldier s,int now){
        if(!underway||finish>0){s.getNavigation().stop();return true;}
        int id=seats.get(s);
        if(id>=CUTTER&&sinking[id]>0){overboard(s);return true;}
        if(id==OWN&&duel.watch.progress()>0&&(s==caulker||s==mate)&&duel.phase()==Phase.SAIL){
            if(duel.watch.progress()%20==1)s.motion(Motion.CRAFT);
            return true;
        }
        boolean deck=id<CUTTER&&onDeck();
        if(!deck&&s.getVehicle()!=ships[id])aboard(s,ships[id]);
        // Emergency passengers on the surviving cutter have no watch.
        // No extra gunner, helm vote or free personal bow shot.
        if(id>=CUTTER&&rescued.contains(s))return true;
        if(deck){
            posts(now);
            if(recover(s))return true;
        }
        if(s.impactAt>=0&&now>=s.impactAt)return false; // Battle.impact owns damage, interrupts and credit.
        if(deck&&battle.blades.busy(s,now,false))return true;
        if(deck&&s.archery!=null&&movingBow(s,now))return true;
        if(s.archery!=null&&s.isUsingItem())s.archery.track(s);
        boolean draw=s.archery!=null&&(s.getId()+now)%5==0&&now>30;
        if(!deck&&(s.archery==null?(s.getId()+now)%7!=0:!draw))return true;
        // Do not walk a bowman into the nearest shield between decisions.
        // The opposite rails can be just 3.4 blocks apart. Only advance
        // under a sidearm order, or to finish a contact inside bow range.
        if(!draw&&s.archery!=null&&!s.archery.sidearm())return true;
        boolean bow=draw&&!s.archery.sidearm();
        LivingEntity target=opponent(s,now,bow);
        if(target==null)return true;
        s.getLookControl().setLookAt(target,45,40);
        Vec3 facing=Battle.line(s,target);
        float yaw=(float)toDegrees(atan2(-facing.x,facing.z));
        s.setYRot(yaw);s.setYBodyRot(yaw);
        int order=battle.fieldOrder(s);
        double range=s.distanceToSqr(target);
        if(s.archery!=null&&now>30){
            if(draw){
                if(deck&&bow&&seekShot(s,target,id,now,range))return true;
                int reach=TroopKit.bowRange(false);
                boolean clear=range<reach*reach&&s.hasLineOfSight(target)
                    &&(!bow||range<=TroopKit.BOW_NEAR*TroopKit.BOW_NEAR||!behindMast(s,target));
                boolean fire=s.archery.think(s,target,now,order,clear,false,true,ground,null);
                if(fire)return true;
            }
            if(s.isUsingItem()||!s.archery.sidearm()&&range>TroopKit.BOW_NEAR*TroopKit.BOW_NEAR)return true;
        }
        if(!deck)return true;
        Vec3 post=wall.get(s);
        boolean strike=range<Fencing.squaredReach(false,s.role,false)&&through(s,target)&&s.hasLineOfSight(target);
        if(post!=null){
            double gap=s.distanceToSqr(post);
            if(gap<.16||strike&&range<3.1){
                if(!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
                // Let vanilla raise the actual item. Hold for an incoming
                // cut; a shield break and a flank can still beat this guard.
                if(!strike||s.getTicksUsingItem()<10||target instanceof Soldier other&&other.marked==s)return true;
            }else{
                if(s.isUsingItem()&&s.getUseItem().is(Items.SHIELD))s.stopUsingItem();
                strike=false;
            }
        }
        if(strike){
            if(now>=s.nextStrike)battle.blades.start(s,target,now,false,false);
            return true;
        }
        Vec3 dest=post==null?target.position():post;
        if(post==null&&s.friendly()&&range>9){
            if(order==1)dest=captain.position();
            else if(order==2||order==3)dest=s.station;
            else if(order==5)dest=ships[RAIDER].station(0,s.file%2==1?4:-4);
        }
        if(post==null&&dest.y<TOP-.68&&!swimmers.isEmpty()){
            // Do not follow a swimmer into the sea. Cover the actual ladder.
            var ladder=NavalGangway.ladder(this.deck.u(dest.x,dest.z),this.deck.v(dest.x,dest.z));
            dest=new Vec3(this.deck.x(ladder.deck(),ladder.v()),TOP,this.deck.z(ladder.deck(),ladder.v()));
        }
        Vec3 next=crossing(s,dest);
        if(s.distanceToSqr(next)>(next==dest&&post==null?1.35:.09)&&s.hurtTime<6){
            Vec3 point=roundMast(s,next);
            if(post!=null||next!=dest||point!=next){
                float stride=(float)toDegrees(atan2(s.getX()-point.x,point.z-s.getZ()));
                s.setYRot(stride);s.setYBodyRot(stride);
            }
            s.getMoveControl().setWantedPosition(point.x,TOP,point.z,order==2?.83:1.17);
        }
        return true;
    }
    boolean press(){
        if(duel.phase()==Phase.SAIL)requested=true;
        return !onDeck();
    }
    private void water(){
        if((duel.now()&3)!=0)return;
        for(int i=0;i<duel.size();i++){
            var vessel=ships[i];
            if(vessel==null||vessel.isRemoved()||duel.hull(i).hp()==0)continue;
            if(vessel.speed()>22){
                Vec3 stern=vessel.station(0,i==MERCHANT?-6.9:-9.3);
                level.sendParticles(ParticleTypes.SPLASH,stern.x,NavalShip.WATER,stern.z,6,.86,.04,.86,.04);
                if(vessel==ships[OWN]&&wave<=duel.now()){
                    sound(vessel,SoundEvents.BOAT_PADDLE_WATER,.34f,.72f);
                    wave=duel.now()+23;
                }
            }
            if(vessel.heat()>0){
                Vec3 origin=vessel.station(vessel.brandU(),vessel.brandV()).add(0,vessel.brandY()+.28,0);
                double air=.036+.024*duel.force();
                // Zero-count particles have a specific initial velocity:
                // the helmsman can read the leeward hazard from the smoke.
                level.sendParticles(ParticleTypes.LARGE_SMOKE,origin.x,origin.y,origin.z,0,
                    sin(duel.wind())*air,.064,-cos(duel.wind())*air,1);
                level.sendParticles(ParticleTypes.FLAME,origin.x,origin.y,origin.z,2+vessel.heat()/7,.27,.27,.35,.039);
                if(duel.now()%20==0)sound(vessel,SoundEvents.FIRE_AMBIENT,1.4f,.94f);
            }else if(vessel.health()<vessel.maxHealth()/3){
                Vec3 wound=vessel.station(2,1.2);
                level.sendParticles(ParticleTypes.SMOKE,wound.x,TOP+.36,wound.z,2,.29,.17,.56,.025);
            }
        }
    }
    private void sink(int i,int duration){
        NavalShip vessel=ships[i];
        if(vessel==null||vessel.isRemoved())return;
        vessel.setPos(vessel.getX(),NavalShip.WATER-duration*.145,vessel.getZ());
        vessel.setXRot(min(38,duration*.98f));
        if(duration%2==0)
            level.sendParticles(ParticleTypes.SPLASH,vessel.getX(),NavalShip.WATER,vessel.getZ(),14,2.7,.15,2.7,.32);
        if(duration>64)vessel.discard();
    }
    private boolean adrift(Soldier s){
        int id=seats.getOrDefault(s,-1);
        return s.friendly()&&s.rosterId>0&&s.isAlive()&&(id==OWN||id>=CUTTER&&id<duel.size())&&duel.hull(id).hp()==0;
    }
    /** Decide every rescue before committing the ledger. Taking a line is
     * the last gameplay event. Reeling it in is only the visible aftermath. */
    private void abandon(){
        lines=new ArrayList<>(4);
        var water=crew.stream().filter(this::adrift).toList();
        patients=water.size();
        int[] free=new int[duel.escorts()];
        for(int i=0;i<free.length;i++){
            int id=CUTTER+i;
            var tender=ships[id];
            if(tender==null||tender.isRemoved()||duel.hull(id).hp()==0)continue;
            for(Entity e:tender.getPassengers())if(e instanceof Soldier s&&s.isAlive()&&!rescued.contains(s)&&s.friendly()){
                free[i]=4-tender.getPassengers().size();break;
            }
        }
        double[] posX=new double[water.size()],posZ=new double[water.size()];
        for(int i=0;i<water.size();i++){
            var man=water.get(i);
            posX[i]=man.getX()-x;posZ[i]=man.getZ()-z;
        }
        var targets=duel.lifelines(posX,posZ,free);
        int[] end=new int[free.length];
        for(int i=0;i<water.size();i++){
            var man=water.get(i);
            int id=targets[i];
            splash(man);
            if(id<0){man.motion(Motion.SIGNAL);continue;}
            int rope=end[id-CUTTER]++;
            var ship=ships[id];
            var hull=duel.hull(id);
            double u=max(-1.99,min(1.99,hull.cross(posX[i],posZ[i])));
            double v=max(-4.7,min(4.7,hull.along(posX[i],posZ[i])));
            Vec3 rail=ship.station(u,v);
            ship.rescueLine(rope,man.getId());
            lines.add(new Line(man,id,rope,man.getX(),man.getZ(),rail.x,rail.z));
            seats.put(man,id);
            patients--;
            sound(ship,SoundEvents.FISHING_BOBBER_THROW,1.5f,.77f);
        }
    }
    private void tow(Line line){
        var s=line.man;
        if(!s.isAlive())return;
        var ship=ships[line.tender];
        if(finish==HAUL_IN){
            ship.rescueLine(line.rope,0);
            aboard(s,ship);castaways.remove(s);
            sound(ship,SoundEvents.CHAIN_HIT,1.1f,1.02f);
            level.sendParticles(ParticleTypes.SPLASH,s.getX(),TOP,s.getZ(),12,.42,.34,.42,.045);
        }else{
            double f=max(0,(finish-4d)/(HAUL_IN-4));
            s.setPos(line.x+(line.toX-line.x)*f,NavalShip.WATER-.86+max(0,f-.86)*10,line.z+(line.toZ-line.z)*f);
            s.setDeltaMovement(Vec3.ZERO);
            s.fallDistance=0;
            if(finish%3==0)level.sendParticles(ParticleTypes.SPLASH,s.getX(),NavalShip.WATER,s.getZ(),4,.18,.09,.18,.034);
        }
    }
    boolean resolved(){return finish>0;}
    /** Deliberately independent of Campaign and FieldMission. A logout can
     * discard all these props at any point with no effect on the result. */
    boolean aftermath(){
        if(!resolved())return true;
        if(++refresh%10==0)tickets();
        if(duel.foe.hp()==0)sink(RAIDER,finish);
        if(duel.own.hp()==0){
            sink(OWN,finish);
            if(finish==8&&captain.getVehicle()==ships[OWN]){
                Vec3 p=captain.position();
                captain.stopRiding();
                captain.connection.teleport(p.x,NavalShip.WATER-.65,p.z,captain.getYRot(),captain.getXRot());
                captain.fallDistance=0;
            }
            if(finish<=HAUL_IN)for(var line:lines)tow(line);
            for(Soldier man:castaways.keySet())if(man.isAlive()&&adrift(man)){
                man.setDeltaMovement(0,max(-.055,min(.095,(NavalShip.WATER-.86-man.getY())*.32+.012)),0);
                man.fallDistance=0;
            }
        }
        return ++finish>=(lines!=null&&!lines.isEmpty()?HAUL_IN+16:28);
    }
    void step(int enemies){
        if(++refresh%10==0)tickets();
        if(onDeck())recover(captain);
        else if(captain.getVehicle()!=ships[OWN])aboard(captain,ships[OWN]);
        // Initial spawn packets can straddle a dimension change. Reaffirm
        // the real seats once their occupants have started tracking, before
        // the launch clock expires. Do not dismount or board anyone again.
        if(!manifestSent&&refresh>=16&&refresh<=140&&duel.phase()==Phase.SAIL&&captain.getVehicle()==ships[OWN]
            &&crew.stream().allMatch(t->!t.isAlive()||battle.tracked(t))){
            for(NavalShip vessel:ships)if(vessel!=null&&vessel.isVehicle()&&!vessel.isRemoved())
                captain.connection.send(new ClientboundSetPassengersPacket(vessel));
            manifestSent=true;
        }
        // Allow the client to load the three ships after the dimension switch.
        // The first helm or weapon input starts both sides immediately.
        if(!underway){
            if(!requested&&!ships[OWN].manual()&&abs(captain.xxa)+abs(captain.zza)<.01&&++warmup<=100)return;
            underway=true;
        }
        if(duel.phase()==Phase.SAIL)for(int id=CUTTER;id<duel.size();id++){
            int hands=0,order=0;
            gunners[id]=null;
            for(Soldier s:crew)if(s.isAlive()&&seats.get(s)==id&&s.getVehicle()==ships[id]&&!rescued.contains(s)){
                if(hands++==0){
                    order=battle.fieldOrder(s);
                    gunners[id]=s;
                }
            }
            duel.order(id-CUTTER,hands,order);
        }
        watch();
        int previous=duel.hooks.left();
        duel.step(-captain.xxa,captain.zza,requested,enemies);requested=false;
        int mates=0;
        if(duel.hooks.missed()||duel.phase()==Phase.HAUL&&duel.grapple()==0)
            for(Soldier s:crew)if(s.friendly()&&s.isAlive()&&s.getVehicle()==ships[OWN]&&s.comrade()>=0)
                mates|=1<<s.comrade();
        ships[OWN].voice(voices.step(campaign,duel,previous,mates));
        if(duel.hooks.left()==NavalHooks.WINDOW)sound(ships[RAIDER],SoundEvents.CHAIN_PLACE,2.7f,.69f);
        if(duel.hooks.left()==NavalHooks.FLIGHT)sound(ships[RAIDER],SoundEvents.FISHING_BOBBER_THROW,2.4f,.74f);
        if(duel.hooks.missed()){
            sound(ships[RAIDER],SoundEvents.CHAIN_BREAK,1.9f,.76f);
            level.sendParticles(ParticleTypes.SPLASH,x+duel.hooks.x(),NavalShip.WATER,z+duel.hooks.z(),18,.42,.31,.42,.077);
        }
        for(int i=0;i<duel.size();i++)if(ships[i]!=null&&!ships[i].isRemoved()&&sinking[i]==0){
            NavalShip hull=ships[i];
            if(hull.heat()>0&&!duel.fire.burning(i)&&duel.hull(i).hp()>0){
                Vec3 p=hull.station(hull.brandU(),hull.brandV()).add(0,hull.brandY()+.28,0);
                level.sendParticles(ParticleTypes.CLOUD,p.x,p.y,p.z,13,.54,.4,.52,.027);
                sound(hull,SoundEvents.FIRE_EXTINGUISH,1.7f,.86f);
            }
            hull.place(duel,x,z,false);
        }
        for(Signal e:duel.events())switch(e.kind()){
            case LOOSE->launch(e.shot());
            case DEFLECT,INTERPOSE->shieldBolt(e);
            case HIT,MISS->impact(e);
            case HOOK->sound(captain,SoundEvents.CHAIN_PLACE,1.2f,.61f);
            case LOCK->lock();
            case PATCH->{
                sound(captain,SoundEvents.WOOD_PLACE,1.55f,.72f);
                sound(captain,SoundEvents.ANVIL_USE,.34f,1.46f);
                Vec3 p=ships[OWN].station(2,1.2);
                level.sendParticles(ParticleTypes.POOF,p.x,p.y,p.z,7,.28,.24,.28,.02);
            }
            case WRECK->{
                sound(ships[e.ship()],SoundEvents.WOOD_BREAK,2.8f,.52f);
                if(e.ship()>=MERCHANT)sinking[e.ship()]=duel.now();
            }
        }
        for(int i=MERCHANT;i<duel.size();i++)if(sinking[i]>0)sink(i,duel.now()-sinking[i]);
        if(onDeck()&&duel.now()==ashore){
            release(captain);
            for(Soldier s:crew)if(s.isAlive()&&seats.get(s)<CUTTER)release(s);
        }
        water();missiles();
        if(duel.ended()){
            finish=1;
            // No arrows arriving after the verdict may alter the manifest.
            for(Soldier s:crew)if(s.isAlive()){
                s.setInvulnerable(true);s.getNavigation().stop();s.stopUsingItem();
                if(s.archery!=null)s.archery.cancel(s);
                s.setNoAi(true);
            }
            for(var bolt:shots.values())bolt.body().discard();
            shots.clear();
            if(duel.own.hp()==0)abandon();
            if(duel.phase()==Phase.WON)sound(captain,SoundEvents.SHIELD_BREAK,.75f,.8f);
        }
    }
    int left(){return duel.left();}
    int outcome(){return duel.phase()==Phase.WON?FieldMission.SUCCESS:FieldMission.FAILURE;}
    int hull(){return duel.own.hp();}
    int merchant(){return duel.merchant.hp();}
    boolean boarded(){return duel.boarded();}
    /** Test the actual hull under each sailor, including the tick it goes
     * under. A person taken off one cutter can be wrecked again on another. */
    int[] stranded(){
        return crew.stream().filter(this::adrift).mapToInt(s->s.rosterId).toArray();
    }
    void account(int ticket){duel.account(campaign,ticket);}
    private enum Cue { FINISH, DECK, HAUL, HOOKS, URGENT, CLOSE, CLEAR, EDGE, HELM }
    private Cue cue(){
        if(finish>0)return Cue.FINISH;
        if(onDeck())return Cue.DECK;
        if(duel.phase()!=Phase.SAIL)return Cue.HAUL;
        if(duel.hooks.left()>0)return Cue.HOOKS;
        if(duel.left()<=20)return Cue.URGENT;
        if(duel.close())return Cue.CLOSE;
        if(duel.clear())return Cue.CLEAR;
        if(hypot(duel.own.x(),duel.own.z())>48)return Cue.EDGE;
        return Cue.HELM;
    }
    int gauge(){return cue()==Cue.HELM?NavalWatch.HELM_KEYS:-1;}
    String hint(){
        Cue cue=cue();
        if(cue==Cue.FINISH)return outcome()==FieldMission.SUCCESS?(duel.foe.hp()<=0?"敌船沉没":"海寇已清剿"):
            duel.own.hp()<=0?"旗舰沉没"+(!lines.isEmpty()?"，僚舰接救 "+lines.size()+" 人":"")+
                (patients>0?"，落水收治 "+patients+" 人":"，返港修船"):duel.left()==0?"海战超时，撤退":"海战失利";
        if(cue==Cue.DECK){
            if(ships[OWN].climb()>0)return "游近绳梯，超时救起损失 3 点生命";
            if(duel.left()<=20)return "尽快清剿敌军，超时撤退";
            if(wallMask!=0)return "盾墙 "+Integer.bitCount(wallMask)+" 人守两端跳板，冲锋过板";
            if(duel.now()-ashore<100)return (ships[OWN].joined()>0?"右舷":"左舷")+"两端搭板，避开舷间水面";
            return "过跳板清剿海寇，落水后 3 秒内贴近绳梯";
        }
        if(cue==Cue.HAUL)return "收绳并舷，等跳板放稳再登船";
        if(cue==Cue.HOOKS)return duel.close()?"敌船抢舷，转舵避钩或按 R 先接舷":"敌船抢舷，转舵避钩";
        if(cue==Cue.URGENT)return "尽快击沉敌船，超时撤退";
        if(cue==Cue.CLOSE)return "按 R 抛钩接舷，并舷后可离舵作战";
        if(cue==Cue.CLEAR)return "已拉开距离，可撤回保货，不计胜利";
        if(cue==Cue.EDGE)return "接近战区边沿，朝内转舵";
        return "W/S 张帆收帆，A/D 转舵，R 射弩或接舷";
    }
    void cleanup(){
        for(var p:held)level.getChunkSource().removeRegionTicket(WATCH,p,2,captain.getId());
        held.clear();needed.clear();
        for(var e:objects)if(!e.isRemoved())e.discard();
        java.util.Arrays.fill(gunners,null);
        lines=null;
        objects.clear();shots.clear();seats.clear();castaways.clear();rescued.clear();crossings.clear();swimmers.clear();sideSteps.clear();wall.clear();deck=null;caulker=mate=null;
    }
}

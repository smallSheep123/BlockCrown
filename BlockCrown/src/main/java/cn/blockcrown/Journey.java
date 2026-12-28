package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Blockade;
import cn.blockcrown.sim.Raid;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.LocalTrade;
import cn.blockcrown.sim.Courtesy;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.HarbourPlan;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Visage;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** The camera can visit another travelling company without moving the player's army there. */
final class Journey {
    private Charter charter;
    private CrownSeat seat;
    private static final int PERIOD=144; // Six campaign minutes at a walking pace in full-scale scenery.
    private final Battle session;
    private final FieldGround ground;
    private final Campaign c;
    private final ServerPlayer player;
    private final Waymarks waymarks;
    private final GateWorks gateWorks;
    private final TownPassage passage;
    private final HouseholdVisitors household;
    final boolean survey;
    final int focus;
    private final Map<Integer,Group> bands=new HashMap<>();
    private int speakerId,speakingUntil;
    // A single use may send both hand packets. This covers only the
    // informational fallback, never a choice, an encounter or a sale.
    record Report(int actor,int tick,boolean crouching,String text){
        boolean echoes(Report previous){
            return previous!=null&&previous.actor==actor&&previous.crouching==crouching&&
                    tick>=previous.tick&&tick-previous.tick<2&&text.equals(previous.text);
        }
    }
    private Report lastReport;
    private final Map<UUID,Integer> trades=new HashMap<>();
    private final List<Soldier> locals=new ArrayList<>(),retinue=new ArrayList<>();
    private final Map<ComradeLook.Slot,Soldier> escort=new LinkedHashMap<>();
    private int settlement=-1,age,localHintUntil;
    private final Map<Long,Soldier> stations=new HashMap<>();
    private final List<Round> rounds=new ArrayList<>();
    private record Round(Soldier walker,Vec3 there,int period) {}
    private StreetLife streets;
    private final Map<Integer,Soldier> travellers=new HashMap<>();
    private int danger=-1;
    private boolean alarm;
    private boolean changed,camped;
    private Vec3 good,trailOrigin;
    private double aheadX,aheadZ=1;
    private final class Group {
        final List<Soldier> men=new ArrayList<>();
        final Campaign.Party source;
        final int faction,leader;
        RaidCamp bivouac;
        private Vec3[] stools;
        private int furnished;
        boolean pitched,checked;
        double x,z;
        Group(Campaign.Party p,double x,double z){
            source=p;faction=p.faction;leader=p.hero;this.x=x;this.z=z;
        }
        boolean matches(Campaign.Party p){return source==p&&faction==p.faction&&leader==p.hero;}
        void rest(int x,int z){
            if(!checked){
                // Wait until the actual pads are visible. The anchor is often
                // a chunk corner and this preview must not generate distant land.
                for(int i=(x-9)>>4;i<=(x+9)>>4;i++)for(int j=(z-9)>>4;j<=(z+9)>>4;j++)
                    if(!ground.level.hasChunk(i,j))return;
                checked=true;
                var scene=new RaidCamp(ground,x,z,List.of(),true);
                if(scene.install()){bivouac=scene;stools=new Vec3[7];}
                else scene.clear();
            }
            if(bivouac!=null)bivouac.smoke(age);
        }
        Vec3 seat(int index){
            if(bivouac==null||index<=0||index>=stools.length)return null;
            if(index>furnished){stools[index]=bivouac.seat(index-1);furnished=index;}
            return stools[index];
        }
        boolean commander(Entity actor,Campaign.Party p){
            return !men.isEmpty()&&men.get(0)==actor&&p.count>0&&p.kind==Dominion.NOBLE&&
                p.hero>=0&&p.hero<Dominion.LORDS.length&&actor instanceof Soldier s&&
                s.captain()&&s.occupation()==5&&s.face()==8+p.hero;
        }
        void remove(){
            men.forEach(this::release);men.clear();
            if(bivouac!=null){bivouac.clear();bivouac=null;}
        }
        void release(Soldier s){session.retireMount(s.getVehicle());s.discard();}
    }
    Journey(Battle session,FieldGround ground,ServerPlayer player,Campaign c,boolean survey,int focus){
        this.session=session;this.ground=ground;this.player=player;this.c=c;this.survey=survey;this.focus=focus;
        waymarks=new Waymarks(ground,c,player,this::person);
        gateWorks=new GateWorks(ground);
        passage=survey?null:new TownPassage(c,ground,player);
        household=new HouseholdVisitors(ground,c,player,survey,locals,retinue);
    }
    Vec3 entry(int x,int z){
        if(passage!=null)return passage.entry(x,z);
        if(focus>=0&&focus<c.parties.size()){
            var camp=Blockade.post(c,c.parties.get(focus));
            if(camp!=null)return ground.required(camp.x(),camp.z()-6);
        }
        return ground.required(x,z);
    }
    void start() {
        good=trailOrigin=player.position();
        if(!survey){
            camped=c.beginWalk(player.getBlockX(),player.getBlockZ());
            if(camped)player.displayClientMessage(Component.literal("随军驻营时步行不离队。回图按空格继续。"),true);
            BlockPos approach=waymarks.approach();
            if(approach!=null){aheadX=approach.getX();aheadZ=approach.getZ();}
            boolean wedding=c.household.feast()>0&&c.household.ceremony(c,c.here);
            if(wedding){aheadX=0;aheadZ=-1;}
            muster();
            int px=approach==null?3:approach.getZ()*4,pz=approach==null?-1:-approach.getX()*5;
            if(wedding){px=5;pz=5;}
            Vec3 p=ground.nearest(player.getBlockX()+px,player.getBlockZ()+pz,4,false);
            if(p!=null)p=ground.mountSpace(p,4,false);
            if(p!=null)session.steed(p,true);
        }
        entourage();
        residents();
        if(!survey)household.feast.face();
        update();
        report();
    }
    /** The march can cross a recovery or desertion date. Keep every unaffected
     * actor and mount in place, even when someone ahead of them returns. */
    private void muster(){
        var seats=ComradeLook.retinue(c);
        for(var it=escort.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            Soldier man=entry.getValue();
            if(man.isAlive()&&seats.contains(entry.getKey()))continue;
            session.retireMount(man.getVehicle());
            retinue.remove(man);it.remove();man.discard();
        }
        int x=player.getBlockX(),z=player.getBlockZ(),n=0;
        for(var seat:seats){
            int i=n++;
            var current=escort.get(seat);
            if(current!=null){
                // Keep the same actor, horse and animation. A recovered
                // captain can end a deputy's commission at daybreak.
                current.file=i;current.roster(c,seat);current.livery(c.gear.color);
                continue;
            }
            int dx=wing(i,seat.role()==3),back=depth(i);
            Vec3 p=ground.nearest((int)Math.floor(player.getX()+dx*aheadZ-back*aheadX),
                (int)Math.floor(player.getZ()-dx*aheadX-back*aheadZ),4,false);
            if(p==null)p=ground.nearest(x-dx,z+back,5,false);
            if(p==null)continue;
            Soldier man=person(p,"",seat.role(),c.gear.color,0,false,seat);
            man.file=i;
            if(seat.role()==3)mount(man,p,null,seat.number());
            escort.put(seat,man);retinue.add(man);
        }
    }
    private static int wing(int file,boolean riding){return (file%2==0?1:-1)*(riding?3:2);}
    private static int depth(int file){return 4+3*(file/2);}
    // Follow the direction of travel, not the crosshair. Looking back to
    // address someone must not send the whole escort running around the player.
    private void heading(){
        double x=player.getX()-trailOrigin.x,z=player.getZ()-trailOrigin.z;
        if(x*x+z*z<4)return;
        double length=Math.hypot(x,z);
        aheadX=x/length;aheadZ=z/length;trailOrigin=player.position();
    }
    private void follow(Soldier man){
        var mover=man.getVehicle() instanceof Horse horse?horse:man;
        boolean mounted=mover!=man;
        if(age<man.repath&&!alarm&&mover.distanceToSqr(player)<36){
            mover.getNavigation().stop();
            if(!mounted)StreetLife.face(man,player.getX(),player.getZ());
            man.getLookControl().setLookAt(player,45,30);
            return;
        }
        man.repath=0;
        int file=man.file,left=wing(file,mounted),back=depth(file);
        double x=player.getX()+left*aheadZ-back*aheadX,z=player.getZ()-left*aheadX-back*aheadZ;
        Vec3 guard=household.feast.guard(file);
        if(guard!=null){x=guard.x;z=guard.z;}
        double dx=mover.getX()-x,dz=mover.getZ()-z;
        boolean far=mover.distanceToSqr(player)>24*24;
        if(!far){
            if(dx*dx+dz*dz<2.25){mover.getNavigation().stop();return;}
            if((age/5+file)%3!=0||dx*dx+dz*dz<6.25||mover.isNoAi())return;
        }
        Vec3 pos=ground.nearest((int)Math.floor(x),(int)Math.floor(z),3,true);
        if(pos!=null&&mounted)pos=ground.mountSpace(pos,2,true);
        if(pos==null)return;
        if(far){
            if(!mounted||passable(pos)){
                mover.getNavigation().stop();
                mover.moveTo(pos.x,pos.y,pos.z,player.getYRot(),0);
                if(mounted)mover.positionRider(man);
            }
        }else mover.getNavigation().moveTo(pos.x,pos.y,pos.z,1.21);
    }
    private boolean passable(Vec3 at){
        var box=new net.minecraft.world.phys.AABB(at.x-.73,at.y,at.z-.73,at.x+.73,at.y+3.24,at.z+.73);
        return ground.level.noCollision(null,box);
    }
    private void mount(Soldier s,Vec3 pos,Campaign.Party company,int seat){
        pos=ground.mountSpace(pos,3,true);
        if(pos==null)return;
        s.moveTo(pos.x,pos.y,pos.z,s.getYRot(),0);
        boolean projection=company!=null;
        Horse h=session.steed(pos,false,company,seat);
        h.setInvulnerable(true);h.setNoAi(projection);h.setNoGravity(projection);
        h.setYBodyRot(s.getYRot());h.setYRot(s.getYRot());
        session.saddle(s,h);
    }
    private Soldier person(Vec3 pos,String name,int role,int side,int job,boolean captain){
        return person(pos,name,role,side,job,captain,null);
    }
    private Soldier person(Vec3 pos,String name,int role,int side,int job,boolean captain,ComradeLook.Slot seat){
        Soldier s=BlockCrown.SOLDIER.get().create(ground.level);
        s.moveTo(pos.x,pos.y,pos.z,180,0);
        s.setYHeadRot(180);s.setYBodyRot(180);
        s.setNoAi(true);s.setInvulnerable(true);s.setNoGravity(true);
        s.friendly(side>=0);s.occupation(job);s.uniform(role,side,captain);
        if(!name.isBlank()){
            s.setCustomName(Component.literal(name));
            s.setCustomNameVisible(true);
        }
        Item item=switch(job){
            case 2 -> Items.EMERALD;
            case 3 -> Items.PAPER;
            case 4 -> Items.BREAD;
            default -> role==3?Armoury.LANCE.get():role==2?Items.BOW:role==0?Items.WOODEN_SWORD:Items.IRON_SWORD;
        };
        s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));
        if(seat!=null){
            s.setNoAi(false);s.setNoGravity(false);s.friendly(true);
            s.roster(c,seat);
            if(role==0&&s.equipped())s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STONE_SWORD));
        }
        if(role==1&&job!=2&&job!=3||role==0&&seat!=null)s.setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(side));
        ground.level.addFreshEntity(s);
        return s;
    }
    private void guide(int dx,int dz,String name,int job) {
        Campaign.Site site=c.sites.get(settlement);
        long key=((long)dx<<32)^(dz&0xffffffffL);
        int x=Terrain.blockX(site.x)+dx,z=Terrain.blockZ(site.y)+dz;
        if(stations.containsKey(key)||player.distanceToSqr(x,player.getY(),z)>78*78)return;
        Vec3 where=ground.nearest(x,z,3,true);
        if(where==null||player.distanceToSqr(where)<1.6)return;
        int appearance=switch(job){case 6->1;case 7->2;default->job;};
        Soldier s=person(where,name,appearance==1?1:0,site.faction,appearance,appearance==1||appearance==5);
        // The armourer wears the vendor's pack. Keep the service independent of
        // that outfit, and put the goods or register in the attendant's hand.
        if(job==7)s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        if(job==5)s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.WRITABLE_BOOK));
        s.identity(Math.floorMod(settlement*17+dx*5+dz*7+job,8));
        s.visage(Visage.local(c.seed,settlement,job+2,dx*65536+dz,appearance==1||appearance==5));
        stations.put(key,s);locals.add(s);trades.put(s.getUUID(),job);
    }
    private void listen(){
        danger=Civic.threat(c,settlement);
        boolean now=danger>=0||c.domain.siege==settlement;
        if(now&&!alarm){
            player.displayClientMessage(Component.literal("§6警钟响起，守卫收拢，居民回屋避险"),true);
            for(var watch:rounds)if(watch.walker.isAlive()){
                watch.walker.getNavigation().stop();watch.walker.motion(Motion.SIGNAL);
                watch.walker.repath=age;watch.walker.lastAt=null;
            }
        }
        alarm=now;
    }
    private void routine(){
        if(streets==null)return;
        if(age%20==1)listen();
        streets.tick(age,danger,alarm);
    }
    private String capacity(int id){
        return c.stories.retained(id)?c.stories.status(c,id):Stories.role(c,Stories.key(false,id));
    }
    private Soldier traveller(Vec3 at,int id){
        var person=Roadfolk.ALL[id];
        String role=capacity(id);
        Soldier s=person(at,"§e"+person.name()+"§7（"+Roadfolk.occupation(c,id)+"）§6"+role,0,id,6,false);
        s.identity(24+id);
        Item item=Portraits.keepsake(id);
        s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));return s;
    }
    private int travellerId(Soldier person){
        int id=person.face()-24;
        if(person.occupation()!=6||id<0||id>=Roadfolk.ALL.length)return -1;
        // A town service number may share an outfit with another job. Only
        // actors created for a Roadfolk entry may speak for that relationship.
        return (travellers.get(id)==person||stations.get(Long.MIN_VALUE+id)==person)?id:-1;
    }
    /** Behind each shoulder, then along the outer flanks. Keep the middle lane clear
     * for a temporary petitioner and the rows behind it for the military escort. */
    private int companySlot(int id){
        if(c.tales.active==id)return 4;
        if(c.tales.companion==id)return 0;
        return 1+Integer.bitCount(c.tales.riders&((1<<id)-1));
    }
    private Vec3 companyPlace(int slot,Soldier self){
        int wing=switch(slot){case 0->-2;case 1->2;case 2->-4;case 3->4;default->0;};
        double back=slot==4?3.4:slot<2?1.5:0.3;
        int x=(int)Math.floor(player.getX()+wing*aheadZ-back*aheadX);
        int z=(int)Math.floor(player.getZ()-wing*aheadX-back*aheadZ);
        // The four wing positions can fall under both canopies of a market.
        // A nearest-block lookup returns the same occupied spot for several
        // probes, so test each candidate exactly once, from near to far.
        for(int ring=0;ring<=5;ring++){
            Vec3 choice=null;
            double best=Double.POSITIVE_INFINITY;
            for(int i=-ring;i<=ring;i++)for(int j=-ring;j<=ring;j++){
                if(Math.max(Math.abs(i),Math.abs(j))!=ring)continue;
                Vec3 a=ground.exact(x+i,z+j,true);
                if(a==null||Math.abs(a.y-player.getY())>2.6||!vacant(a,self))continue;
                double score=i*i+j*j+Math.abs(a.y-player.getY())*3+.06*player.distanceToSqr(a);
                if(score<best){choice=a;best=score;}
            }
            if(choice!=null)return choice;
        }
        return null;
    }
    private boolean vacant(Vec3 at,Soldier self){
        // exact() already tests the column above the road. These actors
        // are pedestrians, so they fit under awnings too low for a horse.
        if(player.distanceToSqr(at)<1.9)return false;
        for(var s:retinue)if(s!=self&&s.isAlive()&&s.distanceToSqr(at)<1.8)return false;
        for(var s:locals)if(s.isAlive()&&s.distanceToSqr(at)<1.35)return false;
        var space=new net.minecraft.world.phys.AABB(at.x-.53,at.y,at.z-.53,at.x+.53,at.y+1.9,at.z+.53);
        return player.level().getEntities(self,space,e->e instanceof net.minecraft.world.entity.LivingEntity&&e.isAlive()).isEmpty();
    }
    private void entourage(){
        for(int id=0;id<Roadfolk.ALL.length;id++){
            var current=travellers.get(id);
            boolean present=c.tales.travelling(id)&&!c.stories.vanished(id);
            if(current!=null&&(!present||!current.isAlive())){
                travellers.remove(id);retinue.remove(current);current.discard();
            }
            if(survey||!present||travellers.containsKey(id))continue;
            Vec3 at=companyPlace(companySlot(id),null);
            if(at==null)continue;
            Soldier s=traveller(at,id);s.setNoAi(false);s.setNoGravity(false);
            retinue.add(s);travellers.put(id,s);
        }
    }
    private void contacts(){
        int slot=0;
        var site=Realm.PLACES[settlement];
        for(int id=0;id<Roadfolk.ALL.length;id++){
            long key=Long.MIN_VALUE+id;
            if(c.stories.vanished(id)||c.tales.travelling(id)||c.tales.where(id)!=settlement){
                Soldier gone=stations.remove(key);
                if(gone!=null){locals.remove(gone);gone.discard();}
                continue;
            }
            int dx=slot%2==0?3:-3,dz=4+3*(slot/2);slot++;
            BlockPos post=waymarks.address(id);
            if(post!=null){dx=post.getX();dz=post.getZ();}
            if(stations.containsKey(key)||player.distanceToSqr(site.bx()+dx,player.getY(),site.bz()+dz)>78*78)continue;
            Vec3 at=ground.nearest(site.bx()+dx,site.bz()+dz,3,true);
            if(at!=null&&player.distanceToSqr(at)>=1.6){
                Soldier s=traveller(at,id);waymarks.garment(s,id);
                stations.put(key,s);locals.add(s);
            }
        }
        household.refresh(settlement,alarm);
    }
    private void round(Soldier s,Vec3 target,int period){
        s.station=s.position();s.setNoAi(false);s.setNoGravity(false);
        s.stage=1;
        rounds.add(new Round(s,target,period));
    }
    private Vec3 parapet(int x,int z){
        if(!ground.level.hasChunk(x>>4,z>>4))return null;
        int y=ground.atlas.column(x,z).floor()+Citadel.WALK+1;
        var pos=new BlockPos(x,y,z);
        if(!ground.level.getBlockState(pos).isAir())pos=pos.above();
        return ground.level.getBlockState(pos.below()).isAir()||!ground.level.getBlockState(pos).isAir()||
            !ground.level.getBlockState(pos.above()).isAir()?null:Vec3.atBottomCenterOf(pos);
    }
    private void wallPatrol(int dir,int flank){
        var place=Realm.PLACES[settlement];
        int z=place.bz()+flank*Realm.WALL,x=place.bx()+dir*20;
        long key=Long.MIN_VALUE/2+(flank+1)*2+dir;
        if(stations.containsKey(key)||player.distanceToSqr(x,player.getY(),z)>84*84)return;
        Vec3 from=parapet(x,z),to=parapet(place.bx()+dir*44,z);
        if(from==null||to==null||player.distanceToSqr(from)<1.6)return;
        Soldier s=person(from,"",dir<0?2:1,c.sites.get(settlement).faction,0,false);
        s.identity(Math.floorMod(settlement+dir+flank*2,8));
        s.visage(Visage.local(c.seed,settlement,10,dir+flank*2,true));
        s.setCustomName(Component.literal("§7"+place.name()+" "+(dir<0?"城头弓手":"巡墙卫兵")));
        if(alarm)s.motion(Motion.SIGNAL);
        stations.put(key,s);locals.add(s);trades.put(s.getUUID(),6);
        round(s,to,184);
    }
    private void pace(){
        for(int i=0;i<rounds.size();i++){
            Round watch=rounds.get(i);
            Soldier s=watch.walker;
            // The far end of a wall walk can leave the viewer's update radius. Its
            // return leg must still run while the near end is in view.
            if(!s.isAlive()||age<s.repath||(age+i*2)%9!=0||
                s.distanceToSqr(player)>82*82&&player.distanceToSqr(s.station)>76*76)continue;
            if(alarm){
                if(danger>=0&&danger<c.parties.size()){
                    var foe=c.parties.get(danger);
                    StreetLife.face(s,Terrain.blockX(foe.x),Terrain.blockZ(foe.y));
                }
                continue;
            }
            var nav=s.getNavigation();
            Vec3 next=s.stage==1?watch.there:s.station;
            if(s.distanceToSqr(next)<2.25){
                nav.stop();s.stage=1-s.stage;s.lastAt=null;
                s.repath=age+watch.period/4+i*5;
                StreetLife.face(s,s.getX(),s.getZ()+Integer.signum(s.getBlockZ()-Realm.PLACES[settlement].bz()));
                continue;
            }
            s.repath=age+watch.period/4;
            if(!nav.isDone()&&s.lastAt!=null&&s.distanceToSqr(s.lastAt)>.36){
                s.lastAt=s.position();continue;
            }
            BlockPos tile=BlockPos.containing(next);
            if(!ground.level.hasChunk(tile.getX()>>4,tile.getZ()>>4))continue;
            nav.stop();
            s.lastAt=s.position();
            if(!nav.moveTo(next.x,next.y,next.z,.76)){s.stage=1-s.stage;s.lastAt=null;}
        }
    }
    private void residents() {
        int bx=player.getBlockX(),bz=player.getBlockZ();
        int next=ground.atlas.place(bx,bz);
        if(next>=0){
            var p=Realm.PLACES[next];
            if(Math.hypot(p.bx()-bx,p.bz()-bz)>p.radius()+19&&
                !(next==HarbourPlan.SITE&&HarbourPlan.district(bx-p.bx(),bz-p.bz())))next=-1;
        }
        if(next==settlement&&age%20!=0)return;
        if(next!=settlement){
            locals.forEach(Entity::discard);locals.clear();trades.clear();stations.clear();rounds.clear();
            if(streets!=null)streets.remove();
            alarm=false;danger=-1;
            settlement=next;
            localHintUntil=age+220;
            if(next>=0)listen();
            streets=next<0?null:new StreetLife(ground,c,player,next,survey,alarm);
            charter=next<0?null:new Charter(ground,c.sites.get(next),next);
            seat=next<0?null:new CrownSeat(ground,next);
        }else if(next>=0&&!charter.owns(c.sites.get(next).faction)){
            // Time still runs when the player is on foot. Change just the
            // charter and the existing military or official uniforms, leaving
            // visitors, residents, travellers and their paths alone.
            var site=c.sites.get(next);
            streets.handover(site.faction);
            for(Soldier actor:stations.values())if(actor.isAlive()&&trades.containsKey(actor.getUUID()))
                actor.livery(site.faction);
            charter=new Charter(ground,site,next);
            listen();
            report();
        }
        waymarks.refresh(next,age);
        gateWorks.refresh(c,next,player);
        if(passage!=null)passage.refresh(next);
        if(next<0){household.refresh(next);return;}
        seat.refresh(c);
        stations.values().removeIf(s->!s.isAlive());
        locals.removeIf(s->{if(s.isAlive())return false;trades.remove(s.getUUID());return true;});
        rounds.removeIf(r->!r.walker.isAlive());
        contacts();
        streets.ceremony(household.feast);
        streets.lesson(waymarks.lesson()?stations.get(Long.MIN_VALUE+5):null);
        guide(-6,-1,"§6商人§7（买卖）",2);
        guide(6,-1,"§6募兵官§7（征兵）",1);
        guide(0,6,"§6驿使§7（差事）",3);
        if(!c.sites.get(next).town)guide(-4,8,"§6军籍官§7（军籍）",5);
        if(next==HarbourPlan.SITE){guide(-7,106,"§6港商§7（买卖）",2);guide(8,106,"§6船驿§7（差事）",3);}
        if(c.sites.get(next).town){
            guide(2,9,"§6领主使节§7（军籍）",5);
            var q=Realm.quarters(ground.atlas,next);
            guide(q.hallX()-10*Integer.signum(q.hallX()),q.hallZ(),"§6城防官§7（领地）",6);
            guide(q.yardX()-8*Integer.signum(q.yardX()),q.yardZ(),"§6军械商§7（行装）",7);
            for(int side:new int[]{-1,1}){
                wallPatrol(side,-1);wallPatrol(side,1);
            }
        }
        // A new watch wears the occupying colours. Families keep their local dress and names.
        int faction=c.sites.get(next).faction,culture=Realm.PLACES[next].side();
        streets.refresh((at,guard)->person(at,"",guard?1:0,guard?faction:culture,guard?1:4,guard));
    }
    private static int bandRole(Campaign.Party party,int i){
        if(party.kind==1&&party.denUntil>0)return i%4==3?2:0;
        return i==0?party.hero>=0?3:1:i==2?2:i==3&&party.kind!=1?3:i%2;
    }
    private String bandTitle(Campaign.Party p){
        if(Raid.hours(c,p)>0)return "§c"+p.name+"§7（匪营 "+p.count+" 人）";
        if(p.kind==0)return "§6"+p.name+"§7（商队 "+p.count+" 人）";
        if(p.kind==Dominion.NOBLE&&p.hero>=0&&p.hero<Dominion.LORDS.length)
            return (c.domain.enemy(c,p)?"§c":"§b")+Dominion.LORDS[p.hero]+"§6（"+Stories.role(c,Stories.key(true,p.hero))+"）§7兵力 "+p.count+" 人";
        return (c.domain.enemy(c,p)?"§c":"§b")+p.name+"§7，共 "+p.count+" 人";
    }
    private void update(){
        // Only companies crossing the local horizon have actors. The rest stay in the ledger.
        int budget=24;
        for(int idx=-1;idx<c.parties.size();idx++){
            int id=idx<0?focus:idx;
            if(id<0||id>=c.parties.size()||idx==focus&&idx>=0)continue;
            Campaign.Party p=c.parties.get(id);
            Group g=bands.get(id);
            // AI ownership can change at dawn. A new banner must not inherit
            // the old party's leader model, equipment or clickable identity.
            boolean den=p.denUntil>0&&Raid.hours(c,p)>0;
            if(g!=null&&(!g.matches(p)||g.pitched!=den)){g.remove();bands.remove(id);g=null;}
            var post=Blockade.post(c,p);
            int x=post==null?Terrain.blockX(p.x):post.x(),z=post==null?Terrain.blockZ(p.y):post.z();
            if(p.count<=0||Math.hypot(x-player.getBlockX(),z-player.getBlockZ())>(g==null?92:106)||budget<1||p.hero>=0&&(c.compact.absent(c,p.hero)||household.feast.active()&&c.household.hosting(c,p.hero))) {
                if(g!=null) {g.remove();bands.remove(id);}
                continue;
            }
            if(!ground.level.hasChunk(x>>4,z>>4))continue;
            if(post==null&&focus>=0&&id!=focus) {
                var watched=c.parties.get(focus);
                if(Math.hypot(Terrain.blockX(watched.x)-x,Terrain.blockZ(watched.y)-z)<9) {
                    x+=id%2==0?6:-6;z+=5+id%3*2;
                }
            }
            if(g==null){
                g=new Group(p,x,z);bands.put(id,g);g.pitched=den;
            }
            if(den)g.rest(x,z);
            double t=post!=null?1:Math.min(1,(age%PERIOD)/(double)PERIOD);
            int gx=(int)Math.round(g.x+(x-g.x)*t),gz=(int)Math.round(g.z+(z-g.z)*t);
            if(household.feast.reserve(gx,gz))gx+=gx<Realm.PLACES[settlement].bx()?-9:9;
            int wanted=Math.min(Math.min(p.count,budget),id==focus?7:4);
            boolean friendly=!c.domain.enemy(c,p);
            int nx=gx,nz=gz+1;
            if(!den&&!p.path.isEmpty()){
                int next=p.path.get(0);
                nx=Terrain.blockX(next%Terrain.W);nz=Terrain.blockZ(next/Terrain.W);
            }
            double yaw=Math.atan2(nx-gx,nz-gz),lateral=Math.cos(yaw),forward=Math.sin(yaw);
            for(int i=0;i<wanted;i++) {
                int row=(i+1)/2;
                double side=i==0?0:((i%2==0?1:-1)*1.3);
                int u=gx+(int)Math.round(side*lateral-row*2*forward),v=gz+(int)Math.round(-side*forward-row*2*lateral);
                if(den){
                    u=gx+(i==0?0:i%2==0?1:-1);
                    v=gz+(i==0?-2:i/2*2);
                }
                if(household.feast.reserve(u,v))u+=u<Realm.PLACES[settlement].bx()?-7:7;
                Vec3 stool=g.seat(i);
                Vec3 pos=stool==null?ground.nearest(u,v,4,true):stool;
                if(pos==null)break;
                if(i>=g.men.size()||!g.men.get(i).isAlive()){
                    int type=i==0?(p.kind==0?2:p.hero>=0?5:0):0;
                    int role=bandRole(p,i);
                    String name=i!=0?"":bandTitle(p);
                    Soldier s=person(pos,name,role,p.faction,type,i==0&&p.kind!=0);
                    if(i==0&&p.kind==0)s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.LEAD));
                    if(i>0&&p.kind==Dominion.NOBLE){
                        s.setCustomName(Component.literal("§7随军"+Campaign.UNITS[role]));
                        s.setCustomNameVisible(false);
                    }
                    int seat=0;
                    if(i==0&&p.hero>=0)s.identity(8+p.hero);
                    else{
                        for(int k=p.hero>=0?1:0;k<=i;k++)if(bandRole(p,k)==role)seat++;
                        s.enlisted(c.seed,p,seat,i);
                    }
                    if(role==3)mount(s,pos,p,seat);
                    if(i==g.men.size())g.men.add(s);else g.release(g.men.set(i,s));
                }else if(i==0&&age%PERIOD==0){
                    // The world just advanced. Refresh the count and the leader's
                    // current office without respawning anyone or changing identity.
                    g.men.get(0).setCustomName(Component.literal(bandTitle(p)));
                }
                Soldier s=g.men.get(i);
                if(s.friendly()!=friendly)s.friendly(friendly);
                boolean answering=s.getId()==speakerId&&age<speakingUntil&&!alarm&&s.distanceToSqr(player)<100;
                if(!answering&&i==0&&p.hero>=0&&s.tickCount>=8&&s.tickCount%106<4)s.motion(Motion.GREET);
                float rot=(float)-Math.toDegrees(yaw);
                if(id==focus)rot=(float)-Math.toDegrees(Math.atan2(player.getX()-pos.x,player.getZ()-pos.z));
                if(stool!=null){
                    if(!s.seated())s.seated(true);
                    rot=g.bivouac.facing(stool);
                }
                // Reprojection runs every four ticks. Keep a reply pointed at the
                // listener, without turning a moving horse or an entire column.
                float head=rot,lookDown=0;
                if(answering){
                    float gaze=(float)-Math.toDegrees(Math.atan2(player.getX()-pos.x,player.getZ()-pos.z));
                    if(stool==null&&(post!=null||p.path.isEmpty())){
                        head=gaze;
                        // Talk over the near shoulder, not across the horse's
                        // muzzle. Turn the mount only while the column is halted.
                        if(s.getVehicle() instanceof Horse){
                            rot=gaze-62f;
                            double near=Math.max(.35,Math.hypot(player.getX()-pos.x,player.getZ()-pos.z));
                            lookDown=(float)Mth.clamp(Math.toDegrees(Math.atan2(s.getEyeY()-player.getEyeY(),near)),-14,25);
                        }else rot=gaze;
                    }
                    else head=rot+Mth.clamp(Mth.wrapDegrees(gaze-rot),-70f,70f);
                }
                if(s.getVehicle() instanceof Horse h){
                    pos=ground.mountSpace(pos,2,true);
                    if(pos==null)continue;
                    h.moveTo(pos.x,pos.y,pos.z,rot,0);h.setYHeadRot(rot);h.setYBodyRot(rot);
                    h.positionRider(s);
                }else s.moveTo(pos.x,pos.y,pos.z,rot,0);
                s.setYRot(rot);s.setYHeadRot(head);s.setYBodyRot(rot);
                if(s.isPassenger())s.setXRot(lookDown);
                if(!answering&&i==0&&p.kind==0&&streets!=null)streets.arrival(s,p,age);
            }
            while(g.men.size()>wanted)g.release(g.men.remove(g.men.size()-1));
            budget-=g.men.size();
        }
    }
    boolean step(){
        age++;
        routine();pace();household.feast.tick(age);
        if(age%20==1){
            entourage();
            if(!survey&&escort.size()<Math.min(6,c.count()))muster();
        }
        if(charter!=null){
            charter.tick();
            if(player.isInWall()){
                Vec3 safe=ground.nearest(player.getBlockX(),player.getBlockZ(),9,true);
                if(safe!=null)player.teleportTo(safe.x,safe.y,safe.z);
            }
        }
        if(!Terrain.inside(player.getBlockX(),player.getBlockZ())||player.getY()<Terrain.LOW+3){
            player.stopRiding();player.teleportTo(good.x,good.y,good.z);
            player.displayClientMessage(Component.literal("已到行军图边界"),true);
        }
        if(age%5==0) {
            if(passage!=null){
                Vec3 outside=passage.correction();
                if(outside!=null){
                    player.stopRiding();player.teleportTo(outside.x,outside.y,outside.z);
                    player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;good=outside;
                }
            }
            int x=player.getBlockX(),z=player.getBlockZ();
            if(player.onGround()||player.isPassenger()) {
                var col=ground.atlas.column(x,z);
                if(!col.flooded()&&player.getY()>=col.floor()){
                    good=player.position();
                    if(!survey&&!camped) {
                        changed=changed||c.x!=Terrain.gridX(x)||c.y!=Terrain.gridY(z);
                        c.stories.onFoot(c,player.isPassenger(),player.isShiftKeyDown());
                        c.setFoot(x,z,true);
                    }
                }
            }
            residents();
            heading();
            for(int i=0;i<retinue.size();i++){
                Soldier s=retinue.get(i);
                if(s.occupation()!=6){follow(s);continue;}
                if(!alarm&&s==travellers.get(5)&&waymarks.interpreting(s,age))continue;
                var walker=s.getVehicle() instanceof Horse h?h:s;
                double d=walker.distanceToSqr(player);
                var guard=household.feast.guard(i);
                if(guard!=null){
                    if(walker.distanceToSqr(guard)>4&&(age/5+i)%3==0)walker.getNavigation().moveTo(guard.x,guard.y,guard.z,1.15);
                    else if(walker.distanceToSqr(guard)<=4)walker.getNavigation().stop();
                    continue;
                }
                int guest=travellerId(s);
                if(guest>=0&&c.tales.seats()>=2&&!alarm){
                    int slot=companySlot(guest);
                    if(d>24*24||(age/5+slot)%3==0&&(d>34||d<1.7)){
                        Vec3 target=companyPlace(slot,s);
                        if(target!=null){
                            if(d>24*24){walker.getNavigation().stop();walker.moveTo(target.x,target.y,target.z,player.getYRot(),0);}
                            else walker.getNavigation().moveTo(target.x,target.y,target.z,1.21);
                        }
                    }else if(d>=1.7&&d<19){
                        walker.getNavigation().stop();
                        s.setYHeadRot((float)-Math.toDegrees(Math.atan2(player.getX()-s.getX(),player.getZ()-s.getZ())));
                    }
                    continue;
                }
                if(d>24*24){
                    Vec3 pos=ground.nearest(x+(i%2==0?-2:2),z-3-i,3,true);
                    if(pos!=null&&(walker==s||passable(pos)))walker.moveTo(pos.x,pos.y,pos.z,player.getYRot(),0);
                }else if(d>39&&(age/5+i)%3==0)
                    walker.getNavigation().moveTo(player,1.21);
                else if(d<13){
                    walker.getNavigation().stop();
                    if(s.occupation()==6)s.setYHeadRot((float)-Math.toDegrees(Math.atan2(player.getX()-s.getX(),player.getZ()-s.getZ())));
                }
            }
        }
        if(!survey&&!camped&&age%PERIOD==0){
            waymarks.beforeStep();
            bands.forEach((id,g)->{
                var p=c.parties.get(id);
                g.x=Terrain.blockX(p.x);g.z=Terrain.blockZ(p.y);
            });
            c.stories.onFoot(c,player.isPassenger(),player.isShiftKeyDown());
            int day=c.day();
            c.advanceOnFoot();
            if(c.encounter>=0)return true;
            if(day!=c.day())muster();
        }
        waymarks.tick(age,age%PERIOD/(double)PERIOD);
        if(age%4==0)update();
        if(age%10==0)for(var s:locals)if(s.distanceToSqr(player)<100){
            if(alarm||waymarks.working(s,age))continue;
            float yaw=(float)-Math.toDegrees(Math.atan2(player.getX()-s.getX(),player.getZ()-s.getZ()));
            s.setYHeadRot(yaw);
            if(s.isNoAi()){
                s.setYBodyRot(yaw);s.setYRot(yaw);
                if(s.distanceToSqr(player)<30&&!silent(s)&&(s.motionStart<0||
                   s.tickCount-s.motionStart>145&&(age/10+s.getId())%15==0))
                    s.motion(s.houseId()>=0?Motion.WAVE:s.occupation()==6||s.face()>=8?Motion.GREET:Motion.WAVE);
            }
        }
        if(age%20==3)report();
        return false;
    }
    private void report(){
        var site=settlement<0?null:c.sites.get(settlement);
        String place=site==null?Terrain.name(ground.atlas.column(player.getBlockX(),player.getBlockZ()).kind()):site.name;
        int flag=site==null?-1:site.faction;
        String news=alarm?"警报，居民正在避险":!survey&&c.tales.active>=0?c.tales.tracker(c):
            !survey&&c.tales.seats()>0?"同行的有"+c.tales.names():"";
        if(!alarm&&!survey&&!camped)news=household.residence.hint(news,age<localHintUntil);
        if(news.isEmpty()&&!survey&&!camped&&site!=null&&settlement==c.here&&age<localHintUntil
            &&!c.domain.hostile(c.career.realm,site.faction)){
            var placeHere=Realm.PLACES[settlement];
            String desk=settlement==HarbourPlan.SITE&&HarbourPlan.district(player.getBlockX()-placeHere.bx(),
                player.getBlockZ()-placeHere.bz())?"船驿":"驿使";
            news="右键"+desk+"看差事。蹲下右键问价或打听军情。";
        }
        if(news.isEmpty()&&!camped&&!survey&&!retinue.isEmpty()&&!player.isPassenger()&&age>=nextGreeting){
            var eye=player.getEyePosition();
            var hit=greetingHit(retinue,eye,player.getLookAngle());
            if(hit!=null&&hit.exact&&hit.actor.youngId()>=0&&canAnswer(hit.actor))news=cn.blockcrown.sim.SideWords.ROOM_HELP;
            if(hit!=null&&hit.exact&&hit.actor.rosterId>0&&eye.distanceToSqr(hit.point)<=9&&
                age>=hit.actor.repath&&canAnswer(hit.actor))news="右键查看军籍，蹲下右键交谈";
        }
        if(!alarm&&!survey&&household.feast.active())news="婚宴上，右键见"+cn.blockcrown.sim.Household.name(c.household.partner())+"，蹲下右键交谈。";
        if(camped&&!alarm)news="随军驻营，"+(news.isEmpty()?"回图后按空格继续":news);
        if(passage!=null&&!passage.notice().isEmpty())news=passage.notice();
        Net.field(player,new Net.Field(survey?Net.Field.SCOUT:Net.Field.WALK,place,flag,c.count(),0,
            c.hour()*60+c.minute(),"","",news,-1,c.sunTicks()+(survey||camped?0:age%PERIOD*100/PERIOD)));
    }
    private int nextGreeting;
    record GreetingHit(Soldier actor,Vec3 point,boolean exact) {}
    /** Resolve who the player is addressing before asking who is willing to answer.
     * A sleeve inside the aiming margin must never steal a direct hit on another person. */
    static GreetingHit greetingHit(List<Soldier> nearby,Vec3 origin,Vec3 aim){
        Vec3 end=origin.add(aim.scale(8));
        GreetingHit first=null;
        for(var s:nearby){
            if(!s.isAlive())continue;
            var body=s.getBoundingBox();
            Vec3 point=body.clip(origin,end).orElse(null);
            boolean exact=point!=null;
            if(!exact){
                if(first!=null&&first.exact)continue;
                point=body.inflate(.12).clip(origin,end).orElse(null);
                if(point==null)continue;
            }
            if(first==null||exact&&!first.exact||origin.distanceToSqr(point)<origin.distanceToSqr(first.point))
                first=new GreetingHit(s,point,exact);
        }
        return first;
    }
    private boolean present(Soldier s,boolean closed){
        if(household.elder(s))return household.visiting(s,settlement);
        if(s.youngId()>=0)return household.canMeet(s,settlement);
        if(s.houseId()>=0)return household.available(s,settlement);
        return retinue.contains(s)||!closed&&(locals.contains(s)||waymarks.owns(s)||streets!=null&&streets.availableForGreeting(s,age));
    }
    private boolean silent(Soldier s){
        return s.face()==27&&s.occupation()==6&&c.stories.silent(3);
    }
    private boolean visit(Soldier s,int id){
        if(id<0||c.stories.vanished(id))return false;
        String line;
        if(silent(s)){
            // An area report can supersede a normal recent line during a
            // siege. It must not put words in the silent smith's mouth.
            var reply=Courtesy.answer(c,Courtesy.SALUTE,s.occupation(),id,retinue.contains(s));
            if(reply==null)return false;
            line=reply.words();
        }else line=c.stories.recent(c,id);
        if(line.isBlank())return false;
        StreetLife.face(s,player.getX(),player.getZ());
        s.motion(silent(s)?Motion.CALM:c.stories.estranged(id)?Motion.PONDER:Motion.GREET);
        Net.reply(player,s,Roadfolk.ALL[id].name()+"（"+capacity(id)+"）",line);
        nextGreeting=age+55;
        return true;
    }
    /** Reading the translation currently on offer cannot reveal hidden clauses
     * or sign for the player. Only the existing letter command can ask for more. */
    private boolean translated(){
        if(alarm||!c.tales.with(5))return false;
        Soldier milo=travellers.get(5);
        if(milo==null||!canAnswer(milo))return false;
        var offer=c.post();
        if(offer==null)return false;
        if(age>=nextGreeting){
            StreetLife.face(milo,player.getX(),player.getZ());
            milo.motion(Motion.PONDER);
            Net.reply(player,milo,offer.title(),offer.speech());
            nextGreeting=age+55;
        }
        return true;
    }
    private boolean canAnswer(Soldier s){
        return s.isAlive()&&s.hurtTime<=0&&!s.isUsingItem()&&s.distanceToSqr(player)<=64
            &&player.hasLineOfSight(s)&&s.hasLineOfSight(player);
    }
    private void columnReply(Soldier s,String words){
        boolean spoken=words!=null&&!words.isBlank();
        int motion=!spoken?Motion.GREET:Soldier.speechMotion(words);
        speakerId=s.getId();
        speakingUntil=age+(!spoken?Motion.duration(motion):Civic.replyTicks(words));
        s.motion(motion);
    }
    private void saluteColumn(Soldier first){
        for(var entry:bands.entrySet()){
            Group group=entry.getValue();
            if(!group.men.contains(first))continue;
            var p=c.parties.get(entry.getKey());
            if(!group.commander(first,p)||c.domain.enemy(c,p))continue;
            int key=Stories.key(true,p.hero);
            String line=c.audience.fieldGreeting(c,p.hero);
            columnReply(first,line);
            if(line!=null&&!line.isBlank())Net.reply(player,first,Dominion.LORDS[p.hero]+"（"+Stories.role(c,key)+"）",line);
            nextGreeting=age+55;
            return;
        }
    }
    /** Emote packets never name a speaker. Choose one present, visible person inside
     * the travel session. No ambient gesture can recruit, buy or start a battle. */
    void greet(int signal){
        if(!Courtesy.known(signal)||session.retiring||survey||alarm||age<nextGreeting||
            c.encounter>=0||!player.isAlive()||player.isSpectator()||player.isUsingItem())return;
        nextGreeting=age+9;
        boolean closed=settlement>=0&&Civic.barred(c,settlement);
        var origin=player.getEyePosition();
        var aim=player.getLookAngle();
        Soldier target=null;
        var nearby=ground.level.getEntitiesOfClass(Soldier.class,player.getBoundingBox().inflate(8));
        var hit=greetingHit(nearby,origin,aim);
        if(hit!=null){
            target=hit.actor;
            // Eye contact above a parapet does not make the body below it reachable.
            if(!canAnswer(target)||ground.level.clip(new ClipContext(origin,hit.point,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,player)).getType()!=HitResult.Type.MISS)return;
            if(!present(target,closed)){
                if(!closed&&signal==Courtesy.SALUTE&&target.captain()&&target.face()>=8)saluteColumn(target);
                return;
            }
        }else{
            // Keep broad, casual greetings when the crosshair falls between people.
            double best=Double.MAX_VALUE;
            for(var s:nearby){
                if(!present(s,closed))continue;
                var delta=s.getEyePosition().subtract(origin);
                double heading=delta.normalize().dot(aim);
                if(heading<.60)continue;
                double score=delta.length()+12*(1-heading);
                if(score<best&&canAnswer(s)){target=s;best=score;}
            }
        }
        if(target==null)return;
        if(household.elder(target)){household.salute(target);nextGreeting=age+55;return;}
        if(target.youngId()>=0){household.welcome(target);nextGreeting=age+55;return;}
        if(target.houseId()>=0){household.greet(target);nextGreeting=age+55;return;}
        boolean attendant=retinue.contains(target);
        int companion=travellerId(target);
        if(waymarks.owns(target)){waymarks.answer(target,age);nextGreeting=age+55;return;}
        if(companion>=0&&c.stories.retired(companion)&&visit(target,companion))return;
        int job=trades.getOrDefault(target.getUUID(),target.occupation());
        if(streets!=null&&streets.smith(target))job=7;
        boolean guard=job==1&&!trades.containsKey(target.getUUID());
        var reply=signal==Courtesy.SALUTE?c.naval.calls.greeting(c,companion,target.comrade()):null;
        if(reply==null&&signal==Courtesy.SALUTE&&companion<0&&!closed&&!household.feast.guest(target))
            reply=c.honour.salute(c,settlement,job,guard,attendant,target.comrade());
        if(reply==null&&trades.containsKey(target.getUUID()))reply=Courtesy.counter(c,signal,job);
        if(reply==null)reply=Courtesy.answer(c,signal,job,companion,attendant);
        if(reply==null)return;
        if(streets==null||!streets.greet(target,reply,age)){
            StreetLife.face(target,player.getX(),player.getZ());
            target.getLookControl().setLookAt(player,42,24);
            target.motion(silent(target)?Motion.CALM:reply.motion());
            String title=companion>=0?Roadfolk.ALL[companion].name()+"（"+capacity(companion)+"）":
                target.comrade()>=0?ComradeLook.name(target.comrade())+"（"+Campaign.UNITS[target.role]+"）":
                attendant&&target.rosterId>0?target.getName().getString():attendant?"随从":target.getName().getString();
            Net.reply(player,target,title,reply.words());
        }
        nextGreeting=age+55;
    }
    void interact(Entity e){
        if(session.retiring||!e.isAlive()||player.distanceToSqr(e)>36)return;
        if(household.residence.matches(e)){
            if(!alarm&&!survey&&!camped&&household.residence.usable(settlement)){
                session.returnPage=cn.blockcrown.sim.FamilyPages.HOUSE;session.retiring=true;
            }
            return;
        }
        if(e instanceof Soldier resident&&household.elder(resident)){
            if(alarm||c.encounter>=0||player.isSpectator()||!household.visiting(resident,settlement)||!canAnswer(resident))return;
            if(player.isShiftKeyDown()){
                if(age>=nextGreeting){household.salute(resident);nextGreeting=age+55;}
            }else{
                session.returnPage=cn.blockcrown.sim.FamilyPages.ELDER;session.retiring=true;
            }
            return;
        }
        if(e instanceof Soldier guest&&household.feast.guest(guest)){
            int hero=guest.face()-8;
            if(survey||alarm||!canAnswer(guest)||!c.household.hosting(c,hero))return;
            session.returnPage=800+hero;session.retiring=true;return;
        }
        if(e instanceof Soldier kin&&kin.youngId()>=0){
            if(alarm||survey||c.encounter>=0||player.isSpectator()||!player.isAlive()||
                !household.canMeet(kin,settlement)||!canAnswer(kin))return;
            if(player.isShiftKeyDown()){
                if(age>=nextGreeting){household.welcome(kin);nextGreeting=age+55;}
            }else{
                session.returnPage=household.childPage(kin);session.retiring=true;
            }
            return;
        }
        if(e instanceof Soldier s&&s.houseId()>=0){
            if(alarm||c.encounter>=0||player.isSpectator()||!household.available(s,settlement)||!canAnswer(s))return;
            if(player.isShiftKeyDown()){
                if(age>=nextGreeting){household.greet(s);nextGreeting=age+55;}
            }else{
                boolean bride=household.feast.active()&&s.houseId()==c.household.partner();
                session.returnPage=household.residence.here(s.houseId())?cn.blockcrown.sim.FamilyPages.HOME_LIFE:bride?(c.household.married(s.houseId())?732:720):710+s.houseId();session.retiring=true;
            }
            return;
        }
        if(e instanceof Soldier s&&waymarks.owns(s)){
            if(survey||alarm)return;
            if(waymarks.delegate(s)){
                if(settlement!=c.here||!canAnswer(s))return;
                if(player.isShiftKeyDown())waymarks.answer(s,age);
                else{session.returnPage=12+5;session.retiring=true;}
            }else if(!c.domain.hostile(c.career.realm,s.side()))waymarks.answer(s,age);
            return;
        }
        int who=e instanceof Soldier s?travellerId(s):-1;
        if(who>=0){
            if(c.stories.vanished(who))return;
            boolean here=locals.contains(e)&&settlement==c.here&&c.tales.where(who)==settlement;
            boolean travelling=travellers.get(who)==e&&c.tales.travelling(who);
            if(survey||!here&&!travelling){
                player.displayClientMessage(Component.literal("请先率队来到这里，再同"+Roadfolk.ALL[who].name()+"交谈。"),true);return;
            }
            if(player.isShiftKeyDown()&&who==5&&translated())return;
            if(player.isShiftKeyDown()&&(c.stories.retired(who)||c.stories.silent(who))){
                if(age<nextGreeting||visit((Soldier)e,who))return;
            }
            session.returnPage=12+who;session.retiring=true;return;
        }
        Integer id=trades.get(e.getUUID());
        if(id==null&&streets!=null)id=streets.job(e);
        if(id!=null){
            if(survey||settlement!=c.here){
                player.displayClientMessage(Component.literal("大队尚未抵达，右键地图上的聚落可行军至此。"),true);
                return;
            }
            boolean muster=id==1&&trades.containsKey(e.getUUID());
            int host=c.sites.get(settlement).faction;
            if(Civic.barred(c,settlement)){
                player.displayClientMessage(Component.literal("守军拒绝接待敌方来客。按 ").append(Component.keybind("key.blockcrown.map")).append("，在领地簿中选择围城。"),true);return;
            }
            // A safe conduct opens the civilian counters. Military suppliers
            // and service offices still belong to the enemy.
            boolean smith=id==7&&player.isShiftKeyDown()&&c.sites.get(settlement).town;
            if(!alarm&&id>=5&&!smith&&c.domain.hostile(c.career.realm,host)){
                player.displayClientMessage(Component.literal("凭通行印可进市场，军需与军务仍受限。"),true);return;
            }
            if(alarm){
                if(streets!=null)streets.talk(e,id,age);
                return;
            }
            if(smith){
                session.returnPage=Net.FORGE_PAGE;session.retiring=true;return;
            }
            if(id==3&&player.isShiftKeyDown()&&translated())return;
            if(streets!=null&&streets.talk(e,id,age))return;
            // Explicit destination list: no ordinary job, even a new one, can
            // accidentally open a personality page by reusing a page number.
            int page=switch(id){case 1->muster?Net.RECRUIT_PAGE:-1;case 2,3->id;case 5->6;case 6->7;case 7->5;default->-1;};
            if(page>=0){session.returnPage=page;session.retiring=true;}
            return;
        }
        if(!survey&&retinue.contains(e)){
            if(e instanceof Soldier man&&man.rosterId>0&&player.isShiftKeyDown()){
                if(alarm||c.encounter>=0||player.isSpectator()||!player.isAlive()||!canAnswer(man)||
                    age<nextGreeting||age<man.repath)return;
                var m=c.roster.get(c,man.rosterId);
                if(m==null||m.status!=Roster.READY||m.role!=man.role||m.member!=man.comrade())return;
                String words=TroopKit.talk(c,m);
                if(words.isBlank())return;
                int group=Lineup.group(m.role);
                var lead=FieldOrders.leading(c,group);
                String rank=lead!=null&&lead.id()==m.id?lead.rank(group):Campaign.UNITS[m.role];
                man.repath=age+Civic.replyTicks(words);nextGreeting=age+35;
                follow(man);man.motion(Soldier.speechMotion(words));
                Net.reply(player,man,m.name+"（"+rank+"）",words);
                return;
            }
            if(e instanceof Soldier man&&man.comrade()>=0&&c.roll.status(man.comrade())==0){
                session.returnPage=350+man.comrade();session.retiring=true;return;
            }
            if(e instanceof Soldier man&&man.rosterId>0&&c.roster.get(c,man.rosterId)!=null){
                session.returnPage=Net.SOLDIER_PAGE+man.rosterId;session.retiring=true;return;
            }
            player.displayClientMessage(Component.literal("§6本队§f可战 "+c.count()+" 人，负伤 "+
                c.company.injured(c)+" 人。口粮还够 "+c.foodDays()+" 天"),true);
            return;
        }
        for(var entry:bands.entrySet())if(entry.getValue().men.contains(e)){
            var p=c.parties.get(entry.getKey());
            if(!survey&&c.domain.enemy(c,p)){c.meet(entry.getKey());session.retiring=c.encounter>=0;}
            else if(!survey&&entry.getValue().commander(e,p)){
                session.returnPage=20+p.hero;session.retiring=true;
            }else{
                String words=survey?"":LocalTrade.road(c,p,e instanceof Soldier escort&&
                        escort.getMainHandItem().is(Armoury.LANCE.get()),p.kind==2&&
                        entry.getValue().men.stream().anyMatch(man->man.isAlive()&&man.getVehicle() instanceof Horse));
                if(!words.isBlank()&&e instanceof Soldier soldier){
                    if(age<nextGreeting||!canAnswer(soldier))return;
                    columnReply(soldier,words);
                    nextGreeting=age+35;
                    Net.reply(player,soldier,p.kind==Dominion.NOBLE?soldier.getName().getString():p.name,words);
                }else{
                    Report report=new Report(e.getId(),player.tickCount,player.isShiftKeyDown(),Civic.roadReport(c,p));
                    if(!report.echoes(lastReport)){
                        lastReport=report;
                        player.displayClientMessage(Component.literal(report.text()),false);
                    }
                }
            }
            return;
        }
    }
    void finish(){
        if(!survey&&!camped&&c.encounter<0){
            int x=player.getBlockX(),z=player.getBlockZ();
            Vec3 outside=passage.correction();
            if(outside!=null){x=(int)Math.floor(outside.x);z=(int)Math.floor(outside.z);}
            if(!Terrain.inside(x,z)||ground.atlas.column(x,z).flooded()){
                x=(int)Math.floor(good.x);z=(int)Math.floor(good.z);
            }
            c.stories.onFoot(c,player.isPassenger(),player.isShiftKeyDown());
            c.setFoot(x,z,true);
            if(changed&&c.here<0)c.message="驻足于（"+x+"，"+z+"）";
        }
    }
    void remove(){
        if(passage!=null)passage.clear();
        gateWorks.clear();
        household.feast.clear();
        household.residence.clear();
        waymarks.remove();
        if(streets!=null)streets.remove();
        locals.forEach(Entity::discard);retinue.forEach(Entity::discard);
        bands.values().forEach(Group::remove);
    }
}

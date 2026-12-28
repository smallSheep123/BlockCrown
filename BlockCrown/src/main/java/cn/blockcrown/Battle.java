package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ChapterBattle;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.FieldSignals.Controls;
import cn.blockcrown.sim.GateControl;
import cn.blockcrown.sim.Raid;
import cn.blockcrown.sim.FieldMission;
import cn.blockcrown.sim.Fencing;
import cn.blockcrown.sim.Practice;
import cn.blockcrown.sim.PracticeGround;
import cn.blockcrown.sim.Muster;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.LanceRun;
import cn.blockcrown.sim.Talents;
import cn.blockcrown.sim.Visage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

import java.util.*;

/** A live session over a surveyed position. The same generator serves travel and battle. */
final class Battle {
    static final ResourceKey<Level> DIM=ResourceKey.create(Registries.DIMENSION,BlockCrown.id("marches"));
    static final String BACKUP="blockcrown.field.v1";
    static final String MOUNT="blockcrown.mount";
    private static final String[] ORDERS={"突击","跟随","盾墙","坚守","散阵","骑兵包抄","停手"};
    private static final String[] GROUPS={"全军","步卒","射手","骑兵"};
    private final int[] orders=new int[4];
    private final Vec3[] anchors=new Vec3[4];
    private final float[] headings=new float[4];
    private FieldPlan plan;
    private String villageTitle;
    private FieldLineup lineup;
    private cn.blockcrown.sim.Deployment.Order deployment;
    private Muster ranks;
    final Bladeplay blades;
    private Practice exercise;
    private int contestAction,contestKey;
    private TourneyArena arena;
    boolean contestDamage(net.minecraftforge.event.entity.living.LivingDamageEvent e){
        return arena!=null&&arena.damage(e);
    }
    private FieldOperation operation;
    private ChapterController story;
    boolean inChapter(){return story!=null;}
    ChapterController chapter(){return story;}
    void hold(boolean state){if(story!=null)story.hold(state,elapsed);}
    void playerFell(){if(story==null||!story.rescue(elapsed))down=true;}
    private final Soldier[] cohort=new Soldier[ComradeLook.COUNT];
    private boolean leadSupport,leadWatch,leadWing;
    // Immutable for one deployment. Each lord keeps his own order rights
    // and casualty files, including when the player follows the junior wing.
    private Campaign.Party alliedWing,opposingWing;
    private int supportBreak=Integer.MAX_VALUE,invaderBreak=Integer.MAX_VALUE;
    private Campaign.Party guest;
    int time(){return elapsed;}
    private int initiative;
    private int openingTick(Soldier s){return 42-(s.friendly()?initiative:0);}
    int readyAt(Soldier s){
        return openingTick(s)-(lineup!=null&&camp==null&&!brokenGround?lineup.initiative(s):0);
    }
    // Shift the staggered slot with the opening. Changing only the gate
    // would round most one-tick advances back to the old slot. The same
    // timing applies to a single commanded volley and to free shooting.
    boolean decisionSlot(Soldier s,int ready){
        return Discipline.decision(elapsed,s.getId(),openingTick(s)-ready,s.archery==null?0:s.archery.beat());
    }
    void firstResponse(Soldier s,int ready){
        if(lineup==null||elapsed>ready+5||officers==null||ready>=openingTick(s))return;
        officers.opening(s,elapsed,ready,openingTick(s));
    }
    private Siege siege;
    private GateShutters reliefGate;
    private CampBattle camp;
    private boolean brokenGround;
    private MountedRanks cavalry;
    private FieldTactics tactics;
    private FieldNerve courage;
    private int standingRiders;
    private Charter charter;
    private int kills,selected,wallPosts,heroAttackers;
    private FieldPlan.Opening opening=FieldPlan.Opening.CHARGE;
    private final ServerPlayer hero;
    private final CampaignData data;
    private Campaign ledger;
    private Campaign.Party engagement;
    private int encounter=-1;
    private boolean deployed,settled,closed;
    private final ServerLevel level;
    private final List<Soldier> men=new ArrayList<>();
    private final List<Horse> mounts=new ArrayList<>();
    private record Rider(Soldier soldier,Horse horse){}
    private final List<Rider> mounting=new ArrayList<>();
    private final Set<Integer> tracking=new HashSet<>();
    private int elapsed,confirmUntil=-1;
    private boolean withdrewByChoice;
    private final LanceRun lance=new LanceRun();
    private final Talents.Sortie proficiency=new Talents.Sortie();
    private int answeredAt=-1,answeredId,chargedAt=-1,chargedId;
    private DamageSource answerSource;
    private boolean mountedLance,blockedLance;
    private int sparksAt;
    int lanceHits;
    int lanceGauge(){return lance.gauge();}
    private Vec3 anchor;
    private boolean won,repulsed;
    boolean retiring;
    final boolean town;
    private final int baseX,baseZ;
    private final FieldGround ground;
    private final FerryWorks ferries;
    private final Journey walk;
    int returnPage;
    boolean down;

    Battle(ServerPlayer hero,CampaignData data,boolean town,int x,int z,boolean survey,int watch) {
        this.hero=hero;this.data=data;this.town=town;
        this.baseX=x;this.baseZ=z;
        level=hero.getServer().getLevel(DIM);
        ground=new FieldGround(level,data.state.seed);
        ferries=new FerryWorks(ground);
        blades=town?null:new Bladeplay(this,hero,level,ground,men);
        walk=town?new Journey(this,ground,hero,data.state,survey,watch):null;
    }
    // Use the ground outside a settlement on the same map. No prop walls,
    // flattening, temporary terrain edits or campaign-party insertion.
    void practice(Practice kind){exercise=kind;returnPage=10;}
    void deployment(cn.blockcrown.sim.Deployment.Order request){
        if(deployment!=null||ledger!=null||town||exercise!=null||closed)
            throw new IllegalStateException("Deployment must precede a field encounter");
        deployment=request;
    }
    void contest(int action,int key){
        var c=data.state;
        if(!c.tourney.mayEnter(c,action,key))throw new IllegalStateException("Invalid tournament ticket");
        int stage=action==cn.blockcrown.sim.Tourney.WATCH?c.day()-c.tourney.first(c,c.here):c.tourney.round();
        exercise=stage==1?Practice.PASS:Practice.BLADE;
        contestAction=action;contestKey=key;returnPage=37;
    }
    private void deployContest(Campaign c){
        arena=new TourneyArena(this,ground,hero,c,contestAction);
        plan=arena.plan;
        guest=exercise.guest(c.gear.color);guest.faction=arena.side;
        Vec3 at=arena.entry;
        hero.teleportTo(level,at.x,at.y,at.z,arena.yaw,0);
        if(hero.level()!=level)throw new IllegalStateException("Tournament transfer rejected");
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        clearOld();anchor=at;
        Arrays.fill(anchors,at);Arrays.fill(headings,plan.yaw());
        int role=arena.riding?3:1;
        beginRanks();
        Soldier blue=arena.watching?spawn(true,role,0,1,false,-1,false,1):null;
        Soldier red=spawn(false,role,0,1,false,arena.guest,false,1);
        ranks=null;
        arena.start(contestAction,contestKey,blue,red);
        data.setDirty();
        report();
    }
    private void beginRanks(){
        ranks=new Muster(hero.getBlockX(),hero.getBlockY(),hero.getBlockZ(),(x,z,mounted)->{
            if(reliefGate!=null&&!reliefGate.outside(z))return Muster.CLOSED;
            var feet=ground.exact(x,z,false);
            if(feet==null||mounted&&!ground.clearance(feet))return Muster.CLOSED;
            return (int)Math.floor(feet.y);
        });
    }
    private Vec3 berth(Vec3 at,boolean mounted){
        if(at==null||reliefGate!=null&&!reliefGate.outside((int)Math.floor(at.z)))return null;
        Muster.Place p=ranks.claim((int)Math.floor(at.x),(int)Math.floor(at.y),(int)Math.floor(at.z),mounted);
        if(p==null)return null;
        return new Vec3(p.x()+.5,p.y(),p.z()+.5);
    }
    private void deployPractice(Campaign c){
        guest=exercise.guest(c.gear.color);
        plan=PracticeGround.choose(ground.atlas,baseX,baseZ,exercise);
        Vec3 at=ground.required(plan.x(),plan.z());
        hero.teleportTo(level,at.x,at.y,at.z,plan.yaw(),0);
        if(hero.level()!=level)throw new IllegalStateException("Drill transfer rejected");
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        clearOld();anchor=at;
        Arrays.fill(anchors,at);Arrays.fill(headings,plan.yaw());
        blades.lesson=exercise==Practice.BLADE;
        beginRanks();
        Vec3 mount=exercise==Practice.PASS?
            berth(ground.mountSpace(ground.required(plan.bx(-3,-1),plan.bz(-3,-1)),5,false),true):null;
        for(boolean ally:new boolean[]{true,false}){
            int[] seats=new int[4];
            int total=exercise.count(ally);
            for(int file=0;file<total;file++){
                int role=exercise.role(ally,file);
                spawn(ally,role,file,total,false,-1,false,++seats[role]);
            }
        }
        opening=exercise==Practice.VOLLEY?FieldPlan.Opening.SCREEN:
            exercise==Practice.PASS?FieldPlan.Opening.RESERVE:FieldPlan.Opening.CHARGE;
        if(exercise==Practice.VOLLEY)order(2);
        if(exercise==Practice.PASS){
            if(mount==null)throw new IllegalStateException("No horse clearance at drill");
            steed(mount,true);
        }
        ranks=null;
        report();
    }
    private String practiceCue(){
        if(exercise==Practice.BLADE){
            if(blades.answers>0)return "还击得手 "+blades.answers+" 次，可继续切磋";
            if(blades.checks>0)return "架开了，快还手";
            if(elapsed<115)return "看教头的刀，临落时正面举盾";
            if(blades.openings>0)return "别老举着盾，试试侧移让刀";
            return "正面抬盾架开，接着还手";
        }
        if(exercise==Practice.VOLLEY)return elapsed<145?"盾墙已列，从侧面开弓":"看清箭路再放，近身换剑";
        return mountedLance?"直行蓄势，贴近前按 R 架枪":"右侧上马，直行五格再架枪";
    }
    private void deployOperation(Campaign c){
        returnPage=c.mission.returnPage();
        operation=new FieldOperation(this,hero,c,ground,men);
        story=operation.story();
        if(story!=null)Arrays.fill(orders,3);
        plan=operation.plan(baseX,baseZ);
        Vec3 entry=operation.entry(plan);
        hero.teleportTo(level,entry.x,entry.y,entry.z,plan.yaw(),operation.crossing()?8:0);
        if(hero.level()!=level)throw new IllegalStateException("Operation transfer rejected");
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        clearOld();anchor=entry;
        Arrays.fill(anchors,entry);Arrays.fill(headings,plan.yaw());
        charter=new Charter(ground,c.sites.get(c.mission.site),c.mission.site);
        beginRanks();
        int own=c.mission.allowed(c),total=own+operation.escorts(),j=0;
        boolean sailing=story!=null&&story.scene.ch.code==ChapterBattle.SHIP;
        leadSupport=sailing||operation.escorts()>0&&mayLead(c,Dominion.lord(c,7));
        int[] detachment=c.mission.type==FieldMission.NAVAL?cn.blockcrown.sim.NavalCrew.deployment(c):
            ComradeLook.deployment(c,own);
        for(int k:new int[]{1,0,3,2})for(int i=0;i<detachment[k];i++)
            spawn(true,k,j++,total,false,-1,false,i+1);
        int[] seats=new int[4];
        for(int i=0;i<operation.escorts();i++){
            int role=i==0&&!sailing?3:i%5==0?2:1;
            boolean leader=i==0&&!sailing;
            spawn(true,role,j++,total,false,leader?7:-1,false,leader?0:-++seats[role]);
        }
        ranks=null;
        operation.deploy(plan,entry);
        report();
    }
    Soldier deployOpponent(int role,int index,int total){
        if(ranks==null)beginRanks();
        Campaign.Party opponent=ledger.mission.opponent(ledger);
        int identity=opponent!=null&&index==0?opponent.hero:-1;
        return spawn(false,role,index,total,false,identity,ledger.mission.watch(),index+1);
    }
    void start() {
        if(ledger!=null||closed||hero.getPersistentData().contains(BACKUP))
            throw new IllegalStateException("An existing field backup must be restored first");
        ledger=data.state;
        if(!town&&exercise==null){
            encounter=ledger.encounter;
            engagement=ledger.parties.get(encounter);
        }
        deploy();
        deployed=true;
    }
    private void deploy() {
        Campaign c=data.state;
        var field=deployment;deployment=null;
        int foes=town||exercise!=null ? 0 : c.opposition();
        // Keep inventory and backup in the same player NBT save, including on a hard disconnect.
        CompoundTag t=new CompoundTag();
        t.put("inventory",hero.getInventory().save(new ListTag()));
        t.putInt("slot",hero.getInventory().selected);
        t.putInt("mode",hero.gameMode.getGameModeForPlayer().getId());
        t.putDouble("x",hero.getX()); t.putDouble("y",hero.getY()); t.putDouble("z",hero.getZ());
        t.putFloat("yaw",hero.getYRot()); t.putFloat("pitch",hero.getXRot());
        t.putFloat("health",hero.getHealth());
        t.putFloat("shieldHearts",hero.getAbsorptionAmount());
        ListTag effects=new ListTag();
        for(var effect:hero.getActiveEffects())effects.add(effect.save(new CompoundTag()));
        t.put("effects",effects);
        t.putInt("air",hero.getAirSupply());t.putInt("cold",hero.getTicksFrozen());
        t.putInt("xpLevel",hero.experienceLevel); t.putInt("xpTotal",hero.totalExperience);
        t.putFloat("xpBar",hero.experienceProgress);
        hero.getFoodData().addAdditionalSaveData(t);
        t.putBoolean("visit",town);
        hero.getPersistentData().put(BACKUP,t);
        hero.stopUsingItem();
        hero.removeAllEffects();hero.setAbsorptionAmount(0);
        hero.setAirSupply(hero.getMaxAirSupply());hero.setTicksFrozen(0);
        hero.getInventory().clearContent();
        hero.setGameMode(GameType.ADVENTURE);
        hero.setHealth(hero.getMaxHealth()*(c.mission.cold(c)?.6f:1));
        hero.getFoodData().setFoodLevel(20);
        hero.getInventory().selected=0;
        hero.connection.send(new ClientboundSetCarriedItemPacket(0));
        Armoury.dress(hero,c.gear);
        if(town) {
            hero.inventoryMenu.broadcastFullState();
            Vec3 entry=walk.entry(baseX,baseZ);
            hero.teleportTo(level,entry.x,entry.y,entry.z,0,0);
            if(hero.level()!=level)throw new IllegalStateException("Transfer rejected");
            hero.setDeltaMovement(Vec3.ZERO);
            clearOld();
            walk.start();
            return;
        }
        ChapterBattle scene=exercise==null&&c.mission.active()?c.mission.chapter:null;
        boolean visiting=scene!=null&&(scene.code==ChapterBattle.INK||scene.code==ChapterBattle.INN||scene.code==ChapterBattle.KEYS);
        int blade=exercise==null?c.smithy.blade(c):exercise.blade;
        if(!visiting){
            var special=exercise==null&&contestAction==0?c.smithy.held():null;
            hero.getInventory().setItem(0,special==null?Armoury.weapon(blade):SmithSteel.issue(special));
            if(contestAction==0){
                hero.getInventory().setItem(1,blade==3?Armoury.weapon(0):new ItemStack(Items.BOW));
                hero.getInventory().setItem(2,new ItemStack(Items.ARROW,48));
            }
            hero.setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(c.gear.color));
        }
        hero.inventoryMenu.broadcastFullState();
        if(contestAction!=0){deployContest(c);return;}
        if(exercise!=null){deployPractice(c);return;}
        if(c.mission.active()){
            if(!c.mission.valid(c))throw new IllegalStateException("Invalid operation");
            deployOperation(c);
            return;
        }
        Campaign.Party opponent=c.parties.get(c.encounter);
        initiative=c.honour.resolve(c)+c.household.fightingSpirit();
        boolean assault=opponent.kind==Dominion.GATE;
        int home=c.defence();
        boolean defending=home>=0;
        FieldPlan bivouac=Raid.layout(c);
        brokenGround=bivouac==null&&Raid.mode(c)!=Raid.FIELD;
        if(assault||defending){
            var settlement=Realm.PLACES[defending?home:opponent.origin];
            if(settlement.town()){
                siege=new Siege(this,hero,ground,c);
                plan=new FieldPlan(settlement.bx(),settlement.bz()-92,0,1,8,false);
            }else{
                // Fight on the same north approach whichever side the player
                // joins. The village watch holds the road nearer its houses.
                villageTitle=settlement.name()+(defending?"防守":"强攻");
                plan=new FieldPlan(settlement.bx(),settlement.bz()-(defending?45:69),0,defending?-1:1,8,false);
            }
        }else if(bivouac!=null)plan=bivouac;
        else plan=field==null?cn.blockcrown.sim.Deployment.ground(c,ground.atlas,baseX,baseZ,opponent):field.field();
        if(siege==null)opening=plan.opening(opponent.hero);
        boolean atop=defending&&siege!=null;
        Vec3 entry=atop?new Vec3(siege.x+.5,siege.y+Citadel.WALK,siege.z-7.6):ground.required(plan.x(),plan.z());
        if(atop&&blade!=3){
            hero.getInventory().selected=1;
            hero.connection.send(new ClientboundSetCarriedItemPacket(1));
        }
        float facing=atop?180:plan.yaw();
        hero.teleportTo(level,entry.x,entry.y,entry.z,facing,atop?42:0);
        if(hero.level()!=level)throw new IllegalStateException("Battle transfer rejected");
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        clearOld();
        anchor=atop?ground.required(siege.x,siege.z+10):hero.position();
        for(int i=0;i<anchors.length;i++){anchors[i]=anchor;headings[i]=facing;}
        int district=defending?home:assault?opponent.origin:Realm.near(baseX,baseZ);
        if(district>=0)charter=new Charter(ground,c.sites.get(district),district);
        if(!assault&&!defending&&bivouac==null&&district>=0&&cn.blockcrown.sim.Blockade.field(c,district)){
            reliefGate=new GateShutters(ground,hero,district,c.sites.get(district).wall);
            reliefGate.close(true);
        }
        if(siege!=null)siege.deploy();
        beginRanks();
        Vec3 hitch=atop?ground.required(siege.x+5,siege.z+8):
            bivouac!=null&&Raid.mode(c)==Raid.GUARD?ground.required(plan.bx(5,-10),plan.bz(5,-10)):
            ground.required(plan.bx(plan.choke()?2:3,-1),plan.bz(plan.choke()?2:3,-1));
        Vec3 personal=berth(ground.mountSpace(hitch,5,false),true);
        int aid=c.career.support(c),total=c.count()+aid+(defending?c.sites.get(home).guards():0),j=0;
        leadSupport=aid>0&&mayLead(c,c.parties.get(c.career.attached));
        leadWatch=defending&&mayLead(c,c.sites.get(home));
        if(!assault&&!defending&&!town&&siege==null&&arena==null&&exercise==null&&operation==null&&(field!=null||c.lineup.active())){
            lineup=new FieldLineup(c,plan,total,orders,field);
            for(var post:lineup.formation.line())
                lineup.install(spawn(true,post.role(),j++,total,false,-1,false,post.seat()),post);
        }else for(int k:new int[]{1,0,3,2})for(int i=0;i<c.troops[k];i++)spawn(true,k,j++,total,false,-1,false,i+1);
        int[] supporting=new int[Campaign.UNITS.length];
        var allies=alliedWing=c.career.reinforcement(c);
        int first=c.career.vanguard(c);
        if(allies!=null){
            supportBreak=j+first;
            leadWing=mayLead(c,allies);
        }
        for(int i=0;i<aid;i++){
            int chief=i==0?c.parties.get(c.career.attached).hero:i==first&&allies!=null?allies.hero:-1;
            if(i==first)java.util.Arrays.fill(supporting,0);
            int role=chief>=0?3:(i>=first?i-first:i)%5==0?2:1;
            spawn(true,role,j++,total,true,chief,false,chief>=0?0:++supporting[role]);
        }
        if(assault||defending){
            int index=defending?j:0;
            int[] watch=c.sites.get(defending?home:opponent.origin).watch;
            for(int k:new int[]{2,1,0,3})for(int i=0;i<watch[k];i++)
                spawn(defending,k,index++,defending?total:foes,false,-1,true,i+1);
        }
        int[] opposing=new int[Campaign.UNITS.length];
        var relief=opposingWing=c.enemyWing();
        if(relief!=null)invaderBreak=opponent.count;
        if(!assault)for(int i=0;i<foes;i++){
            int role=cn.blockcrown.sim.Deployment.enemyRole(opponent,relief,i);
            int chief=i==0?opponent.hero:relief!=null&&i==opponent.count?relief.hero:-1;
            if(i==opponent.count)java.util.Arrays.fill(opposing,0);
            spawn(false,role,i,foes,false,chief,false,chief>=0?0:++opposing[role]);
        }
        if(siege!=null)siege.staff(men);
        else if(!assault&&!defending&&!town&&exercise==null&&operation==null&&!plan.choke()&&men.stream().anyMatch(s->s.role==3))
            cavalry=new MountedRanks(this,ground,men,plan);
        if(personal!=null)steed(personal,true);
        if(bivouac!=null){
            camp=new CampBattle(this,hero,c,ground,plan,men);
            if(!camp.start()){camp.clear();camp=null;brokenGround=true;}
        }
        if(!town&&!assault&&!defending&&bivouac==null&&!brokenGround)
            tactics=new FieldTactics(this,ground,hero,men,plan,opening);
        officers=new FieldOfficers(c,men,lineup!=null);
        if(tactics!=null&&!plan.choke())
            courage=new FieldNerve(this,hero,c,ground,plan,tactics,officers,men);
        ranks=null;
        if(foes==0)won=true;
    }

    void greet(int signal){if(walk!=null)walk.greet(signal);}
    void interact(Entity e) {
        if(e instanceof Horse horse&&mounts.contains(horse)&&hero.distanceToSqr(horse)<30&&!horse.isVehicle()){
            if(mounting.stream().noneMatch(pair->pair.horse==horse))hero.startRiding(horse);
            return;
        }
        if(walk!=null)walk.interact(e);
    }
    Horse steed(Vec3 at,boolean personal){
        return steed(at,personal,null,personal?0:1);
    }
    Horse steed(Vec3 at,boolean personal,Campaign.Party company,int seat){
        Horse h=EntityType.HORSE.create(level);
        h.setVariant(HorseCoats.forSeat(data.state.seed,company,seat));
        h.moveTo(at.x,at.y,at.z,0,0);
        if(personal){
            h.setInvulnerable(true);
            h.setOwnerUUID(hero.getUUID());
            // A saddled campaign horse waits where the rider left it. Keep
            // looking, grazing, floating, and all normal mounted controls.
            h.goalSelector.removeAllGoals(goal->goal instanceof net.minecraft.world.entity.ai.goal.RandomStrollGoal);
            h.setCustomName(Component.literal("战马"));
        }
        h.addTag(MOUNT);
        h.setTamed(true);
        h.equipSaddle(SoundSource.NEUTRAL);
        h.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.29);
        h.setPersistenceRequired();
        level.addFreshEntity(h);
        mounts.add(h);
        return h;
    }

    void tracked(Entity actor,boolean present){
        if(!(actor instanceof Horse||actor instanceof Soldier))return;
        if(present)tracking.add(actor.getId());else tracking.remove(actor.getId());
    }
    boolean tracked(Entity actor){return tracking.contains(actor.getId());}
    void saddle(Soldier soldier,Horse horse){
        mounting.add(new Rider(soldier,horse));
    }
    private void mountUp(){
        // The server can generate an adjacent chunk well before the client starts
        // tracking it. Both spawn packets must precede the passenger relationship.
        for(var it=mounting.iterator();it.hasNext();){
            var pair=it.next();
            var s=pair.soldier;var h=pair.horse;
            if(!s.isAlive()||!h.isAlive()||h.isVehicle()||s.isPassenger()){
                it.remove();
                if(!h.isVehicle())retireMount(h);
                continue;
            }
            if(!tracking.contains(s.getId())||!tracking.contains(h.getId()))continue;
            it.remove();
            if(!s.startRiding(h,true))retireMount(h);
        }
    }
    void reposition(Soldier s,Vec3 at,float yaw){
        if(!s.isAlive()||s.level()!=level||!men.contains(s))return;
        Horse h=s.getVehicle() instanceof Horse current?current:null;
        if(h==null)for(var pair:mounting)if(pair.soldier==s){h=pair.horse;break;}
        if(h!=null){
            h.getNavigation().stop();h.setDeltaMovement(Vec3.ZERO);
            h.moveTo(at.x,at.y,at.z,yaw,0);h.setYBodyRot(yaw);h.setYHeadRot(yaw);
        }
        s.getNavigation().stop();s.setDeltaMovement(Vec3.ZERO);
        s.moveTo(at.x,at.y,at.z,yaw,0);s.setYBodyRot(yaw);s.setYHeadRot(yaw);
        s.station=at;s.repath=0;s.runThrough=-1;s.wheelUntil=0;
        if(cavalry!=null)cavalry.clear(s);
    }
    void retireMount(Entity e){
        if(e instanceof Horse horse&&mounts.remove(horse))horse.discard();
    }

    private Soldier spawn(boolean ally,int role,int index,int total,boolean attached,int identity,boolean watchman,int seat) {
        int files=Math.min(plan.files(),total);
        double lane=(index%files-(files-1)*.5)*(plan.choke()?1.65:1.99);
        double row=index/files;
        boolean outsideArmy=siege!=null&&siege.defending?!ally:ally;
        double along=outsideArmy?3-row*2.29-(role==2?3:0):25+row*2.17+(role==2?4:0);
        if(operation!=null&&operation.crossing()){
            var placement=operation.place(ally,index,total);
            lane=placement.lane();along=placement.along();
        }
        // Leave a sight line and room for the player's mount. Do not spread
        // the line across a bridge, a gate or a scripted objective.
        if(ally&&role==3&&exercise==null&&operation==null&&siege==null&&!plan.choke()){
            if(!attached&&lineup!=null&&(orders[3]==3||orders[3]==1)){
                // Start the standing wings where they are to hold, before
                // the archer files settle. Avoid crossing through the line.
                var slot=cn.blockcrown.sim.RidingLine.wing(standingRiders++,orders[3]);
                lane=slot.x();along=slot.z();
            }else{
                double wing=lane<0||lane==0&&((int)row&1)!=0?-1:1;
                lane=lane*1.2+wing*2.5;
                along=3-row*2.8;
            }
        }
        Soldier s=BlockCrown.SOLDIER.get().create(level);
        Campaign c=data.state;
        var foe=guest!=null?guest:c.parties.get(c.encounter);
        boolean borrowed=operation!=null&&ally&&seat<=0;
        int side=ally?watchman?c.sites.get(c.here).faction:attached?c.parties.get(c.career.attached).faction:c.gear.color:foe.faction;
        if(operation!=null)side=operation.colors(ally,borrowed,side);
        if(arena!=null)side=arena.side;
        s.uniform(role,side,identity>=0);
        s.setAggressive(true);
        if(role==2)s.archery=new Archery();
        s.watchman=watchman;
        boolean teacher=exercise==Practice.BLADE&&arena==null;
        boolean upgraded=teacher||arena!=null&&arena.round>0;
        if(upgraded)s.issue(true);
        s.lane=lane;s.file=index;s.auxiliary=attached||borrowed;
        if(ally&&role==0&&!attached&&!watchman&&lineup!=null&&lineup.rear()){
            var rear=cn.blockcrown.sim.Deployment.fallback(plan,index,lineup.formation.line().size(),c.troops[0]);
            lane=rear.lane();along=rear.along();
        }
        s.friendly(ally);
        Campaign.Party company=borrowed?Dominion.lord(c,story!=null?3:7):attached?c.parties.get(c.career.attached):ally?null:foe;
        if(attached&&index>=supportBreak)company=alliedWing;
        if(!ally&&index>=invaderBreak)company=opposingWing;
        if(!ally&&operation!=null&&c.mission.opponent(c)!=null)company=c.mission.opponent(c);
        if(identity>=0){s.occupation(5);s.identity(identity+8);}
        else if(watchman){
            int site=ally?c.here:foe.origin;
            s.identity(Terrain.hash(c.seed,site,role*256+seat)%8);
            s.visage(Visage.local(c.seed,site,12+role,seat,true));
        }else if(exercise!=null||!ally||attached||borrowed)s.enlisted(c.seed,company,borrowed?-seat:seat,index);
        // A moving ship has its own deck space. Never look for land or
        // put the whole boarding party at the helmsman's feet.
        Vec3 rail=operation==null?null:operation.navalStation(ally,index);
        Vec3 at;
        if(rail!=null)at=rail;
        else if(teacher){
            s.identity(5);
            s.visage(Visage.preset(28));
            at=ground.required(plan.bx(0,6),plan.bz(0,6));
        }else if(siege!=null&&!outsideArmy){
            if(role==2&&wallPosts<4){
                int post=wallPosts++;
                int x=siege.x+(post%2==0?-1:1)*(post<2?2:19),z=siege.z-(post<2?8:1);
                int y=ground.atlas.column(x,z).floor()+1+Citadel.WALK;
                if(!level.getBlockState(new BlockPos(x,y,z)).isAir())y++;
                at=new Vec3(x+.5,y,z+.5);
                s.parapet=true;
            }else{
                // Leave a sally party outside. The remaining garrison is protected by the gate.
                boolean outside=!siege.defending&&index>=2&&index<=4;
                lane=outside?(index==3?-4:4+index%2*2):(index%5-2)*1.67;
                along=outside?19:42+index/5*2.1;
                at=ground.required(plan.bx(lane,along),plan.bz(lane,along));
                s.inside=!outside;
            }
        }else{
            at=ground.nearest(plan.bx(lane,along),plan.bz(lane,along),5,false);
            if(at==null)at=ground.nearest(plan.bx(0,outsideArmy?0:16),plan.bz(0,outsideArmy?0:16),12,false);
            // A unit on a narrow switchback must never start in open water or a wall.
            if(at==null)at=anchor;
        }
        if(reliefGate!=null&&!reliefGate.outside((int)Math.floor(at.z))){
            Vec3 outside=ground.nearest(plan.bx(lane,0),plan.bz(lane,0),5,false);
            at=outside!=null&&reliefGate.outside((int)Math.floor(outside.z))?outside:anchor;
        }
        boolean riding=role==3&&!plan.choke()&&siege==null;
        if(riding){
            Vec3 space=berth(ground.mountSpace(at,3,false),true);
            if(space==null)riding=false;else at=space;
        }
        // Wall sentries have fixed, elevated posts. Keep those exact slots.
        // In a completely full pocket let foot soldiers bunch together on
        // the original firm ground instead of jumping a wall or river.
        if(rail==null&&!riding&&(siege==null||outsideArmy)){
            Vec3 free=berth(at,false);
            if(free!=null)at=free;
        }
        s.station=at;
        float yaw=plan.yaw()+(outsideArmy?0:180);
        s.moveTo(at.x,at.y,at.z,yaw,0);
        s.setYBodyRot(yaw);s.setYHeadRot(yaw);
        s.setCustomName(Component.literal((ally?"§b":"§c")+(identity>=0?
            Dominion.LORDS[identity]:!ally&&foe.kind==1?(role==2?"匪弓手":"劫匪"):Campaign.UNITS[role])));
        if(teacher)s.setCustomName(Component.literal("§6持盾教头"));
        s.setCustomNameVisible(identity>=0);
        if(ally&&watchman&&exercise==null&&operation==null&&seat>0){
            int home=c.defence();
            var slot=home<0?null:c.roster.postedSlot(c,home,role,seat-1);
            if(slot!=null){
                s.roster(c,slot);
                seat=slot.number();
            }
        }else if(exercise==null&&ally&&!watchman&&!attached&&!borrowed&&seat>0){
            var slot=ComradeLook.slot(c,role,seat-1);
            s.roster(c,slot);
            upgraded=s.equipped();
            if(slot.member()>=0)cohort[slot.member()]=s;
            seat=slot.number();
        }
        // Hand also seeds its timing from the face. Resolve the roster first.
        s.hand=new Bladeplay.Hand(blades,s,teacher);
        boolean bandit=!ally&&foe.kind==1;
        int health=identity>=0?34:bandit?15:TroopKit.health(role,upgraded,s.experience);
        if(teacher)health=30;
        s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        s.setHealth(health);
        s.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(TroopKit.footAttack(role)+Discipline.melee(s.drill));
        s.getAttribute(Attributes.ARMOR).setBaseValue(TroopKit.armour(role,upgraded)+Discipline.armour(s.drill));
        s.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(TroopKit.pace(role));
        s.arms(role,upgraded,teacher,ally);
        s.setDropChance(EquipmentSlot.MAINHAND,0);
        s.setDropChance(EquipmentSlot.OFFHAND,0);
        level.addFreshEntity(s);
        men.add(s);
        if(riding){
            Horse h=steed(at,false,company,seat);
            h.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.328*(1+Discipline.pace(s.drill)*.01));
            h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(32);
            h.setHealth(32);
            h.setYRot(yaw);h.setYBodyRot(yaw);saddle(s,h);
        }
        return s;
    }
    private static int group(Soldier s){return s.role<2?1:s.role;}
    // Resolve at deployment, while the council and battlefield still share
    // one roster. Never scan all armies during each soldier's AI update.
    static boolean mayLead(Campaign c,Campaign.Party legion){
        int rank=c.career.rank;
        return rank>=5&&legion!=null&&legion.kind==Dominion.NOBLE&&legion.hero>=0&&
            c.career.realm>=0&&legion.faction==c.career.realm&&
            (rank==7||legion.hero==Dominion.commander(c));
    }
    static boolean mayLead(Campaign c,Campaign.Site home){
        return home!=null&&c.career.realm>=0&&home.faction==c.career.realm&&
            (c.career.rank==7||c.career.rank==6&&home.lord==Dominion.HOLDER);
    }
    boolean commands(Soldier s){
        if(!s.friendly())return false;
        if(s.watchman)return leadWatch;
        if(s.auxiliary)return s.file>=supportBreak?leadWing:leadSupport;
        return true;
    }
    boolean receivesOrder(Soldier s){
        return commands(s)&&(selected==0||group(s)==selected);
    }
    int standingOrder(Soldier s){
        if(!commands(s))return 0;
        if(s.hand!=null&&s.hand.cease)return FieldOrders.STOP;
        if(pennant!=null&&pennant.post(s)!=null)return 3;
        if(lineup!=null&&lineup.guarding(s))return 3;
        int g=group(s);
        return s.auxiliary&&lineup!=null&&lineup.personal(g)?0:orders[g];
    }
    private int orderFor(Soldier s){
        int original=standingOrder(s);
        return original!=FieldOrders.STOP&&intercepting(s)?0:original;
    }
    boolean mustering(Soldier s){
        return lineup!=null&&lineup.guarding(s)||cavalry!=null&&cavalry.circling(s);
    }
    Vec3 stationOf(Soldier s,int order){return formation(s,order);}
    int fieldOrder(Soldier s){return orderFor(s);}
    Vec3 commandPoint(Soldier s){
        int n=orderFor(s);
        return freeToPursue(n)?null:n==6?s.position():formation(s,n);
    }
    void disengage(Soldier s){
        Bladeplay.recall(s);
        reserve(s,null);s.marked=null;s.impactAt=-1;
        if(s.archery!=null&&s.isUsingItem())s.archery.cancel(s);
    }
    boolean guideFormation(Soldier s){
        int n=orderFor(s);
        if(freeToPursue(n))return false;
        disengage(s);
        if((elapsed+s.file)%5==0)move(s,n==6?null:formation(s,n),1.04);
        if((n==2||n==6)&&s.getOffhandItem().is(Items.SHIELD)&&!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
        return true;
    }
    private static boolean freeToPursue(int order){return order==0||order==5;}
    private Vec3 formation(Soldier s,int order){
        if(pennant!=null){
            Vec3 point=pennant.post(s);
            if(point!=null)return point;
        }
        if(lineup!=null&&lineup.guarding(s))return s.station;
        int group=group(s);
        Vec3 pivot=order==1?hero.position():anchors[group];
        double theta=Math.toRadians(order==1?hero.getYRot():headings[group]);
        boolean mounted=s.isPassenger()&&group==3;
        if(mounted&&cavalry!=null){
            if(order==3&&lineup!=null&&lineup.personal(group)&&!s.auxiliary)return s.station;
            Vec3 post=cavalry.station(s,order,pivot,theta);
            if(post!=null)return post;
        }
        double side=s.lane*(order==4?1.21:mounted?1:order==2?.52:.82);
        double z=(group==2?-5:group==3?-2:order==2?3:0)-s.file/plan.files()*(mounted?2.65:1.32);
        if(order==1)z-=3;
        double x=pivot.x+Math.cos(theta)*side-Math.sin(theta)*z;
        double v=pivot.z+Math.sin(theta)*side+Math.cos(theta)*z;
        if(siege!=null&&s.parapet){
            var top=siege.route.post(s,order,pivot,(int)Math.floor(x));
            if(top!=null)return top;
        }
        if(tactics!=null&&!mounted)return tactics.position(s,pivot,x,v);
        int y=ground.atlas.column((int)Math.floor(x),(int)Math.floor(v)).floor()+1;
        return new Vec3(x,y,v);
    }
    // One reservation per decision, changed only by the staggered five-tick AI.
    // Counters live on the actors, avoiding a second O(n²) scan or per-frame maps.
    private void reserve(Soldier s,LivingEntity foe){
        if(s.opponent==foe)return;
        if(s.opponent==hero)heroAttackers--;
        else if(s.opponent instanceof Soldier old)old.engaged--;
        s.opponent=foe;
        if(foe==hero)heroAttackers++;
        else if(foe instanceof Soldier next)next.engaged++;
    }
    private double compare(Soldier s,LivingEntity foe,boolean rider){
        boolean previous=foe==s.opponent;
        int count=heroAttackers,role=-1;
        if(foe instanceof Soldier other){count=other.engaged;role=other.role;}
        double cross=(foe.getX()-s.getX())*plan.dz()-(foe.getZ()-s.getZ())*plan.dx();
        double dist=s.distanceToSqr(foe);
        double score=FieldPlan.threat(dist,cross,count-(previous?1:0),previous,s.role==2,rider,role==2,role==3);
        if(s.archery==null)return score;
        double base=s.archery.score(foe,score,dist,elapsed);
        return pennant==null?base:pennant.score(s,foe,base,dist,elapsed);
    }
    private LivingEntity target(Soldier s){
        boolean rider=s.isPassenger();
        if(story!=null){
            LivingEntity directed=story.scene.preferred(s);
            if(directed!=null&&directed.isAlive()&&!story.unavailable(directed)){
                reserve(s,directed);return directed;
            }
        }
        LivingEntity pick=s.friendly()||arena!=null&&arena.watching||story!=null&&story.down()||siege!=null&&siege.sheltered(s)?null:hero;
        double best=pick==null?Double.MAX_VALUE:compare(s,pick,rider);
        LivingEntity next=null,third=null;
        double secondScore=Double.MAX_VALUE,thirdScore=Double.MAX_VALUE;
        if(probe!=null){probe.seeks++;probe.candidates+=men.size();}
        for(Soldier other:men){
            if(s.friendly()==other.friendly()||!other.isAlive()||story!=null&&story.unavailable(other))continue;
            if(siege!=null&&!siege.opened&&siege.attacking(s)&&
                    (other.inside&&!siege.detail.inCourtyard(s)&&!(siege.port()&&siege.detail.postern.mouth(s)&&siege.detail.postern.mouth(other))||
                     other.parapet&&!s.parapet&&s.role!=2))continue;
            if(other.parapet&&s.role!=2&&siege!=null&&siege.opened&&other.getY()-s.getY()>7)continue;
            double d=compare(s,other,rider);
            if(d<best){
                if(tactics!=null){third=next;thirdScore=secondScore;next=pick;secondScore=best;}
                best=d;pick=other;
            }else if(tactics!=null&&d<secondScore){
                third=next;thirdScore=secondScore;next=other;secondScore=d;
            }else if(tactics!=null&&d<thirdScore){third=other;thirdScore=d;}
        }
        if(tactics!=null)pick=tactics.choose(s,pick,next,third,pennant!=null&&pennant.assigned(s));
        if(siege!=null&&s.inside&&!siege.opened)pick=siege.detail.postern.intercept(s,pick);
        if(siege!=null&&s.archery!=null&&(pennant==null||!pennant.assigned(s)))
            pick=siege.tactics.aim(s,pick);
        if(pennant!=null)pick=pennant.direct(s,pick);
        reserve(s,pick);
        return pick;
    }
    /** One finite, terrain-checked waypoint for each flank. It can be abandoned
     * on contact or if a new order arrives. Never bypass a gate or leave a bridge. */
    private Vec3 wheel(Soldier s,double distance){
        if(siege!=null||plan.choke()||s.wheelUntil<0)return null;
        if(distance<=30.25){s.wheelUntil=-1;return null;}
        if(s.wheelUntil==0){
            double side=s.lane==0?(s.file%2==0?1:-1):Math.signum(s.lane);
            double lane=side*(10.5+Math.min(5,Math.abs(s.lane)*.54));
            int depth=s.friendly()?21:6;
            Vec3 at=ground.nearest(plan.bx(lane,depth),plan.bz(lane,depth),3,true);
            if(at==null||Math.abs(at.y-s.getY())>6){s.wheelUntil=-1;return null;}
            s.flank=at;s.wheelUntil=elapsed+72;s.repath=0;
        }
        if(elapsed>s.wheelUntil||s.distanceToSqr(s.flank)<11){s.wheelUntil=-1;s.repath=0;return null;}
        return s.flank;
    }
    void move(Soldier soldier,Vec3 where,double speed){
        if(siege!=null&&where!=null){
            if(soldier.parapet){
                if(soldier.distanceToSqr(where)>1.27)where=siege.route.upper(soldier,where);
            }else{
                where=siege.route.street(soldier,where);
                if(siege.opened&&siege.redoubt.bar.up())where=siege.redoubt.bypass(soldier,where);
            }
        }
        var actor=soldier.getVehicle() instanceof Horse horse?horse:soldier;
        var path=actor.getNavigation();
        boolean following=cavalry!=null&&actor!=soldier&&!freeToPursue(orderFor(soldier));
        if(following&&where!=null)where=cavalry.follow(soldier,where);
        if(where==null||actor.distanceToSqr(where)<1.28){path.stop();return;}
        if(elapsed<soldier.repath&&(!path.isDone()||following||siege!=null&&soldier.parapet))return;
        if(operation!=null)where=operation.course(soldier,where);
        soldier.repath=elapsed+11+soldier.file%4;
        if(!navigate(path,where,speed)){
            if(following||siege!=null&&soldier.parapet){path.stop();return;}
            // Partial paths through a narrow gate can fail when another actor occupies the end.
            Vec3 toward=where.subtract(actor.position());
            if(toward.lengthSqr()>6){
                var mid=actor.position().add(toward.normalize().scale(3));
                var step=ground.nearest((int)Math.floor(mid.x),(int)Math.floor(mid.z),2,true);
                if(step!=null)navigate(path,step,speed*.93);
            }
        }
    }
    private boolean navigate(net.minecraft.world.entity.ai.navigation.PathNavigation path,Vec3 to,double speed){
        var sample=probe;
        if(sample==null)return path.moveTo(to.x,to.y,to.z,speed);
        long start=System.nanoTime();
        boolean moved=path.moveTo(to.x,to.y,to.z,speed);
        sample.navigation+=System.nanoTime()-start;
        sample.paths++;
        if(!moved)sample.missed++;
        return moved;
    }
    static Vec3 line(Soldier s,LivingEntity foe){
        return new Vec3(foe.getX()-s.getX(),0,foe.getZ()-s.getZ()).normalize();
    }
    /** Only an actual lance in the rider's main hand can carry the run.
     * Recheck at impact, including a change of weapon or horse within one tick. */
    static Horse lanceHorse(LivingEntity rider){
        if(!rider.isAlive()||rider instanceof Soldier s&&s.role!=3||
           !(rider.getVehicle() instanceof Horse h)||!h.isAlive()||h.getFirstPassenger()!=rider||
           !h.isSaddled()||!rider.getMainHandItem().is(Armoury.LANCE.get()))return null;
        return h;
    }
    static boolean carried(LivingEntity rider,LanceRun run){
        Horse h=lanceHorse(rider);
        return h!=null&&run!=null&&run.onHorse(h.getId());
    }
    private static boolean crosses(Entity actor,Vec3 from,Vec3 to,AABB span){
        if(!actor.isAlive()||actor.isSpectator()||!actor.getBoundingBox().intersects(span))return false;
        AABB body=actor.getBoundingBox().inflate(.11);
        return body.contains(from)||body.contains(to)||body.clip(from,to).isPresent();
    }
    /** The same short shaft ray for riders and the player. Check the battle's
     * mounts separately so a loose horse still screens the person behind it. */
    boolean lanceLane(LivingEntity rider,LivingEntity target){
        if(!(rider.getVehicle() instanceof Horse horse)||!rider.hasLineOfSight(target))return false;
        double tipY=rider.getY()+.56;
        Vec3 from=new Vec3(horse.getX(),tipY,horse.getZ());
        double chest=Math.min(tipY,target.getY()+target.getBbHeight()*.78);
        Vec3 to=new Vec3(target.getX(),Math.max(chest,target.getY()+.45),target.getZ());
        AABB span=new AABB(from,to).inflate(.12);
        if(rider!=hero&&target!=hero&&crosses(hero,from,to,span))return false;
        for(Soldier s:men)if(s!=rider&&s!=target&&crosses(s,from,to,span))return false;
        for(Horse h:mounts)if(h!=horse&&h!=target.getVehicle()&&crosses(h,from,to,span))return false;
        return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,rider))
            .getType()==HitResult.Type.MISS;
    }
    private void impact(Soldier s){
        LivingEntity foe=s.marked,ward=s.hand.ward;
        s.marked=null;s.impactAt=-1;s.hand.ward=null;
        int action=s.gesture();
        if(foe==null||!foe.isAlive()||foe.level()!=level||story!=null&&story.unavailable(foe)||
           foe instanceof Soldier other&&s.friendly()==other.friendly()||foe==hero&&s.friendly())return;
        // Stagger breaks a wind-up. A late sidestep, a shut gate or a dead target is a clean miss.
        if(s.hurtTime>(s.hand.second?0:7)&&!s.isPassenger()){s.motion(Motion.RECOIL);return;}
        Vec3 toward=line(s,foe);
        double bearing=s.strikeLine.dot(toward);
        // A rider may have hit an obstacle or received a recall during the
        // three-tick wind-up. Being close to a target alone cannot keep the
        // force of an approach which has already ended.
        boolean advancing=action!=Motion.COUCH||carried(s,s.lance)&&
            s.lance.impact(orderFor(s),s.strikeLine.x,s.strikeLine.z);
        if(!advancing||!Motion.within(action,s.distanceToSqr(foe),bearing)||action!=Motion.COUCH&&!s.hasLineOfSight(foe)){
            if(!advancing)s.motion(Motion.RECOIL);
            if(action==Motion.COUCH&&cavalry!=null&&s.isPassenger()&&s.lance!=null){
                boolean crossing=advancing||carried(s,s.lance)&&
                        s.lance.crossing(orderFor(s),s.strikeLine.x,s.strikeLine.z);
                s.lance.spend(cn.blockcrown.sim.RidingLine.REST);
                // A horse that has actually stopped cannot carry on into a
                // pass. Let the rider fence normally and regroup once ready.
                if(crossing&&freeToPursue(orderFor(s)))cavalry.leave(s,s.strikeLine,true,elapsed);
            }
            blades.miss(s,action,elapsed);
            return;
        }
        if(action==Motion.COUCH&&!lanceLane(s,foe)){
            s.lance.spend(cn.blockcrown.sim.RidingLine.REST);
            s.motion(Motion.RECOIL);
            if(cavalry!=null)cavalry.leave(s,s.strikeLine,true,elapsed);
            return;
        }
        if(blades.meet(s,foe,action,toward,elapsed))return;
        boolean shield=foe.isBlocking()&&foe.getLookAngle().dot(toward)<-.35;
        if(action==Motion.COUCH){
            if(!s.isPassenger())return;
            s.lance.spend(cn.blockcrown.sim.RidingLine.REST);
            if(shield){
                sparks(foe,toward);
                s.playSound(SoundEvents.SHIELD_BLOCK,.8f,.72f);
                s.motion(Motion.RECOIL);
                s.getVehicle().setDeltaMovement(s.getVehicle().getDeltaMovement().scale(.21));
                s.nextStrike+=10;
                if(cavalry!=null)cavalry.leave(s,s.strikeLine,true,elapsed);
                return;
            }
            if(foe.hurt(s.damageSources().mobAttack(s),TroopKit.charge(s.equipped())+Discipline.impact(s.drill))){
                sparks(foe,toward);
                foe.knockback(1.4,-toward.x,-toward.z);
                s.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK,.68f,.74f);
            }
            // Carry the horse forward and round the flank before turning for another run.
            if(cavalry!=null)cavalry.leave(s,s.strikeLine,false,elapsed);
            else if(siege==null&&!plan.choke()&&freeToPursue(orderFor(s))){
                double side=(s.file&1)==0?3.7:-3.7;
                int tx=(int)Math.floor(foe.getX()+toward.x*8+toward.z*side);
                int tz=(int)Math.floor(foe.getZ()+toward.z*8-toward.x*side);
                Vec3 far=ground.nearest(tx,tz,3,true);
                if(far!=null&&Math.abs(far.y-s.getY())<5){
                    s.exit=far;s.runThrough=elapsed+24;s.repath=0;
                    move(s,far,1.38);
                }
            }
        }else if(action==Motion.BASH){
            boolean steel=s.role!=2;
            if(foe.hurt(s.damageSources().mobAttack(s),steel?3.5f:2.5f)&&!shield)
                foe.knockback(steel?.88:.34,-toward.x,-toward.z);
        }else {
            float before=foe.getHealth();
            if(s.doHurtTarget(foe)&&foe.getHealth()<before){
                if(ward!=null&&foe instanceof Soldier enemy)blades.helped(s,enemy,ward,elapsed);
                if(officers!=null&&!shield)blades.landed(s,foe,action,elapsed);
            }
        }
        if(action!=Motion.COUCH)blades.afterBlow(s,foe,action,toward,elapsed);
        if(action==Motion.THRUST&&cavalry!=null&&s.role==3)cavalry.regroup(s,s.strikeLine,elapsed);
    }

    private void think(Soldier s) {
        if(cavalry!=null&&s.role==3&&cavalry.proceed(s,elapsed)){reserve(s,null);return;}
        if(s.isPassenger()&&s.runThrough>elapsed&&s.exit!=null){move(s,s.exit,1.4);return;}
        LivingEntity foe=target(s);
        int formation=orderFor(s);
        boolean bow=s.role==2,wall=formation==2;
        boolean free=freeToPursue(formation);
        double d=foe==null?1e8:s.distanceToSqr(foe);
        boolean see=foe!=null&&d<38*38&&(tactics==null?s.hasLineOfSight(foe):tactics.seen(s,foe));
        boolean mounted=s.isPassenger();
        boolean strike=see&&d<Fencing.squaredReach(mounted,s.role,false);
        if(foe!=null)s.getLookControl().setLookAt(foe,40,35);
        Vec3 post=!free?formation(s,formation):null;
        boolean ranged=bow&&s.archery.think(s,foe,elapsed,formation,see,siege!=null,plan.choke(),ground,post);
        Vec3 dest=null;
        double speed=mounted?1.31:1.09;
        if(!strike&&!ranged){
            if(!free){
                dest=post!=null?post:formation(s,formation);
                if(wall)speed=.97;
            }else if(foe!=null){
                dest=foe.position();
                if(mounted&&cavalry!=null&&see){
                    Vec3 lead=cavalry.lead(s,foe);
                    if(lead!=null)dest=lead;
                }
                if(mounted&&arena==null&&d>(cavalry==null?220:24*24)&&!plan.choke()){
                    double side=s.file%2==0?1:-1;
                    Vec3 offset=dest.subtract(s.position()).normalize();
                    dest=dest.add(offset.z*side*5.2,0,-offset.x*side*5.2);
                }
            }
        }
        boolean screen=siege==null&&!s.friendly()&&!bow&&opening.waits(elapsed,d,mounted);
        if(screen)dest=null;
        else if(mounted&&foe!=null&&!strike&&(formation==5||!s.friendly()&&opening.wheels)){
            Vec3 flank=wheel(s,d);
            dest=flank==null?foe.position():flank;
        }
        if(siege!=null&&!intercepting(s)){
            if(!siege.opened){
                if(siege.attacking(s)&&!s.parapet&&free&&!strike&&(!ranged||siege.defending&&bow)&&(!see||d>36)){
                    dest=siege.attackPoint(siege.axes.file(s));
                    if(bow&&s.getZ()>siege.z-14&&siege.axes.screened())dest=null;
                }
                if(free&&!strike&&!ranged&&siege.attacking(s)&&s.role!=2&&!s.parapet&&
                        (siege.detail.postern.chosen(s)||siege.detail.inCourtyard(s))&&(!see||d>36))
                    dest=siege.detail.entry(s);
                if(free&&!siege.attacking(s)&&(s.inside&&!siege.detail.repelling(s)||s.parapet))dest=null;
            }else if(s.parapet){
                // A specific wall order stays in effect through the breach.
                // Unoccupied archers leave the gallery via actual stairs.
                if(free&&!ranged&&!strike)dest=siege.square(s.file);
            }else if(free&&!strike&&!ranged&&siege.attacking(s)&&s.getZ()<siege.z+4&&
                (foe==null||foe.getZ()>=siege.z))dest=siege.attackPoint(s.file);
            else if(free&&!strike&&!ranged&&!siege.attacking(s)&&s.getZ()>siege.z+6&&foe!=null&&foe.getZ()<siege.z)
                dest=new Vec3(siege.x+.5,siege.y,siege.z-5);
        }
        if(siege!=null&&siege.opened&&!strike&&!ranged&&free&&!s.parapet&&!intercepting(s)){
            // A squad holds the inner gate instead of chasing unreachable archers.
            boolean attack=siege.attacking(s);
            if(attack&&(foe==null||foe.getY()-s.getY()>6||s.file%3==0&&d>7*7)){
                dest=s.getZ()<siege.z+3?siege.attackPoint(s.file):siege.square(s.file);
            }else if(!attack&&s.getZ()>=siege.z-1&&(siege.objective.percent()>0||s.file%5==1&&d>8*8)){
                dest=siege.square(s.file);
            }
        }
        boolean shieldPost=false;
        if(tactics!=null&&free&&!mounted&&!strike&&!ranged&&!bow){
            Vec3 step=tactics.course(s,foe,see,screen);
            if(step!=null){
                dest=step;
                shieldPost=tactics.guarding(s)!=null&&s.getOffhandItem().is(Items.SHIELD)&&s.hurtTime<=7;
            }
        }
        if(siege!=null&&free&&!s.parapet&&!strike&&!ranged&&!bow){
            Vec3 postAt=siege.tactics.destination(s,foe,see,d);
            if(postAt!=null){
                dest=postAt;
                shieldPost=s.getOffhandItem().is(Items.SHIELD)&&s.hurtTime<=7;
            }
        }
        if(bow&&s.archery.step!=null)dest=s.archery.step;
        move(s,dest,speed);
        if(ranged)return;
        boolean cover=shieldPost||!s.getOffhandItem().isEmpty()&&d<450&&
            (wall||screen||s.hand.posture>elapsed||!s.friendly()&&s.role==1&&see&&d<64);
        if(cover&&(!strike||s.nextStrike-elapsed>6)){
            if(!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
        }else if(s.isUsingItem())s.stopUsingItem();
        if(strike&&elapsed>=s.nextStrike){
            boolean room=siege==null&&!plan.choke()&&foe instanceof Soldier other&&freeToPursue(orderFor(other));
            blades.start(s,foe,elapsed,false,room);
        }
    }
    void groupOrder() {
        if(town||arena!=null)return;
        selected=(selected+1)%4;report();
    }
    private FieldPennant pennant;
    private FieldOfficers officers;
    private int resumed=-1;
    void relay(Collection<Soldier> recipients){
        if(officers!=null)officers.relay(this,recipients);
    }
    void echoOrder(String name,String words){Net.caption(hero,name,words);}
    boolean signalled(Soldier s){return pennant!=null&&pennant.assigned(s);}
    boolean intercepting(Soldier s){return pennant!=null&&pennant.intercepting(s);}
    boolean regrouping(Soldier s){return courage!=null&&courage.active(s);}
    boolean maySteady(Soldier s){
        return regular()&&confirmUntil<elapsed&&courage!=null&&hero.isAlive()&&hero.level()==level&&
            s.isAlive()&&s.level()==level&&s.role>=0&&s.role<=1&&!s.isPassenger()&&
            commands(s)&&standingOrder(s)==0&&!signalled(s)&&!mustering(s)&&!regrouping(s)&&
            elapsed>=readyAt(s)&&tactics.guarding(s)==null;
    }
    void relieve(Soldier s,Soldier foe){
        if(!s.isAlive()||s.level()!=level)return;
        if(s.marked==foe||s.opponent==foe)disengage(s);
        if(cavalry!=null&&cavalry.circling(s)&&freeToPursue(standingOrder(s)))return;
        if(cavalry!=null)cavalry.clear(s);
        s.repath=0;move(s,null,0);
    }
    private boolean canSignal(){
        return regular()&&arena==null&&hero.isAlive()&&hero.level()==level;
    }
    void signal(){
        if(!canSignal())return;
        if(pennant==null)pennant=new FieldPennant(this,hero,ground,plan,siege,men);
        int previous=pennant.calls();
        pennant.signal(selected);
        if(camp!=null&&pennant.calls()>previous)camp.signal(pennant);
        report();
    }
    void rally(Soldier s){
        if(courage!=null)courage.recall(s,elapsed);
        Bladeplay.recall(s);
        s.runThrough=-1;s.repath=0;s.wheelUntil=0;s.flank=null;
        if(s.hand!=null&&s.hand.cease){
            s.hand.stop();s.hand.cease=false;
            if(s.isUsingItem()&&s.getUseItem().is(Items.SHIELD))s.stopUsingItem();
        }
        if(tactics!=null)tactics.cancel(s);
        if(cavalry!=null)cavalry.clear(s);
        if(s.archery!=null)s.archery.cancel(s);
    }
    /** A stop signal recalls an uncommitted swing, draw, or charge. Launched
     * missiles keep their trajectories. A climber first secures a foothold. */
    private void stopRank(Soldier s){
        disengage(s);
        if(s.hand!=null){s.hand.stop();s.hand.cease=true;}
        if(s.lance!=null)s.lance.halt();
        move(s,null,0);
        if(Motion.delay(s.gesture())>0)s.motion(Motion.CALM);
    }
    private void stand(Soldier s){
        if(s.hand.recover>elapsed)return; // A broken guard still needs its full recovery.
        if(pennant!=null&&s.archery!=null&&pennant.singleVolley(s,elapsed))return;
        if(s.archery!=null&&s.isUsingItem())s.archery.cancel(s);
        if(!s.isUsingItem()&&s.getOffhandItem().is(Items.SHIELD))s.startUsingItem(InteractionHand.OFF_HAND);
        if((elapsed+s.file)%5==0)move(s,null,0);
    }
    /** Suspend only the men receiving this command. Underlying positions,
     * mixed startup orders and the previous rally remain available on G. */
    private void pauseRank(boolean resume){
        int code=resume?FieldOrders.RESUME:FieldOrders.STOP;
        int speakers=officers.speakers(this,code);
        if(pennant!=null)pennant.hush(selected);
        for(Soldier s:men)if(s.isAlive()&&receivesOrder(s)&&s.hand!=null&&s.hand.cease==resume){
            rally(s);
            if(!resume)stopRank(s);
        }
        resumed=resume?selected:-1;
        officers.relay(this,men,code,speakers);
        hero.playSound(SoundEvents.ARMOR_EQUIP_CHAIN,.72f,resume?1.1f:.72f);
        report();
    }
    void order(int value) {
        if(town||arena!=null)return;
        boolean present=false,waiting=false;
        for(Soldier s:men)if(s.isAlive()&&receivesOrder(s)){
            present=true;
            if(s.hand!=null&&s.hand.cease){waiting=true;break;}
        }
        if(!present){report();return;}
        int n=value;
        boolean field=officers!=null;
        if(field){
            if(!regular()||value>FieldOrders.STOP)return;
            if(value<0)n=FieldOrders.next(selected,orders[selected],siege!=null||plan.choke(),
                    hero.isShiftKeyDown(),waiting,resumed==selected);
            if(n==FieldOrders.STOP||n==FieldOrders.RESUME){pauseRank(n==FieldOrders.RESUME);return;}
            resumed=-1;
        }else if(story==null){
            if(value<0)n=(orders[selected]+1)%6;
            if(n<0||n>=6)return;
        }else{
            if(story.down())return;
            if(value<0)n=switch(orders[selected]){case 0->1;case 1,2->3;case 3->6;default->0;};
            if(n!=0&&n!=1&&n!=2&&n!=3&&n!=6)return;
        }
        int speakers=field?officers.speakers(this,n):0;
        if(camp!=null)camp.order(selected);
        if(siege!=null)siege.tactics.order(selected,n);
        if(tactics!=null)tactics.order(selected);
        if(lineup!=null)lineup.replace(selected);
        if(pennant!=null)pennant.cancel(selected);
        anchor=hero.position();
        for(int g=0;g<=3;g++)if(selected==0||g==selected) {
            orders[g]=n;anchors[g]=anchor;headings[g]=hero.getYRot();
        }
        if(n==5&&selected==0){orders[1]=2;orders[2]=4;}
        boolean signalled=false;
        for(Soldier man:men)if(man.isAlive()&&receivesOrder(man)){
            rally(man);
            if(n==FieldOrders.STOP)disengage(man);
            if(!field&&!signalled&&man.marked==null&&!man.isUsingItem()&&man.hand.recover<=elapsed&&man.hand.holdUntil<=elapsed){
                man.motion(Motion.SIGNAL);signalled=true;
            }
        }
        if(field)officers.relay(this,men,n,speakers);
        hero.playSound(SoundEvents.ARMOR_EQUIP_CHAIN,.72f,.73f);
        report();
    }
    private void sparks(LivingEntity foe,Vec3 toward){
        if(elapsed<sparksAt||foe.distanceToSqr(hero)>18*18)return;
        // One short flash on the edge of a shield, never a particle trail.
        sparksAt=elapsed+3;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
            foe.getX()-toward.x*.42,foe.getY()+foe.getBbHeight()*.64,foe.getZ()-toward.z*.42,
            4,.10,.11,.10,.095);
    }
    private boolean regular(){
        return !town&&exercise==null&&operation==null&&deployed&&!settled&&!closed&&!retiring&&!down&&
                ledger==data.state&&ledger.encounter==encounter;
    }
    float counter(Soldier target,DamageSource source,float amount){
        if(siege!=null&&siege.dropping(source))return 0;
        float bonus=blades.counter(target,amount,elapsed);
        if(bonus>0){
            answeredAt=elapsed;answeredId=target.getId();answerSource=source;
        }
        return bonus;
    }
    /** Use the actual post-shield and post-armour damage event. The same
     * target cannot earn credit twice in one tick, even on a sweep. */
    float proficiency(Soldier target,DamageSource source,float amount){
        if(!regular()||!hero.isAlive()||!target.isAlive()||target.level()!=level||source.getEntity()!=hero||
                target.friendly()||target.hand==null||target.hand.field!=blades||siege!=null&&siege.dropping(source))return 0;
        int id=target.getId(),kind;
        var direct=source.getDirectEntity();
        if(direct instanceof Arrow arrow&&arrow.getOwner()==hero)kind=Talents.BOW;
        else if(direct==hero){
            var item=hero.getMainHandItem().getItem();
            if(chargedAt==elapsed&&chargedId==id&&item==Armoury.LANCE.get())kind=Talents.RIDE;
            else if(item!=Armoury.LANCE.get()&&(item instanceof SwordItem||item instanceof AxeItem))kind=Talents.BLADE;
            else return 0;
        }else return 0; // in particular, thrown oil and siege stones
        double range=hero.distanceTo(target);
        if(!proficiency.hit(kind,id,elapsed,range,amount))return 0;
        boolean answer=kind==Talents.BLADE&&answeredAt==elapsed&&answeredId==id&&answerSource==source;
        return ledger.talents.bonus(kind,amount,range,answer);
    }
    float lanceHit(Soldier target){
        if(!mountedLance||town||siege!=null||down||retiring||settled||closed||
           !target.isAlive()||target.level()!=level||target.friendly()||!men.contains(target)||
           !carried(hero,lance)||!lance.aimed(target.getX(),target.getZ())||!lanceLane(hero,target))return 0;
        float bonus=lance.consume(target.getX(),target.getZ());
        if(bonus>0){
            lanceHits++;blockedLance=false;
            if(regular()){
                chargedAt=elapsed;chargedId=target.getId();
                lance.spend(ledger.talents.recovery());
            }
            Vec3 direction=new Vec3(target.getX()-hero.getX(),0,target.getZ()-hero.getZ()).normalize();
            sparks(target,direction);
            level.playSound(null,target.blockPosition(),SoundEvents.PLAYER_ATTACK_KNOCKBACK,SoundSource.PLAYERS,.66f,.82f);
            report();
        }
        return bonus;
    }
    // A spoken count must arrive after, or alongside, its numeric HUD update.
    void objectiveChanged(){if(story!=null)report();}
    private void report(){
        int ours=0,theirs=0,commanded=0,eligible=0;
        if(officers!=null)officers.report.clear();
        Campaign c=data.state;
        for(var s:men)if(s.isAlive()){
            if(s.friendly()){
                ours++;
                if(selected==0||group(s)==selected)eligible++;
                if(receivesOrder(s)){
                    commanded++;
                    if(officers!=null)officers.report.add(group(s),orderFor(s));
                }
            }else if(story==null||!story.unavailable(s))theirs++;
        }
        int mode=siege==null?Net.Field.FIELD:siege.defending?Net.Field.HOLD:Net.Field.STORM;
        int seconds=Math.max(0,(siege==null?300:GateControl.WATCH_SECONDS)-elapsed/20);
        String unit=GROUPS[selected]+(eligible>commanded?" 可指挥"+commanded+"人 友军"+(eligible-commanded)+"人":" "+commanded+" 人");
        String order=commanded>0?ORDERS[orders[selected]]:eligible>0?"友军自领":"无人";
        boolean paused=officers!=null&&officers.report.paused();
        if(officers!=null&&commanded>0){
            order=officers.report.summary(selected);
            if(selected!=0)unit=officers.unit(selected,unit);
        }
        if(pennant!=null){
            pennant.refresh();
            String current=pennant.summary(selected);
            if(current!=null&&commanded>0&&(!paused||pennant.focus()!=null))order=current;
        }
        String title=siege!=null?siege.place+(siege.defending?"防守":"强攻"):
            villageTitle!=null?villageTitle:"野战";
        String task=siege==null?"":siege.status();
        if(elapsed<=105&&siege==null)task=opening.cue;
        if(elapsed<=110&&siege==null&&ours>commanded&&selected==0)task="可指挥 "+commanded+" 人，友军自领 "+(ours-commanded)+" 人";
        if(elapsed<=60&&exercise==null&&operation==null&&siege==null){
            String call=c.roll.opening(c,commanded);
            if(!call.isEmpty())task=call;
        }
        // The live readout already covers ordinary deployment. Only explain
        // a special starting position while the original plan is in force.
        if(lineup!=null&&elapsed>110&&elapsed<=190&&task.isEmpty()&&selected==0&&!paused&&
                (lineup.rear()||lineup.formation.dismounted())&&
                (pennant==null||pennant.calls()==0))task=lineup.notice();
        if(brokenGround&&elapsed<=110)task="营地地势险窄，就地野战";
        if(courage!=null&&task.isEmpty())task=courage.status(elapsed);
        if(officers!=null&&task.isEmpty())task=officers.notice(elapsed);
        if(cavalry!=null&&selected==3&&!mountedLance&&task.isEmpty())task=cavalry.status();
        if(arena!=null){
            title=arena.title();task=arena.hint(elapsed);seconds=arena.seconds(elapsed);
            unit=arena.unit();order=arena.opponent();
        }else if(exercise!=null){title=Practice.HEADER+exercise.title;task=practiceCue();}
        int gauge=siege==null?-1:siege.progress();
        if(camp!=null){
            title="野战　"+Raid.title(c);task=camp.hint();gauge=camp.gauge();
            if(commanded>0&&!paused&&camp.waiting(selected))order="潜伏";
        }
        boolean braced=false;
        if(mountedLance&&(arena==null||arena.ready())&&(task.isEmpty()||lance.gauge()>0||lance.recovering())){
            gauge=lance.gauge();
            braced=!lance.recovering()&&lance.braced();
            task=lance.recovering()?(blockedLance?"受阻，拨马再冲":"命中，拨马再冲"):
                braced?"架枪中，保持直线":gauge==100?"骑枪就绪，按 R 架枪":"骑枪直行五格蓄势";
        }
        if(reliefGate!=null&&task.isEmpty()&&cn.blockcrown.sim.Blockade.radius(hero.getBlockX(),hero.getBlockZ(),reliefGate.site)<=Realm.WALL+12)
            task="正与援军交战，城门紧闭";
        if(operation!=null){
            title=c.mission.title();seconds=operation.left(elapsed);
            task=operation.hint(elapsed);gauge=operation.gauge(elapsed);
        }
        long sun=c.sunTicks()+(operation!=null&&c.mission.type==FieldMission.WATER?elapsed:0);
        if(story!=null){
            mode=Net.Field.CHAPTER;sun=story.sun(sun);
            if(story.scene.ch.cap()==0){
                unit="";order=story.scene.ch.foes==0?"走访":"潜行";
                if(story.scene instanceof KeyHouse house&&house.entered)order="仓内";
            }
        }
        boolean able=commanded>0&&!town&&(story==null||!story.down())&&(officers==null||regular());
        Controls controls;
        if(arena!=null)controls=Controls.arena(arena.watching,arena.done(),arena.ready(),arena.riding);
        else if(exercise!=null)controls=Controls.exercise(exercise,able);
        else if(story!=null&&story.scene.ch.cap()==0)
            controls=Controls.visit(story.scene instanceof KeyHouse house&&house.entered);
        else controls=Controls.ranks(selected,able,canSignal(),paused,pennant!=null&&pennant.pursuing(selected));
        if(braced&&mode==Net.Field.FIELD&&operation==null&&gauge==100)controls=controls.brace();
        Net.field(hero,new Net.Field(mode,title,arena!=null?arena.side:c.career.realm,ours+(arena!=null&&arena.watching?0:1),theirs,seconds,
            unit,order,task,gauge,sun,controls));
    }
    void bash(){
        if(siege!=null){if(!down&&!retiring)siege.bash();return;}
        if(camp!=null&&!down&&!retiring&&camp.press()){report();return;}
        if(operation!=null&&!down&&!retiring&&operation.use(elapsed)){report();return;}
        if(town||down||retiring||!mountedLance||hero.isUsingItem()||!carried(hero,lance))return;
        if(lance.brace()){
            hero.playSound(SoundEvents.ARMOR_EQUIP_LEATHER,.7f,.74f);
            report();
        }
    }
    /** Only R braces the shaft. The ordinary attack binding is left to the player or
     * combat mod. Test the first body along the straight shaft, including our own
     * line, so a charge cannot reach through friends, a closed gate or a ridge. */
    private void brushLance(){
        if(!lance.braced()||hero.isUsingItem()||hero.getAttackStrengthScale(.5f)<.9f)return;
        double best=Double.POSITIVE_INFINITY;
        Soldier struck=null;
        double tipY=hero.getY()+.56;
        for(Soldier s:men){
            if(!s.isAlive()||s.isRemoved()||s.level()!=level)continue;
            double along=lance.contact(s.getX(),s.getZ());
            if(along<0||s.getY()-.55>tipY||s.getBoundingBox().maxY+.62<tipY)continue;
            if(along<best||along==best&&s.friendly()){
                best=along;struck=s;
            }
        }
        if(struck==null||struck.friendly()||!lanceLane(hero,struck))return;

        // One normal player attack. LivingHurtEvent spends the run on a valid hit,
        // including the usual armour and shield handling. No second damage source.
        hero.attack(struck);
        hero.swing(InteractionHand.MAIN_HAND,true);
        if(lance.braced()){
            blockedLance=true;
            lance.spend(LanceRun.RECOVERY);
            report();
        }
    }
    void chopGate(){
        if(siege!=null&&!down&&!retiring&&!closed&&!settled&&hero.level()==level)siege.axes.attack();
    }
    void strikeBlock(BlockPos target){
        if(siege!=null&&!down&&!retiring&&siege.defending&&siege.ladders.chop(target))return;
        if(siege!=null&&!down&&!retiring&&siege.redoubt.contains(target))siege.redoubt.press();
        if(siege!=null&&!down&&!retiring&&!siege.defending&&siege.atDoor(target))siege.axes.press(target);
        if(operation!=null&&!down&&!retiring&&operation.knock(target,elapsed))report();
    }
    void kill(Soldier target){
        if(!target.friendly()&&men.contains(target))kills++;
    }
    void retreat() {
        if(operation!=null&&operation.navalResolved())return;
        if(arena!=null&&!arena.watching&&!arena.done()){
            if(confirmUntil>=elapsed){retiring=true;return;}
            confirmUntil=elapsed+55;
            hero.displayClientMessage(Component.literal("§c再按 M 弃赛，押金不退"),true);return;
        }
        if(town||exercise!=null) { retiring=true; return; }
        if(story!=null){story.requestExit();report();return;}
        if (confirmUntil>=elapsed){retiring=true;withdrewByChoice=true;}
        else {
            confirmUntil=elapsed+55;
            hero.displayClientMessage(Component.literal(operation==null?"§c再次按 M 撤退，按战败结算":"§c再次按 M 离场，按任务失败结算"),true);
        }
    }
    private static boolean lostFromField(Soldier s){
        var reason=s.getRemovalReason();
        return reason!=null&&!reason.shouldDestroy()&&s.getHealth()>0;
    }
    // Installed for disposable proof battles only. Ordinary fields allocate
    // no samples and do not read clocks. All writes are on the server thread.
    static class Probe {
        int size,paths,missed,seeks,candidates,nearby,checked,rays,bodies;
        long logic,logicCpu,navigation;
        long cpu(){return 0;}
        void reset(){
            size=paths=missed=seeks=candidates=nearby=checked=rays=bodies=0;
            logic=logicCpu=navigation=0;
        }
    }
    Probe probe;
    boolean step(){
        var sample=probe;
        if(sample==null)return fieldStep();
        sample.size=men.size();
        long start=System.nanoTime(),cpu=sample.cpu();
        try{return fieldStep();}
        finally{
            sample.logic+=System.nanoTime()-start;
            sample.logicCpu+=sample.cpu()-cpu;
        }
    }
    private boolean fieldStep() {
        if(!deployed||closed)return true;
        if(settled)return operation==null||!operation.navalResolved()||hero.level()!=level||operation.navalAftermath();
        elapsed++;
        if(down||retiring||hero.level()!=level)return true;
        if(reliefGate!=null&&!reliefGate.complete()&&elapsed%10==0)reliefGate.close(true);
        // The dimension transfer replaces LocalPlayer after its first equipment
        // packet. Re-send the server values once, after the equipped pieces
        // have applied their modifiers. Never add a second modifier locally.
        if(elapsed==4)hero.connection.send(new net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket(
            hero.getId(),List.of(hero.getAttribute(Attributes.ARMOR),hero.getAttribute(Attributes.ARMOR_TOUGHNESS),
                hero.getAttribute(Attributes.KNOCKBACK_RESISTANCE))));
        if(story!=null){
            story.begin(elapsed);
            if(story.expired){down=true;return true;}
            if(story.withdrawing){retiring=true;withdrewByChoice=true;return true;}
        }
        ferries.tick(hero.getBlockX(),hero.getBlockZ(),elapsed);
        if(!mounting.isEmpty())mountUp();
        if(arena!=null&&arena.tick(elapsed)){won=arena.won();return true;}
        if(town) {
            if(!walk.survey&&elapsed%5==0)data.setDirty();
            return walk.step();
        }
        boolean outside=Math.max(Math.abs(hero.getX()-plan.x()),Math.abs(hero.getZ()-plan.z()))>
            (story!=null?story.scene.ch.code==ChapterBattle.HART?225:155:siege==null?87:134);
        if(operation==null&&elapsed>20*(siege==null?300:GateControl.WATCH_SECONDS)){
            // The last playable tick still resolves breaches and every sword
            // or missile. A final kill before this tick is a full victory.
            if(siege!=null&&siege.defending&&!outside&&hero.isAlive()&&!siege.objective.taken()){
                for(Soldier s:men)if(!s.friendly()&&s.isAlive()){repulsed=true;break;}
                won=!repulsed;
            }
            return true;
        }
        if(outside){
            hero.stopRiding();retiring=true;return true;
        }
        boolean wasMounted=mountedLance;
        int wasReady=lance.gauge();
        boolean wasRecovering=lance.recovering();
        Horse mount=siege==null&&(arena==null||arena.ready())?lanceHorse(hero):null;
        mountedLance=mount!=null;
        if(mount!=null){
            lance.sample(mount.getId(),mount.getX(),mount.getZ(),mount.getYRot());
            brushLance();
        }else lance.dismount();
        if(charter!=null)charter.tick();
        if(pennant!=null)pennant.tick();
        if(siege!=null)siege.tick(men);
        if(camp!=null)camp.tick(elapsed);
        if(tactics!=null)tactics.tick(elapsed);
        if(courage!=null)courage.tick(elapsed);
        int theirs=0;
        for(Soldier s:men){
            if(!s.isAlive()){
                if(lostFromField(s))return true;
                if(courage!=null)courage.casualty(s,elapsed);
                reserve(s,null);continue;
            }
            if(!s.friendly()&&(story==null||!story.unavailable(s)))theirs++;
            if(story!=null){
                if(story.assist(s))continue;
                if(orderFor(s)==6&&guideFormation(s))continue;
            }
            if(operation!=null&&operation.guide(s,elapsed))continue;
            if(arena!=null&&arena.guide(s,elapsed))continue;
            if(siege!=null&&s.parapet&&(elapsed+s.file)%5==0)siege.route.floor(s);
            if(siege!=null&&siege.guides(s))continue;
            if(camp!=null&&camp.guide(s))continue;
            if(s.hand!=null&&s.hand.cease&&commands(s)){
                if(s.lance!=null)s.lance.dismount();
                stand(s);continue;
            }
            if(courage!=null&&courage.guide(s,elapsed))continue;
            Horse horse=lanceHorse(s);
            if(horse!=null){
                if(s.lance==null)s.lance=new LanceRun();
                var path=cavalry==null?null:cavalry.approach(s);
                if(path==null)s.lance.sample(horse.getId(),horse.getX(),horse.getZ(),horse.getYRot());
                else s.lance.follow(horse.getId(),horse.getX(),horse.getZ(),path);
            }else if(s.lance!=null)s.lance.dismount();
            if(elapsed==12&&s.captain())s.motion(Motion.DRILL);
            if(s.archery!=null&&s.isUsingItem())s.archery.track(s);
            if(s.impactAt>=0&&elapsed>=s.impactAt)impact(s);
            else if(cavalry!=null&&s.impactAt>elapsed&&s.isPassenger())cavalry.guide(s,elapsed);
            int ready=readyAt(s);
            if(elapsed>ready&&!s.isNoAi()&&!blades.busy(s,elapsed,siege==null&&!plan.choke()&&freeToPursue(orderFor(s)))){
                if(cavalry!=null&&s.isPassenger()&&cavalry.contact(s,elapsed))continue;
                if(decisionSlot(s,ready)){
                    firstResponse(s,ready);
                    think(s);
                }
            }
        }
        if(siege!=null&&siege.objective.taken()){won=!siege.defending;return true;}
        if(operation!=null){
            if(operation.tick(elapsed,theirs))return true;
            // Commit before the sinking animation. M, logout or a save
            // during those last frames cannot replay or reverse the result.
            if(operation.navalResolved()){
                report();
                settle();
                return false;
            }
        }else if(arena==null&&theirs==0&&(siege==null||siege.opened||siege.defending)){won=true;return true;}
        if(siege!=null&&(siege.gallery.warningChanged()|siege.fires.alarmChanged())||elapsed%10==1||mountedLance!=wasMounted||wasRecovering!=lance.recovering()||
            (wasReady==100)!=(lance.gauge()==100)||mountedLance&&elapsed%3==0&&wasReady!=lance.gauge())report();
        return false;
    }
    void settle() {
        // A delayed callback must never debit the next engagement or leave its
        // casualty mask armed. In particular, discarded actors are not losses.
        if(!deployed||settled||closed||data.state!=ledger)return;
        settled=true;
        if(engagement!=null&&(ledger.encounter!=encounter||encounter>=ledger.parties.size()||
            ledger.parties.get(encounter)!=engagement))return;
        if(town){walk.finish();data.setDirty();return;}
        if(arena!=null){
            arena.settle(!arena.done()||hero.level()!=level);
            data.setDirty();return;
        }
        if(exercise!=null){
            String result=won?"操演得胜":down?"教头叫停":"收操";
            String notes=switch(exercise){
                case BLADE -> "架开 "+blades.checks+" 次，还击 "+blades.answers+
                    " 次"+(blades.openings>0?"，被破防 "+blades.openings+" 次":"，截招 "+blades.interrupted+" 次");
                case VOLLEY -> "击倒 "+kills+" 人，架开 "+blades.checks+" 次，还击 "+blades.answers+" 次";
                case PASS -> "骑枪命中 "+lanceHits+" 次，击倒 "+kills+" 人";
            };
            data.state.message=Practice.HEADER+exercise.title+"    "+result+"    "+notes;
            data.setDirty();
            return;
        }
        int[] losses=new int[4],watch=new int[4];
        int reserves=0,fallen=0,reserveWing=0,invadingWing=0;
        for(Soldier s:men)if(!s.isAlive()){
            if(story!=null&&s.getHealth()>0&&!lostFromField(s))continue;
            if(lostFromField(s)){
                // A living unit unloading at low simulation distance must not
                // count as a kill, an injury or a victory. Keep the encounter.
                ledger.message=cn.blockcrown.sim.Deployment.TOO_FAR;
                data.setDirty();
                return;
            }
            if(s.watchman||operation!=null&&!s.friendly())watch[s.role]++;
            else if(!s.friendly()){
                fallen++;
                if(s.file>=invaderBreak)invadingWing++;
            }else if(s.auxiliary){
                reserves++;
                if(s.file>=supportBreak)reserveWing++;
            }
            else losses[s.role]++;
        }
        int fallenFriends=0;
        for(int i=0;i<cohort.length;i++)if(cohort[i]!=null&&!cohort[i].isAlive())fallenFriends|=1<<i;
        if(operation==null||ledger.mission.type!=FieldMission.HUNT){
            int n=0,lost=0;
            for(var unit:men)if(unit.rosterId>0){n++;if(!unit.isAlive())lost++;}
            int[] fieldIds=new int[n],outIds=new int[lost],scores=new int[n];
            n=lost=0;
            for(var unit:men)if(unit.rosterId>0){
                fieldIds[n]=unit.rosterId;scores[n++]=unit.victories;
                if(!unit.isAlive())outIds[lost++]=unit.rosterId;
            }
            ledger.roster.field(fieldIds,outIds,scores);
        }
        boolean leftWounded=withdrewByChoice&&
            (story==null||!story.scene.ch.errand()||story.scene.ch.escort())&&
            (losses[0]+losses[1]+losses[2]+losses[3]>0);
        boolean abandoned=leftWounded&&ledger.tales.with(0);
        if(leftWounded&&!won&&!down)ledger.honour.withdraw(ledger);
        boolean waiting=ledger.roll.rollPending();
        if(operation!=null){
            operation.settle(down,retiring||hero.level()!=level,losses,fallenFriends,reserves,watch);
            if(abandoned)departure(ledger,waiting);
            data.setDirty();
            return;
        }
        data.state.roll.fieldLoss(fallenFriends);
        // Unwalled villages still deploy the site's watch. Open battles have
        // actual enemy losses too, including soldiers struck down by allies.
        Campaign.WallReport walls=siege==null?new Campaign.WallReport(watch,0,fallen,false,false,reserveWing,invadingWing):
            new Campaign.WallReport(watch,siege.damageToWall(),fallen,siege.opened,siege.objective.taken(),reserveWing,invadingWing,repulsed);
        var deeds=blades.deeds(lanceHits);
        ledger.talents.settle(ledger,proficiency,deeds);
        ledger.raidLost=camp!=null&&camp.lost&&won;
        try{
            int expected=ledger.battles+1;
            ledger.finishBattle(won,losses,kills,reserves,walls,deeds,retiring&&!down&&!won);
            if(officers!=null&&ledger.battles==expected)officers.record(ledger.fieldRecord,expected);
            if(ledger.raidLost)ledger.message+="。辎重损失 1 份面包";
            if(won&&camp!=null&&camp.mode!=Raid.GUARD)ledger.message+="。匪营已破";
        }finally{ledger.raidLost=false;}
        if(abandoned)departure(ledger,waiting);
        data.setDirty();
    }
    private static void departure(Campaign ledger,boolean waiting){
        String report=ledger.message;
        ledger.stories.warn(ledger,0);
        if(!waiting&&ledger.roll.rollPending())ledger.message=report;
    }
    private void clearOld() {
        // A mounted journey may end far from its starting point. Only scan
        // loaded actors in the private Marches, never load chunks for cleanup.
        var stale=new ArrayList<Entity>();
        for(Entity e:level.getAllEntities()){
            if(e instanceof ServerPlayer||e.isRemoved())continue;
            if (e instanceof Soldier || e instanceof SiegeCart || e.getTags().contains(MOUNT) || e instanceof Arrow
                    || e instanceof ItemEntity || e instanceof ExperienceOrb) stale.add(e);
        }
        stale.forEach(Entity::discard);
    }
    void cleanup() {
        if(closed)return;
        closed=true;
        deployment=null;
        try{
            hero.stopRiding();
            hero.stopUsingItem();
            if(operation!=null)operation.cleanup();
            if(arena!=null)arena.cleanup();
            if(blades!=null)blades.finish(elapsed);
            if(walk!=null)walk.remove();
            if(siege!=null)siege.cleanup();
            if(reliefGate!=null)reliefGate.clear();
            if(tactics!=null)tactics.clear();
            courage=null;
            if(camp!=null)camp.clear();
            if(pennant!=null)pennant.cancel(0);
        }finally{
            lineup=null;
            men.forEach(Entity::discard);
            mounts.forEach(Entity::discard);
            clearOld();
        }
    }
    static boolean restore(ServerPlayer p) {
        CompoundTag root=p.getPersistentData();
        if (!root.contains(BACKUP)) return true;
        CompoundTag t=root.getCompound(BACKUP);
        if (!(t.get("inventory") instanceof ListTag stored)
            || (!stored.isEmpty() && stored.getElementType()!=Tag.TAG_COMPOUND)
            || !t.contains("slot",Tag.TAG_INT) || t.getInt("slot")<0 || t.getInt("slot")>8
            || !t.contains("mode",Tag.TAG_INT) || !t.contains("health",Tag.TAG_FLOAT)
            || !t.contains("x",Tag.TAG_DOUBLE) || !t.contains("y",Tag.TAG_DOUBLE)
            || !t.contains("z",Tag.TAG_DOUBLE) || !Double.isFinite(t.getDouble("x"))
            || !Double.isFinite(t.getDouble("y")) || !Double.isFinite(t.getDouble("z"))
            || !(t.getFloat("health")>0)) {
            p.sendSystemMessage(Component.literal("§c返程记录异常，已保留原始备份。请保存存档副本。"));
            return false;
        }
        if(t.contains("shutter")||t.contains(SiegeLadders.SAVED)||t.contains(SiegeRedoubt.SAVED))
            Siege.restore(p.getServer().getLevel(DIM),t);
        p.stopUsingItem();
        p.closeContainer();
        p.stopRiding();
        p.teleportTo(p.getServer().overworld(),t.getDouble("x"),t.getDouble("y"),t.getDouble("z"),
            t.getFloat("yaw"),t.getFloat("pitch"));
        if (p.level()!=p.getServer().overworld()) {
            p.sendSystemMessage(Component.literal("§c返程受阻，已保留背包。按 M 重试。"));
            return false;
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        p.getInventory().load(stored);
        p.getInventory().selected=t.getInt("slot");
        p.connection.send(new ClientboundSetCarriedItemPacket(t.getInt("slot")));
        p.setGameMode(GameType.byId(t.getInt("mode")));
        p.getFoodData().readAdditionalSaveData(t);
        if(t.contains("effects",Tag.TAG_LIST)){
            p.removeAllEffects();p.clearFire();
            for(Tag raw:t.getList("effects",Tag.TAG_COMPOUND)){
                var effect=net.minecraft.world.effect.MobEffectInstance.load((CompoundTag)raw);
                if(effect!=null)p.addEffect(effect);
            }
            p.setAirSupply(t.getInt("air"));p.setTicksFrozen(t.getInt("cold"));
            p.setAbsorptionAmount(t.getFloat("shieldHearts"));
        }
        p.setHealth(t.getFloat("health"));
        p.experienceLevel=t.getInt("xpLevel");
        p.totalExperience=t.getInt("xpTotal");
        p.experienceProgress=t.getFloat("xpBar");
        p.inventoryMenu.broadcastFullState();
        root.remove(BACKUP);
        return true;
    }
}

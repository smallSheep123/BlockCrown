package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.Raid;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.List;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Isolated survey: a real caravan interception, a walk to the fire, a night
 * approach, and two overnight waits struck by real outlaw parties. Key edges
 * are issued on the client. Victory, damage and losses use normal callbacks. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyRaid {
    private static final int X=7040,Z=5248,DAY=240;
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int phase,age,sent;
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile boolean prepared,active,exit,back,plain;
        volatile String photo,error;
        volatile int taps;
        volatile int pass;
        int t,round,slot,bread,coins,loot,foes,engaged,expiry;
        int used=-1,work=-1,delay=-1;
        boolean intercepted;
        ListTag bag;
        Campaign.Party outlaw;
        Battle battle;
        FieldGround ground;
        CampBattle raid;
        List<Soldier> men;
        void fail(Throwable e){
            if(error==null)error="phase="+phase+" pass="+pass+" t="+t+" "+e;
            active=false;
        }
        Campaign ledger(ServerPlayer p){
            check("raid".equals(System.getProperty("blockcrown.survey"))&&world!=null&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not the survey world");
            Campaign c=CampaignData.get(p).state;
            check(c.seed==143748L,"seed");
            return c;
        }
        void prepare(ServerPlayer p){
            Campaign c=ledger(p);
            t=0;back=false;exit=false;prepared=false;used=work=delay=-1;plain=false;
            round=c.battles;
            if(pass==0){
                check(c.time<120&&c.encounter<0&&c.battles==0,"not a new campaign");
                p.getInventory().setItem(6,new ItemStack(Items.LEATHER,5));
                slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
                c.time=174;c.safeUntil=195;c.troops=new int[]{4,1,0,0};
                c.setFoot(X-102,Z,false);
                var cart=c.parties.get(0);
                outlaw=c.parties.get(4);
                cart.count=3;cart.purse=34;cart.good=0;cart.freight=5;
                outlaw.count=7;outlaw.purse=0;
                outlaw.path.clear();outlaw.destination=-1;
                cart.path.clear();cart.destination=-1;
                outlaw.x=cart.x=Terrain.gridX(X);outlaw.y=cart.y=Terrain.gridY(Z);
                c.command("wait",1,0);
                for(int i=0;i<35&&outlaw.denUntil==0;i++)c.tick();
                c.command("stop",0,0);
                check(cart.count==0&&cart.purse==0&&cart.freight==0&&outlaw.purse==34&&
                    Raid.hours(c,outlaw)==18,"theft failed "+c.message);
                expiry=outlaw.denUntil;
                trace("RAID_CARAVAN t="+c.time+" x="+outlaw.x+" z="+outlaw.y+" purse="+outlaw.purse+" expiry="+expiry);
            }else if(pass==1){
                check(outlaw==c.parties.get(4)&&expiry==outlaw.denUntil,"inspect replaced party");
                c.troops[2]=FieldSignals.CAP+2;
                c.command("wait",2,0);
                for(int i=0;i<160&&!c.paused;i++)c.tick();
                c.command("chase",4,0);
                for(int i=0;i<160&&!c.paused;i++)c.tick();
                check(c.encounter==4&&Raid.mode(c)==Raid.STEAL,"chase "+c.message+" t="+c.time);
            }else{
                int id=pass+3;
                c.troops[2]=0; // Restore the original five-man watch for both defensive runs.
                c.time=Math.max(202,c.time+1);c.safeUntil=0;
                c.setFoot(X,Z,false);
                outlaw=c.parties.get(id);
                outlaw.count=7;outlaw.path.clear();outlaw.destination=-1;outlaw.denUntil=0;
                outlaw.inactiveUntil=0;outlaw.purse=0;outlaw.x=c.x+.8;outlaw.y=c.y;
                c.command("wait",6,0);
                for(int i=0;i<40&&!c.paused;i++)c.tick();
                check(c.encounter==id&&Raid.mode(c)==Raid.GUARD&&c.raidWatch&&c.waitUntil<0,
                        "night watch "+c.encounter+" "+c.message);
            }
            if(pass!=0){
                check(Raid.layout(c)!=null,"no ground");
                c.cargo[0]=9;c.gear.worn=new int[]{3,3,2,2,0};
                c.morale=89;foes=outlaw.count;loot=8+foes*4+outlaw.purse;
                coins=c.gold;bread=c.cargo[0];engaged=c.time;
                trace("RAID_APPROACH id="+c.encounter+" mode="+Raid.mode(c)+" t="+c.time+" men="+c.count()+" foes="+foes);
            }
            Net.sendView(p,c,0);prepared=true;
        }
        void face(ServerPlayer p,Vec3 from,Vec3 to){
            Vec3 delta=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),
                    (float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);check(battle!=null&&battle.town==(pass==0),"wrong field");
            ground=(FieldGround)member(battle,"ground");
            if(pass==0){
                face(p,ground.required(X+7,Z-10),new Vec3(X+.5,ground.required(X,Z).y+1.04,Z+1));
                plain=true;
            }else{
                men=(List<Soldier>)member(battle,"men");
                raid=(CampBattle)member(battle,"camp");
                check(raid!=null&&raid.mode==(pass==1?Raid.STEAL:Raid.GUARD),"ordinary field instead of camp");
                check(raid.camp.rack.isAlive()&&raid.camp.rack.stones()==1&&!raid.sleeping.isEmpty(),"no guard or sleepers");
                check(men.stream().filter(s->!s.friendly()).count()==foes,"added men");
                int coats=0;
                for(var s:men)if(!s.friendly()&&s.role!=2){
                    check(s.occupation()==0&&s.side()==-1&&!s.captain()&&s.face()<8,"wrong raider identity");
                    coats|=1<<(s.face()%3);
                }
                check(coats==7,"missing raider coats");
                trace("RAID_CAMP pass="+pass+" tick="+battle.time()+" horn="+raid.camp.horn+
                        " wagon="+raid.camp.wagon+" sleeping="+raid.sleeping.size()+" watch="+raid.watch.size());
                if(pass==1){
                    check(raid.quiet()&&raid.waiting(),"immediate detection");
                    silentVolley(p);
                }
                if(pass==3)standBack(p);
            }
            active=true;
        }
        /** Cancel within the same server tick to leave the horn scenario
         * undisturbed. Selection still uses the full server reticle ray. */
        void silentVolley(ServerPlayer p){
            var line=(FieldPlan)member(battle,"plan");
            var target=raid.watch.get(0);
            var bows=men.stream().filter(s->s.friendly()&&s.role==2).toList();
            check(bows.size()==FieldSignals.CAP+2,"missing archers");
            for(int i=0;i<bows.size();i++){
                int side=-8+2*i;
                var at=ground.required(line.bx(side,5),line.bz(side,5));
                battle.reposition(bows.get(i),at,line.yaw());
            }
            var guest=bows.get(2);
            var start=p.position();
            float yaw=p.getYRot(),pitch=p.getXRot();
            guest.auxiliary=true;
            try{
                check(!battle.commands(guest),"not a guest");
                face(p,ground.required(line.bx(-4,7),line.bz(-4,7)),target.getBoundingBox().getCenter());
                battle.signal();
                var flag=(FieldPennant)member(battle,"pennant");
                check(flag!=null&&flag.focus()==target&&flag.shooters()==FieldSignals.CAP,"night mark failed");
                int awake=0;
                for(Soldier s:men)if(s.friendly()&&!raid.guide(s)){
                    check(s!=guest&&s.role==2&&flag.assigned(s),"unselected ally broke cover");
                    awake++;
                }
                check(awake==FieldSignals.CAP&&raid.waiting(FieldSignals.INFANTRY)&&
                        !raid.waiting(FieldSignals.ARCHERS),"night formation released");
                flag.cancel(0);
                check(raid.waiting()&&raid.quiet(),"recalled volley left guard awake");
                trace("RAID_VOLLEY selected="+awake+" bows="+bows.size()+" guest=held infantry=held recalled=true");
            }finally{
                guest.auxiliary=false;
                p.connection.teleport(start.x,start.y,start.z,yaw,pitch);
            }
        }
        void standBack(ServerPlayer p){
            Vec3 retreat=ground.required(X-14,Z);
            face(p,retreat,raid.camp.wagon.add(0,1,0));
            battle.order(3);
            for(Soldier s:men)if(s.friendly()&&!s.seated())battle.reposition(s,ground.required(X-16,Z+2+s.file),-90);
        }
        void beside(ServerPlayer p){
            Vec3 post=raid.camp.horn;
            for(int[] delta:new int[][]{{0,-3},{1,-3},{-1,-3},{0,3},{0,-2},{-2,-1},{2,-1},{-2,1},{2,1},{0,2}}){
                Vec3 a=ground.exact((int)Math.floor(post.x)+delta[0],(int)Math.floor(post.z)+delta[1],true);
                if(a==null||a.distanceToSqr(post)>10.6||men.stream().anyMatch(s->s.distanceToSqr(a)<3.1))continue;
                face(p,a,post.add(0,1.02,0));
                if(raid.camp.close(p))return;
            }
            throw new AssertionError("no usable side of rack "+post);
        }
        void finishFight(ServerPlayer p){
            for(Soldier s:men)if(!s.friendly()&&s.isAlive()){
                s.stopUsingItem();s.invulnerableTime=0;
                s.hurt(p.damageSources().playerAttack(p),160);
                if(s.isAlive())s.hurt(p.damageSources().genericKill(),160);
                check(!s.isAlive(),"enemy not defeated");
            }
            active=false;exit=true;
        }
        void step(ServerPlayer p){
            t++;
            check(t<360&&field(p)==battle,"trial timed out or departed "+t);
            p.setHealth(p.getMaxHealth());
            if(pass==0){
                if(t==79){
                    int canvas=0,horn=0,actors=0,seated=0,carts=0;
                    for(var e:ground.level.getAllEntities()){
                        if(e instanceof Soldier s){actors++;if(s.seated())seated++;}
                        if(e instanceof SiegeCart v){
                            if(v.cargo()==SiegeCart.CANVAS)canvas++;
                            if(v.cargo()==SiegeCart.HORN)horn++;
                            if(v.cargo()==SiegeCart.SACKS)carts++;
                        }
                    }
                    trace("RAID_INSPECT tents="+canvas+" horn="+horn+" men="+actors+" seats="+seated+" wagons="+carts);
                    check(canvas>0&&horn==1&&actors>=4&&seated>=2&&carts==1,"no physical camp");
                    photo="raid-camp";
                }
                if(t==92)plain=false;
                if(t==101){active=false;exit=true;}
                return;
            }
            if(pass<=2){
                if(t==5)beside(p);
                if(t==15)photo=pass==1?"raid-horn":"raid-watch";
                if(t==22)taps++;
                if(used<0&&(pass==1?raid.cut:raid.sleeping.isEmpty())){
                    check(t>=22&&t<=50,"premature awakening");
                    used=t;taps++;
                    trace("RAID_R pass="+pass+" cut="+raid.cut+" t="+t+" sleeping="+raid.sleeping.size());
                    if(pass==2)standBack(p);
                }
                if(t>50)check(used>0,"R rejected "+raid.hint());
                if(pass==1){
                    if(used>=0&&t-used==26){
                        check(!raid.sleeping.isEmpty()&&raid.camp.rack.stones()==0,"no delay after cutting");
                        delay=raid.sleeping.size();photo="raid-silence";
                    }
                    if(used>=0&&t-used==43){check(delay>0,"not held");finishFight(p);}
                    return;
                }
            }
            if(raid.heat>0&&work<0){
                work=t;
                Vec3 w=raid.camp.wagon;
                Vec3 shot=ground.required((int)Math.floor(w.x)+2,(int)Math.floor(w.z)-6);
                check(shot.distanceToSqr(w)>15,"camera blocked the raider");
                face(p,shot,w.add(1,1.02,0));
                trace("RAID_TORCH pass="+pass+" attacker="+raid.thief.getId()+" t="+t+" at="+raid.thief.position());
            }
            if(work<0&&t>190)throw new AssertionError("no real threat "+raid.hint());
            if(work<0)return;
            if(t-work==13)photo=pass==2?"raid-counter":"raid-torch";
            if(pass==3&&t-work==47&&raid.lost)photo="raid-burn";
            if(pass==2){
                if(t-work==18){
                    check(raid.heat>=13&&raid.thief!=null,"no fire action");
                    var target=raid.thief;
                    target.stopUsingItem();
                    check(target.hurt(p.damageSources().playerAttack(p),60),"failed interruption");
                }
                if(t-work>=25){
                    check(!raid.lost&&raid.heat==0&&raid.thief==null,"stolen after interruption");
                    intercepted=true;finishFight(p);
                }
            }else if(raid.lost&&t-work>=54){
                check(intercepted,"guard not exercised");finishFight(p);
            }
        }
        void verify(ServerPlayer p){
            Campaign c=ledger(p);
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(field(p)==null&&c.encounter<0&&!c.raidLost&&c.battles==round+(pass==0?0:1),"duplicate result");
            for(var e:ground.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            if(pass!=0){
                check(outlaw.count==0&&outlaw.denUntil==0&&c.gold==coins+loot,"party/purse");
                check(c.cargo[0]==bread+1+foes/3-(pass==3?1:0),"bread "+c.cargo[0]);
                check(outlaw.inactiveUntil>=engaged+(pass==1?5:2)*DAY&&
                        outlaw.inactiveUntil<=engaged+(pass==1?7:4)*DAY,"wrong regroup");
                for(Soldier s:men)check(!s.seated(),"seated on exit");
                trace("RAID_LEDGER pass="+pass+" loot="+loot+" food="+(c.cargo[0]-bread)+
                        " rest="+((outlaw.inactiveUntil-engaged)/DAY)+" lost="+raid.lost);
            }
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        Trial r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.step(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial r,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}});
    }
    private static void press(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.bash")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing R key");
    }
    private static void next(){phase++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=phase=sent=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(phase==3?680:360))r.fail(new AssertionError("phase "+phase));
        if(r.error!=null){trace("RAID_ERROR "+r.error);trace("RAID_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(phase){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=21&&r.prepared){Net.send(r.pass==0?"inspect":"fight",r.pass==0?4:0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    mc.options.hideGui=r.plain;
                    while(sent<r.taps){press(mc);sent++;}
                    if(r.photo!=null){String k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){if(r.pass==0)Net.send("open",0,0);next();}
                }
                case 4->{if(mc.screen instanceof CampaignScreen){drive(mc,r,r::verify);next();}}
                case 5->{if(r.back){
                    if(++r.pass<4){phase=age=0;return;}
                    trace("RAID_END theft=true watch=true horn=true interruption=true loss=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}

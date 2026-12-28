package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Tourney;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.Tourney.*;

/** Scratch town only. Walk through one observed bout and all three rounds
 * via network commands. A controlled server strike tests the real last-hit
 * referee; the survey never writes the score, wager, bracket or result. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyTourney {
    private static volatile Trial current;
    private static int phase,age;
    private static CameraType camera;
    private static boolean hidden;
    private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    static final class Trial {
        final String world=Survey.scratch;
        volatile String error,photo;
        volatile boolean ready,active,back,exit,checked;
        volatile int round=-1;
        private ServerPlayer owner;
        private Battle battle;
        private TourneyArena arena;
        private ListTag bag;
        private int selected,army,games,heroCount,clock;
        private float health;
        private boolean recorded;
        void fail(Throwable e){active=false;error=e.toString();}
        void safe(ServerPlayer p){
            check("tourney".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP)&&SurveyEngines.field(p)==null,"not a fresh arena");
        }
        void prepare(ServerPlayer p){
            safe(p);
            var c=CampaignData.get(p).state;
            check(c.time<240&&c.encounter<0&&c.tourney.championships()==0,"not scratch campaign");
            var home=Realm.PLACES[1];
            c.setFoot(home.bx(),home.bz(),false);c.gold=250;c.renown=2;c.paused=true;
            var lord=Dominion.lord(c,0);
            lord.x=c.x;lord.y=c.y;lord.expedition=false;lord.camp=-1;
            check(c.tourney.open(c,1)&&c.tourney.noble(c,1)==0,"missing host");
            selected=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            owner=p;health=p.getHealth();army=c.count();games=c.battles;clock=c.time;heroCount=lord.count;
            Net.sendView(p,c,0);ready=true;
        }
        void observe(ServerPlayer p){
            if(p!=owner)return;
            var session=SurveyEngines.field(p);
            if(session==null)return;
            if(battle==null){
                battle=session;arena=(TourneyArena)SurveyEngines.member(session,"arena");
                check(arena!=null&&arena.host==1&&arena.watching==(round<0)&&arena.round==Math.max(0,round),"wrong bout");
                check(((List<?>)SurveyEngines.member(arena,"crowd")).size()>=9&&arena.judge.isAlive(),"no spectators");
                check(arena.red.isAlive()&&arena.red.face()==(round==2?8:arena.red.face()),"missing lord");
                if(round<0)check(arena.blue!=null&&p.isSpectator(),"invalid stand");
                trace("TOURNEY_START round="+round+" host="+arena.side+" rival="+arena.rival+" at="+arena.entry+" centre="+arena.centre);
                recorded=false;
            }
            int t=battle.time();
            check(t<=450,"stalled "+round+" t="+t+" at="+p.position()+" rival="+arena.red.position());
            if(t>=72&&!recorded){
                photo=round<0?"tourney-stands":round==0?"tourney-duel":round==1?"tourney-horse":"tourney-lord";
                recorded=true;
            }
            if(round<0){
                if(t>145||arena.done()){
                    check(arena.red.isAlive()&&arena.blue.isAlive(),"lethal display");
                    active=false;exit=!arena.done();
                }
                return;
            }
            if(arena.done()){
                check(arena.won()&&arena.red.isAlive()&&arena.red.getHealth()==1,"not a yield");
                trace("TOURNEY_YIELD round="+round+" at="+t+" target="+arena.red.face()+" alive=true");
                active=false;return;
            }
            if(!arena.ready()||t<80)return;
            if(round==1)check(p.isPassenger()&&arena.red.isPassenger(),"lost saddle");
            if(p.distanceToSqr(arena.red)>16||!p.hasLineOfSight(arena.red)||t%7!=0)return;
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
            arena.red.hurt(p.damageSources().playerAttack(p),88f);
        }
        void confirm(ServerPlayer p){
            safe(p);
            var c=CampaignData.get(p).state;
            check(battle!=null&&arena!=null&&recorded,"never saw the field");
            check(c.here==1&&c.time==clock&&c.count()==army&&c.battles==games&&Dominion.lord(c,0).count==heroCount,"campaign changes");
            check(p.getHealth()==health&&!p.isPassenger()&&p.getInventory().selected==selected&&bag.equals(p.getInventory().save(new ListTag())),"restoration");
            for(var actor:p.getServer().getLevel(Battle.DIM).getAllEntities())check(actor.isRemoved()||
                    !(actor instanceof Soldier||actor.getTags().contains(Battle.MOUNT)),"lingering "+actor);
            check(c.tourney.valid(c)&&c.tourney.championships()==(round==2?1:0),"prize");
            check(c.tourney.host()==(round==0||round==1?1:-1)&&c.tourney.round()==(round==0||round==1?round+1:0),"progress");
            check(c.gold==(round<0?250:250-FEE+(round+1)*30+(round==2?PRIZE:0))&&c.renown==(round==2?2+FAME:2),"purse "+c.gold);
            for(int i=0;i<3;i++)check(c.talents.lastGain(i)==0,"show bout learned skill");
            trace("TOURNEY_BACK round="+round+" purse="+c.gold+" fame="+c.renown+" result="+c.message);
            battle=null;arena=null;exit=false;back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial r,Consumer<ServerPlayer> worker){
        SurveyTowns.drive(mc,p->{try{worker.accept(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}});
    }
    private static void go(int next){phase=next;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();phase=age=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var r=current;
        if(++age>(phase==3?820:320))r.fail(new AssertionError("phase "+phase+" round "+r.round));
        if(r.error!=null){
            trace("TOURNEY_ERROR "+r.error);trace("TOURNEY_END errors=1");restore(mc);mc.stop();return;
        }
        try{
            if(phase==3){
                if(live(mc)){
                    if(age%16==0)mc.getToasts().clear();
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){r.exit=false;Net.send("open",0,0);}
                }
                if(!r.active&&mc.screen instanceof CampaignScreen){
                    drive(mc,r,r::confirm);go(4);
                }
                return;
            }
            if(!(mc.screen instanceof CampaignScreen screen))return;
            var c=(Campaign)SurveyEngines.member(screen,"c");
            int key=c.tourney.packet(c,1);
            switch(phase){
                case 0->{if(age>=18){drive(mc,r,r::prepare);go(1);}}
                case 1->{
                    if(!r.ready||c.here!=1||c.gold!=250)return;
                    screen.showPage(37);go(2);
                }
                case 2->{
                    if(age==12)capture("tourney-open");
                    if(age==24){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                        r.active=true;Net.send("tourney",WATCH,key);go(3);
                    }
                }
                case 4->{
                    if(!r.back||age<10)return;
                    check((int)SurveyEngines.member(screen,"tab")==37,"return tab");
                    r.back=false;
                    if(++r.round==3){go(7);return;}
                    if(r.round==0){Net.send("tourney",JOIN,key);Net.send("tourney",JOIN,key);}
                    go(5);
                }
                case 5->{
                    if(c.tourney.host()==1&&c.tourney.round()==r.round&&age>=6){
                        Net.send("tourney",LARGE,key);Net.send("tourney",SMALL,key);go(6);
                    }
                }
                case 6->{
                    if(c.tourney.bet()!=30)return;
                    if(age==15&&r.round==2)capture("tourney-wager");
                    if(age>=24){r.active=true;Net.send("tourney",ENTER,key);go(3);}
                }
                case 7->{
                    if(age==10)capture("tourney-champion");
                    if(age>=22){
                        trace("TOURNEY_END observed=1 fights=3 mounted=true champion=true errors=0");
                        restore(mc);Survey.complete(mc);
                    }
                }
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}

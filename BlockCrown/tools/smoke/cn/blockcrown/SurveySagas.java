package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.sim.ChapterBattle.*;

/** Compiled only for runClient. Isolated singleplayer worlds, genuine tickets
 * and entity damage. No writing progress, stage or result from the test. */
public final class SurveySagas {
    private static int index,phase,wait,serial,kind,shots;
    private static String world,mode;
    private static boolean observing;
    private static volatile String error;
    private static volatile boolean ready;
    private static volatile Case active;
    private static int[] codes;
    private static final class Case {
        final int code;
        final SurveyTrail trail=new SurveyTrail();
        final SurveyTide tide=new SurveyTide();
        final SurveyTrack track=new SurveyTrack();
        final SurveyErrand errand=new SurveyErrand();
        Battle field;
        int ticks,previous=-1,done=-1,step,at,loss,inventory;
        volatile int sceneAge;
        volatile String snap="";
        String captured="";
        ListTag bag;
        boolean paused,spotted,assisted;
        Case(int code){this.code=code;}
    }
    static boolean owns(String key){
        return switch(key){
            case "sagas","oaks","trail","crossroads","escapes","cavalcade","sail","shoal","traces","crosscheck","depart","blueflag","recalled","warrants","alarm","captured","witnesses","archives","track"->true;
            default->false;
        };
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Object read(Class<?> type,Object owner,String name){
        try{
            var field=type.getDeclaredField(name);field.setAccessible(true);return field.get(owner);
        }catch(ReflectiveOperationException e){throw new AssertionError(name,e);}
    }
    private static Battle session(ServerPlayer p){
        return (Battle)((Map<?,?>)read(CampaignServer.class,null,"FIELDS")).get(p.getUUID());
    }
    private static void phase(int next){phase=next;wait=0;}
    private static boolean scratch(ServerPlayer p){
        return world.equals(Survey.scratch)&&mode.equals(System.getProperty("blockcrown.survey"))&&
            p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
            .getFileName().toString().equals(world);
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> fn,int next){
        ready=false;phase(next);
        SurveyTowns.drive(mc,p->{
            try{check(scratch(p),"wrong world");fn.accept(p);ready=true;}
            catch(Throwable ex){ex.printStackTrace();error=ex.toString();}
        });
    }
    private static void prepare(ServerPlayer p){
        int code=codes[index];
        check(p.getServer().overworld()==p.level()&&session(p)==null&&
                !p.getPersistentData().contains(Battle.BACKUP),"unclean state");
        var source=CheckManuscript.openEngagement(code);
        if(mode.equals("warrants")&&code==KEYS){
            source.sites.get(24).faction=5;
            check(!ChapterTasks.heldPass(source),"occupied fortress");
        }
        check(source.mission.chapter.code==code&&p.getServer().overworld().getSeed()==source.seed,"ticket seed "+source.seed);
        var tag=new CampaignData(source).save(new CompoundTag());
        CampaignData copy=CampaignData.load(tag);
        var c=copy.state;
        check(c.mission.valid(c)&&c.mission.chapter.code==code&&c.mission.chapter.own==source.mission.chapter.own,"saved ticket");
        String name="blockcrown_"+p.getStringUUID();
        p.getServer().overworld().getDataStorage().set(name,copy);
        copy.setDirty();
        var t=new Case(code);
        t.bag=p.getInventory().save(new ListTag());
        t.inventory=p.getInventory().selected;
        serial=c.mission.serial;kind=c.mission.type;
        check(CampaignData.get(p).state==c,"test account");
        trace("SAGA_TICKET id="+code+" serial="+serial+" site="+c.mission.site+" force="+
            c.mission.allowed(c)+"+"+c.mission.escorts()+" vs "+c.mission.chapter.foes+" message="+c.message);
        Net.sendView(p,c,0);
        active=t;
    }
    private static void move(ChapterScene op,Vec3 p,Vec3 to){
        Vec3 v=to.subtract(p);
        float yaw=TrailRoad.yaw(v);
        float pitch=(float)Math.toDegrees(Math.atan2(1.28-v.y,Math.max(.12,v.horizontalDistance())));
        op.hero.teleportTo(op.level,p.x,p.y,p.z,yaw,pitch);
        op.hero.setDeltaMovement(Vec3.ZERO);op.hero.fallDistance=0;
    }
    private static boolean drop(ChapterScene op,Soldier s){
        if(s.friendly()||!s.isAlive()||op.casualty(s)||op.repelled(s)||op.routing(s))return false;
        s.stopUsingItem();s.invulnerableTime=0;
        s.hurt(op.hero.damageSources().playerAttack(op.hero),256);
        return op.casualty(s);
    }
    private static void clear(ChapterScene op){
        for(Soldier s:op.men){
            if(op.fallen()>=op.ch.breakAt())break;
            drop(op,s);
        }
    }
    private static void runKeep(Case t,KeepOperation op,int age){
        var p=op.hero;
        p.setHealth(p.getMaxHealth());p.getFoodData().setFoodLevel(20);
        if(age==1){
            check(op.men.stream().filter(s->s.friendly()).count()==op.ch.own,"count");
            check(!p.isInWall()&&p.distanceToSqr(op.goal)>15,"spawn");
            trace("SAGA_KEEP id="+t.code+" from="+p.position()+" to="+op.goal);
        }
        if(age==42)t.snap="entry";
        switch(t.code){
            case STORE->{
                if(age==67){
                    move(op,op.ladders,op.stairs);
                    op.battle.bash();
                }
                if(age==90)t.snap="flank";
                if(age==608){
                    check(op.stage==1,"flank did not reach door");
                    move(op,op.post[0],op.post[1]);
                    op.battle.bash();
                }
                if(age==645){
                    move(op,op.post[1],op.ruler.position());op.battle.bash();
                    op.ruler.stopUsingItem();op.ruler.hurt(p.damageSources().playerAttack(p),128);
                    check(op.ruler.isAlive()&&op.ruler.getHealth()>=op.ruler.getMaxHealth()*.09f,"ruler");
                }
                if(age==671)clear(op);
                if(age==720){
                    check(op.stage==2&&op.routed,"stand down");
                    move(op,op.floor(.4,13),op.goal.add(0,1,0));
                }
                if(age==740)t.snap="door";
                if(age>=720&&age%3==0)op.battle.hold(true);
            }
            case SEAL->{
                if(age==69)for(Soldier s:op.men){
                    if(op.fallen()>=(op.ch.foes+3)/4)break;
                    drop(op,s);
                }
                if(age==103){
                    check(op.stage==1,"hall unopened");
                    move(op,op.floor(-1,10),op.goal);
                    check(op.ruler.isInvulnerable(),"regent not protected");
                }
                if(age==132)t.snap="steps";
                if(age==382)move(op,op.floor(0,14),op.goal);
                if(age==450)t.snap="charge";
                if(age==498){
                    check(op.chargeAt>600,"shield cadence");
                    clear(op);
                }
                if(age==523)move(op,op.floor(0,15),op.goal.add(0,.42,0));
                if(age==548)t.snap="seal";
                if(age>=534&&age%3==0)op.battle.hold(true);
            }
            case OAK->{
                if(age==64||age==148||age==233){
                    var target=op.men.stream().filter(s->!s.friendly()).findFirst().orElseThrow();
                    Vec3 eye=target.position();move(op,eye.add(0,0,-1.9),eye.add(0,1,0));
                    op.battle.bash();
                    if(age==233)check(op.repelled(target),"nonlethal dispersal");
                }
                if(age==244){
                    int n=op.fallen();clear(op);
                    check(op.fallen()>n&&op.dead==0,"oak wounds");
                }
                if(age==249)op.battle.order(1);
                if(age>259&&op.progress<3){
                    if(!op.routed&&op.progress>=1)clear(op);
                    if((age%180)==0)trace("OAK_TREE n="+op.progress+" player="+p.position()+" at="+op.trees[op.progress]+
                            " gauge="+op.gauge()+" wounded="+op.fallen()+" dispersed="+op.routed);
                    if(t.step!=op.progress+1||p.distanceToSqr(op.trees[op.progress])>12.5&&age%20==0){
                        boolean first=t.step!=op.progress+1;
                        t.step=op.progress+1;
                        Vec3 tree=op.trees[op.progress];
                        move(op,op.point((op.progress-1)*3,op.progress==1?18:17),tree.add(0,1.5,0));
                        if(first)t.at=age;
                    }
                    if(age==t.at+43&&t.step==1)t.snap="axe";
                    if(age%3==0)op.battle.hold(true);
                }
                if(op.progress==3&&(t.step!=4||p.distanceToSqr(op.goal)>64&&age%20==0)){
                    t.step=4;op.battle.hold(false);
                    move(op,op.point(0,26),op.goal.add(0,1,0));
                    t.snap="road";
                }
            }
        }
        check(age<4100,"keep timeout "+op.hint()+" @"+op.hero.position());
    }
    private static void rescue(Case t,ChapterScene op,int tick){
        Battle b=op.battle;ServerPlayer p=op.hero;
        if(tick==16){
            var helper=op.men.stream().filter(s->s.friendly()).findFirst().orElseThrow();
            b.reposition(helper,p.position().add(1.4,0,0),0);
            p.invulnerableTime=0;p.hurt(p.damageSources().genericKill(),512);
        }
        if(tick==32){
            check(b.chapter().down(),"rescue not active");t.snap="rescue";
        }
        if(tick==148){
            check(!b.chapter().down()&&p.getHealth()>0,"no help");t.assisted=true;
            b.retreat();
            move(op,b.chapter().banner,op.hero.position());
        }
        if(tick>154&&tick%3==0)b.hold(true);
        check(tick<350,"withdrawal failed");
    }

    @SubscribeEvent public static void step(TickEvent.PlayerTickEvent event){
        var t=active;
        if(t==null||error!=null||event.phase!=TickEvent.Phase.START||
                !(event.player instanceof ServerPlayer p)||!scratch(p))return;
        var b=session(p);
        if(b==null)return;
        try{
            check(b.inChapter()&&b.chapter().scene.ch.code==t.code,"wrong operation");
            var op=b.chapter().scene;
            t.field=b;
            int age=++t.ticks;
            if(age==9||age==62){
                var old=CampaignData.load(CampaignData.get(p).save(new CompoundTag())).state;
                check(old.mission.active()&&old.mission.chapter!=op.ch&&
                      old.mission.chapter.fallen==0&&old.mission.chapter.stage==0,"unsettled save");
            }
            if(t.previous!=op.stage||t.done!=op.progress){
                t.previous=op.stage;t.done=op.progress;
                trace("SAGA_STEP id="+t.code+" elapsed="+age+" stage="+op.stage+" progress="+op.progress+" "+op.hint());
            }
            if(mode.equals("escapes"))rescue(t,op,age);
            else if(op instanceof KeepOperation keep)runKeep(t,keep,age);
            else if(op instanceof TrailOperation trail){
                t.trail.tick(trail,age);
                if(age==switch(t.code){case SNARE->65;case REINS->95;case WITNESS->180;case CONVOY->75;case GRAIN->85;default->110;})t.snap="road";
                if(t.code==SNARE&&op.stage==4)t.snap="catch";
                if(t.code==IRON&&op.extra==12)t.snap="relief";
            }else if(op instanceof TideOperation tide){
                t.tide.tick(tide,age);
                if(age==switch(t.code){case TIDE->140;case HART->270;default->50;})t.snap="field";
                if(t.code==HART&&tide.stage==3&&age>452)t.snap="deer";
                if(t.code==PRISONER&&age==105)t.snap="sair";
            }else if(op instanceof TrackOperation track){
                t.track.tick(track,age);
                if(t.code==TRACK&&(age==76||age==185||age==325))t.snap=age==76?"fork":age==185?"patrol":"saddle";
                if(t.code==BELLTOWER&&age==170)t.snap="tower";
            }else if(op instanceof ErrandOperation errand){
                t.snap=t.errand.tick(errand,age,mode);
            }else throw new AssertionError("unhandled scene");
            t.sceneAge=age;
        }catch(Throwable ex){ex.printStackTrace();error=ex.toString();}
    }
    private static void verify(ServerPlayer p){
        Case t=active;
        var data=CampaignData.get(p);
        var c=data.state;
        check(session(p)==null&&p.getServer().overworld()==p.level()&&
            p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
            !p.getPersistentData().contains(Battle.BACKUP),"overworld");
        check(t.bag.equals(p.getInventory().save(new ListTag()))&&t.inventory==p.getInventory().selected,"inventory");
        check(!c.mission.active()&&c.encounter<0&&c.mission.valid(c)&&c.stories.valid(c),"unsettled "+c.message);
        check(t.field!=null,"no field");
        var op=t.field.chapter().scene;
        var receipt=op.ch;
        var field=(FieldOperation)read(Battle.class,t.field,"operation");
        int result=(int)read(FieldOperation.class,field,"outcome");
        // outcome is only the scene's return value. Battle may have stopped it
        // before its next tick, and an injury during an errand means capture.
        if(t.field.down)result=receipt.errand()?FieldMission.FAILURE:FieldMission.INJURY;
        else if(t.field.retiring)result=FieldMission.WITHDRAW;
        check(op.men.stream().noneMatch(Soldier::isAlive),"orphan soldiers");
        if(op instanceof ErrandOperation err){
            check(result==(SurveyErrand.viaFlag(mode)?FieldMission.WITHDRAW:t.errand.expected(mode,t.code)),"result "+result+" "+err.hint());
            t.errand.verify(c,err,mode);
            if(t.code==LEDGER&&(!SurveyErrand.viaFlag(mode)||mode.equals("blueflag"))){
                String actual=c.message;
                check(actual.startsWith("老温《第七辆》\n")&&
                    c.log.stream().filter(line->line.contains(actual)).count()==1,"lost ledger message "+c.message);
                trace("SAGA_NOTICE retained=true laterReports="+c.log.stream().takeWhile(line->!line.contains(actual)).count());
            }
        }else if(mode.equals("escapes")){
            check(t.assisted&&c.mission.chapter==null&&p.getForcedPose()==null,"aid");
        }else{
            check(result==FieldMission.SUCCESS,"result "+result+" @"+t.ticks+" "+op.hint());
            if(t.code==SEAL){
                check(c.sites.get(36).faction==Dominion.AMBER&&c.domain.hostile(Dominion.AMBER,6),"breakaway");
                check(receipt.foes-receipt.fallen==Dominion.lord(c,12).count,"army survivors");
            }
            if(t.code==OAK)check(receipt.dead==0&&receipt.progress==3,"forest deaths");
            if(t.code==CONVOY)check(!receipt.alarm&&receipt.fallen==0,"parley");
            if(t.code==IRON)check(receipt.extra==12,"horn");
            if(t.code==TRACK)check(c.message.contains("鞍布")&&c.log.stream().filter(l->l.contains(c.message)).count()==1,"lost saddle report "+c.message);
        }
        String before=Net.JSON.toJson(c);
        t.field.settle();
        check(before.equals(Net.JSON.toJson(c)),"duplicate settlement");
        var reload=CampaignData.load(data.save(new CompoundTag())).state;
        check(reload.mission.valid(reload)&&reload.stories.valid(reload)&&!reload.mission.active(),"story restore");
        trace("SAGA_RETURN id="+t.code+" age="+t.ticks+" result="+result+" stage="+receipt.stage+
            " progress="+receipt.progress+" alarm="+receipt.alarm+" fallen="+receipt.fallen+" extra="+receipt.extra+
            " flags="+receipt.flags+" oath="+c.career.loyalty+" side36="+c.sites.get(36).faction+
            " reload=true inventory=true message="+c.message);
    }
    private static String prefix(){
        return switch(mode){
            case "warrants","alarm","captured","crosscheck","depart","blueflag","recalled"->"saga-"+mode+"-";
            default->"saga-";
        };
    }
    private static void setup(String key){
        if(!observing){MinecraftForge.EVENT_BUS.register(SurveySagas.class);observing=true;}
        world=Survey.scratch;mode=key;active=null;phase(0);index=shots=0;error=null;
        codes=switch(key){
            case "sagas"->new int[]{STORE,SEAL,OAK};
            case "oaks"->new int[]{OAK};
            case "escapes"->new int[]{STORE};
            case "trail"->new int[]{SNARE,REINS,WITNESS,CONVOY,GRAIN,IRON};
            case "crossroads"->new int[]{SNARE,REINS,WITNESS};
            case "cavalcade"->new int[]{CONVOY,GRAIN,IRON};
            case "shoal"->new int[]{TIDE,HART};
            case "sail"->new int[]{SHIP,PRISONER};
            case "track"->new int[]{TRACK,BELLTOWER};
            case "traces","crosscheck","depart"->new int[]{LEDGER,INK,INN,LOFT,KEYS};
            case "warrants"->new int[]{LEDGER,INK,LOFT,KEYS};
            case "blueflag"->new int[]{LEDGER,LOFT,KEYS};
            case "recalled"->new int[]{LEDGER,KEYS};
            case "alarm"->new int[]{LEDGER,LOFT};
            case "captured"->new int[]{LEDGER};
            case "witnesses"->new int[]{INN,LOFT,KEYS};
            case "archives"->new int[]{INK,INN,LOFT,KEYS};
            default->throw new IllegalArgumentException(key);
        };
    }
    static void tick(Minecraft mc,String key){
        if(!Survey.scratch.equals(world))setup(key);
        if(++wait>6400)error="timeout "+phase;
        if(error!=null){if(phase!=-1){phase=-1;trace("SAGA_ERROR "+mode+" index="+index+" "+error);trace("SAGAS_END errors=1");mc.stop();}return;}
        try{
            switch(phase){
                case 0->{if(mc.screen instanceof CampaignScreen&&wait>=10)server(mc,SurveySagas::prepare,1);}
                case 1->{
                    if(ready&&mc.screen instanceof CampaignScreen&&wait>=21){
                        capture(prefix()+active.code+"-card");shots++;
                        phase(2);
                    }
                }
                case 2->{
                    if(wait>=9&&mc.screen instanceof CampaignScreen map){
                        int w=Math.min(374,map.width-16),x=(map.width-w)/2,y=(map.height-202)/2;
                        boolean clicked=map.mouseClicked(x+55,y+147,0);
                        check(clicked,"confirmation not clickable");phase(3);
                    }
                }
                case 3->{
                    Case t=active;
                    if(t.field==null&&wait>180)throw new AssertionError("field did not start");
                    if(mc.screen==null&&mc.level!=null&&mc.level.dimension()==Battle.DIM){
                        mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);mc.getToasts().clear();
                        if(!t.snap.isEmpty()&&!t.snap.equals(t.captured)&&mc.getOverlay()==null){
                            var bar=read(ClientEvents.class,null,"ribbon");
                            if(bar!=null){
                                var hud=(Net.Field)read(bar.getClass(),bar,"state");
                                check(hud.mode()==Net.Field.CHAPTER,"no chapter HUD");
                                t.captured=t.snap;
                                capture(prefix()+t.code+"-"+t.captured);shots++;
                            }
                        }
                    }else if(t.sceneAge>0&&mc.screen instanceof CampaignScreen)phase(4);
                }
                case 4->{if(wait>=13&&mc.screen instanceof CampaignScreen){
                    capture(prefix()+active.code+"-return");shots++;
                    server(mc,SurveySagas::verify,5);
                }}
                case 5->{if(ready&&wait>=6){
                    active=null;
                    if(++index<codes.length){phase(0);return;}
                    trace("SAGAS_END mode="+mode+" scenes="+codes.length+" shots="+shots+" errors=0");complete(mc);
                }}
            }
        }catch(Throwable ex){ex.printStackTrace();error=ex.toString();}
    }
}

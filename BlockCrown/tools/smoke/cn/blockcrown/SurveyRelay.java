package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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
import static cn.blockcrown.sim.RelayStage.X;
import static cn.blockcrown.sim.RelayStage.Z;

/** A posted column, a real automatic settlement, then a separately prepared
 * field rehearsal in the same disposable save. Only X and G issue orders. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyRelay {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age,photos,w,h,scale;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String error,photo,key;
        volatile boolean live,exit,prepared,back,small,advanced,retried;
        volatile int heard;
        private ListTag bag;
        private int slot,saves;
        private Battle battle;
        private FieldGround ground;
        private FieldOfficers leaders;
        private final Soldier[] crew=new Soldier[7];
        private final ColumnLines.Voice[] voices=new ColumnLines.Voice[4];
        private static final int[] G={0,1,3,2};
        private static final int[] turn={2,3,1,2,3,2,0,0};
        private static final String[] labels={"charge","follow","wall","hold","loose","wheel","stop","resume"};
        private volatile int step=-1;
        private int due,armed=-1,repeat,shouts;
        private final int[] before=new int[4];
        void fail(Throwable e){if(error==null)error="scene="+scene+" command="+step+" at="+armed+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("relay".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                    world.startsWith("Survey")&&p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                    .getFileName().toString().equals(world)&&p.level()==p.getServer().overworld()&&
                    p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&!p.getPersistentData().contains(Battle.BACKUP),
                "not a survey world");
        }
        void departure(ServerPlayer p){
            checkWorld(p);
            var data=CampaignData.get(p);
            check(data.state.seed==143748&&data.state.battles==0,"world reuse");
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            var c=RelayStage.patrol();
            String call=c.career.roadNotice(c);
            data=CampaignData.load(new CampaignData(c).save(new CompoundTag()));saves++;
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"survey readback");
            check(data.state.career.roadNotice(data.state).equals(call),"order lost on load");
            data.state.paused=true;
            Net.sendView(p,data.state,0);
            trace("RELAY_ROAD "+call);
        }
        void march(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            RelayStage.travel(c);
            Net.sendView(p,c,0);
        }
        void army(ServerPlayer p){
            checkWorld(p);
            var data=CampaignData.get(p);
            var settled=CampaignData.load(data.save(new CompoundTag())).state;saves++;
            check(settled.roll.sieges==1&&settled.career.missions==3&&settled.victories==1&&
                settled.chronicle.pages.stream().anyMatch(row->row.detail.contains("：“")&&row.detail.contains("军令 +18 银")),
                "reply not in annals "+settled.message);
            trace("RELAY_RETURN "+settled.message);
            data=new CampaignData(RelayStage.army());
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"survey field setup");
            Net.sendView(p,data.state,0);
            prepared=true;
        }
        private Vec3 at(int dx,int dz){return ground.required(X+dx,Z+dz);}
        private void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            ground=new FieldGround(p.serverLevel(),143748);
            var men=(List<Soldier>)member(battle,"men");
            leaders=(FieldOfficers)member(battle,"officers");
            int n=0;
            for(var s:men){
                s.getNavigation().stop();s.setNoAi(true);
                if(s.friendly()){
                    check(s.rosterId>0&&s.rosterId<crew.length,"wrong force");
                    crew[s.rosterId]=s;
                }else battle.reposition(s,at(18+n++*2,20),180);
            }
            for(int i=1;i<=3;i++){
                check(crew[i].comrade()==i-1&&leaders.officer(crew[i]),"missing commissioned comrade "+i);
                voices[i]=((ColumnLines.Voice[])member(leaders,"voices"))[G[i]];
            }
            line();
            face(p,at(0,-7),at(0,0).add(0,1.3,0));
            due=battle.time()+36;live=true;
        }
        private void line(){
            for(int i=1;i<=3;i++){
                int x=i==1?0:i==2?3:-3;
                var officer=crew[i];
                if(officer.isAlive()){
                    officer.setNoAi(true);
                    battle.reposition(officer,at(x,0),180);
                }
                battle.reposition(crew[3+G[i]],at(x,3),180);
            }
        }
        private int expires(int id){return (int)member(voices[id],"next");}
        private boolean active(int id){return step>=0&&step<8&&(turn[step]==0||turn[step]==id);}
        private int expected(){return step<0||step>=8?0:turn[step]==0?14:1<<turn[step];}
        private void arm(ServerPlayer p,int now){
            line();
            int focus=step>=0&&step<8?turn[step]:0;
            if(focus==0)face(p,at(0,-7),at(0,0).add(0,1.24,0));
            else{
                int x=focus==1?0:focus==2?3:-3;
                face(p,at(x,-5),at(x,0).add(0,focus==2?1.62:1.13,0));
            }
            for(int i=1;i<=3;i++){
                before[i]=expires(i);
                if(step<0||step==8||active(i))crew[i].setNoAi(false);
            }
            if(step<0||step==8){
                // Nobody free: one still in combat, one without a listener,
                // the last struck or fallen before the command.
                crew[1].hand.recover=now+42;
                battle.reposition(crew[6],at(-18,8),180);
                if(step<0)crew[3].hurtTime=16;else crew[3].kill();
            }
            armed=now;heard=0;
            key=step<=0||step>=8?"charge":"order";
        }
        private int delivered(){
            int mask=0;
            for(int i=1;i<=3;i++)if(expires(i)>before[i])mask|=1<<i;
            return mask;
        }
        void tick(ServerPlayer p){
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            int now=battle.time();
            if(armed<0){
                if(now<due||photo!=null)return;
                arm(p,now);return;
            }
            int age=now-armed;
            check(age<100,"timeout t="+now+" delivered="+delivered()+" heard="+heard+" key="+key);
            if(age<12||key!=null||photo!=null)return;
            int want=expected();
            if(want==0){
                check(delivered()==0&&heard==0,"spurious call after combat, distance or casualty");
                if(age<20)return;
            }else{
                if(delivered()!=want||heard!=want)return;
                for(int i=1;i<=3;i++)if(active(i))check(step==FieldOrders.RESUME?!crew[i].hand.cease:
                    battle.standingOrder(crew[i])==step,"spoken order differs from received order");
                if(step==0){
                    if(repeat==0){repeat=expires(2);key="charge";return;}
                    if(age<25)return;
                    check(expires(2)==repeat,"double charge restarted cooldown");
                }
                shouts+=Integer.bitCount(want);
                photo="relay-"+labels[step];
            }
            trace("RELAY_CHECK n="+step+" t="+now+" delivered="+delivered()+" received="+heard);
            if(++step==9){
                var counters=(FieldOrders.Tally[])member(leaders,"counts");
                for(int group=1;group<=3;group++)check(counters[group].relayed()==1,"repeat recipient "+group);
                check(shouts==12,"wrong number of voices");
                live=false;exit=true;return;
            }
            for(int i=1;i<=3;i++)crew[i].setNoAi(true);
            if(step==6)small=true;
            armed=-1;due=now+(step==0?45:30);
            for(int i=1;i<=3;i++)if(active(i)||step>=8)due=Math.max(due,expires(i)+4);
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var data=CampaignData.get(p);
            var c=CampaignData.load(data.save(new CompoundTag())).state;saves++;
            check(field(p)==null&&c.battles==1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(c.fieldRecord.valid()&&c.fieldRecord.commands().size()==3,"command report incomplete");
            for(int id=1;id<=3;id++)check(c.fieldRecord.command(id).relayed()==1,"heard twice "+id);
            for(var e:ground.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            back=true;
        }
        void retrySetup(ServerPlayer p){
            checkWorld(p);
            var c=RelayStage.patrol();
            c.morale=20;
            RelayStage.travel(c);
            var data=new CampaignData(c);
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"retry setup");
            Net.sendView(p,c,0);
        }
        void remain(ServerPlayer p){
            checkWorld(p);
            var data=CampaignData.load(CampaignData.get(p).save(new CompoundTag()));saves++;
            RelayStage.remain(data.state);
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"retry save");
            data.setDirty();
            Net.sendView(p,data.state,0);
            advanced=true;
        }
        void defeat(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.load(CampaignData.get(p).save(new CompoundTag())).state;saves++;
            check(c.battles==1&&c.victories==0&&c.career.duty<0&&c.career.lastDuty==c.day()
                    &&c.career.skirmishes==3&&c.career.missions==2&&c.roll.sieges==1&&c.roll.battles==1,
                "retry not a single defeat "+c.message);
            trace("RELAY_RETRY "+c.message);
            c.command("patrol",0,0);
            check(c.career.duty<0&&c.career.skirmishes==3&&c.roll.sieges==1,"same-day replacement");
            retried=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var t=current;
        if(t==null||!t.live||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{t.tick(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void press(Minecraft mc,String binding){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+binding)){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing mapping "+binding);
    }
    private static void next(){scene++;age=0;}
    private static boolean resized;
    private static void size(Minecraft mc,int width,int height,int gui){
        mc.getWindow().setWidth(width);mc.getWindow().setHeight(height);
        mc.options.guiScale().set(gui);mc.resizeDisplay();
    }
    private static void restore(Minecraft mc){
        if(resized)size(mc,w,h,scale);
        resized=false;mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    private static void shot(String name){capture("relay-"+name);photos++;}
    private static Campaign state(CampaignScreen screen){return (Campaign)member(screen,"c");}
    private static void engage(CampaignScreen screen,boolean auto){
        engage(screen,auto,false);
    }
    private static void engage(CampaignScreen screen,boolean auto,boolean evade){
        int art=((String)member(screen,"warningFromWagon")).isEmpty()?0:18;
        int x=screen.width/2+(evade?66:-66),y=(screen.height-148-art)/2+art+(auto||evade?95:71);
        check(screen.mouseClicked(x,y,0),"unreachable encounter order "+x+" "+y);
        screen.mouseReleased(x,y,0);
    }
    private static void listen(Minecraft mc,Trial r){
        if(age%15==0)mc.getToasts().clear();
        if(r.key!=null){
            String action=r.key;r.key=null;press(mc,action);
        }
        int n=r.step;
        if(n<=8){
            int order=n<0||n==8?0:n,mask=0;
            for(int id=1;id<=3;id++)if(ClientEvents.heard(0,ColumnLines.relay(order,id-1)))mask|=1<<id;
            r.heard=mask;
        }
        if(r.photo!=null){
            String name=r.photo;
            capture(name+(resized?"-small":""));photos++;r.photo=null;
        }else if(r.small&&!resized){
            size(mc,1280,960,4);resized=true;
            check(mc.getWindow().getGuiScaledWidth()==320&&mc.getWindow().getGuiScaledHeight()==240,"window size");
        }
        if(r.exit){Net.send("open",0,0);next();}
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=scene=photos=0;resized=false;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
            w=mc.getWindow().getWidth();h=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
        }
        Trial r=current;
        if(++age>(scene==9?1800:360))r.fail(new AssertionError("client stage "+scene));
        if(r.error!=null){trace("RELAY_ERROR "+r.error);trace("RELAY_END errors=1");restore(mc);mc.stop();return;}
        try{
            CampaignScreen screen=mc.screen instanceof CampaignScreen page?page:null;
            Campaign c=screen==null?null:state(screen);
            switch(scene){
                case 0->{if(age>=16&&c!=null){drive(mc,r,r::departure);next();}}
                case 1->{if(age>=10&&c!=null&&c.career.duty>=0){
                    var target=c.parties.get(c.career.duty);
                    check(c.career.roadNotice(c).contains("随军截击敌军 "+target.count+" 人，获胜可得 18 银"),"call not synched");
                    screen.showPage(4);next();
                }}
                case 2->{if(age>=10&&c!=null){
                    shot("march");screen.showPage(0);drive(mc,r,r::march);next();
                }}
                case 3->{if(age>=10&&c!=null&&c.encounter>=0){
                    check(c.encounter==c.career.duty,"wrong encounter");engage(screen,true);next();
                }}
                case 4->{if(age>=10&&c!=null&&c.victories==1&&c.encounter<0){
                    check(c.message.contains("军令 +18 银")&&c.message.contains("：“"),"no reply "+c.message);
                    screen.showPage(4);next();
                }}
                case 5->{if(age>=10&&c!=null){
                    shot("return");screen.showPage(0);drive(mc,r,r::army);next();
                }}
                case 6->{if(age>=10&&c!=null&&c.encounter>=0&&r.prepared){engage(screen,false);next();}}
                case 7->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    next();
                }}
                case 8->{if(live(mc)&&age>=10){drive(mc,r,r::arrange);next();}}
                case 9->listen(mc,r);
                case 10->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(screen!=null){drive(mc,r,r::finish);next();}
                }
                case 11->{if(r.back&&screen!=null){
                    if(resized){size(mc,w,h,scale);resized=false;}
                    drive(mc,r,r::retrySetup);next();
                }}
                case 12->{if(age>=12&&c!=null&&c.encounter>=0&&c.encounter==c.career.duty){
                    check(c.career.support(c)>0,"missing initial escort");
                    engage(screen,false,true);next();
                }}
                case 13->{if(age>=10&&c!=null&&c.encounter<0&&c.career.duty>=0){
                    check(c.career.passed(c.career.duty,c.parties.get(c.career.duty)),"not evaded");
                    drive(mc,r,r::remain);next();
                }}
                case 14->{if(age>=10&&r.advanced&&c!=null&&c.time>c.safeUntil&&c.encounter<0){
                    screen.showPage(6);next();
                }}
                case 15->{if(age>=12&&c!=null){
                    var court=member(screen,"court");
                    check((int)member(screen,"tab")==6&&(int)member(court,"rolePage")==0,"service tab");
                    shot("retry");
                    int x=(int)member(court,"x")+26,y=(int)member(court,"end")-29;
                    check(screen.mouseClicked(x,y,0),"continue column");
                    screen.mouseReleased(x,y,0);next();
                }}
                case 16->{if(age>=10&&c!=null&&c.encounter>=0){
                    check(c.career.duty==c.encounter&&c.career.support(c)==0&&c.battles==0,"retreat or chase");
                    engage(screen,true);next();
                }}
                case 17->{if(age>=10&&c!=null&&c.encounter<0&&c.battles==1){
                    drive(mc,r,r::defeat);next();
                }}
                case 18->{if(r.retried){
                    trace("RELAY_END errors=0 orders=8 voices="+r.shouts+" blocked=2 duplicate=1 retryLoss=true saves="+r.saves+" photos="+photos);
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}

package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.LocalTrade;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.TradeGuide;
import cn.blockcrown.sim.Wardrobe;
import cn.blockcrown.SurveyChapters.Box;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.check;
import static cn.blockcrown.SurveyChapters.number;
import static cn.blockcrown.SurveyChapters.press;
import static cn.blockcrown.SurveyChapters.serif;
import static cn.blockcrown.SurveyChapters.tab;
import static cn.blockcrown.SurveyFaces.read;

/** Enter real settlements, ask while crouching and open the same counter
 * with Use. The client never supplies the addressee, reply or target page. */
final class SurveyCounters {
    private static final long SEED=143748L;
    private static final int[][] SPOTS={{0,-2},{-2,0},{2,0},{0,2},{-2,-1},{2,-1},{-1,2},{1,2}};
    private record Route(String key,int site,int job,String name,String page,boolean pass,boolean book,boolean alert){}
    private static final Route[] RUN={
        new Route("market-pixel",0,2,"商人","TRADE",false,false,false),
        new Route("market-serif",0,2,"商人","TRADE",false,true,false),
        new Route("recruit",0,1,"募兵官","ARMY",false,false,false),
        new Route("post",0,3,"驿使","QUEST",false,false,false),
        new Route("service",0,5,"军籍官","SERVICE",false,false,false),
        new Route("pass-recruit",0,1,"募兵官","ARMY",true,true,false),
        new Route("pass-market",0,2,"商人","TRADE",true,false,false),
        new Route("pass-post",0,3,"驿使","QUEST",true,false,false),
        new Route("city",1,2,"商人","TRADE",false,false,false),
        new Route("alarm",0,2,"商人","MAP",false,false,true),
        new Route("pass-smith",1,7,"军械商","FORGE",true,false,false)
    };
    private record Home(CompoundTag data,Vec3 pos,ListTag items,int slot){}
    private record Address(int actor,String title,String words,Vec3 spot,Vec3 pos,int face){}
    private static Home home;
    private static Address pixel;
    private static volatile Address target;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static int stage,index,age,ticks,pointed,trial,photos,uses,spoken,pages,purchases,recruits,oldFov;
    private static boolean oldGui,oldFont,oldShift;
    private static CameraType oldView;
    private static CampaignScreen last;
    private static String world;
    private static Campaign before;
    private static int goods,askedAt,denials,stowed,restored;
    private static ItemStack main,off;
    private static boolean retryUse;
    private static void begin(Minecraft mc){
        world=scratch;
        stage=index=age=ticks=photos=uses=spoken=pages=purchases=recruits=trial=pointed=0;
        denials=stowed=restored=0;main=off=ItemStack.EMPTY;home=null;target=pixel=null;error=null;pending=false;before=null;last=null;
        oldFont=serif();oldView=mc.options.getCameraType();oldGui=mc.options.hideGui;
        oldFov=mc.options.fov().get();oldShift=mc.options.keyShift.isDown();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
        mc.options.fov().set(58);mc.getToasts().clear();
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> work){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var host=p.getServer();
                var root=host.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                check("counters".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    world.equals(root.getFileName().toString())&&host.overworld().getSeed()==SEED&&
                    host.isSingleplayerOwner(p.getGameProfile()),"not a disposable survey");
                work.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static void setup(ServerPlayer p){
        check(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP),"still walking");
        var data=CampaignData.get(p);
        check(data.state.seed==SEED&&data.state.paused&&data.state.encounter<0,"unsettled campaign");
        if(home==null){
            check(data.state.here==0&&data.state.gold==200&&data.state.battles==0,"not a fresh campaign");
            home=new Home(data.save(new CompoundTag()),p.position(),p.getInventory().save(new ListTag()),p.getInventory().selected);
        }else{
            check(p.position().distanceToSqr(home.pos)<.25&&home.items.equals(p.getInventory().save(new ListTag()))&&
                home.slot==p.getInventory().selected,"journey changed inventory or return point");
            check(p.getServer().getLevel(Battle.DIM).getEntity(target.actor)==null,"old counter left in world");
        }
        var copy=CampaignData.load(home.data.copy());
        var c=copy.state;
        if(index<RUN.length){
            var r=RUN[index];
            c.time=100;
            SurveyChapters.travel(c,r.site);
            var s=c.sites.get(r.site);
            if(r.pass){
                c.career.rank=3;c.career.realm=2;c.gear.color=2;
                check(c.domain.hostile(c.career.realm,s.faction)&&!TradeGuide.open(c,r.site),"expected enemy market");
                int cash=c.gold,men=c.count(),stock=s.stock[0],pool=s.recruits,load=c.load();
                c.command("hire",1,0);c.command("buy",0,1);
                check(c.gold==cash&&men==c.count()&&s.stock[0]==stock&&pool==s.recruits&&c.load()==load,"entry without pass");
                c.compact.decrees.pass[s.faction]=c.day()+14;
            }
            if(r.alert){
                var band=c.parties.stream().filter(q->q.kind==1&&q.count>0).findFirst().orElseThrow();
                band.path.clear();band.destination=band.camp=-1;band.readyAt=c.time+Campaign.PER_DAY;
                band.x=s.x+4;band.y=s.y;
            }
            check((Civic.threat(c,r.site)>=0)==r.alert,"unexpected threat");
            check(r.alert||TradeGuide.open(c,r.site)&&!c.compact.draftFrozen(c,r.site),"no access after pass");
            if(r.job==7)check(!Wardrobe.merchant(c).isEmpty()&&c.smithy.access(c).isEmpty(),"civilian and military privileges");
            copy=CampaignData.load(copy.save(new CompoundTag()));
            check(copy.state.here==r.site&&(!r.pass||TradeGuide.open(copy.state,r.site)),"pass lost after reload");
        }
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),copy);
        check(copy==CampaignData.get(p),"failed to install campaign");
        copy.setDirty();Net.sendView(p,copy.state,0);
    }
    private static String expected(Campaign c,Route r){
        if(r.alert)return Civic.watchWord(c,r.site);
        return switch(r.job){
            case 1->LocalTrade.enlist(c,r.site);
            case 2->LocalTrade.merchant(c,r.site,0);
            case 3->Civic.errands(c);
            case 5->Civic.report(c,r.site);
            case 7->"";
            default->throw new AssertionError("job "+r.job);
        };
    }
    // Move the observer only. Keep the merchant, camera offset and reply
    // identical in the two type samples; the actual settlement supplies the cast.
    private static void stand(ServerPlayer p){
        var r=RUN[index];
        var c=CampaignData.get(p).state;
        check(p.level().dimension()==Battle.DIM&&c.here==r.site&&p.getPersistentData().contains(Battle.BACKUP),"not visiting");
        var ground=new FieldGround(p.serverLevel(),c.seed);
        // The armourer shares the vendor's visual occupation. Only his
        // station has a smithy, and only crouching asks to use it.
        for(var s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(r.job==7?68:42),
                a->a.hasCustomName()&&a.occupation()==(r.job==7?2:r.job)&&!a.isInWall())){
            String name=ChatFormatting.stripFormatting(s.getName().getString());
            String station=r.name+"（"+switch(r.job){case 1->"征兵";case 2->"买卖";
                case 3->"差事";case 5->"军籍";case 7->"行装";default->throw new AssertionError(r.job);}+"）";
            if(!station.equals(name))continue;
            for(int i=0;i<SPOTS.length;i++){
                var off=SPOTS[(i+trial)%SPOTS.length];
                var spot=ground.exact(s.getBlockX()+off[0],s.getBlockZ()+off[1],true);
                if(spot==null||Math.abs(spot.y-s.getY())>.55||spot.distanceToSqr(s.position())>7.1||
                    spot.distanceToSqr(s.position())<2.4||!p.serverLevel().noCollision(p,p.getBoundingBox().move(spot.subtract(p.position()))))continue;
                if(index==1&&spot.distanceToSqr(pixel.spot)>.01)continue;
                var point=new Address(s.getId(),name,expected(c,r),spot,s.position(),s.visage());
                check((r.job==7||!point.words.isBlank())&&point.face!=0,"unexpected actor");
                if(index==1)check(point.pos.distanceToSqr(pixel.pos)<.01&&point.words.equals(pixel.words)&&
                    point.face==pixel.face,"different face, lighting position or quote");
                double dx=s.getX()-spot.x,dz=s.getZ()-spot.z;
                p.teleportTo(p.serverLevel(),spot.x,spot.y,spot.z,(float)-Math.toDegrees(Math.atan2(dx,dz)),0);
                p.setDeltaMovement(Vec3.ZERO);target=point;
                return;
            }
        }
    }
    private static void shift(Minecraft mc,boolean down){
        var key=mc.options.keyShift;
        if(key.isDown()!=down)key.setDown(down||mc.options.toggleCrouch().get());
    }
    private static void phase(int n){stage=n;age=pointed=0;}
    private static void shot(String suffix){capture("counters-"+RUN[index].key+suffix);photos++;}
    private static void aim(Minecraft mc,boolean first){
        if(!live(mc)||mc.getOverlay()!=null)return;
        boolean ask=RUN[index].job==7?!first:first;
        shift(mc,ask);
        if(age>45){
            check(++trial<=8,"no line of sight for "+target);
            retryUse=!first;target=null;phase(2);return;
        }
        if(!(mc.level.getEntity(target.actor) instanceof Soldier s))return;
        var p=mc.player;
        double dx=s.getX()-p.getX(),dz=s.getZ()-p.getZ();
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)Math.toDegrees(Math.atan2(p.getEyeY()-s.getY(.69),Math.hypot(dx,dz))));
        if(!(mc.hitResult instanceof EntityHitResult hit)||hit.getEntity()!=s||!p.hasLineOfSight(s)||p.isShiftKeyDown()!=ask){
            pointed=0;return;
        }
        if(++pointed<5||age<9)return;
        var use=mc.options.keyUse;
        check(!use.isUnbound()&&s.visage()==target.face,"incorrect appearance or use key");
        trace("COUNTERS_USE "+RUN[index].key+" id="+s.getId()+" crouch="+ask+" key="+use.saveString()+" d="+p.distanceTo(s));
        if(first){
            main=s.getMainHandItem().copy();off=s.getOffhandItem().copy();
            check(!main.isEmpty()&&(RUN[index].job!=1||!off.isEmpty()),"missing equipment at "+RUN[index].key);
        }
        KeyMapping.click(use.getKey());uses++;
        phase(first?4:6);
    }
    private static boolean denied(Minecraft mc){
        // Observe the real action bar. A failed hit must not pass this check
        // simply because no page happened to open.
        for(Class<?> k=mc.gui.getClass();k!=null;k=k.getSuperclass())for(var field:k.getDeclaredFields()){
            if(!Component.class.isAssignableFrom(field.getType()))continue;
            try{
                field.setAccessible(true);
                if(field.get(mc.gui) instanceof Component message&&message.getString().contains("通行印")&&
                    message.getString().contains("军务"))return true;
            }catch(IllegalAccessException ex){throw new AssertionError(ex);}
        }
        return false;
    }
    private static void listen(Minecraft mc){
        check(live(mc),"question opened a book");
        check(mc.level.getEntity(target.actor) instanceof Soldier,"absent counter");
        if(RUN[index].job==7){
            check(age<50,"guard did not explain refusal of military trade");
            if(age<6||!denied(mc))return;
            shot("-refused");denials++;trial=0;phase(5);return;
        }
        var actor=(Soldier)mc.level.getEntity(target.actor);
        var p=mc.player;
        if(!ClientEvents.heard(target.actor,target.words)){
            if(age>50){
                var line=read("FieldReply","current");
                throw new AssertionError("expected "+target.words+" got "+(line==null?"no subtitle":read(line,"words")));
            }
            return;
        }
        double dx=actor.getX()-p.getX(),dz=actor.getZ()-p.getZ();
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz))+8,(float)Math.toDegrees(Math.atan2(p.getEyeY()-actor.getY(.66),Math.hypot(dx,dz))));
        var actual=read("FieldReply","current");
        check(actual!=null&&read(actual,"speaker")==actor&&target.title.equals(read(actual,"name")),"misattributed reply");
        if(p.tickCount-number(actual,"start")<14||mc.getOverlay()!=null)return;
        check(p.hasLineOfSight(actor)&&target.title.equals(read(actual,"title")),"clipped title");
        var lines=(List<?>)read(actual,"rows");
        var text=new StringBuilder();
        for(var row:lines)text.append(row);
        check(target.words.contentEquals(text)&&number(actual,"textWidth")<=number(actual,"span"),"caption clipped "+lines);
        check(serif()==RUN[index].book&&(boolean)read(actual,"book")==serif(),"wrong subtitle type");
        if(index==0)pixel=target;
        check(index>1||p.position().distanceToSqr(pixel.spot)<.05,"merchant camera moved");
        if(!RUN[index].alert){
            check(actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty(),"gestured with stock or shield");
            stowed++;
        }
        askedAt=number(actual,"start");shot("");
        trace("COUNTERS_REPLY "+RUN[index].key+" speaker="+target.title+" serif="+serif()+
            " lines="+lines.size()+" x="+p.getX()+" y="+p.getY()+" z="+p.getZ()+" yaw="+p.getYRot()+" pitch="+p.getXRot()+" text="+text);
        spoken++;shift(mc,false);trial=0;
        phase(index==0||index==2||index==3||index==4?12:5);
    }
    // Borrow the camera for one close shot of the passer-by behind the
    // market stall. No client puppet enters the level, and no path changes.
    private static ArmorStand lens;
    private static void detach(Minecraft mc){
        if(lens==null)return;
        if(mc.getCameraEntity()==lens)mc.setCameraEntity(mc.player);
        lens=null;mc.options.hideGui=false;
    }
    private static void closeup(Minecraft mc){
        var p=mc.player;
        if(age==4&&mc.getCameraEntity()==p){
            double bearing=Math.toRadians(p.getYRot()-24);
            var ray=new Vec3(-Math.sin(bearing),0,Math.cos(bearing));
            var person=mc.level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(22),e->
                e.getId()!=target.actor&&e.isAlive()&&e.distanceToSqr(p)>8&&e.visage()!=0&&p.hasLineOfSight(e))
                .stream().max(Comparator.comparingDouble(e->e.position().subtract(p.position()).horizontalDistance()>.1?
                    e.position().subtract(p.position()).normalize().dot(ray):-2.0)).orElse(null);
            if(person==null)return;
            trace("COUNTERS_EXTRA id="+person.getId()+" name="+person.getName().getString()+" visage="+person.visage());
            float heading=person.getYHeadRot();double f=Math.toRadians(heading);
            var at=person.position().add(-1.38*Math.sin(f),1.49,1.38*Math.cos(f));
            if(!mc.level.getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir())
                at=person.position().add(-.93*Math.sin(f),1.49,.93*Math.cos(f));
            lens=new ArmorStand(mc.level,at.x,at.y,at.z);
            lens.moveTo(at.x,at.y-lens.getEyeHeight(),at.z,heading+180,0);
            lens.yRotO=lens.yBodyRot=lens.yBodyRotO=lens.yHeadRot=lens.yHeadRotO=heading+180;
            lens.xo=lens.getX();lens.yo=lens.getY();lens.zo=lens.getZ();
            mc.options.hideGui=true;mc.setCameraEntity(lens);
        }
        if(age==7&&lens!=null)shot("-resident");
        if(age>=9)detach(mc);
    }
    private static void restore(Minecraft mc){
        if(index==0)closeup(mc);
        if(age<Civic.replyTicks(target.words)-10)return;
        var actor=(Soldier)mc.level.getEntity(target.actor);
        check(actor!=null&&actor.isAlive(),"missing speaker");
        check(age<=Civic.replyTicks(target.words)+35,"did not resume work");
        if(ClientEvents.heard(target.actor,target.words)||!ItemStack.matches(actor.getMainHandItem(),main)||
           !ItemStack.matches(actor.getOffhandItem(),off))return;
        trace("COUNTERS_RESUME "+RUN[index].key+" main="+main+" off="+off);
        if(index==2)shot("-resume");
        restored++;phase(5);
    }
    private static Campaign state(CampaignScreen map){return (Campaign)read(map,"c");}
    private static void page(CampaignScreen map){
        var r=RUN[index];
        var c=state(map);
        check(!tab(map,"PEOPLE")&&tab(map,r.page),"counter "+r.key+" opened tab "+number(map,"tab"));
        check(c.here==r.site&&c.encounter<0&&c.questTo<0,"unexpected destination or automatic errand");
        if(tab(map,"ARMY")){
            var army=read(map,"army");
            check(number(army,"page")==number("ArmyBook","TRAIN")&&number(army,"division")==0,"not on recruits");
        }
        check(c.gold==200&&c.count()==3,"unexpected automatic purchase");
        var panel=new Box(read(map,"panel"));
        var buttons=((List<?>)read(map,"actions")).stream().map(b->new Box(read(b,"box"))).filter(panel::contains).toList();
        if(!r.alert)check(!buttons.isEmpty(),"empty counter");
        if(!r.alert){pages++;shot("-page");}
        trace("COUNTERS_PAGE "+r.key+" tab="+r.page+" controls="+buttons.size()+" pass="+r.pass);
        if(r.job==7){
            check(!Wardrobe.merchant(c).isEmpty()&&c.smithy.access(c).isEmpty()&&c.smithy.forged()==0,
                "armourer visit made a purchase or blocked forge");
            phase(8);return;
        }
        if(!r.pass||r.job==3){phase(8);return;}
        check(c.domain.hostile(c.career.realm,c.sites.get(c.here).faction)&&TradeGuide.open(c,c.here),"no enemy permit");
        before=c;
        if(r.job==1){
            var hires=buttons.stream().filter(b->b.x()+b.w()==panel.x()+panel.w()-9&&b.y()>=panel.y()+panel.h()-32&&b.w()>=70).toList();
            check(hires.size()==1,"missing hire button "+hires);
            hires.get(0).hit(map);
        }else{
            goods=Realm.PLACES[r.site].produce();
            check(target.words.equals(Civic.price(c,r.site,goods)),"spoken and listed prices differ");
            var prices=buttons.stream().filter(b->b.w()==44&&b.h()==14).sorted(
                Comparator.comparingInt(Box::y).thenComparingInt(Box::x)).toList();
            int live=0;
            Box purchase=null;
            for(int i=0;i<Campaign.GOODS.length;i++)for(boolean buy:new boolean[]{true,false}){
                int mid=panel.y()+36+(i*2+1)*Math.min(33,(panel.h()-54)/Campaign.GOODS.length)/2;
                int left=panel.x()+panel.w()-8-(buy?91:44);
                var hit=prices.stream().filter(b->b.x()==left&&b.y()==mid-7).findFirst();
                boolean allowed=TradeGuide.order(c,i,1,buy).units()==1;
                check(allowed==hit.isPresent(),"wrong market access for "+i+" buy="+buy+" "+prices);
                if(allowed)live++;
                if(i==goods&&buy)purchase=hit.orElseThrow();
            }
            check(prices.size()==live&&purchase!=null,"unexpected price controls "+prices);
            purchase.hit(map);
        }
        phase(7);
    }
    private static void invoice(CampaignScreen map){
        var c=state(map);
        if(c==before)return;
        var r=RUN[index];
        check(tab(map,r.page)&&c.here==r.site,"receipt changed tab");
        var old=before.sites.get(r.site);var now=c.sites.get(r.site);
        if(r.job==1){
            check(c.troops[0]==before.troops[0]+1&&c.gold==before.gold-before.hirePrice()&&
                c.count()==before.count()+1&&now.recruits==old.recruits-1,"hiring with pass "+c.message);
            recruits++;
        }else{
            check(before.gold-c.gold==old.buy(goods)&&now.cash-old.cash==old.buy(goods)&&
                c.cargo[goods]==before.cargo[goods]+1&&now.stock[goods]==old.stock[goods]-1,"buying with pass "+c.message);
            purchases++;
        }
        trace("COUNTERS_INVOICE "+r.key+" paid="+(before.gold-c.gold)+" message="+c.message);
        phase(8);
    }
    private static boolean font(CampaignScreen map,boolean wanted){
        if(serif()==wanted)return true;
        press(map,GLFW.GLFW_KEY_F7);
        return false;
    }
    private static void release(Minecraft mc){
        detach(mc);
        shift(mc,oldShift);mc.options.fov().set(oldFov);mc.options.hideGui=oldGui;mc.options.setCameraType(oldView);
        if(last!=null)font(last,oldFont);
    }
    private static void run(Minecraft mc){
        if(!scratch.equals(world))begin(mc);
        if(error!=null)throw new AssertionError(error);
        check(++ticks<=4200&&++age<=330,"timeout "+mc.screen+" "+target);
        if(pending)return;
        if(mc.screen instanceof ChatScreen||mc.screen instanceof PauseScreen){mc.setScreen(null);return;}
        if(mc.screen instanceof CampaignScreen map){
            last=map;
            check(!tab(map,"PEOPLE"),"unexpected story page");
        }
        switch(stage){
            case 0->{
                if(age<9||!(mc.screen instanceof CampaignScreen map))return;
                check(tab(map,"MAP"),"first page");
                press(map,GLFW.GLFW_KEY_B);
                check(tab(map,"ARMY")&&number(read(map,"army"),"page")==number("ArmyBook","ROLL"),"B skipped roster");
                phase(9);
            }
            case 9->{
                if(age<6||!(mc.screen instanceof CampaignScreen map))return;
                check(tab(map,"ARMY")&&number(read(map,"army"),"page")==0,"B did not stay on roster");
                capture("counters-roster");photos++;
                press(map,GLFW.GLFW_KEY_B);check(tab(map,"MAP"),"return to map");
                phase(8);
            }
            case 8->{
                if(age<6||!(mc.screen instanceof CampaignScreen map))return;
                if(target!=null){
                    if(RUN[index].pass&&RUN[index].job<=2)shot("-invoice");
                    index++;
                }
                before=state(map);server(mc,SurveyCounters::setup);phase(1);
            }
            case 1->{
                if(age<3||!(mc.screen instanceof CampaignScreen map)||state(map)==before)return;
                if(index==RUN.length){
                    if(!font(map,oldFont))return;
                    check(state(map).here==0&&state(map).gold==200&&state(map).count()==3&&
                        uses==RUN.length*2&&stowed==RUN.length-2&&restored==4&&denials==1&&spoken==RUN.length-1&&pages==RUN.length-1&&recruits==1&&purchases==1,"counter totals");
                    release(mc);
                    trace("COUNTERS_END errors=0 replies="+spoken+" clicks="+uses+" pages="+pages+
                        " stowed="+stowed+" resumed="+restored+" denied="+denials+" hired="+recruits+" bought="+purchases+" restored="+(serif()==oldFont)+" photos="+photos+" ticks="+ticks);
                    complete(mc);phase(10);return;
                }
                if(!font(map,RUN[index].book))return;
                target=null;trial=0;retryUse=false;shift(mc,false);
                Net.send("enter",0,0);phase(2);
            }
            case 2->{
                if(!live(mc)||mc.getOverlay()!=null||age<18)return;
                if(target!=null){phase(retryUse?5:3);return;}
                if(age%10==8)server(mc,SurveyCounters::stand);
            }
            case 3->aim(mc,true);
            case 4->listen(mc);
            case 12->restore(mc);
            case 5->aim(mc,false);
            case 6->{
                if(RUN[index].alert){
                    check(live(mc),"normal use under alarm opened business");
                    if(age<13)return;
                    var speech=read("FieldReply","current");
                    check(ClientEvents.heard(target.actor,target.words)&&speech!=null&&
                        number(speech,"start")>askedAt,"normal use under alarm did not warn again");
                    Net.send("open",0,0);phase(11);
                }else if(mc.screen instanceof CampaignScreen map){
                    shift(mc,false);
                    if(++pointed>=7)page(map);
                }
            }
            case 11->{if(mc.screen instanceof CampaignScreen map&&++pointed>=5)page(map);}
            case 7->{if(mc.screen instanceof CampaignScreen map)invoice(map);}
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable ex){
            release(mc);
            trace("COUNTERS_ERROR route="+index+" stage="+stage+" age="+age+" target="+target+" "+ex);
            trace("COUNTERS_END errors=1 replies="+spoken+" clicks="+uses+" pages="+pages+" ticks="+ticks);
            ex.printStackTrace();mc.stop();
        }
    }
}

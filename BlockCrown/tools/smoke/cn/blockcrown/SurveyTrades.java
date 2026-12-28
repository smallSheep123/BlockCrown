package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.HarbourPlan;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Visage;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** Inspect the actual village and dock schedules first. Only the empty-
 * handed turntable is staged, using the same six villagers' appearance
 * codes, on a level stretch of road in a disposable Survey world. */
final class SurveyTrades {
    private static final int X=1920,Z=709;
    private static final long SEED=143748L;
    private static final Item[] TOOLS={Items.BREAD,Items.WHEAT,Items.WOODEN_AXE,Items.SHEARS,Items.LEATHER,Items.IRON_PICKAXE};
    private static final int[] face=new int[6],visage=new int[6],line=new int[6];
    private static final double SPACE=1.50;
    private static final String[] VIEWS={"front","side","back","reverse","baker","weaver","twelve"};
    private static final int[] TURN={180,90,0,-90,180,180,180};
    private static int phase,age,ticks,view,oldFov,tools,dockTools,photos;
    private static int reply,pointed,sent,heard,trial;
    private static volatile Quote worker;
    private static Vec3 standing;
    private static int turns;
    private static volatile Band signal;
    private record Band(Campaign.Party band,double x,double y,int time){}
    private static final int[][] VIEWS_OF_STALL={{0,-2},{-2,0},{2,0},{0,2},{-2,-1},{2,-1},{-1,2},{1,2}};
    private record Quote(int actor,int job,String name,String price,String news,int buy,int sell){}
    private static volatile int realMask,realDock;
    private static CameraType oldView;
    private static ArmorStand lens;
    private static boolean oldGui;
    private static volatile boolean pending;
    private static volatile Throwable error;
    private static String world;
    private static Home home;
    private static double floor;
    private record Home(int time,boolean paused,long rng,Vec3 pos,ListTag items,int slot){}
    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
    private static void step(int n){age=0;phase=n;}
    private static void begin(Minecraft mc){
        world=scratch;phase=age=ticks=tools=dockTools=view=photos=realMask=realDock=0;
        pending=false;error=null;home=null;lens=null;
        worker=null;signal=null;standing=null;reply=pointed=sent=heard=trial=turns=0;
        oldFov=mc.options.fov().get();oldGui=mc.options.hideGui;oldView=mc.options.getCameraType();
        Arrays.fill(face,-1);Arrays.fill(visage,0);Arrays.fill(line,0);
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> work){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require("trades".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                    world.equals(root.getFileName().toString())&&p.getServer().overworld().getSeed()==SEED&&
                    p.getServer().isSingleplayerOwner(p.getGameProfile()),"not a survey world");
                work.accept(p);
            }catch(Throwable ex){error=ex;}finally{pending=false;}
        });
    }
    private static void start(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        require(p.level().dimension()==Level.OVERWORLD&&c.seed==SEED&&c.here==0&&!p.getPersistentData().contains(Battle.BACKUP),"not at Qinghe");
        home=new Home(c.time,c.paused,c.random,p.position(),p.getInventory().save(new ListTag()),p.getInventory().selected);
        // Morning work shift, no elapsed day or other change to the campaign.
        c.time=100;c.paused=true;
        var s=BlockCrown.SOLDIER.get().create(p.serverLevel());
        s.occupation(4);s.uniform(0,9,false);s.issue(true);
        require(s.craft()==-1,"legacy apron");
        for(int i=-1;i<=6;i++){
            s.craft(i);
            require(s.craft()==(i>=0&&i<6?i:-1)&&s.equipped()&&s.unitClass()==0&&s.side()==9&&
                s.comrade()<0&&!s.captain()&&s.houseStyle()==0,"worker packed bits "+i);
        }
        s.craft(3);s.occupation(1);s.craft(2);s.occupation(4);
        require(s.craft()==-1&&s.equipped()&&s.side()==9,"stale job");
        s.uniform(1,8,true);s.craft(5);
        require(s.craft()==-1&&s.captain()&&s.unitClass()==1&&s.side()==8,"guard priority");
        for(int style=0;style<16;style++){
            s.household(style%8,5,style);s.craft(1);
            require(s.houseStyle()==style&&s.houseId()==style%8&&s.craft()<0&&s.occupation()==6,"overwritten family");
        }
        trace("TRADES_KIT workers=6 legacy=true captain=true styles=16");
    }
    private static void inspect(ServerPlayer p,int id){
        require(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"street not running");
        int mask=0,guards=0;
        for(var s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(43))){
            if(s.occupation()!=4){
                require(s.craft()<0,"uniform leaked to "+s.occupation());
                if(s.occupation()==1&&s.station!=null){
                    guards++;require(s.unitClass()==1&&s.captain()&&s.craft()<0,"watch");
                }
                continue;
            }
            require(s.craft()>=0&&s.craft()<6&&s.houseStyle()==0,"missing street clothing");
            if(s.station==null||!s.hasCustomName())continue;
            for(int worker=id==0?0:12;worker<(id==0?6:14);worker++){
                int product=Civic.product(id,worker);
                if(s.visage()!=Visage.local(SEED,id,0,worker,false))continue;
                String name=s.getName().getString();
                require(s.craft()==product&&name.contains(Civic.name(id,worker,false))&&name.contains(Civic.role(id,worker))&&
                    s.side()==Realm.PLACES[id].side()&&!s.captain(),"model/worker "+worker+" "+name);
                if(!s.getMainHandItem().isEmpty())require(s.getMainHandItem().is(TOOLS[product]),"wrong implement "+worker+" product="+product+" main="+s.getMainHandItem()+" age="+s.tickCount);
                mask|=1<<product;
                if(id==0){face[product]=s.face();visage[product]=s.visage();}
            }
        }
        if(id==0&&guards>=2)realMask|=mask;
        if(id!=0)realDock|=mask;
    }
    private static void street(Minecraft mc,int id){
        if(!live(mc)||age<16)return;
        int mask=0;
        for(var s:mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(43))){
            if(s.occupation()!=4||s.craft()<0||s.visage()==0)continue;
            for(int worker=id==0?0:12;worker<(id==0?6:14);worker++){
                int product=Civic.product(id,worker);
                if(s.visage()==Visage.local(SEED,id,0,worker,false)&&s.craft()==product&&s.getMainHandItem().is(TOOLS[product]))
                    mask|=1<<product;
            }
        }
        if(id==0)tools|=mask;else dockTools|=mask;
        int actual=id==0?realMask:realDock,needed=id==0?63:12;
        if((id==0?tools:dockTools)==needed&&actual==needed){
            trace("TRADES_STREET site="+id+" serverMask="+actual+" tools="+(id==0?tools:dockTools));
            if(id==0)step(12);else{Net.send("open",0,0);step(phase+1);}
            return;
        }
        if(age%15==1)server(mc,p->inspect(p,id));
    }
    // Aim from a clear, walkable spot near a real worker. Only move the
    // tester, never a villager, an item, an answer or a gesture.
    private static void vantage(ServerPlayer p){
        require(p.level().dimension()==Battle.DIM,"left street");
        var c=CampaignData.get(p).state;var ground=new FieldGround(p.serverLevel(),c.seed);
        require(c.here==0&&Civic.threat(c,0)<0,"wrong settlement");
        var people=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(40),s->s.occupation()==4&&s.craft()>=0);
        for(int pass=0;pass<2;pass++)for(var s:people){
            if((pass==0&&!s.getNavigation().isDone())||s.isInWall())continue;
            // This worker has the largest tool and his opening line continues
            // beyond the wave. Revisit the same actor after walking away.
            if(s.craft()!=5||worker!=null&&s.getId()!=worker.actor)continue;
            int item=s.craft(),w=Math.floorMod(item-Realm.PLACES[0].produce(),6);
            if(s.visage()!=visage[item])continue;
            for(int i=0;i<VIEWS_OF_STALL.length;i++){
                int[] v=VIEWS_OF_STALL[(i+trial)%VIEWS_OF_STALL.length];
                var at=ground.exact(s.getBlockX()+v[0],s.getBlockZ()+v[1],true);
                if(at==null||Math.abs(at.y-s.getY())>.55||at.distanceToSqr(s.position())>7.1||
                    at.distanceToSqr(s.position())<2.4||!p.serverLevel().noCollision(p,p.getBoundingBox().move(at.subtract(p.position()))))continue;
                double dx=s.getX()-at.x,dz=s.getZ()-at.z;
                p.teleportTo(p.serverLevel(),at.x,at.y,at.z,(float)-Math.toDegrees(Math.atan2(dx,dz)),0);
                p.setDeltaMovement(Vec3.ZERO);
                var site=c.sites.get(0);
                var price=Civic.price(c,0,item);
                require(site.stock[item]>0&&site.space(item)>0&&site.cash>=site.sell(item)&&
                    price.equals(Campaign.GOODS[item]+"啊，买一份 "+site.buy(item)+" 银。你要卖，我给 "+site.sell(item)+" 银。"),
                    "price differs from market "+price);
                worker=new Quote(s.getId(),w,Civic.name(0,w,false)+"（"+Civic.role(0,w)+"）",
                    price,Civic.news(c,0,w,0),site.buy(item),site.sell(item));
                return;
            }
        }
    }
    private static Object read(Class<?> owner,Object value,String field)throws ReflectiveOperationException{
        var member=owner.getDeclaredField(field);member.setAccessible(true);
        return member.get(value);
    }
    private static int subtitle(Soldier actor,String text)throws ReflectiveOperationException{
        var type=Class.forName("cn.blockcrown.client.FieldReply");
        var value=read(type,null,"current");
        require(value!=null&&read(type,value,"speaker")==actor&&worker.name.equals(read(type,value,"name"))&&
            worker.name.equals(read(type,value,"title")),"caption not signed by "+worker.name);
        StringBuilder draw=new StringBuilder();
        for(Object row:(java.util.List<?>)read(type,value,"rows"))draw.append(row);
        require(text.contentEquals(draw),"caption not rendered verbatim");
        return Minecraft.getInstance().player.tickCount-(int)read(type,value,"start");
    }
    private static void shift(Minecraft mc,boolean down){
        var key=mc.options.keyShift;
        if(key.isDown()!=down)key.setDown(down||mc.options.toggleCrouch().get());
    }
    private static void empty(Soldier actor){
        require(actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty(),
            "tool raised during a reply, id="+actor.getId()+" main="+actor.getMainHandItem()+" other="+actor.getOffhandItem());
    }
    private static void closeUp(Soldier actor,int t,String text)throws ReflectiveOperationException{
        empty(actor);
        require(actor.position().distanceToSqr(standing)<.16,"left mid-sentence "+actor.position()+" from "+standing);
        var sample=Class.forName("cn.blockcrown.client.VisageLook").getDeclaredMethod("pose",
            net.minecraft.world.entity.LivingEntity.class,int.class,boolean.class);
        sample.setAccessible(true);
        int pose=(int)sample.invoke(null,actor,actor.visage(),true);
        int i=t/3;
        require(i<text.length()&&"，。！？：、；… “”".indexOf(text.charAt(i))<0&&
            pose==((text.charAt(i)+i)%3==0?VisagePaint.VOWEL:VisagePaint.SPEAK),"lip sync t="+t+" pose="+pose);
        capture(t==10?"trades-news":"trades-news"+t);photos++;turns++;
        trace("TRADES_LIP tick="+t+" actor="+actor.getId()+" char="+text.charAt(i)+" pose="+pose+" hands=empty");
    }
    // An obsolete recall from this person, or the same words from a different
    // person, must not cancel the current answer. No new words are supplied.
    private static void late(ServerPlayer p){
        Soldier s=(Soldier)p.serverLevel().getEntity(worker.actor);
        empty(s);
        Net.interruptReply(p,s,worker.price);
        for(var other:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(11)))
            if(other!=s&&other.isAlive()){Net.interruptReply(p,other,worker.news);break;}
    }
    private static void nextReply(){
        reply++;pointed=sent=heard=trial=0;step(12);
    }
    private static void converse(Minecraft mc)throws ReflectiveOperationException{
        if(!live(mc)||mc.getOverlay()!=null)return;
        boolean ask=reply!=1;
        shift(mc,ask&&heard==0);
        if(worker==null||age==1){
            server(mc,SurveyTrades::vantage);return;
        }
        if(!(mc.level.getEntity(worker.actor) instanceof Soldier actor))return;
        var p=mc.player;
        String words=ask?worker.price:worker.news;
        if(sent>0&&heard==0&&ClientEvents.heard(worker.actor,words)){
            heard=age;
            // Capture on the first visible frame. If a packet is late, report
            // both sides even though the next frame may already be correct.
            String first=actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty()?"empty":
                actor.getMainHandItem()+" / "+actor.getOffhandItem();
            int id=actor.getId();
            server(mc,q->{
                var speaker=q.serverLevel().getEntity(id);
                require(speaker instanceof Soldier&&speaker.isAlive(),"reply from missing worker "+id);
                trace("TRADES_HANDS id="+id+" server="+((Soldier)speaker).getMainHandItem()+" / "+
                    ((Soldier)speaker).getOffhandItem()+" firstFrame="+first);
                empty((Soldier)speaker);
                require(first.equals("empty"),"tool visible on first frame "+first+", id="+id);
            });
        }
        double dx=actor.getX()-p.getX(),dz=actor.getZ()-p.getZ(),dy=p.getEyeY()-actor.getY(heard>0?.66:.69);
        look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz))+(heard>0?8:0),
                (float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
        if(sent==0){
            if(age>35){
                require(++trial<=8,"no clear speaking position");
                age=pointed=0;return;
            }
            boolean pointing=mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==actor&&
                p.hasLineOfSight(actor)&&p.isShiftKeyDown()==ask;
            if(!pointing){pointed=0;return;}
            if(++pointed<4||age<8)return;
            var key=mc.options.keyUse;
            require(!key.isUnbound(),"missing use key");
            trace("TRADES_USE id="+actor.getId()+" ask="+ask+" hit="+key.saveString()+" reach="+p.distanceTo(actor));
            KeyMapping.click(key.getKey());sent=age;return;
        }
        require(heard>0||age-sent<50,"no exact response "+worker.name+" ask="+ask);
        if(heard==0||age-heard<6)return;
        require(p.hasLineOfSight(actor)&&actor.craft()==Civic.product(0,worker.job)&&ClientEvents.heard(worker.actor,words),
            "response did not stay with the actual villager");
        int t=subtitle(actor,words);
        empty(actor);
        if(t<10)return;
        if(ask){
            if(reply==0){capture("trades-price");photos++;}
            trace("TRADES_REPLY name="+worker.name+" ask=true buy="+worker.buy+" sell="+worker.sell+" words="+words);
            shift(mc,false);
            if(reply==0)nextReply();
            else if(reply==2){server(mc,q->moveListener(q,false));step(14);}
            else{server(mc,SurveyTrades::bell);step(16);}
            return;
        }
        if(t==10){
            standing=actor.position();
            trace("TRADES_REPLY name="+worker.name+" ask=false words="+words);
        }
        if(t==10||t==40||t==70)closeUp(actor,t,words);
        if(t==14)server(mc,SurveyTrades::late);
        if(t>=70){require(turns==3,"missed lip frame "+turns);step(13);}
    }
    // Only the observer moves. Stand to the side on a second walkable cell,
    // then leave earshot while the worker is still answering.
    private static void moveListener(ServerPlayer p,boolean leave){
        Soldier s=(Soldier)p.serverLevel().getEntity(worker.actor);
        empty(s);
        var ground=new FieldGround(p.serverLevel(),SEED);
        double rad=Math.atan2(p.getZ()-s.getZ(),p.getX()-s.getX());
        for(int extra=0;extra<4;extra++)for(int i=0;i<24;i++){
            double angle=rad+(i%2==0?1:-1)*(leave?i/2:6+i/2)*Math.PI/12;
            double d=(leave?14:3)+extra;
            int x=(int)Math.floor(s.getX()+d*Math.cos(angle)),z=(int)Math.floor(s.getZ()+d*Math.sin(angle));
            var at=ground.exact(x,z,true);
            if(at==null||ground.atlas.place(x,z)!=0||Math.abs(at.y-s.getY())>1.2||
                !p.serverLevel().noCollision(p,p.getBoundingBox().move(at.subtract(p.position()))))continue;
            if(leave?at.distanceToSqr(s.position())<13*13:at.distanceToSqr(p.position())<4)continue;
            p.teleportTo(p.serverLevel(),at.x,at.y,at.z,
                (float)Math.toDegrees(Math.atan2(at.x-s.getX(),s.getZ()-at.z)),0);
            p.setDeltaMovement(Vec3.ZERO);
            return;
        }
        throw new AssertionError("nowhere to stand");
    }
    private static void bell(ServerPlayer p){
        var c=CampaignData.get(p).state;var home=c.sites.get(0);
        empty((Soldier)p.serverLevel().getEntity(worker.actor));
        require(c.here==0&&Civic.threat(c,0)<0&&signal==null,"unexpected danger");
        for(var party:c.parties)if(party.kind==1&&party.count>0&&Math.hypot(party.x-home.x,party.y-home.y)>9){
            signal=new Band(party,party.x,party.y,c.time);
            party.x=home.x+4;party.y=home.y;
            require(Civic.threat(c,0)==c.parties.indexOf(party),"no real threat");
            return;
        }
        throw new AssertionError("no band");
    }
    private static void quiet(ServerPlayer p){
        var c=CampaignData.get(p).state;
        signal.band.x=signal.x;signal.band.y=signal.y;
        require(Civic.threat(c,0)<0&&c.here==0,"danger did not clear");
        signal=null;
    }
    private static void finishLine(Minecraft mc)throws ReflectiveOperationException{
        if(!live(mc)||!(mc.level.getEntity(worker.actor) instanceof Soldier s))return;
        if(phase==13){
            if(ClientEvents.heard(worker.actor,worker.news)){
                int t=subtitle(s,worker.news);
                if(t+4<Civic.replyTicks(worker.news))empty(s);
                return;
            }
            if(!s.getMainHandItem().is(Items.IRON_PICKAXE))return;
            require(age>=Civic.replyTicks(worker.news)-73,"shortened reply");
            trace("TRADES_DONE hands=restored priorRecall=ignored");nextReply();
        }else if(phase==14){
            if(age<14)return;
            empty(s);
            var p=mc.player;
            float toward=(float)-Math.toDegrees(Math.atan2(p.getX()-s.getX(),p.getZ()-s.getZ()));
            float angle=Math.abs(net.minecraft.util.Mth.wrapDegrees(s.getYHeadRot()-toward));
            require(angle<18&&ClientEvents.heard(worker.actor,worker.price),"lost listener "+angle);
            trace("TRADES_TURN distance="+p.distanceTo(s)+" yawError="+angle);
            server(mc,q->moveListener(q,true));step(15);
        }else if(phase==15){
            require(age<42,"distance did not release speaker");
            if(age<8||ClientEvents.heard(worker.actor,worker.price)||!s.getMainHandItem().is(Items.IRON_PICKAXE))return;
            require(s.distanceToSqr(mc.player)>12*12,"too close for release");
            trace("TRADES_LEFT distance="+s.distanceTo(mc.player)+" tool="+s.getMainHandItem());nextReply();
        }else{
            require(age<49,"bell did not cancel reply");
            if(s.gesture()!=Motion.SHELTER||ClientEvents.heard(worker.actor,worker.price))return;
            require(s.distanceToSqr(mc.player)<=12*12,"left before bell");
            empty(s);
            trace("TRADES_ALARM actor="+s.getId()+" shelter=true text=false t="+age);
            server(mc,SurveyTrades::quiet);step(17);
        }
    }
    private static void lineUp(ServerPlayer p){
        require(p.level().dimension()==Battle.DIM,"no field");
        var level=p.serverLevel();var ground=new FieldGround(level,SEED);
        for(int i=0;i<6;i++){
            double x=X+.5+SPACE*(2.5-i);
            var at=ground.exact((int)Math.floor(x),Z,false);
            require(at!=null&&face[i]>=0&&visage[i]!=0,"missing model or stage "+i);
            if(i==0)floor=at.y;
            require(floor==at.y,"uneven stage");
            var s=BlockCrown.SOLDIER.get().create(level);
            s.moveTo(x,floor,Z+.5,180,0);s.setYHeadRot(180);s.setYBodyRot(180);
            s.friendly(true);s.setNoAi(true);s.setNoGravity(true);s.setInvulnerable(true);
            s.occupation(4);s.uniform(0,Realm.PLACES[0].side(),false);s.identity(face[i]);
            s.visage(visage[i]);s.craft(i);
            require(s.getMainHandItem().isEmpty()&&s.getOffhandItem().isEmpty()&&level.noCollision(s)&&level.addFreshEntity(s),"occupied stage "+i);
            line[i]=s.getId();
        }
    }
    private static void turn(ServerPlayer p){
        int yaw=TURN[view];
        for(int id:line){
            var actor=(Soldier)p.serverLevel().getEntity(id);
            require(actor!=null&&actor.isAlive(),"lost worker");
            actor.moveTo(actor.getX(),floor,actor.getZ(),yaw,0);
            actor.setYHeadRot(yaw);actor.setYBodyRot(yaw);
        }
    }
    private static boolean ready(Minecraft mc){
        if(!live(mc))return false;
        for(int i=0;i<6;i++){
            if(!(mc.level.getEntity(line[i]) instanceof Soldier s)||s.craft()!=i||s.visage()!=visage[i]||
                s.face()!=face[i]||s.houseStyle()!=0||!s.getMainHandItem().isEmpty()||!s.getOffhandItem().isEmpty()||
                Math.abs(net.minecraft.util.Mth.wrapDegrees(s.getYHeadRot()-TURN[view]))>5)return false;
        }
        return true;
    }
    private static void frame(Minecraft mc){
        boolean close=view==4||view==5;
        double d=close?4.52:view==6?12.12:7.56;
        double aspect=mc.getWindow().getWidth()/(double)mc.getWindow().getHeight();
        double height=close?Math.max(2.52,4.46/aspect):Math.max(3.2,9.72/aspect);
        double dx=close?(view==4?1:-1)*SPACE*1.5:0;
        Vec3 eye=new Vec3(X+.5+dx,floor+1.25,Z+.5-d);
        require(mc.level.noCollision(new AABB(eye,eye).inflate(.2)),"lens collision");
        lens=new ArmorStand(mc.level,eye.x,eye.y,eye.z);
        lens.setPos(eye.x,eye.y-lens.getEyeHeight(),eye.z);
        lens.setYRot(lens.yRotO=0);lens.yHeadRot=lens.yHeadRotO=0;
        lens.setXRot(lens.xRotO=(float)Math.toDegrees(Math.atan2(eye.y-floor-1.09,d)));
        lens.xo=lens.getX();lens.yo=lens.getY();lens.zo=lens.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
        mc.options.fov().set(view==6?58:Math.max(30,(int)Math.ceil(Math.toDegrees(2*Math.atan(height/(2*d))))));
        mc.setCameraEntity(lens);
    }
    private static void release(Minecraft mc){
        if(lens!=null&&mc.player!=null)mc.setCameraEntity(mc.player);
        lens=null;
        shift(mc,false);
        mc.options.setCameraType(oldView);mc.options.hideGui=oldGui;mc.options.fov().set(oldFov);
    }
    /** A simultaneous luminance capture for the 12-block recognition test.
     * No texture, shader, material or graphics setting is changed. */
    private static void luminance(Minecraft mc) throws IOException{
        try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
                int abgr=image.getPixelRGBA(x,y);
                int grey=(54*(abgr&255)+183*(abgr>>>8&255)+19*(abgr>>>16&255)+128)>>8;
                image.setPixelRGBA(x,y,(abgr&0xff000000)|grey*0x010101);
            }
            image.writeToFile(mc.gameDirectory.toPath().resolve("screenshots/v3-trades-grey.png"));
        }
    }
    private static void clear(ServerPlayer p){
        if(p.level().dimension()!=Battle.DIM)return;
        for(int id:line)if(p.serverLevel().getEntity(id) instanceof Soldier s)s.discard();
    }
    private static void returned(ServerPlayer p){
        var data=CampaignData.get(p);var c=data.state;
        for(int id:line)require(p.getServer().getLevel(Battle.DIM).getEntity(id)==null,"left actor "+id);
        // A real town visit may advance the six-minute campaign clock. Remote
        // photos may not advance it, move the party or change the inventory.
        require(c.here==0&&c.time>=100&&c.time<=105,"left village or ran clock");
        if(c.time==100)require(c.random==home.rng,"unexpected random draw");
        c.time=home.time+(c.time-100);c.paused=home.paused;data.setDirty();
        require(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.position().distanceToSqr(home.pos)<.25&&home.items.equals(p.getInventory().save(new ListTag()))&&
            p.getInventory().selected==home.slot,"return state");
    }
    private static void run(Minecraft mc)throws IOException,ReflectiveOperationException{
        if(!scratch.equals(world))begin(mc);
        if(error!=null)throw new AssertionError(error);
        if(++ticks>1750||++age>360)throw new AssertionError("timeout "+mc.screen);
        if(pending)return;
        if(mc.screen instanceof PauseScreen||mc.screen instanceof ChatScreen){mc.setScreen(null);return;}
        switch(phase){
            case 0->{if(age>10&&mc.screen instanceof CampaignScreen){server(mc,SurveyTrades::start);step(1);}}
            case 1->{mc.options.hideGui=false;mc.getToasts().clear();Net.send("enter",0,0);step(2);}
            case 12->converse(mc);
            case 13,14,15,16->finishLine(mc);
            case 17->{if(live(mc)&&age>=24){Net.send("open",0,0);step(3);}}
            case 2->street(mc,0);
            case 3->{if(age>=10&&mc.screen instanceof CampaignScreen){
                var q=Realm.PLACES[HarbourPlan.SITE];Net.send("foot",q.bx(),q.bz()+99);step(4);
            }}
            case 4->street(mc,HarbourPlan.SITE);
            case 5->{if(age>=10&&mc.screen instanceof CampaignScreen){Net.send("foot",X,Z-16);step(6);}}
            case 6->{if(live(mc)&&age>=20&&mc.level.hasChunk(X>>4,Z>>4)){server(mc,SurveyTrades::lineUp);step(7);}}
            case 7->{if(age>=6&&ready(mc)){frame(mc);step(8);}}
            case 8->{
                if(age<19||!ready(mc))return;
                require(mc.getCameraEntity()==lens,"lens displaced");
                capture("trades-"+VIEWS[view]);photos++;
                if(view==6){luminance(mc);photos++;}
                trace("TRADES_FRAME "+VIEWS[view]+" eye="+lens.getEyePosition()+" fov="+mc.options.fov().get());
                if(++view<VIEWS.length){server(mc,SurveyTrades::turn);step(7);}
                else{release(mc);server(mc,SurveyTrades::clear);step(9);}
            }
            case 9->{if(live(mc)){Net.send("open",0,0);step(10);}}
            case 10->{if(age>8&&mc.screen instanceof CampaignScreen){server(mc,SurveyTrades::returned);step(11);}}
            case 11->{
                require(photos==12&&turns==3&&signal==null,"missing photograph");
                trace("TRADES_OK tools="+tools+" guards=2 dock="+dockTools+" styles=16 photos="+photos+" cleared=true ticks="+ticks);
                Survey.complete(mc);
            }
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(Throwable ex){
            release(mc);
            trace("TRADES_ERROR phase="+phase+" age="+age+" view="+view+" tools="+tools+" dock="+dockTools+" server="+realMask+"/"+realDock+" reply="+reply+" sent="+sent+" heard="+heard+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}

package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import java.util.HashSet;
import java.util.List;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.check;
import static cn.blockcrown.SurveyTowns.drive;

/** Only for the disposable, generated survey world. Keep a real observer in Qinghe,
 * check the two synced speakers and interact before staging the four time cues. */
final class SurveyCivic {
    private static final Realm.Place PLACE=Realm.PLACES[0];
    private static int phase,age,first=-1,answer=-1,clicked=-1,cue,noonTicks,nightTicks;
    private static boolean responded,seenNoon,seenNight,originalGui;
    private static volatile boolean seenMeal;
    private static ArmorStand lunchCamera;
    private static CameraType originalCamera;
    private static int eater=-1,framed;
    private static Vec3 tether;
    private static Vec3 waitingHorse(ServerPlayer p){
        var horses=p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class,
            p.getBoundingBox().inflate(36),h->h.getTags().contains(Battle.MOUNT)&&p.getUUID().equals(h.getOwnerUUID()));
        check(horses.size()==1,"missing personal mount");
        if(horses.isEmpty())return p.position();
        var horse=horses.get(0);
        check(horse.goalSelector.getAvailableGoals().stream().noneMatch(g->
            g.getGoal() instanceof net.minecraft.world.entity.ai.goal.RandomStrollGoal),"saddled horse still wanders");
        return horse.position();
    }
    private static final HashSet<Integer> eating=new HashSet<>();
    private static volatile boolean returned;
    private static volatile int scene;
    private static volatile boolean pending;
    private static int started,originalTime,originTick;
    private static Stop cart,foe;
    private record Stop(Campaign.Party actor,double x,double y){
        void place(int x,int z){actor.x=Terrain.gridX(PLACE.bx()+x);actor.y=Terrain.gridY(PLACE.bz()+z);}
        void restore(){actor.x=x;actor.y=y;}
    }
    private static Stop guest(Campaign campaign,int kind){
        for(var party:campaign.parties)if(party.kind==kind&&party.count>0&&
            Math.hypot(party.x-PLACE.x(),party.y-PLACE.y())>9)
            return new Stop(party,party.x,party.y);
        throw new IllegalStateException("missing moving party "+kind);
    }
    private static void view(Minecraft mc,double x,double y,double z){
        var p=mc.player;
        look(mc,(float)-Math.toDegrees(Math.atan2(x-p.getX(),z-p.getZ())),
            (float)Math.toDegrees(Math.atan2(p.getEyeY()-y,Math.hypot(x-p.getX(),z-p.getZ()))));
    }
    private static List<Soldier> actors(ServerPlayer p){
        return p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(42));
    }
    private static void market(ServerPlayer p){
        int workers=0,guards=0,moved=0,companions=0;
        var names=new HashSet<String>();
        for(var s:actors(p)){
            if(s.occupation()==6&&s.face()==24)companions++;
            if(s.station==null)continue;
            check(!s.isInWall(),"actor in a wall "+s.blockPosition());
            if(s.occupation()==1)guards++;
            if(s.occupation()!=4)continue;
            workers++;
            trace("CIVIC_WALK "+s.getId()+" "+s.getName().getString()+" motion="+s.gesture()+
                " x="+Math.round((s.getX()-PLACE.bx())*10)/10.+" z="+Math.round((s.getZ()-PLACE.bz())*10)/10.+
                " onGround="+s.onGround()+" idle="+s.getNavigation().isDone()+" seen="+s.hasLineOfSight(p));
            if(s.distanceToSqr(s.station)>2.25)moved++;
            check(s.hasCustomName()&&names.add(s.getName().getString()),"unidentified or duplicated resident");
        }
        trace("CIVIC_MARKET workers="+workers+" guards="+guards+" moved="+moved+" companions="+companions);
        check(workers==6&&guards==2&&moved>=5&&companions==1,"market roster");
    }
    private static void inspectClient(Minecraft mc){
        var actors=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(14),
            s->s.occupation()==4&&s.hasCustomName());
        Soldier nearest=null;
        double distance=17;
        boolean talking=false;
        for(var s:actors){
            if(s.isCustomNameVisible()){
                talking=true;
                Soldier other=null;
                double nearby=31;
                for(var peer:actors)if(peer!=s&&mc.player.hasLineOfSight(peer)&&peer.distanceToSqr(s)<nearby){
                    nearby=peer.distanceToSqr(s);other=peer;
                }
                if(other==null)view(mc,s.getX(),s.getY()+1.36,s.getZ());
                else{
                    // Frame the two bearings, not the midpoint in world coordinates.
                    // Otherwise the near speaker's face and caption fall outside the shot.
                    var eye=mc.player.getEyePosition();
                    var lead=s.position().add(0,1.29,0).subtract(eye).normalize();
                    var second=other.position().add(0,1.29,0).subtract(eye).normalize();
                    var aim=eye.add(lead.scale(.57)).add(second.scale(.43));
                    view(mc,aim.x,aim.y,aim.z);
                }
                if(first<0&&s.gesture()==Motion.WAVE){
                    first=s.getId();trace("CIVIC_CALL "+s.getName().getString());
                    cue=age+13;
                }
                if(first>=0&&s.getId()!=first&&answer<0&&s.gesture()==Motion.GREET){
                    answer=s.getId();trace("CIVIC_ANSWER "+s.getName().getString());
                    cue=age+13;
                }
            }
            if(clicked==s.getId()&&!responded){
                Object current=SurveyFaces.read("FieldReply","current");
                if(current!=null&&SurveyFaces.read(current,"speaker")==s){
                    String line=(String)SurveyFaces.read(current,"words");
                    if(!line.isBlank()&&s.gesture()==Soldier.speechMotion(line)&&s.gestureTime(s.tickCount)<34&&
                       s.getMainHandItem().isEmpty()&&s.getOffhandItem().isEmpty()){
                        trace("CIVIC_SPOKEN gesture="+s.gesture()+" line="+line);
                        responded=true;
                    }
                }
            }
            double d=s.distanceToSqr(mc.player);
            if(d<distance&&mc.player.hasLineOfSight(s)){nearest=s;distance=d;}
        }
        if(cue>0&&age==cue){
            int id=answer<0?first:answer;
            if(mc.level.getEntity(id) instanceof Soldier speaker)
                check(speaker.getMainHandItem().isEmpty(),"waving a tool");
            capture(answer<0?"civic-call":"civic-answer");
        }
        if(phase==3){
            if(age>42){
                check(responded,"right-click answer and delivery");
                trace("CIVIC_CLICK id="+clicked+" responded="+responded);
                phase=4;age=0;
            }
            return;
        }
        if(age==105||age==210&&answer<0)drive(mc,SurveyCivic::market);
        if(age<120||talking||answer<0&&age<320)return;
        check(first>=0&&answer>=0&&first!=answer,"two visible speakers");
        if(nearest!=null){
            view(mc,nearest.getX(),nearest.getY()+1.42,nearest.getZ());
            clicked=nearest.getId();
            mc.gameMode.interact(mc.player,nearest,InteractionHand.MAIN_HAND);
        }else check(false,"no worker in reach");
        phase=3;age=0;
    }
    private static void next(ServerPlayer p){scene++;started=p.tickCount;}
    private static int indoor(ServerPlayer p){
        int sheltered=0;
        for(var s:actors(p))if(s.occupation()==4){
            BlockPos floor=s.blockPosition().below();
            check(!s.isInWall(),"blocked threshold "+floor);
            if(p.serverLevel().getBlockState(floor).is(Blocks.SPRUCE_PLANKS))sheltered++;
            else if(scene==4)trace("CIVIC_OUTSIDE "+s.getName().getString()+" position="+s.blockPosition()+
                " distance="+s.distanceToSqr(s.station)+" idle="+s.getNavigation().isDone());
        }
        return sheltered;
    }
    private static void fixture(ServerPlayer p){
        Campaign c=CampaignData.get(p).state;
        if(c.seed!=143748L||c.here!=0||!"civic".equals(System.getProperty("blockcrown.survey"))){
            check(false,"requires a fresh civic survey in Qinghe");scene=-1;return;
        }
        int t=p.tickCount-started;
        switch(scene){
            case 0->{
                originalTime=c.time;originTick=p.tickCount;
                cart=guest(c,0);foe=guest(c,1);
                c.time=100;
                next(p);
            }
            case 1->{
                if(t<118)return;
                int workers=0;
                for(var s:actors(p))if(s.occupation()==4&&s.gesture()==Motion.CRAFT)workers++;
                trace("CIVIC_WORK crafting="+workers);
                check(workers>=3,"work animation");
                cart.place(0,-13);
                next(p);
            }
            case 2->{
                if(t<45)return;
                boolean guard=false,driver=false;
                for(var s:actors(p)){
                    if(s.occupation()==1&&s.station!=null&&s.gesture()==Motion.SIGNAL)guard=true;
                    if(s.occupation()==2&&s.gesture()==Motion.WAVE&&s.getName().getString().contains(cart.actor.name))driver=true;
                }
                trace("CIVIC_ARRIVAL signal="+guard+" driver="+driver);
                check(guard&&driver,"gate exchange");
                cart.restore();
                c.time=120;
                next(p);
            }
            case 3->{
                for(var s:actors(p))if(s.occupation()==4&&s.isUsingItem()&&s.getMainHandItem().is(Items.BREAD))eating.add(s.getId());
                if(t<150||!seenMeal&&t<260)return;
                int bread=0;
                for(var s:actors(p))if(s.occupation()==4&&s.getMainHandItem().is(Items.BREAD))bread++;
                trace("CIVIC_MEAL bread="+bread+" eating="+eating.size());
                check(bread==6&&eating.size()>=2,"lunch missing "+bread);
                foe.place(128,0);
                next(p);
            }
            case 4->{
                if(t<240)return;
                int alarm=0,signal=0,home=indoor(p);
                for(var s:actors(p)){
                    if(s.occupation()==4&&s.gesture()==Motion.SHELTER&&!s.isUsingItem())alarm++;
                    if(s.occupation()==1&&s.station!=null&&s.gesture()==Motion.SIGNAL)signal++;
                }
                trace("CIVIC_SHELTER warned="+alarm+" guards="+signal+" inside="+home);
                check(alarm==6&&signal==2&&home>=5,"shelter and signals");
                foe.restore();c.time=220;
                next(p);
            }
            case 5->{
                if(t<110)return;
                check(indoor(p)>=5,"residents left at night");
                c.time=originalTime+(p.tickCount-originTick)/144;
                next(p);
            }
            case 6->{
                if(t<188)return;
                double drift=waitingHorse(p).distanceTo(tether);
                trace("CIVIC_MOUNT distance="+drift);
                check(drift<5,"mount left the market");
                int remaining=indoor(p);
                trace("CIVIC_REOPEN stillInside="+remaining);
                check(remaining==0,"failed dawn departure");
                next(p);
            }
        }
    }
    /** Survey-only camera. It is never added to a level and never moves the player.
     * Check the face and the hand separately so passing escorts cannot mask the loaf. */
    private static boolean clear(Minecraft mc,Soldier diner,Vec3 eye){
        var box=new AABB(eye,eye).inflate(.24);
        if(mc.level.getBlockCollisions(null,box).iterator().hasNext())return false;
        var chest=diner.position().add(0,1.08,0);
        var others=mc.level.getEntitiesOfClass(LivingEntity.class,new AABB(eye,chest).inflate(.65),e->e!=diner);
        for(var to:new Vec3[]{chest,diner.getEyePosition()}){
            if(mc.level.clip(new ClipContext(eye,to,ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,mc.player)).getType()!=HitResult.Type.MISS)return false;
            for(var other:others){
                var body=other.getBoundingBox().inflate(.2);
                if(body.contains(eye)||body.clip(eye,to).isPresent())return false;
            }
        }
        return true;
    }
    private static boolean frameMeal(Minecraft mc,Soldier diner){
        // Prefer a three-quarter view on the bread hand. Smaller distances also fit
        // the two indoor dining spots, where the front wall is close to the table.
        for(double radius:new double[]{2.25,1.83,1.46})for(int turn:new int[]{34,49,-34,18,-52,68,-68,0,83,-83}){
            double yaw=Math.toRadians(diner.yBodyRot+turn);
            var from=diner.position().add(-Math.sin(yaw)*radius,1.48,Math.cos(yaw)*radius);
            if(!clear(mc,diner,from))continue;
            var eye=new ArmorStand(mc.level,from.x,from.y,from.z);
            eye.setPos(from.x,from.y-eye.getEyeHeight(),from.z);
            var aim=diner.position().add(0,1.14,0).subtract(from);
            eye.setYRot(eye.yRotO=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z)));
            eye.yHeadRot=eye.yHeadRotO=eye.getYRot();
            eye.setXRot(eye.xRotO=(float)Math.toDegrees(Math.atan2(-aim.y,aim.horizontalDistance())));
            eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
            originalCamera=mc.options.getCameraType();originalGui=mc.options.hideGui;
            lunchCamera=eye;eater=diner.getId();framed=0;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui=true;
            mc.setCameraEntity(eye);
            trace("CIVIC_LUNCH_VIEW id="+eater+" angle="+turn+" radius="+radius);
            return true;
        }
        return false;
    }
    private static void releaseCamera(Minecraft mc){
        if(lunchCamera==null)return;
        if(mc.player!=null)mc.setCameraEntity(mc.player);
        mc.options.setCameraType(originalCamera);mc.options.hideGui=originalGui;
        lunchCamera=null;framed=noonTicks=0;eater=-1;
    }
    private static void lunch(Minecraft mc){
        if(lunchCamera!=null){
            if(mc.level.getEntity(eater) instanceof Soldier s&&s.isUsingItem()&&
                s.getMainHandItem().is(Items.BREAD)&&clear(mc,s,lunchCamera.getEyePosition())){
                // Do not photograph the previous frame or the lowering hand.
                if(++framed>=4&&(s.getTicksUsingItem()>=13||framed>=15)){
                    trace("CIVIC_BITE id="+eater+" useTicks="+s.getTicksUsingItem());
                    capture("civic-lunch");seenMeal=true;
                }
                return;
            }
            releaseCamera(mc);
        }
        for(var s:mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(32)))
            if(s.occupation()==4&&s.isUsingItem()&&s.getMainHandItem().is(Items.BREAD)&&
                s.getUseItemRemainingTicks()>=7&&frameMeal(mc,s))break;
    }
    // The integrated server can deliver its time between client ticks.
    // Check what is passed to the renderer once day/night have settled.
    private static int noonFrames,nightFrames,skyErrors;
    static void beforeRender(){
        int stage=scene;
        if(phase!=4||!(stage==3&&seenNoon||stage==5&&seenNight))return;
        var mc=Minecraft.getInstance();
        if(!live(mc))return;
        long sky=Math.floorMod(mc.level.getDayTime(),24000L);
        if(stage==3)noonFrames++;else nightFrames++;
        long start=stage==3?5900:15900;
        if(sky<start||sky>start+1000){
            if(skyErrors++==0)trace("CIVIC_FLASH stage="+stage+" sky="+sky);
        }
    }
    static void tick(Minecraft mc){
        if(scene!=3||seenMeal||!live(mc))releaseCamera(mc);
        if(++age>1500){
            trace("CIVIC_TIMEOUT phase="+phase+" scene="+scene+" screen="+mc.screen);
            releaseCamera(mc);mc.options.hideGui=false;capture("civic-stall");mc.stop();return;
        }
        if(phase==0&&age>=24&&mc.screen instanceof CampaignScreen){
            Net.send("enter",0,0);phase=1;age=0;return;
        }
        if(phase==5){
            if(!(mc.screen instanceof CampaignScreen))return;
            if(!pending&&!returned){
                pending=true;
                drive(mc,p->{
                    var c=CampaignData.get(p).state;
                    check(c.here==0&&c.encounter<0&&!p.getPersistentData().contains(Battle.BACKUP)&&
                        p.level().dimension()==net.minecraft.world.level.Level.OVERWORLD,"return to Qinghe");
                    trace("CIVIC_RETURN here="+c.here+" encounter="+c.encounter+" backup="+p.getPersistentData().contains(Battle.BACKUP));
                    returned=true;
                });
            }
            if(returned){
                trace("CIVIC_END noon="+seenNoon+" night="+seenNight+" errors="+SurveyTowns.errors);
                Survey.complete(mc);
            }
            return;
        }
        if(!live(mc))return;
        if(phase==1){
            // Wait for the actual mount before checking ownership on the server.
            // Vanilla syncs a horse's label and saddle to clients, not its owner UUID.
            if(mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class,
                    mc.player.getBoundingBox().inflate(36),h->h.hasCustomName()&&h.isSaddled()&&h.getName().getString().equals("战马")).isEmpty())return;
            drive(mc,p->{
                var ground=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed);
                tether=waitingHorse(p);
                var where=ground.required(PLACE.bx()-3,PLACE.bz()-8);
                p.teleportTo(where.x,where.y,where.z);
            });
            phase=2;age=0;return;
        }
        if(phase==2||phase==3){
            if(first<0)view(mc,PLACE.bx()-5.5,mc.player.getY()+1.4,PLACE.bz()-4.5);
            inspectClient(mc);return;
        }
        if(scene<0||scene==7){
            check(seenNoon&&seenNight,"sky did not follow clock");
            trace("CIVIC_SKY noon="+noonFrames+" night="+nightFrames+" mismatches="+skyErrors);
            check(noonFrames>0&&nightFrames>0&&skyErrors==0,"clock flicker at render time");
            phase=5;age=0;
            Net.send("open",0,0);return;
        }
        long sky=Math.floorMod(mc.level.getDayTime(),24000L);
        // The screen texture still belongs to the previous frame when a packet arrives.
        // Measure the client sky as well as the clock after the renderer has had time to settle.
        noonTicks=scene==3&&sky>=5900&&sky<=6900?noonTicks+1:0;
        nightTicks=scene==5&&sky>=15900&&sky<=16900?nightTicks+1:0;
        if(noonTicks>=18&&!seenNoon&&lunchCamera==null){
            float stars=mc.level.getStarBrightness(1f);
            check(stars<.05f,"stars overhead at noon");
            seenNoon=true;trace("CIVIC_NOON sky="+sky+" stars="+stars);capture("civic-noon");
        }
        if(nightTicks>=18&&!seenNight){
            float stars=mc.level.getStarBrightness(1f);
            check(stars>.18f,"no starlight after dark");
            seenNight=true;trace("CIVIC_NIGHT sky="+sky+" stars="+stars);capture("civic-night");
        }
        if(scene==2)view(mc,PLACE.bx()-.5,mc.player.getY()+1.4,PLACE.bz()-12.5);
        else if(scene==1)view(mc,PLACE.bx()-6.5,mc.player.getY()+1.4,PLACE.bz()-8.5);
        else view(mc,PLACE.bx()-8.5,mc.player.getY()+2.5,PLACE.bz()-6);
        if(scene==3&&!seenMeal)lunch(mc);
        if(age%4==0&&!pending){
            pending=true;
            drive(mc,p->{
                try {fixture(p);}
                finally {pending=false;}
            });
        }
    }
}

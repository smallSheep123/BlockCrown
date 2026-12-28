package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.member;

/** Four invited companions, a fifth petitioner with an open delivery,
 * a real sentinel greeting, and two right-click transitions from the street. */
final class SurveyEntourage {
    private static final int[] GUESTS={1,3,4,6,0};
    private static int stage,age,visits,looked,focus,images,precision;
    private static volatile boolean waiting;
    private static volatile String error,expected;
    private static volatile int target;
    private static String world;
    private static CameraType view;
    private static int fov;
    private static boolean hidden;
    private static ListTag bag;
    private static long[] signature;
    private static final Set<Integer> seen=new HashSet<>();
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void next(int phase){stage=phase;age=precision=0;}
    private static void drive(Minecraft mc,Consumer<ServerPlayer> work){
        waiting=true;
        SurveyTowns.drive(mc,p->{
            try{
                check("entourage".equals(System.getProperty("blockcrown.survey"))&&world!=null&&world.startsWith("Survey")&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.getServer().isSingleplayerOwner(p.getGameProfile()),"scratch only");
                work.accept(p);
            }catch(RuntimeException|AssertionError e){error=e.toString();}
            finally{waiting=false;}
        });
    }
    private static void say(Campaign c,int who,int code){
        var link=c.tales.links[who];int ticket=Tales.token(link,code),before=link.revision;
        c.command("talk",who,ticket);
        check(link.revision==before+1,"unavailable option "+who+" / "+code+" at "+c.here+" "+c.message);
    }
    private static void visit(Campaign c,int site){
        var p=Realm.PLACES[site];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"wrong town");
    }
    private static long[] key(Campaign c){
        var t=c.tales;
        return new long[]{t.companion,t.riders,t.active,t.until,c.battles,c.gold,c.renown,c.xp,c.count(),
            t.links[1].revision,t.links[3].revision,t.links[4].revision,t.links[6].revision,t.links[0].revision};
    }
    private static void launch(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level()==p.getServer().overworld()&&c.seed==143748L&&c.battles==0&&!p.getPersistentData().contains(Battle.BACKUP),"fresh world");
        if(visits==0){
            check(c.tales.seats()==0&&c.tales.active<0,"existing company");
            c.paused=true;c.gold=500;c.renown=45;
            bag=p.getInventory().save(new ListTag());
            for(int who:GUESTS){
                var person=Roadfolk.ALL[who];visit(c,person.home());say(c,who,Tales.VILLAGE);
                if(who==0)break;
                c.cargo[person.good()]=person.amount();visit(c,person.refuge());
                say(c,who,Tales.PROOF);say(c,who,Tales.PUBLIC);say(c,who,Tales.INVITE);
            }
            check(c.here==0&&c.tales.seats()==4&&c.tales.active==0&&c.tales.validSeats(c)&&c.stories.valid(c),"preparation");
            signature=key(c);trace("ENTOURAGE_MAP seats="+c.tales.names()+" traveller="+Roadfolk.ALL[0].name()+" request="+c.tales.tracker(c));
        }else check(Arrays.equals(signature,key(c)),"state changed between visits");
        Net.sendView(p,c,0);
    }
    @SuppressWarnings("unchecked")
    private static void place(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM,"wrong dimension");
        var c=CampaignData.get(p).state;var field=SurveyEngines.field(p);
        var list=(Map<Integer,Soldier>)member(member(field,"walk"),"travellers");
        check(list.size()==5,"street party "+list.keySet()+" riders="+c.tales.names()+" active="+c.tales.active);
        var floor=(FieldGround)member(field,"ground");
        var near=p.level().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(35),LivingEntity::isAlive);
        double closest=100;
        for(int who:GUESTS){
            Soldier s=list.get(who);
            check(s!=null&&s.isAlive()&&s.face()==24+who&&s.occupation()==6&&
                s.getName().getString().contains(Roadfolk.ALL[who].name())&&s.distanceToSqr(p)<150,
                "missing accompanying traveller "+who);
            check(near.stream().filter(f->f.occupation()==6&&f.face()==s.face()).count()==1,"duplicate at home "+who);
            check(seen.add(s.getId()),"stale entity id");
            for(var other:list.values())if(s!=other)closest=Math.min(closest,s.distanceToSqr(other));
        }
        check(closest>.59,"traveller overlap "+closest);
        var actor=list.get(focus);target=actor.getId();
        expected=Courtesy.answer(c,Courtesy.SALUTE,6,focus,true).words();
        Vec3 result=null;double score=Double.POSITIVE_INFINITY;
        for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
            int d=dx*dx+dz*dz;if(d<4||d>9)continue;
            var at=floor.exact(actor.getBlockX()+dx,actor.getBlockZ()+dz,true);
            if(at==null||Math.abs(at.y-actor.getY())>1.1)continue;
            Vec3 eye=at.add(0,p.getEyeHeight(),0),face=actor.getEyePosition();
            if(p.level().clip(new net.minecraft.world.level.ClipContext(eye,face,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS)continue;
            if(!p.level().getEntitiesOfClass(LivingEntity.class,new AABB(eye,face).inflate(.4),
                m->m!=p&&m!=actor&&m.getBoundingBox().inflate(.2).clip(eye,face).isPresent()).isEmpty())continue;
            double cost=at.distanceTo(p.position())+Math.abs(Math.sqrt(d)-2.65);
            if(cost<score){score=cost;result=at;}
        }
        check(result!=null,"no angle to speaker");
        p.teleportTo(result.x,result.y,result.z);
        trace("ENTOURAGE_FIELD visit="+visits+" active="+c.tales.active+" minSpace="+Math.sqrt(closest)+" target="+focus+" id="+target);
    }
    private static void verify(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
            SurveyEngines.field(p)==null&&bag.equals(p.getInventory().save(new ListTag())),"inventory and return");
        check(Arrays.equals(signature,key(c))&&c.here==0&&c.tales.validSeats(c),"party or ongoing commission mutated");
        var room=p.getServer().getLevel(Battle.DIM);
        for(var e:room.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e.getTags().contains(Battle.MOUNT)),"actor survived visit");
    }
    private static boolean aim(Minecraft mc){
        if(!live(mc)||!(mc.level.getEntity(target) instanceof Soldier actor))return false;
        var d=actor.getEyePosition().subtract(mc.player.getEyePosition());
        look(mc,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)Math.toDegrees(Math.atan2(-d.y,d.horizontalDistance())));
        boolean hit=mc.hitResult instanceof EntityHitResult i&&i.getEntity()==actor&&mc.player.hasLineOfSight(actor);
        if(hit){looked=age;precision++;}else precision=0;
        if(precision==0&&age>22&&age%17<3)mc.options.keyLeft.setDown(true);else mc.options.keyLeft.setDown(false);
        return precision>=8;
    }
    private static void restore(Minecraft mc){
        mc.options.keyLeft.setDown(false);mc.options.keyUp.setDown(false);
        mc.setCameraEntity(mc.player);mc.options.setCameraType(view);mc.options.fov().set(fov);mc.options.hideGui=hidden;
    }
    private static void camera(Minecraft mc){
        var center=mc.player.position().add(0,.9,-1);
        var pos=center.add(-.45,3.8,-7.6);
        var stand=new ArmorStand(mc.level,pos.x,pos.y,pos.z);
        var d=center.subtract(stand.getEyePosition());
        stand.setYRot(stand.yRotO=(float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        stand.yHeadRot=stand.yHeadRotO=stand.getYRot();
        stand.setXRot(stand.xRotO=(float)Math.toDegrees(Math.atan2(-d.y,d.horizontalDistance())));
        stand.xo=stand.getX();stand.yo=stand.getY();stand.zo=stand.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(69);mc.options.hideGui=true;mc.setCameraEntity(stand);
    }
    static void tick(Minecraft mc){
        if(!Objects.equals(world,Survey.scratch)){
            world=Survey.scratch;next(0);images=visits=looked=0;seen.clear();error=null;waiting=false;
            view=mc.options.getCameraType();fov=mc.options.fov().get();hidden=mc.options.hideGui;
        }
        try{
            if(error!=null)throw new AssertionError(error);
            check(++age<390,"timeout "+stage+" focus "+focus+" last "+looked);
            if(waiting)return;
            switch(stage){
                case 0->{if(age>15&&mc.screen instanceof CampaignScreen){
                    focus=visits==0?4:0;
                    drive(mc,SurveyEntourage::launch);next(1);
                }}
                case 1->{if(age>15){Net.send("enter",0,0);next(2);}}
                case 2->{if(live(mc)&&age>48){if(visits==0)camera(mc);next(3);}}
                case 3->{
                    if(age>65){
                        if(visits==0){capture("entourage-street");images++;restore(mc);}
                        drive(mc,SurveyEntourage::place);next(4);
                    }
                }
                case 4->{if(aim(mc)){Net.send("greet",Courtesy.SALUTE,0);next(5);}}
                case 5->{
                    if(!aim(mc)||!ClientEvents.heard(target,expected))return;
                    capture(visits==0?"entourage-salute":"entourage-errand");images++;
                    trace("ENTOURAGE_HEARD target="+focus+" "+expected);
                    KeyMapping.click(mc.options.keyUse.getKey());next(6);
                }
                case 6->{if(mc.screen instanceof CampaignScreen map&&age>10){
                    var people=member(map,"people");
                    check(SurveyChapters.tab(map,"PEOPLE")&&(int)member(people,"id")==focus&&
                        !(boolean)member(people,"nobles")&&!(boolean)member(people,"family"),"wrong right-click conversation "+member(people,"id"));
                    capture(visits==0?"entourage-companion":"entourage-delivery");images++;
                    drive(mc,SurveyEntourage::verify);next(7);
                }}
                case 7->{if(++visits<2){next(0);return;}
                    trace("ENTOURAGE_END errors=0 visits="+visits+" contacts=2 entities="+seen.size()+" photos="+images+" cleanup=true inventory=true");
                    restore(mc);Survey.complete(mc);
                }
            }
        }catch(RuntimeException|AssertionError e){
            if(mc.player!=null)restore(mc);
            trace("ENTOURAGE_ERROR phase="+stage+" "+e);trace("ENTOURAGE_END errors=1");Survey.complete(mc);
        }
    }
}

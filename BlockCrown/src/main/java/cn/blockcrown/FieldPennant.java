package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.FieldSignals;
import cn.blockcrown.sim.FieldOrders;
import cn.blockcrown.sim.Muster;
import cn.blockcrown.sim.Rampart;
import cn.blockcrown.sim.RallyTrail;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;

import static cn.blockcrown.sim.FieldSignals.*;

/** Transient, authoritative signals. The client sends a key edge only. All
 * selection, line of sight and terrain work happens once on the server.
 * No extra AI goal, persistent blocks, tracking packets or chunk tickets. */
final class FieldPennant {
    private final Battle battle;
    private final ServerPlayer hero;
    private final FieldGround ground;
    private final FieldPlan plan;
    private final Siege siege;
    private final List<Soldier> men;
    private final FieldMarks target,standard;
    private FieldIntercept pursuit;
    private final IdentityHashMap<Soldier,Vec3> posts=new IdentityHashMap<>();
    private final ArrayList<Soldier> bowmen=new ArrayList<>(CAP);
    private Soldier mark;
    private int until,next,flagUntil,flagLimit,flagGroups,groups,nextSweep;
    private final int[] assignedCount=new int[4],atPost=new int[4];
    int volleys,rallies;
    private boolean single;
    FieldPennant(Battle b,ServerPlayer p,FieldGround world,FieldPlan line,Siege wall,List<Soldier> troops){
        battle=b;hero=p;ground=world;plan=line;siege=wall;men=troops;
        target=new FieldMarks(ground.level);standard=new FieldMarks(ground.level);
    }
    private void message(String line){hero.displayClientMessage(Component.literal(line),true);}
    private void sound(){hero.playSound(SoundEvents.ARMOR_EQUIP_CHAIN,.77f,1.28f);}
    int posted(){return posts.size();}
    int arrived(){return atPost[0];}
    int shooters(){return bowmen.size();}
    Soldier focus(){return mark;}
    int calls(){return volleys+rallies+(pursuit==null?0:pursuit.dispatched);}
    boolean intercepting(Soldier s){return pursuit!=null&&pursuit.assigned(s);}
    boolean pursuing(int group){return pursuit!=null&&pursuit.size(group)>0;}
    LivingEntity direct(Soldier s,LivingEntity foe){return pursuit==null?foe:pursuit.focus(s,foe);}
    void tick(){if(pursuit!=null)pursuit.tick();}
    Vec3 post(Soldier s){return posts.get(s);}
    boolean assigned(Soldier s){
        return intercepting(s)||posts.containsKey(s)||mark!=null&&mark.isAlive()&&battle.time()<until&&bowmen.contains(s);
    }
    String summary(int group){
        if(mark!=null&&(group==0||group==ARCHERS))return (single?"单轮齐射 ":"集射 ")+bowmen.size()+" 人";
        if(pursuit!=null){
            String current=pursuit.summary(group);
            if(current!=null)return current;
        }
        if(groups!=0&&(group==0||(groups&(1<<group))!=0))
            return "集结 "+atPost[group]+"/"+assignedCount[group]+" 人到位";
        return null;
    }
    void cancel(int group){
        nextSweep=0;
        if(pursuit!=null)pursuit.cancel(group);
        if(group==0||group==ARCHERS)clearTarget();
        if(group==0){posts.clear();groups=0;}
        else if((groups&(1<<group))!=0){
            posts.keySet().removeIf(s->group(s.role)==group);
            groups&=~(1<<group);
        }
        flagGroups&=groups;
        if(flagGroups==0){standard.clear();flagUntil=0;}
    }
    private void clearTarget(){
        target.clear();bowmen.clear();mark=null;until=0;single=false;
    }
    void hush(int group){
        if(pursuit!=null)pursuit.cancel(group);
        if(group==0||group==ARCHERS)clearTarget();
    }
    /** A designated target is the only exception to hold fire. Use the
     * ordinary draw, impact prediction, friendly body and terrain checks.
     * An archer that releases is removed from this volley immediately. */
    boolean singleVolley(Soldier s,int now){
        if(mark==null||!bowmen.contains(s))return false;
        if(now>=until||!mark.isAlive()||mark.level()!=ground.level){
            clearTarget();return false;
        }
        if(s.isNoAi()||s.archery.sidearm()||!s.getMainHandItem().is(Items.BOW))return false;
        if(s.isUsingItem())s.archery.track(s);
        int ready=battle.readyAt(s);
        if(now<=ready||!battle.decisionSlot(s,ready))return true;
        if(!marksman(ARCHERS,s.role,battle.commands(s),s.hurtTime<=7,s.parapet,s.distanceToSqr(mark))){
            s.archery.cancel(s);return true;
        }
        int released=s.archery.releases;
        battle.firstResponse(s,ready);
        s.archery.think(s,mark,now,3,s.hasLineOfSight(mark),siege!=null,plan.choke(),ground,s.position());
        if(s.archery.releases!=released){
            bowmen.remove(s);
            if(bowmen.isEmpty())clearTarget();
        }
        return true;
    }
    /** Called with the ordinary ten-tick HUD report, never from rendering. */
    void refresh(){
        int now=battle.time();
        if(!posts.isEmpty()&&now>=nextSweep){
            nextSweep=now+10;
            groups=0;
            boolean advancing=false;
            java.util.Arrays.fill(assignedCount,0);
            java.util.Arrays.fill(atPost,0);
            for(var it=posts.entrySet().iterator();it.hasNext();){
                var entry=it.next();
                Soldier s=entry.getKey();
                Vec3 p=entry.getValue();
                if(!s.isAlive()||s.level()!=ground.level||!battle.commands(s)||
                        siege!=null&&!s.parapet&&siege.route.upstairs(p)&&!siege.stairs.ascending(s,p)){
                    it.remove();continue;
                }
                int group=group(s.role);
                groups|=1<<group;
                assignedCount[group]++;assignedCount[0]++;
                var body=s.isPassenger()?s.getVehicle():s;
                if(Rampart.arrived(body.getX()-p.x,body.getY()-p.y,body.getZ()-p.z,s.isPassenger())&&
                    (siege==null||!siege.route.upstairs(p)||siege.route.upstairs(s.position()))){
                    atPost[group]++;atPost[0]++;
                }else if((flagGroups&1<<group)!=0)advancing=true;
            }
            flagGroups&=groups;
            // Long marches over parapets and down stairs keep the same
            // standard. Once the rank is together, fighting cannot renew it.
            if(!advancing)flagLimit=flagUntil;
            else if(flagUntil<flagLimit)flagUntil=Math.min(flagLimit,Math.max(flagUntil,now+40));
        }
        if(flagUntil>0&&(now>=flagUntil||flagGroups==0)){standard.clear();flagUntil=0;flagGroups=0;}
        if(mark==null)return;
        if(!mark.isAlive()||mark.level()!=ground.level||now>=until){clearTarget();return;}
        bowmen.removeIf(s->!s.isAlive()||!battle.commands(s)||s.archery.sidearm());
        if(bowmen.isEmpty()){clearTarget();return;}
        target.guide(mark.position().add(0,mark.getBbHeight()+.86,0),"集射",now);
    }
    double score(Soldier s,LivingEntity foe,double base,double sq,int now){
        if(mark!=foe||now>=until||!bowmen.contains(s)||s.archery.sidearm())return base;
        boolean available=marksman(ARCHERS,s.role,battle.commands(s),s.hurtTime<=7,s.parapet,sq);
        if(!available)return base;
        // The archer's existing blocked-lane backoff must win over the flag.
        boolean ignored=s.archery.score(foe,0,sq,now)>0;
        return priority(base,sq,ignored,!ignored&&s.hasLineOfSight(foe));
    }
    /** The first body in front of the first solid face owns the reticle.
     * Do not select an enemy behind a friend, a horse or a gate. */
    void signal(int selected){
        if(battle.time()<next)return;
        next=battle.time()+COOLDOWN;
        if(siege!=null&&siege.artillery.signals.signal(selected))return;
        var eye=hero.getEyePosition();
        var end=eye.add(hero.getLookAngle().scale(RANGE));
        var hit=ground.level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,hero));
        end=hit.getLocation();
        double first=eye.distanceToSqr(end);
        Soldier pick=null;
        for(var unit:men){
            if(!unit.isAlive()||unit.level()!=ground.level)continue;
            var body=unit.getBoundingBox().inflate(.12,.06,.12).clip(eye,end);
            if(body.isPresent()&&eye.distanceToSqr(body.get())<first){
                pick=unit;first=eye.distanceToSqr(body.get());
            }
            if(unit.isPassenger()){
                var horse=unit.getVehicle().getBoundingBox().clip(eye,end);
                if(horse.isPresent()&&eye.distanceToSqr(horse.get())<first){
                    pick=unit;first=eye.distanceToSqr(horse.get());
                }
            }
        }
        if(pick!=null){
            if(pick.friendly()){message("前方是友军");return;}
            if(!hero.hasLineOfSight(pick)){message("目标被遮挡");return;}
            if(selected==INFANTRY||selected==MOUNTED){
                if(pursuit==null)pursuit=new FieldIntercept(battle,hero,siege,men,plan.choke());
                if(pursuit.call(selected,pick))sound();
            }else designate(selected,pick);
            return;
        }
        if(hit.getType()!=HitResult.Type.BLOCK||hit.getDirection()!=Direction.UP){
            message("对准敌军或 "+RANGE+" 格内的地面");return;
        }
        var pos=hit.getBlockPos();
        if(siege!=null){
            Vec3 top=siege.route.deck(pos.getX(),pos.getZ());
            if(top!=null&&Math.abs(top.y-end.y)<=.85){rally(selected,top,true);return;}
        }
        var point=ground.exact(pos.getX(),pos.getZ(),true);
        if(point==null||Math.abs(point.y-end.y)>.85||Math.abs(point.x-plan.x())>74||Math.abs(point.z-plan.z())>74){
            message("此处无法列阵");return;
        }
        rally(selected,point,false);
    }
    private void designate(int selected,Soldier enemy){
        if(!selected(selected,ARCHERS)){message("请先选射手或全军");return;}
        var able=new ArrayList<Soldier>();
        for(Soldier s:men){
            if(s.archery==null||!s.isAlive()||!battle.receivesOrder(s)||s.isNoAi()||s.hurtTime>7||
                    s.archery.sidearm()||!s.getMainHandItem().is(Items.BOW)||siege!=null&&siege.artillery.crewing(s))continue;
            if(marksman(selected,s.role,true,true,s.parapet,s.distanceToSqr(enemy))&&s.hasLineOfSight(enemy))able.add(s);
        }
        if(able.isEmpty()){message("没有可指挥且能瞄准目标的射手");return;}
        able.sort(Comparator.comparingDouble(s->s.distanceToSqr(enemy)));
        clearTarget();
        single=true;
        for(int i=0;i<Math.min(CAP,able.size());i++){
            var shooter=able.get(i);bowmen.add(shooter);
            single&=battle.fieldOrder(shooter)==FieldOrders.STOP;
        }
        mark=enemy;until=battle.time()+VOLLEY;volleys++;
        sound();refresh();
        message(single?"§f"+bowmen.size()+" 名射手单轮齐射，放箭后停手":
                "§f"+bowmen.size()+" 名射手集射，持续 "+VOLLEY/20+" 秒");
    }
    private boolean bank(double from,double to){
        return sameSide(siege!=null,siege==null||siege.opened,siege==null?0:siege.z,from,to);
    }
    private int floor(int x,int z,boolean riding){
        Vec3 spot=ground.exact(x,z,true);
        if(spot==null||riding&&!ground.clearance(spot))return Muster.CLOSED;
        return (int)spot.y;
    }
    private int deckFloor(int x,int z,boolean riding){
        Vec3 p=siege.route.deck(x,z);
        return riding||p==null?Muster.CLOSED:(int)p.y;
    }
    private void rally(int selected,Vec3 centre,boolean high){
        int[] counts=new int[4],placed=new int[4];
        var able=new ArrayList<Soldier>();
        for(Soldier s:men)if(s.isAlive()&&battle.receivesOrder(s)&&!s.isNoAi()){
            if(siege!=null){
                if(siege.artillery.crewing(s)||!s.parapet&&siege.ladders.carrier(s))continue;
                if(high){
                    if(!s.parapet||!siege.route.upstairs(s.position()))continue;
                }else if(s.parapet){
                    if(centre.z<siege.z+5||!siege.opened&&siege.attacking(s))continue;
                }else if(!bank(s.getZ(),centre.z))continue;
            }
            able.add(s);counts[group(s.role)]++;
        }
        if(high)siege.stairs.nominate(able,selected,centre);
        if(able.isEmpty()){message(high?"没有可调的守墙部队":"没有可调往此处的部队");return;}
        if(high)able.sort(Comparator.comparingDouble(Soldier::getX));
        var feet=new Muster(hero.getBlockX(),hero.getBlockY(),hero.getBlockZ(),high?this::deckFloor:this::floor);
        var nextPosts=new IdentityHashMap<Soldier,Vec3>();
        double theta=Math.toRadians(hero.getYRot()),sin=Math.sin(theta),cos=Math.cos(theta);
        int row=0,remaining=RallyTrail.BUDGET;
        for(var s:able){
            if(high){
                int z=(int)Math.floor(centre.z);
                int x=siege.x+Rampart.rank((int)Math.floor(centre.x)-siege.x,row++,able.size());
                if(z<siege.z-1)x=Math.max(siege.x-2,Math.min(siege.x+2,x));
                int y=deckFloor(x,z,false);
                if(y==Muster.CLOSED)continue;
                var at=feet.claim(x,y,z,false);
                if(at!=null)nextPosts.put(s,new Vec3(at.x()+.5,at.y(),at.z()+.5));
                continue;
            }
            int g=group(s.role);
            boolean riding=s.isPassenger();
            var v=slot(g,placed[g]++,counts[g],plan.files(),plan.choke());
            int x=(int)Math.floor(centre.x+cos*v.x()-sin*v.z());
            int z=(int)Math.floor(centre.z+sin*v.x()+cos*v.z());
            if(!bank(centre.z,z+.5))continue;
            int y=floor(x,z,riding);
            if(riding&&y==Muster.CLOSED){
                int side=v.x()<0?-1:1;
                for(int i=0;i<RallyTrail.EXTRA&&remaining>0;i++){
                    remaining--;
                    int a=x+RallyTrail.x(i,side),b=z+RallyTrail.z(i);
                    int h=floor(a,b,true);
                    if(h==Muster.CLOSED||Math.abs(h-centre.y)>3)continue;
                    x=a;z=b;y=h;break;
                }
            }
            if(y==Muster.CLOSED||Math.abs(y-centre.y)>3)continue;
            var p=feet.claim(x,y,z,riding);
            if(p==null||!bank(centre.z,p.z()+.5)||Math.abs(p.y()-centre.y)>3)continue;
            nextPosts.put(s,new Vec3(p.x()+.5,p.y(),p.z()+.5));
        }
        int climbing=0;
        if(high)for(var s:able)if(!s.parapet&&nextPosts.containsKey(s)){
            if(siege.stairs.order(s,nextPosts.get(s)))climbing++;
            else nextPosts.remove(s);
        }
        if(nextPosts.isEmpty()){message("地面受阻，换一处集结");return;}
        cancel(selected);
        boolean wallRoute=high;
        for(var s:able)if(nextPosts.containsKey(s)){
            posts.put(s,nextPosts.get(s));groups|=1<<group(s.role);
            wallRoute|=s.parapet;
            battle.rally(s);
        }
        battle.relay(nextPosts.keySet());
        standard.clear();
        boolean roof=high&&Math.abs(centre.x-siege.x-.5)<17&&centre.z>=siege.z-4;
        if(!roof)standard.standard(centre,hero.position());
        standard.guide(centre.add(0,roof?2.3:4.8,0),high?"墙头集结":"集结",battle.time());
        flagUntil=battle.time()+120;flagGroups=selected==0?groups:1<<selected;rallies++;
        flagLimit=siege!=null&&wallRoute?battle.time()+900:flagUntil;
        sound();message((high?"§f墙头集结 ":"§f集结 ")+nextPosts.size()+" 人，"+
            (climbing>0?climbing+" 人沿城梯增援":"距你 "+Math.round(centre.distanceTo(hero.position()))+" 格"));
    }
}

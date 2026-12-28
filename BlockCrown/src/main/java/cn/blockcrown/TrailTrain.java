package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.FAILURE;
import static cn.blockcrown.sim.FieldMission.SUCCESS;
import static cn.blockcrown.ChapterScene.RUNNING;
import static cn.blockcrown.TrailOperation.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Three uses of the same train, with deliberately different control and
 * ownership rules: a convoy, an intercepted grain train, or iron under guard. */
final class TrailTrain {
    private final TrailOperation field;
    private final int code;
    private final TrailRoad road;
    final Cart[] carts;
    final class Cart {
        final int index;
        WagonTeam team;
        Soldier archer;
        boolean taken,finished,lost;
        double d,verge;
        int paused,blocked,pushers;
        Cart(int index){this.index=index;d=-7*index;}
        void place(){
            team=new WagonTeam(field.level,field.c.seed,index,
                code==CONVOY?SiegeCart.MARKET:code==GRAIN?SiegeCart.SACKS:SiegeCart.BILLETS,
                road.wheels(d),road.center(d+3),code!=IRON);
        }
        Vec3 centre(){return team.cart.position();}
        Vec3 shaft(){return centre().lerp(team.horse.position(),.55);}
        boolean active(){return !finished&&!lost;}
        private void shoulder(double target){
            double next=verge+Math.max(-.155,Math.min(.155,target-verge));
            if(Math.abs(next-verge)<.001)return;
            Vec3 p=road.sample(d,next),lead=road.sample(d+3,next);
            if(field.blocked(p)||field.blocked(lead))return;
            verge=next;team.move(p,lead);
        }
        void advance(double rate,double end){
            double next=Math.min(end,d+rate*.05);
            boolean passing=false;
            for(Cart other:carts)if(other!=this&&other.active()){
                double gap=other.d-d;
                if(code==IRON&&!other.taken&&gap>-6.4&&gap<10)passing=true;
                if(gap>0&&gap<6.5&&Math.abs(other.verge-verge)<2.23)next=Math.min(next,other.d-6.4);
            }
            if(code==IRON)shoulder(passing?-2.54:0);
            if(next<=d)return;
            // Stop at a real obstruction. After five seconds try the first
            // viable waypoint ahead instead of drifting through a wall.
            if(!passable(next)){
                if(++blocked<100)return;
                blocked=0;
                while(next<end&&!passable(next)&&next-d<8)next=Math.min(end,next+1);
                if(!passable(next))return;
            }
            blocked=0;d=next;
            if(Math.abs(verge)<.01)team.move(road.wheels(d),road.center(d+3));
            else team.move(road.sample(d,verge),road.sample(d+3,verge));
            if(archer!=null&&archer.isAlive())archer.setPos(road.wheels(d-.69).add(0,1.4,0));
        }
        private boolean passable(double d){
            return !field.blocked(road.center(d))&&!field.blocked(road.center(d+3));
        }
        void unload(){
            if(archer!=null&&archer.isAlive()){
                archer.setNoGravity(false);archer.parapet=false;
                field.battle.reposition(archer,field.spot(d,-2.6),team.cart.getYRot());
            }
            archer=null;
        }
        void clear(){if(team!=null)team.clear();}
    }
    private final FieldMarks barrier;
    private final List<Soldier> workers=new ArrayList<>(4);
    private final Map<Soldier,Cart> jobs=new IdentityHashMap<>();
    private final Vec3[] sides=new Vec3[2];
    private final boolean warnOnly;
    Vec3 latch,log;
    private Soldier caller;
    private Cart current;
    private boolean tree,stopped,close,alerted,threeReported;
    private int work,crew,lost,hold,haltUntil,blast,hornAt,hornEnd,reinforce,endAt;
    private ItemStack oldMain;
    TrailTrain(TrailOperation scene){
        field=scene;road=field.road;code=field.ch.code;
        carts=new Cart[code==GRAIN?4:3];
        barrier=new FieldMarks(field.level);
        warnOnly=field.ch.peaceful(field.c);
    }
    void start(){
        for(int i=0;i<carts.length;i++){
            carts[i]=new Cart(i);carts[i].place();
        }
        // Keep the first rank clear of the shafts and horses.
        for(var s:field.men)if(s.friendly()){
            for(Cart cart:carts)if(s.distanceToSqr(cart.centre())<6||s.distanceToSqr(cart.team.horse)<5){
                field.battle.reposition(s,field.spot(-13-s.file/2*2,4+(s.file%2)*2),field.plan.yaw());
                break;
            }
        }
        int n=field.ch.foes;
        switch(code){
            case CONVOY->{
                latch=field.spot(16,0);
                for(int i=-3;i<=3;i++){
                    Vec3 at=field.spot(16,i);
                    barrier.block(at,STRIPPED_DARK_OAK_LOG,.83,4.9,.83);
                    barrier.block(at.add(0,3.32,0),IRON_BLOCK,.86,.25,.86);
                }
                barrier.beam(field.spot(16,-3).add(0,1.34,0),field.spot(16,3),OAK_LOG,1.04,.42);
                barrier.block(latch.add(0,1.29,0),IRON_BLOCK,1.15,.53,1.15);
                for(int i=0;i<n;i++){
                    int rank=i/2;
                    field.guard(1,18+rank*1.76,(i%2==0?-1:1)*2.7,null);
                }
                field.say("守军","敢砸断门闩，就别再说自己是过路的！");
                field.target(latch,"R 砸门闩");
            }
            case GRAIN->{
                log=field.spot(10,0);
                for(int i=0;i<n-2;i++){
                    int f=i/2;
                    field.guard(i%3==0?0:1,(f%2==0?6+f:-24-f),i%2==0?2:-2,null);
                }
                for(int i=0;i<2;i++){
                    Cart cart=carts[1+i*2];
                    Soldier a=field.guard(2,cart.d,2.5,null);
                    cart.archer=a;a.setNoGravity(true);a.parapet=true;
                    a.setPos(road.wheels(cart.d-.69).add(0,1.4,0));
                }
                field.target(log,"R 倒木");
            }
            case IRON->{
                for(int i=0;i<2;i++){
                    sides[i]=field.spot(-20,i==0?-5:5);
                    field.marks.flag(sides[i],i==0?ORANGE_WOOL:LIGHT_BLUE_WOOL);
                }
                for(int i=0;i<n;i++){
                    var s=field.guard(1,5-i/2*2,(i%2==0?1:-1)*2.65,null);
                    s.issue(true);s.getAttribute(Attributes.ARMOR).setBaseValue(9);
                }
                field.target(sides[0],"R 出击");
            }
        }
    }
    void keep(TrailTickets tickets){
        for(Cart cart:carts)if(cart!=null&&cart.team!=null&&cart.active()){
            tickets.keep(cart.centre());tickets.keep(road.center(cart.d+6));
        }
    }
    void clear(){
        for(Cart cart:carts)if(cart!=null)cart.clear();
        barrier.clear();jobs.clear();workers.clear();
    }
    private void engage(){
        if(field.alarm)return;
        field.alarm=true;
        for(Soldier s:field.guards)if(s.isAlive()&&s.isUsingItem())s.stopUsingItem();
        if(code==IRON){
            field.stage=1;
            hornAt=field.now+400;
        }
    }
    float damage(LivingEntity victim,DamageSource source,float amount){
        if(victim instanceof Soldier s&&!s.friendly()&&field.guards.contains(s)){
            var attacker=source.getEntity();
            if(attacker==field.hero||attacker instanceof Soldier ally&&ally.friendly())engage();
        }
        return amount;
    }
    private boolean protectedByCrew(Vec3 p,double radius){
        if(field.near(p,radius))return true;
        for(Soldier s:field.men)if(s.friendly()&&s.isAlive()&&s.distanceToSqr(p)<radius*radius)return true;
        return false;
    }
    private Cart nearest(Vec3 at,boolean taken){
        Cart best=null;
        double score=Double.POSITIVE_INFINITY;
        for(Cart cart:carts)if(cart.active()&&cart.taken==taken){
            double d=cart.shaft().distanceToSqr(at);
            if(d<score){score=d;best=cart;}
        }
        return best;
    }
    private boolean eligible(Soldier s){
        return s.friendly()&&s.isAlive()&&!s.isPassenger()&&s.role!=2&&field.battle.fieldOrder(s)!=6;
    }
    private void bar(){
        if(field.breached)return;
        if(field.now%10==1){
            workers.removeIf(s->!eligible(s));
            for(Soldier s:field.men){
                if(workers.size()>=4)break;
                if(eligible(s)&&!workers.contains(s))workers.add(s);
            }
        }
        crew=0;
        for(Soldier s:workers)if(eligible(s)&&s.distanceToSqr(latch)<=13&&s.hurtTime==0){
            crew++;
            if((field.now+s.file*6)%25==0)s.motion(Motion.CHOP);
        }
        int effort=crew;
        if(field.held&&field.near(latch,3.6)){
            crew++;effort+=2; // The player is one person doing two soldiers' work.
            if(field.now%20==0)field.hero.swing(InteractionHand.MAIN_HAND,true);
        }
        if(crew>0&&field.now%18==0)sound(latch,SoundEvents.WOOD_HIT,1);
        work+=Math.min(4,effort);
        if(work>=1600){
            field.breached=true;field.stage=1;barrier.clear();workers.clear();
            sound(latch,SoundEvents.WOOD_BREAK,.8f);
            if(!warnOnly)engage();
        }
    }
    private void sound(Vec3 pos,net.minecraft.sounds.SoundEvent event,float pitch){
        field.level.playSound(null,pos.x,pos.y,pos.z,event,SoundSource.PLAYERS,.86f,pitch);
    }
    private int convoy(){
        bar();
        if(!field.breached)return RUNNING;
        Cart focus=null;
        for(Cart cart:carts)if(cart.active()){
            if(field.alarm&&!field.routed&&field.threat(cart.centre(),4)&&!protectedByCrew(cart.centre(),4)){
                if(++cart.paused>=200){cart.lost=true;lost++;cart.team.leave(field.spot(cart.d,2));}
            }else{
                cart.paused=0;cart.advance(2,50);
                if(cart.d>=50){cart.finished=true;field.progress++;cart.clear();}
            }
            if(cart.active()&&(focus==null||cart.paused>focus.paused))focus=cart;
        }
        if(lost>=2)return FAILURE;
        if(focus==null)return field.progress>=2?SUCCESS:FAILURE;
        field.target(focus.centre(),focus.paused>0? "商车将被扣，剩 "+secs(200-focus.paused):"商车");
        return RUNNING;
    }
    private void claim(Cart cart,int ticks){
        if(current!=cart){hold=0;current=cart;}
        if(cart==null||!field.held||!field.near(cart.shaft(),3.2)||
            code==IRON&&field.threat(cart.centre(),5)){hold=0;return;}
        engage();
        if(++hold<ticks)return;
        cart.taken=true;cart.paused=0;hold=0;current=null;
        if(code==GRAIN){
            cart.unload();field.progress++;
            cart.team.leave(field.spot(cart.d,2.5));
            if(!alerted){alerted=true;field.say("赶车人","别砍我！粮是磨坊湾的，我就是个赶车的！");}
            if(field.progress==3&&!threeReported){
                threeReported=true;
                field.say("士兵",lost==0?"石泉村的粮够了。剩下那辆，要还是不要？":
                    "三辆都截下了。跑掉的那辆别追了，够石泉村用了。");
            }
        }
    }
    private void placeTree(){
        tree=true;
        barrier.beam(field.spot(10,-3),field.spot(10,3),SPRUCE_LOG,.97,.98);
        barrier.beam(field.spot(10,-2).add(0,.8,0),field.spot(10,2),SPRUCE_LOG,.64,.59);
        sound(log,SoundEvents.WOOD_BREAK,.79f);
    }
    private int grain(){
        if(field.now<900&&!field.alarm){
            if(!tree){field.target(log,"R 放倒树");return RUNNING;}
            field.target(carts[0].shaft(),"车辕");
            return RUNNING;
        }
        field.stage=1;
        if(tree&&carts[0].d>=6&&!stopped){
            stopped=true;haltUntil=field.now+240;
            sound(log,SoundEvents.WOOD_HIT,.75f);
        }
        if(stopped&&haltUntil>0&&field.now>=haltUntil){barrier.clear();haltUntil=0;}
        for(Cart cart:carts)if(cart.active()){
            if(cart.taken){
                cart.shoulder(2.54);
                if(!field.routed&&field.threat(cart.centre(),3)&&!protectedByCrew(cart.centre(),3.5)){
                    if(++cart.paused>=60){
                        cart.paused=0;cart.taken=false;field.progress--;cart.team.board();
                    }
                }else cart.paused=0;
                continue;
            }
            if(cart.verge!=0)cart.shoulder(0);
            if(!field.routed&&field.now>=haltUntil){
                cart.advance(field.alarm?3.5:1.45,100);
                if(cart.d>=100){cart.unload();cart.lost=true;cart.clear();lost++;}
            }
        }
        if(lost>=2)return FAILURE;
        Cart goal=nearest(field.hero.position(),false);
        claim(goal,60);
        if(field.progress>=3&&(close||field.progress+lost>=4))return SUCCESS;
        if(goal!=null)field.target(goal.shaft(),"R 车辕");
        return RUNNING;
    }
    private void chooseSide(int i){
        if(field.alarm)return;
        int side=i==0?-1:1;
        int slot=0;
        for(Soldier s:field.men)if(s.friendly()&&s.isAlive()){
            Vec3 pos=field.spot(-17+(slot%8)*2,side*(7+slot/8*2.5));
            field.battle.reposition(s,pos,TrailRoad.yaw(carts[1].centre().subtract(pos)));
            slot++;
        }
        engage();
    }
    private void horn(){
        if(reinforce>0){
            if(field.now<reinforce)return;
            reinforce=0;endAt=field.now+1800;field.stage=3;field.extra=12;
            for(int i=0;i<12;i++)field.guard(i<4?3:1,-46-i/4*3,(i%4-1.5)*2,null);
            field.say("士兵","关上的骑兵来了！推得动的车赶紧推！");
            return;
        }
        if(caller!=null){
            if(!field.danger(caller)||field.now>=hornEnd){
                if(field.danger(caller)){
                    sound(caller.position(),SoundEvents.RAID_HORN.value(),1.05f);
                    reinforce=field.now+2400;field.stage=2;hornAt=0;
                }else if(blast<2)hornAt=field.now+1200;
                caller.setItemSlot(EquipmentSlot.MAINHAND,oldMain);
                caller.setCustomNameVisible(false);caller=null;
            }
        }else if(hornAt>0&&field.now>=hornAt){
            hornAt=0;
            for(Soldier s:field.guards)if(field.danger(s)){
                caller=s;blast++;hornEnd=field.now+120;
                oldMain=caller.getMainHandItem();
                caller.setCustomName(Component.literal("号手"));caller.setCustomNameVisible(true);
                caller.stopUsingItem();caller.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.GOAT_HORN));
                caller.motion(Motion.SIGNAL);
                field.say("士兵","有人要吹号！快拦住他！");break;
            }
        }
    }
    private void assign(){
        jobs.clear();
        for(Cart car:carts)car.pushers=0;
        for(Soldier s:field.men)if(eligible(s)&&s.hurtTime==0){
            Cart cart=nearest(s.position(),true);
            if(cart==null||cart.pushers>=4||s.distanceToSqr(cart.centre())>25||field.threat(s.position(),3.1))continue;
            jobs.put(s,cart);cart.pushers++;
        }
    }
    private int iron(){
        if(!field.alarm){
            int i=field.hero.distanceToSqr(sides[0])<field.hero.distanceToSqr(sides[1])?0:1;
            field.target(sides[i],"R 出击");return RUNNING;
        }
        horn();
        if(field.now%8==0)assign();
        for(Cart car:carts)if(car.active()&&car.taken){
            car.advance(1+car.pushers*.25,70);
            if(car.d>=70){
                field.progress++;car.finished=true;car.clear();
                jobs.values().removeIf(c->c==car);
            }
        }
        Cart goal=nearest(field.hero.position(),false);
        claim(goal,100);
        if(field.progress>=2&&(close||field.progress==3||endAt>0&&field.now>=endAt))return SUCCESS;
        if(endAt>0&&field.now>=endAt)return FAILURE;
        if(caller!=null)field.target(caller.position(),"号手");
        else if(goal!=null)field.target(goal.shaft(),field.threat(goal.centre(),5)?"击退车旁敌人":"长按 R 夺车");
        else field.target(road.center(70),"出口");
        return RUNNING;
    }
    int play(){return switch(code){case CONVOY->convoy();case GRAIN->grain();default->iron();};}
    private boolean barDuty(Soldier s){
        int i=workers.indexOf(s);
        if(i<0||!eligible(s))return false;
        Vec3 p=road.sample(14.7,(i-1.5)*1.31);
        if(s.distanceToSqr(p)>1.6)field.walk(s,p,1.04);else halt(s);
        s.getLookControl().setLookAt(latch.x,latch.y+1,latch.z);
        return true;
    }
    private boolean push(Soldier s,Cart c){
        if(!c.active()||!eligible(s))return false;
        Vec3 p=road.sample(c.d-1.85,s.file%2==0?-.72:.72);
        field.walk(s,p,1.11);
        if((field.now+s.file)%24==0)s.motion(Motion.CRAFT);
        return true;
    }
    boolean guide(Soldier s){
        if(s.friendly()){
            if(code==CONVOY&&!field.breached&&barDuty(s))return true;
            if(jobs.containsKey(s)&&push(s,jobs.get(s)))return true;
            if(!field.alarm){
                return field.battle.guideFormation(s);
            }
            return false;
        }
        if(!field.alarm){
            if(code==GRAIN&&field.now>=900&&s.role!=2){
                Cart c=s.file%4<2?carts[0]:carts[carts.length-1];
                if(c.active())field.walk(s,road.sample(c.d+(c.index==0?5:-3),s.file%2==0?2.35:-2.35),.96);
                else halt(s);
                return true;
            }
            return field.shield(s);
        }
        if(s==caller){
            halt(s);if(field.now%30==0)s.motion(Motion.SIGNAL);
            return true;
        }
        if(code==GRAIN){
            for(Cart c:carts)if(c.archer==s){s.getNavigation().stop();return false;}
            Cart car=nearest(s.position(),true);
            if(car!=null&&s.distanceToSqr(car.centre())>6&&!protectedByCrew(s.position(),3)){
                field.walk(s,car.centre(),1.18);return true;
            }
        }else if(code==CONVOY){
            Cart c=nearest(s.position(),false);
            Vec3 pos=s.file%2==0?road.sample(20,s.file%5-2):c!=null?c.centre():latch;
            if(!protectedByCrew(s.position(),3.3)){
                if(s.distanceToSqr(pos)>6)field.walk(s,pos,1.12);
                else return field.shield(s);
                return true;
            }
        }else if(s.file<field.ch.foes&&!protectedByCrew(s.position(),4)){
            Vec3 p=s.station;
            if(s.distanceToSqr(p)>4){field.walk(s,p,1.04);return true;}
            return field.shield(s);
        }
        return false;
    }
    boolean press(){
        if(code==CONVOY)return !field.breached&&field.near(latch,3.6);
        if(code==GRAIN&&!tree&&field.now<900&&!field.alarm&&field.near(log,3.6)){
            placeTree();return true;
        }
        if(code==IRON&&!field.alarm){
            for(int i=0;i<2;i++)if(field.near(sides[i],3.1)){chooseSide(i);return true;}
            return false;
        }
        Cart car=nearest(field.hero.position(),false);
        if(car!=null&&field.near(car.shaft(),3.2))return true;
        if(field.progress>=(code==IRON?2:3)){close=true;return true;}
        return false;
    }
    Vec3 flank(int i){return sides[i];}
    String hint(){
        String title=(code==IRON?"已运出铁车 ":code==GRAIN?"已夺粮车 ":"商车过关 ")+field.progress+"/"+carts.length+" 辆";
        if(code==CONVOY&&!field.breached)title="长按 R 砸门闩 "+work*100/1600+"%，"+crew+" 人出力";
        else if(code==CONVOY)title+="，至少护送 2 辆";
        if(code==GRAIN){
            if(!field.alarm&&field.now<900)title="布防还剩 "+secs(900-field.now)+(tree?"，已放倒树":"，按 R 放倒树拦车");
            else if(field.progress>=3)title+=current!=null&&field.near(current.shaft(),3.2)?"，长按 R 夺最后一辆":"，按 R 收兵或夺最后一辆";
            else title+="，车辕旁长按 R "+secs(60-hold)+(haltUntil>field.now?"，拦车 "+secs(haltUntil-field.now):"");
        }
        if(code==IRON){
            if(!field.alarm)title="选定山道一侧，按 R 出击";
            else if(caller!=null)title+="，在 "+secs(hornEnd-field.now)+" 内打断号手";
            else if(field.progress>=2)title+=current!=null&&field.near(current.shaft(),3.2)?"，离开车辕再按 R 收兵":"，按 R 收兵";
            else if(endAt>0)title+="，还剩 "+secs(endAt-field.now);
            else if(reinforce>0)title+="，援军在 "+secs(reinforce-field.now)+" 后赶到";
            else if(current!=null)title+=field.threat(current.centre(),5)?"，击退车旁 5 格内的敌人":"，长按 R 夺车 "+secs(100-hold);
            else title+="，护送至少 2 辆到出口";
        }
        return title+FieldOperation.bearing(field.hero,field.focus);
    }
    int gauge(){
        if(code==CONVOY&&!field.breached)return work*100/1600;
        if(hold>0)return hold*100/(code==IRON?100:60);
        if(code==GRAIN&&field.now<900&&!field.alarm)return field.now/9;
        return Math.min(100,field.progress*100/(code==IRON?2:3));
    }
}

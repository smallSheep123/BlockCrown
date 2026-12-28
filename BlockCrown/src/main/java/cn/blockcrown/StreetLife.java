package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Civic;
import cn.blockcrown.sim.LocalTrade;
import cn.blockcrown.sim.Courtesy;
import cn.blockcrown.sim.Civic.Duty;
import cn.blockcrown.sim.CivicPlan;
import cn.blockcrown.sim.CivicPlan.Post;
import cn.blockcrown.sim.CivicPlan.Stop;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TradeGuide;
import cn.blockcrown.sim.Visage;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Short-lived, server-side actors for the currently visited parish. Only jobs, names
 * and addresses are deterministic. Conversation, paths and gestures are local to this visit. */
final class StreetLife {
    interface Spawner { Soldier at(Vec3 pos,boolean guard); }
    private final int site,bx,bz;
    private final FieldGround ground;
    private final Campaign campaign;
    private final ServerPlayer player;
    private final boolean survey;
    private final List<Resident> people=new ArrayList<>();
    private boolean alert;
    private Soldier host,tutor;
    private WeddingTable feast;
    void ceremony(WeddingTable table){feast=table;}
    private final List<Soldier> admitted=new ArrayList<>();
    private int guardCooldown,cartCooldown,talkCooldown,nextChat=45,chats,marketVisits;
    private Resident caller,listener,herald;
    private int quietAfter;
    private int started,lastPair=-1;
    private Civic.Exchange words;
    // A local reply is addressed to one listener. Ambient exchanges and
    // chapter subtitles never own the town's stop-and-look timer.
    private record Reply(Soldier speaker,Resident resident,String line,int until,int motionStart,ItemStack main,ItemStack off){}
    private Reply answer;

    private static final class Resident {
        final Post post;
        final String name,role;
        final Component badge;
        Soldier actor;
        Duty duty;
        Stop goal;
        Vec3 aim,lastStep;
        int visits,leg,arrived,retry,gesture,check,misses,pause,answer;
        boolean throughDoor;
        int mealDay=-1,biteAt;
        ItemStack stowed=ItemStack.EMPTY,offhand=ItemStack.EMPTY;
        Resident(int site,Post post){
            this.post=post;
            name=Civic.name(site,post.worker(),post.guard());
            role=post.guard()?"守卫":Civic.role(site,post.worker());
            badge=Component.literal("§f"+name+"§7（"+role+"）");
        }
        void reset(){
            goal=null;aim=lastStep=null;arrived=retry=misses=0;
        }
        boolean alive(){return actor!=null&&actor.isAlive();}
        void label(){
            actor.setCustomName(badge);actor.setCustomNameVisible(false);
            // An alarm or an interaction can dismiss the bubble early.
            // Do not interrupt a newer greeting, blow or work gesture.
            if(actor.voicedGesture()&&actor.tickCount-actor.motionStart<Motion.duration(actor.gesture()))
                actor.motion(Motion.CALM);
        }
        void interruptMeal(int age){
            if(duty==Duty.MEAL&&actor.isUsingItem()){
                actor.stopUsingItem();mealDay=-1;biteAt=age+53;
            }
        }
        // Don't wave axes, shears or a fresh load of goods through the other person's face.
        void freeHands(){
            if(post.guard())return;
            if(!actor.getMainHandItem().isEmpty()){
                stowed=actor.getMainHandItem();
                actor.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
            }
            if(!actor.getOffhandItem().isEmpty()){
                offhand=actor.getOffhandItem();
                actor.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            }
        }
        void resumeTrade(){
            if(!stowed.isEmpty())actor.setItemSlot(EquipmentSlot.MAINHAND,stowed);
            if(!offhand.isEmpty())actor.setItemSlot(EquipmentSlot.OFFHAND,offhand);
            stowed=offhand=ItemStack.EMPTY;
        }
        void remove(){
            if(actor!=null)actor.discard();
            stowed=offhand=ItemStack.EMPTY;
            actor=null;duty=null;pause=answer=gesture=leg=0;reset();
        }
    }
    StreetLife(FieldGround ground,Campaign campaign,ServerPlayer player,int site,boolean survey,boolean alarm){
        this.ground=ground;this.campaign=campaign;this.player=player;this.site=site;this.survey=survey;
        bx=Realm.PLACES[site].bx();bz=Realm.PLACES[site].bz();
        alert=alarm;
        for(Post post:CivicPlan.assign(ground.atlas,site))people.add(new Resident(site,post));
    }
    private Vec3 location(Stop stop,int attempts){
        int x=bx+stop.x(),z=bz+stop.z();
        if(!ground.level.hasChunk(x>>4,z>>4))return null;
        if(stop.exact()){
            BlockPos feet=new BlockPos(x,stop.floor(),z);
            var floor=feet.below();
            if(!ground.level.getBlockState(floor).isCollisionShapeFullBlock(ground.level,floor))return null;
            for(int i=0;i<2;i++){
                BlockPos pos=feet.above(i);
                var state=ground.level.getBlockState(pos);
                if(!state.getFluidState().isEmpty()||!state.getCollisionShape(ground.level,pos).isEmpty())return null;
            }
            return Vec3.atBottomCenterOf(feet);
        }
        // An obstructed stall or an awkward step must not strand the worker. Try one
        // adjacent square on successive retries, never a roof or a different building.
        if(attempts>=2){
            int n=(attempts-2)%4;
            Vec3 step=ground.exact(x+(n==0?1:n==1?-1:0),z+(n==2?1:n==3?-1:0),true);
            if(step!=null)return step;
        }
        return ground.nearest(x,z,2,true);
    }
    private boolean available(Vec3 at){
        if(at==null||player.distanceToSqr(at)<3.25)return false;
        var box=new AABB(at.x-.52,at.y,at.z-.52,at.x+.52,at.y+1.94,at.z+.52);
        return ground.level.getEntitiesOfClass(LivingEntity.class,box,LivingEntity::isAlive).isEmpty();
    }
    void refresh(Spawner spawn){
        admitted.removeIf(s->!s.isAlive()||s.distanceToSqr(player)>48*48);
        for(Resident r:people){
            Post post=r.post;
            Duty d=Civic.duty(campaign.hour(),post.worker(),post.guard(),alert);
            Stop first=post.indoors(d)?post.home():post.start();
            double range=player.distanceToSqr(bx+first.x()+.5,player.getY(),bz+first.z()+.5);
            if(r.alive()&&(range<94*94||r.actor.distanceToSqr(player)<94*94))continue;
            if(r.actor!=null)r.remove();
            if(range>72*72)continue;
            Vec3 at=location(first,0);
            if(!available(at)||feast!=null&&feast.aisle(at.x,at.z))continue;
            Soldier s=r.actor=spawn.at(at,post.guard());
            s.station=s.position();s.setNoAi(false);s.setNoGravity(false);
            s.identity(Math.floorMod(site*5+post.worker()*3+(post.guard()?2:0),8));
            if(!post.guard()){
                // Journey gives an unassigned civilian a loaf. Apply the
                // real tool with the trade, before the staggered first walk.
                int product=Civic.product(site,post.worker());
                s.craft(product);
                if(d!=Duty.MEAL)s.setItemSlot(EquipmentSlot.MAINHAND,
                    d==Duty.HOME||d==Duty.SHELTER?ItemStack.EMPTY:new ItemStack(implement(product)));
            }
            s.visage(Visage.local(campaign.seed,site,post.guard()?1:0,post.worker(),post.guard()));
            r.label();
        }
    }
    void handover(int side){
        // Service counters can be answering with their shield put away. Give
        // it back before replacing the blazon. Ordinary residents keep their
        // tools, their local colours and their current conversation.
        if(answer!=null&&(answer.resident==null||answer.resident.post.guard()))finishReply(true);
        if(herald!=null)hush();
        host=null;guardCooldown=0;admitted.clear();
        for(Resident r:people)if(r.post.guard()&&r.alive())r.actor.livery(side);
    }
    void remove(){for(Resident r:people)r.remove();}
    void lesson(Soldier actor){tutor=actor;}
    // Two existing neighbours study on their normal break. They keep their
    // names, homes, trading hours, meals and emergency shelter assignments.
    private boolean listening(Resident r){
        return tutor!=null&&tutor.isAlive()&&r.duty==Duty.WORK&&!r.post.guard()&&
            r.post.worker()<2&&(r.leg&1)==1;
    }
    private static Item implement(int product){
        return switch(product){
            case 1->Items.WHEAT;case 2->Items.WOODEN_AXE;case 3->Items.SHEARS;
            case 4->Items.LEATHER;case 5->Items.IRON_PICKAXE;default->Items.BREAD;
        };
    }
    static void face(Soldier s,double x,double z){
        float turn=(float)-Math.toDegrees(Math.atan2(x-s.getX(),z-s.getZ()));
        s.setYRot(turn);s.setYHeadRot(turn);s.setYBodyRot(turn);
    }
    private static void face(Soldier s,LivingEntity to){
        face(s,to.getX(),to.getZ());
        s.getLookControl().setLookAt(to,45,30);
    }
    private void assignment(Resident r,Duty duty,int age){
        Soldier s=r.actor;
        r.interruptMeal(age);r.stowed=r.offhand=ItemStack.EMPTY;
        r.leg=0;r.reset();r.duty=duty;r.pause=r.answer=0;
        r.throughDoor=!r.post.indoors(duty)||
            s.distanceToSqr(bx+r.post.home().x()+.5,r.post.home().floor(),bz+r.post.home().z()+.5)<3;
        r.gesture=age+22+r.post.worker()*5;
        s.getNavigation().stop();
        if(duty==Duty.SHELTER)s.motion(Motion.SHELTER);
        if(duty==Duty.ALARM)s.motion(Motion.SIGNAL);
        if(!r.post.guard()){
            Item tool=switch(duty){
                case MEAL->Items.BREAD;
                case HOME,SHELTER->Items.AIR;
                default->implement(Civic.product(site,r.post.worker()));
            };
            // A meal consumes one portion. Keep the rest of the loaf in hand until the next shift.
            int count=duty==Duty.MEAL&&r.mealDay!=campaign.day()?2:1;
            s.setItemSlot(EquipmentSlot.MAINHAND,tool==Items.AIR?ItemStack.EMPTY:new ItemStack(tool,count));
        }
    }
    private void atWork(Resident r,int age,int danger){
        var s=r.actor;
        if(!r.throughDoor){r.throughDoor=true;r.reset();return;}
        if(r.arrived==0){
            r.arrived=age;r.lastStep=null;
            if(r.duty==Duty.MEAL)r.biteAt=age+16+Math.floorMod(r.post.worker()*23,85);
            s.getNavigation().stop();
            if(r.post.guard())face(s,bx,bz);
        }
        if(r.duty==Duty.ALARM&&danger>=0&&danger<campaign.parties.size()){
            var enemy=campaign.parties.get(danger);
            face(s,Terrain.blockX(enemy.x),Terrain.blockZ(enemy.y));
        }
        if(listening(r)){
            r.freeHands();
            face(s,tutor);
        }
        if(r.duty==Duty.MEAL&&age>=r.biteAt&&r.mealDay!=campaign.day()&&
            s.distanceToSqr(player)<26*26&&s.getMainHandItem().is(Items.BREAD)){
            s.startUsingItem(InteractionHand.MAIN_HAND);
            if(s.isUsingItem())r.mealDay=campaign.day();
        }
        if(age>=r.gesture&&s.distanceToSqr(player)<=32*32){
            if(r.duty==Duty.WORK&&(r.leg&1)==0)s.motion(Motion.CRAFT);
            if(r.duty==Duty.WATCH)s.motion(Motion.DRILL);
            r.gesture=age+(r.post.guard()?192:82)+r.post.worker()*3;
        }
        int dwell=r.post.dwell(r.duty,r.leg);
        if(dwell>0&&age-r.arrived>=dwell){
            r.leg++;r.reset();
        }
    }
    private void failed(Resident r,int age){
        r.actor.getNavigation().stop();r.lastStep=r.aim=null;
        r.retry=age+Math.min(95,9+(++r.misses)*9);
        // If a changed doorstep is impassable, let vanilla find another way indoors.
        if(!r.throughDoor&&r.misses>=2){r.throughDoor=true;r.reset();}
    }
    /** Return true only when a path was actually requested. Ground is resolved at
     * departure, so a closed chunk on first sight never permanently replaces a home. */
    private boolean walk(Resident r,int age,int danger,boolean budget){
        Soldier s=r.actor;
        Duty duty=Civic.duty(campaign.hour(),r.post.worker(),r.post.guard(),alert);
        // Finish a sentence even at the change of shift. The alarm releases
        // the speaker immediately in tick(), before the next path request.
        if(r.duty!=duty&&age>=r.answer)assignment(r,duty,age);
        if(age<r.pause||r==caller||r==listener){
            if(age<r.answer)face(s,player);
            return false;
        }
        boolean lesson=listening(r);
        if(!lesson||r.arrived==0)r.resumeTrade();
        if(r.goal==null)r.goal=!r.throughDoor?r.post.door():lesson?
            new Stop(r.post.worker()==0?1:5,-8):r.post.destination(duty,(r.leg&1)!=0);
        if(r.aim==null){
            if(age<r.retry)return false;
            r.aim=location(r.goal,r.misses);
            if(r.aim==null){
                if(!r.throughDoor){r.throughDoor=true;r.reset();}
                else r.retry=age+41;
                return false;
            }
        }
        double dx=r.aim.x-s.getX(),dz=r.aim.z-s.getZ();
        if(dx*dx+dz*dz<.96&&Math.abs(s.getY()-r.aim.y)<1.02){
            atWork(r,age,danger);return false;
        }
        r.arrived=0;
        var nav=s.getNavigation();
        if(!nav.isDone()){
            if(!alert&&feast!=null&&feast.giveWay(s)){
                nav.stop();r.pause=age+33;r.lastStep=null;
                return false;
            }
            if(age>=r.check&&r.lastStep!=null){
                if(s.distanceToSqr(r.lastStep)<.36){failed(r,age);return false;}
                r.lastStep=s.position();r.check=age+45;
            }
            return false;
        }
        if(!budget||age<r.retry)return false;
        if(r.lastStep!=null&&s.distanceToSqr(r.lastStep)<.36){failed(r,age);return false;}
        BlockPos end=BlockPos.containing(r.aim);
        if(!ground.level.hasChunk(end.getX()>>4,end.getZ()>>4)){
            r.aim=null;r.retry=age+37;return false;
        }
        var path=nav.createPath(end,0);
        if(path==null||!path.canReach()||!nav.moveTo(path,alert?1.17:r.post.guard()?.86:.76)){
            failed(r,age);return true;
        }
        r.lastStep=s.position();r.check=age+45;r.retry=age+23;
        return true;
    }
    private void attend(Soldier s,Resident r,String words,int age){
        if(answer!=null&&answer.speaker!=s)finishReply(false);
        int until=age+Civic.replyTicks(words);
        if(r!=null)r.pause=r.answer=until;
        nextChat=Math.max(nextChat,until);
        // An attendant may be holding a shield as well as an item for sale.
        // Keep both original stacks across follow-up questions. Residents
        // carry their own saved tools through meals and changes of shift.
        ItemStack main=ItemStack.EMPTY,off=ItemStack.EMPTY;
        if(r==null){
            if(answer==null){
                main=s.getMainHandItem();off=s.getOffhandItem();
                if(!main.isEmpty())s.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
                if(!off.isEmpty())s.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            }else{main=answer.main;off=answer.off;}
        }
        answer=new Reply(s,r,words,until,s.motionStart,main,off);
        // The subtitle can reach the listener before the next tracked item
        // update, especially as a street loads. Order the real hand state
        // before that caption, once per reply, without changing the guard's kit.
        if(r==null||!r.post.guard())sendHands(s);
    }
    private void sendHands(Soldier s){
        player.connection.send(new ClientboundSetEquipmentPacket(s.getId(),List.of(
            Pair.of(EquipmentSlot.MAINHAND,s.getMainHandItem().copy()),
            Pair.of(EquipmentSlot.OFFHAND,s.getOffhandItem().copy()))));
    }
    private void finishReply(boolean interrupted){
        var s=answer.speaker;
        var r=answer.resident;
        if(r!=null&&r.actor==s)r.pause=r.answer=0;
        if(r==null&&s.isAlive()){
            if(!answer.main.isEmpty()&&s.getMainHandItem().isEmpty())s.setItemSlot(EquipmentSlot.MAINHAND,answer.main);
            if(!answer.off.isEmpty()&&s.getOffhandItem().isEmpty())s.setItemSlot(EquipmentSlot.OFFHAND,answer.off);
            if(!answer.main.isEmpty()||!answer.off.isEmpty())sendHands(s);
        }
        if(interrupted&&s.isAlive()){
            Net.interruptReply(player,s,answer.line);
            if(s.motionStart==answer.motionStart)s.motion(Motion.CALM);
        }
        answer=null;
    }
    void tick(int age,int danger,boolean alarm){
        alert=alarm;
        if(answer!=null){
            var s=answer.speaker;
            if(age>=answer.until||!s.isAlive())finishReply(false);
            else if(alarm||s.distanceToSqr(player)>12*12)finishReply(true);
        }
        if(caller!=null)reply(age);
        if(herald!=null&&(alarm||age>=quietAfter||!herald.alive()||herald.actor.distanceToSqr(player)>14*14))hush();
        int size=people.size();
        boolean budget=true;
        for(int offset=0;offset<size;offset++){
            int i=(offset+age/5)%size;
            if((age+i)%5!=0)continue;
            Resident r=people.get(i);
            if(!r.alive()||r.actor.distanceToSqr(player)>72*72)continue;
            if(walk(r,age,danger,budget))budget=false;
        }
        if(!alarm&&age%10==0){
            if(!survey&&age>=guardCooldown)welcome(age);
            if(caller==null&&herald==null&&age>=nextChat)converse(age);
        }
    }

    // Gestures for arrivals never open a menu, halt the caravan or write to chat.
    private Resident sentry(LivingEntity visitor,double radius){
        Resident best=null;double nearest=radius*radius;
        for(Resident r:people)if(r.post.guard()&&r.alive()){
            double d=r.actor.distanceToSqr(visitor);
            if(d<nearest&&r.actor.hasLineOfSight(visitor)){best=r;nearest=d;}
        }
        return best;
    }
    private static void salute(Resident r,LivingEntity visitor,int motion,int age){
        r.interruptMeal(age);r.freeHands();r.actor.getNavigation().stop();
        r.pause=age+Motion.duration(motion);r.gesture=age+115;r.lastStep=null;
        face(r.actor,visitor);r.actor.motion(motion);
    }
    private void announce(Resident r,String message,int age){
        if(message.isEmpty()||caller!=null||herald!=null||r.actor.distanceToSqr(player)>12*12||
            !r.actor.hasLineOfSight(player))return;
        r.actor.setCustomName(Component.literal("§7"+r.role+" §6"+r.name+"  §f"+message));
        r.actor.setCustomNameVisible(true);
        herald=r;quietAfter=age+50;
    }
    private void hush(){
        if(herald.alive())herald.label();
        herald=null;
    }
    private void welcome(int age){
        if(host!=null&&host.isAlive()&&host.distanceToSqr(player)<13*13)return;
        host=null;
        Resident r=sentry(player,8);
        if(r==null||age<r.pause)return;
        var home=campaign.sites.get(site);
        boolean enemy=Civic.barred(campaign,site);
        boolean familiar=home.faction==campaign.career.realm||campaign.renown>=10;
        salute(r,player,enemy?Motion.SIGNAL:familiar?Motion.GREET:Motion.WAVE,age);
        announce(r,Civic.hail(campaign,site),age);
        host=r.actor;guardCooldown=age+240;
    }
    void arrival(Soldier cart,Campaign.Party troop,int age){
        if(alert||age<cartCooldown||cart.distanceToSqr(player)>36*36||admitted.contains(cart))return;
        Resident r=sentry(cart,10);
        if(r==null||age<r.pause)return;
        salute(r,cart,Motion.SIGNAL,age);cart.motion(Motion.WAVE);
        announce(r,Civic.traffic(site,troop),age);
        admitted.add(cart);cartCooldown=age+165;
    }

    private boolean sociable(Resident r){
        return r.alive()&&!r.post.guard()&&r.actor.distanceToSqr(player)<12*12&&
            (r.duty==Duty.MARKET||r.duty==Duty.MEAL||r.duty==Duty.WORK)&&
            r.duty==Civic.duty(campaign.hour(),r.post.worker(),false,false);
    }
    private void pauseForChat(Resident r,int age){
        // A passer-by can stop for an acquaintance, then resume the same errand.
        r.interruptMeal(age);
        // Between neighbours the loaf stays visible at the midday table.
        if(r.duty!=Duty.MEAL)r.freeHands();
        r.actor.getNavigation().stop();
        r.lastStep=null;r.retry=age;
    }
    private void converse(int age){
        double best=Double.MAX_VALUE;
        Resident a=null,b=null;
        for(int i=0;i<people.size();i++){
            Resident one=people.get(i);
            if(!sociable(one)||age<one.pause||!one.actor.onGround()||!one.actor.hasLineOfSight(player))continue;
            for(int j=i+1;j<people.size();j++){
                Resident two=people.get(j);
                if(!sociable(two)||age<two.pause||!two.actor.onGround())continue;
                double d=one.actor.distanceToSqr(two.actor);
                boolean atStall=one.arrived>0||two.arrived>0;
                if(d<.8||d>(atStall?30.25:16)||Math.abs(one.actor.getY()-two.actor.getY())>1.3||
                    !one.actor.hasLineOfSight(two.actor)||!two.actor.hasLineOfSight(player))continue;
                double cost=one.actor.distanceToSqr(player)+two.actor.distanceToSqr(player)+d*3;
                if(lastPair==one.post.worker()*16+two.post.worker())cost+=200;
                if(cost<best){a=one;b=two;best=cost;}
            }
        }
        if(a==null){nextChat=age+10;return;}
        lastPair=a.post.worker()*16+b.post.worker();
        caller=(chats&1)==0?a:b;listener=caller==a?b:a;
        words=Civic.chatter(campaign,site,caller.post.worker(),listener.post.worker(),chats++);
        started=age;
        pauseForChat(caller,age);pauseForChat(listener,age);
        face(caller.actor,listener.actor);face(listener.actor,caller.actor);
        speak(caller,words.call(),Motion.WAVE);
    }
    private void speak(Resident who,String line,int motion){
        who.actor.setCustomName(Component.literal("§7"+who.role+" §f"+who.name+"  §f"+line));
        who.actor.setCustomNameVisible(true);who.actor.voice(motion);
    }
    private void endConversation(int age){
        for(Resident r:new Resident[]{caller,listener})if(r!=null&&r.alive()){
            r.label();r.resumeTrade();r.gesture=age+48;
            if(r.arrived>0)r.arrived+=age-started;
        }
        caller=listener=null;words=null;
        nextChat=age+165+Math.floorMod(site*67+chats*31,83);
    }
    private void reply(int age){
        int t=age-started;
        if(alert||t>=108||!sociable(caller)||!sociable(listener)||
            t%12==0&&(!caller.actor.hasLineOfSight(player)||!listener.actor.hasLineOfSight(player))){
            endConversation(age);return;
        }
        if(t==54){
            caller.label();speak(listener,words.response(),Motion.GREET);
        }
        if(t%8==0){
            face(caller.actor,listener.actor);face(listener.actor,caller.actor);
        }
    }
    private Resident person(Entity e){
        for(Resident r:people)if(r.actor==e)return r;
        return null;
    }
    boolean availableForGreeting(Soldier s,int age){
        Resident r=person(s);
        return !alert&&r!=null&&age>=r.pause&&caller!=r&&listener!=r&&herald!=r&&
            r.duty!=Duty.HOME&&r.duty!=Duty.SHELTER&&r.duty!=Duty.ALARM;
    }
    boolean smith(Soldier s){
        Resident r=person(s);
        return r!=null&&!r.post.guard()&&Civic.product(site,r.post.worker())==5;
    }
    boolean greet(Soldier s,Courtesy.Reply line,int age){
        Resident r=person(s);
        if(r==null)return false;
        salute(r,player,line.motion(),age);
        attend(s,r,line.words(),age);
        Net.reply(player,s,r.name+"（"+r.role+"）",line.words());
        return true;
    }
    Integer job(Entity e){
        Resident r=person(e);
        if(r==null)return null;
        return r.post.guard()?1:4;
    }
    /** Plain right-click at a counter opens its normal page. Asking for a quote
     * or hearing street news never selects an answer or opens a character page. */
    boolean talk(Entity e,int job,int age){
        boolean ask=player.isShiftKeyDown();
        if(!alert&&!ask&&job!=4&&(job!=1||person(e)==null))return false;
        if(!(e instanceof Soldier s)||age<talkCooldown)return true;
        Resident r=person(e);
        if(r!=null&&(caller==r||listener==r))endConversation(age);
        if(r!=null&&herald==r)hush();
        String speaker,news;
        if(r!=null){
            int worker=r.post.worker();
            speaker=r.name+"（"+r.role+"）";
            news=r.post.guard()?Civic.watchWord(campaign,site):
                ask&&!alert?Civic.price(campaign,site,Civic.product(site,worker)):
                Civic.news(campaign,site,worker,r.visits++);
            if(!alert)salute(r,player,Soldier.speechMotion(news),age);
        }else{
            speaker=e.hasCustomName()?e.getName().getString():"守卫";
            news=alert?Civic.watchWord(campaign,site):switch(job){
                case 1->LocalTrade.enlist(campaign,site);
                case 2->{
                    var welcome=ask?campaign.professions.askMerchant(campaign,site):"";
                    if(!welcome.isEmpty()){
                        CampaignData.get(player).setDirty();
                        yield welcome+" "+Civic.price(campaign,site,cn.blockcrown.sim.Realm.PLACES[site].produce());
                    }
                    yield LocalTrade.merchant(campaign,site,marketVisits++);
                }
                case 3->Civic.errands(campaign);
                case 5->Civic.report(campaign,site);
                case 7->"先说你要打什么仗，我再给你挑。盔甲别买太贵，留点银子买口粮。";
                default->Civic.watchWord(campaign,site);
            };
            if(!alert){face(s,player);s.motion(Soldier.speechMotion(news));}
        }
        if(!alert)attend(s,r,news,age);
        if(!alert&&(talkCooldown==0||ask)){
            String help=switch(job){
                case 1->r==null?"松开潜行，右键招募或整队":"征兵找募兵官，接差事找驿使";
                case 2->"松开潜行，右键买卖。送信、短工找驿使。";
                case 3->"松开潜行，右键打开差事，选择送信或短工";
                case 5->"松开潜行，右键查看军籍与军令";
                case 6->"松开潜行，右键查看驻地与城防";
                case 7->"松开潜行，右键挑选兵刃和盔甲";
                default->ask?"买卖找商人，接差事找驿使":"蹲下右键问价或打听军情。接差事找驿使。";
            };
            if(job>=1&&job<=4&&!TradeGuide.open(campaign,site))help=TradeGuide.block(campaign,site);
            player.displayClientMessage(Component.literal("§7"+help),true);
        }
        Net.reply(player,s,speaker,news);
        talkCooldown=age+12;
        return true;
    }
}

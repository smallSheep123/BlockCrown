package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.GatePressure.*;

/** One committed player swing and a rotating work file. Hits against the
 * real shutter are checked again at contact; pressure is never inferred
 * from a nearby player or an archer twenty paces behind the ram. */
final class SiegeAxes {
    private final Siege wall;
    private BlockPos chosen,work;
    private Item tool;
    private int slot,contactAt,ready,next,lift,request;
    private Soldier man;
    int attempts,hits,stops,blows,interrupts,checks,clicks;
    SiegeAxes(Siege wall){this.wall=wall;}
    private void note(String text){wall.hero.displayClientMessage(Component.literal(text),true);}
    private static int weapon(Item item){
        return item instanceof AxeItem?AXE:item==Armoury.LANCE.get()?SHAFT:item instanceof SwordItem?BLADE:0;
    }
    private boolean fit(){
        var p=wall.hero;
        return p.isAlive()&&!p.isUsingItem()&&!p.isPassenger()&&p.hurtTime==0&&p.level()==wall.level;
    }
    boolean working(Soldier s){return man==s;}
    boolean winding(){return chosen!=null;}
    boolean nearDoor(){
        return near(wall.hero.getX()-wall.x-.5,wall.hero.getZ()-wall.z-.5,wall.hero.getY()-wall.y);
    }
    private BlockPos sight(){
        var p=wall.hero;
        return board(p,p.getEyePosition().add(p.getLookAngle().scale(REACH)));
    }
    private BlockPos board(LivingEntity actor,Vec3 end){
        checks++;
        var hit=wall.artillery.missiles.touch(actor,end);
        return hit!=null&&hit.block()!=null&&wall.atDoor(hit.block())?hit.block():null;
    }
    /** Both the physical block interaction and the action key enter here.
     * An event coordinates the requested block; it does not prove a ray. */
    void attack(){
        if(wall.age<request)return;
        request=wall.age+3;
        if(press(null,true))clicks++;
    }
    void press(BlockPos target){press(target,false);}
    private boolean press(BlockPos target,boolean quiet){
        if(wall.opened||wall.defending||chosen!=null||wall.age<ready)return false;
        var p=wall.hero;
        if(!nearDoor()){if(!quiet&&target==null)note("靠近正门后再破门");return false;}
        Item item=p.getMainHandItem().getItem();
        if(weapon(item)==0){if(!quiet)note("换上刀、斧或骑枪");return false;}
        if(!fit()){if(!quiet)note("收盾站稳后再破门");return false;}
        var mark=sight();
        if(mark==null||target!=null&&!target.equals(mark)){if(!quiet)note("对准近处的门板");return false;}
        chosen=mark;tool=item;slot=p.getInventory().selected;
        contactAt=wall.age+SWING;ready=wall.age+interval(weapon(tool));attempts++;
        p.swing(InteractionHand.MAIN_HAND,true);
        note("§6先对准门板再劈门");
        return true;
    }
    private void player(){
        if(chosen==null)return;
        var p=wall.hero;
        var now=fit()&&p.getMainHandItem().getItem()==tool&&p.getInventory().selected==slot?sight():null;
        if(now==null||!contact(chosen.getX(),chosen.getY(),now.getX(),now.getY())){
            chosen=null;tool=null;stops++;
            note("§c劈门中断，"+(p.hurtTime>0?"受到攻击":"重新对准门板"));
            return;
        }
        if(wall.age<contactAt)return;
        int amount=blow(weapon(tool),true);
        chosen=null;tool=null;hits++;wall.damage(amount,now);
        if(!wall.opened)note("§6北门耐久 −"+amount+"，剩 §f"+wall.hits()+"/"+wall.max);
    }
    String status(){
        if(wall.defending||wall.opened||!nearDoor())return null;
        String stem="北门耐久 "+wall.hits()+"/"+wall.max;
        if(winding())return stem+"，劈门中";
        if(wall.age<ready)return stem+"，正在收势";
        if(weapon(wall.hero.getMainHandItem().getItem())==0)return stem+"，请换近战武器";
        return stem+(wall.hero.isUsingItem()?"，收盾后破门":"。对准门板攻击或按 R 破门");
    }
    // A man on a ladder, gun, side door or explicit command cannot take
    // the gate. Share a single short scan across all bowmen for five ticks.
    private int assess;
    private boolean screen;
    private final Soldier[] lead=new Soldier[2];
    private boolean advancing(Soldier s){
        return wall.free(s)&&!s.parapet&&!s.inside&&!wall.battle.signalled(s)&&
            !wall.detail.inCourtyard(s)&&!wall.detail.postern.chosen(s)&&!wall.ladders.detailed(s)&&
            !wall.artillery.operator(s)&&!wall.artillery.throwing(s)&&!wall.fires.working(s)&&!wall.redoubt.guide(s);
    }
    private void ranks(){
        if(wall.age<assess)return;
        assess=wall.age+5;
        screen=false;lead[0]=lead[1]=null;
        for(var s:wall.artillery.men)if(wall.attacking(s)&&advancing(s)){
            if(s.role!=2)screen=true;
            int side=s.file&1;
            var other=lead[side];
            if(other==null||nearer(s,other))lead[side]=s;
        }
    }
    private boolean nearer(Soldier s,Soldier other){
        if((s.role==2)!=(other.role==2))return s.role!=2;
        return priority(s)<priority(other);
    }
    private double priority(Soldier s){
        return Math.abs(s.getZ()-wall.z)+Math.abs(s.getX()-wall.x-.5)*.18;
    }
    boolean screened(){ranks();return screen;}
    int file(Soldier s){
        if(wall.cart!=null||wall.opened)return s.file;
        ranks();
        return approach(s.file,lead[s.file&1]==s&&(s.role!=2||!screen));
    }
    private boolean capable(Soldier s){
        return canCut(s.getX()-wall.x-.5,s.getZ()-wall.z,s.getY()-wall.y)&&
            advancing(s)&&s.onGround()&&s.hurtTime==0&&s.impactAt<0&&wall.age>wall.battle.readyAt(s)&&
            (s.hand==null||!s.hand.cease&&s.hand.holdUntil<=wall.age&&s.hand.recover<=wall.age);
    }
    private BlockPos plank(Soldier s){
        int x=Mth.clamp(s.getBlockX(),wall.x-3,wall.x+3),y=wall.y+1;
        if(!wall.atDoor(new BlockPos(x,y,wall.z)))y++;
        var end=new Vec3(x+.5,y+.32,wall.z+.04);
        return s.getEyePosition().distanceToSqr(end)<=SOLDIER*SOLDIER?board(s,end):null;
    }
    private void choose(){
        // One linear shortlist every five ticks when there is no engine.
        // At most two near-arm rays, never a search over all possible tiles.
        next=wall.age+5;
        Soldier first=null,second=null,bow=null;
        double a=Double.POSITIVE_INFINITY,b=a,r=a;
        for(var s:wall.artillery.men){
            if(!wall.attacking(s)||!s.isAlive()||s.isNoAi())continue;
            if(!capable(s)||s.nextStrike>wall.age||s.isUsingItem()&&!s.isBlocking())continue;
            double d=Math.abs(s.getZ()-wall.z)+Math.abs(s.getX()-wall.x-.5)*.08;
            if(s.role==2){if(d<r){r=d;bow=s;}continue;}
            if(weapon(s.getMainHandItem().getItem())==0)continue;
            if(d<a){b=a;second=first;a=d;first=s;}
            else if(d<b){b=d;second=s;}
        }
        if(first==null&&bow!=null&&!screened())first=bow;
        for(int i=0;i<2;i++){
            var s=i==0?first:second;
            if(s==null||wall.contested(s,wall.artillery.men,3.5))continue;
            var at=plank(s);
            if(at==null)continue;
            if(s.archery!=null&&!s.archery.doorBlade(s,wall.age))continue;
            wall.battle.disengage(s);s.getNavigation().stop();
            if(s.isUsingItem())s.stopUsingItem();
            man=s;work=at;lift=wall.age+CHOP;next=wall.age+AGAIN/2;
            s.nextStrike=Math.max(s.nextStrike,wall.age+AGAIN);
            s.motion(Motion.CHOP);
            s.getLookControl().setLookAt(at.getX()+.5,at.getY()+.4,at.getZ(),55,37);
            break;
        }
    }
    private void stop(){
        if(man!=null&&man.gesture()==Motion.CHOP)man.motion(Motion.CALM);
        man=null;work=null;
    }
    private void workers(){
        if(man==null){
            if(wall.age>=next)choose();
            return;
        }
        if(!capable(man)||man.gesture()!=Motion.CHOP||wall.contested(man,wall.artillery.men,3.5)){
            stop();interrupts++;return;
        }
        man.getLookControl().setLookAt(work.getX()+.5,work.getY()+.4,work.getZ(),43,36);
        if(wall.age<lift)return;
        int amount=blow(weapon(man.getMainHandItem().getItem()),false);
        if(amount<=0||!work.equals(plank(man))){
            stop();interrupts++;return;
        }
        man.swing(InteractionHand.MAIN_HAND,true);
        if(man.archery!=null)man.archery.doorBlade(man,wall.age);
        man=null;var at=work;work=null;blows++;wall.damage(amount,at);
    }
    void tick(){
        if(wall.opened)return;
        player();
        if(!wall.opened&&wall.cart==null&&wall.age>19)workers();
    }
    void clear(){chosen=null;tool=null;stop();}
}

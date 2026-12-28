package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Wardrobe;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Best of three with no borrowed manpower, carried-over damage or campaign
 * gear advantage. The field backup, not this class, restores the player. */
final class FieldHunt {
    private final Battle battle;
    private final ServerPlayer hero;
    private final FieldGround ground;
    private final FieldMarks marks;
    private final FieldPlan plan;
    private final Vec3 entry;
    private final Wardrobe kit=new Wardrobe();
    private final Vec3[] targets=new Vec3[3];
    private final boolean[] struck=new boolean[3];
    private final Set<Integer> mountedShots=new HashSet<>();
    private int wins,round,hits,ready,limit=1500;
    private Vec3 centre,aim;
    private Horse mount;
    private Soldier other;
    private boolean mountedOnce;

    FieldHunt(Battle field,ServerPlayer hero,Campaign c,FieldGround ground,FieldMarks marks,FieldPlan plan,Vec3 entry){
        this.battle=field;this.hero=hero;this.ground=ground;this.marks=marks;this.plan=plan;this.entry=entry;
        kit.worn=new int[5];kit.color=7;kit.visage=c.gear.visage;
    }
    private Vec3 point(double side,double along){
        return ground.required(plan.bx(side,along),plan.bz(side,along));
    }
    private void issue(){
        hero.stopUsingItem();
        hero.getInventory().clearContent();
        Armoury.dress(hero,kit);
        hero.getInventory().selected=0;
        hero.connection.send(new ClientboundSetCarriedItemPacket(0));
        if(round==0){
            hero.getInventory().setItem(0,new ItemStack(Items.BOW));
            hero.getInventory().setItem(1,new ItemStack(Items.ARROW,12));
        }else if(round==2)hero.getInventory().setItem(0,new ItemStack(Items.WOODEN_SWORD));
        hero.inventoryMenu.broadcastFullState();
        hero.setHealth(hero.getMaxHealth());hero.getFoodData().setFoodLevel(20);
    }
    void start(){
        Vec3 place=ground.mountSpace(entry,5,false);
        if(place==null)throw new IllegalStateException("No safe position for the riding trial");
        issue();
        mount=battle.steed(place,true);
        mount.setYRot(plan.yaw());mount.setYBodyRot(plan.yaw());mount.setYHeadRot(plan.yaw());
        for(int i=0;i<3;i++){
            targets[i]=point(i==1?-3:3,10+8*i);
            marks.archery(targets[i]);
        }
        aim=targets[0];
        marks.guide(aim.add(0,2.87,0),"骑射靶",0);
    }
    private void archery(int now){
        if(!mountedOnce&&now>=12&&battle.tracked(mount)){
            mountedOnce=true;
            if(hero.distanceToSqr(mount)<=16)hero.startRiding(mount,true);
        }
        // Test the swept shaft, not the block at its end. A display target
        // never alters the underlying terrain and has no vanilla hitbox.
        for(Arrow a:ground.level.getEntitiesOfClass(Arrow.class,new AABB(entry,entry).inflate(38),v->v.getOwner()==hero)){
            if(a.tickCount<=2&&hero.getVehicle()==mount)mountedShots.add(a.getId());
            if(!mountedShots.contains(a.getId()))continue;
            Vec3 from=new Vec3(a.xo,a.yo,a.zo),to=a.position();
            if(from.distanceToSqr(to)<.01)continue;
            for(int i=0;i<3;i++){
                if(struck[i])continue;
                Vec3 centre=targets[i].add(0,1.66,0);
                AABB box=new AABB(centre,centre).inflate(.70);
                if(!box.contains(to)&&box.clip(from,to).isEmpty())continue;
                struck[i]=true;hits++;
                a.discard();
                hero.playSound(SoundEvents.ARROW_HIT_PLAYER,.86f,1.2f);
                ground.level.sendParticles(ParticleTypes.CRIT,centre.x,centre.y,centre.z,9,.34,.3,.1,.04);
                marks.block(targets[i].add(0,2.32,0),Blocks.LANTERN,.9,.9,.9);
                break;
            }
        }
        if(now%5!=0)return;
        aim=null;
        for(int i=0;i<3;i++)if(!struck[i]&&(aim==null||hero.distanceToSqr(targets[i])<hero.distanceToSqr(aim)))
            aim=targets[i];
        if(aim!=null)marks.guide(aim.add(0,2.87,0),"骑射靶",now);
    }
    private void match(int now){
        hero.connection.teleport(entry.x,entry.y,entry.z,plan.yaw(),0);
        hero.setDeltaMovement(Vec3.ZERO);hero.fallDistance=0;
        issue();
        centre=point(0,3);
        for(int i=0;i<16;i++){
            double a=Math.PI*i/8;
            marks.block(point(5.5*Math.sin(a),3+5.5*Math.cos(a)),
                i%4==0?Blocks.ORANGE_WOOL:Blocks.WHITE_WOOL,.82,.14,.82);
        }
        Vec3 at=point(0,6);
        other=battle.deployOpponent(0,0,1);
        other.moveTo(at.x,at.y,at.z,plan.yaw()+180,0);
        other.station=at;
        other.setCustomName(Component.literal(round==1?"§6角力手":"§6刀手"));
        other.setItemSlot(EquipmentSlot.MAINHAND,round==1?ItemStack.EMPTY:new ItemStack(Items.WOODEN_SWORD));
        other.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        other.getAttribute(Attributes.ARMOR).setBaseValue(0);
        other.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1);
        other.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hero.getMaxHealth());
        other.setHealth(other.getMaxHealth());
        other.setInvulnerable(true);
        ready=now+36;limit=ready+1200;
    }
    boolean waiting(Soldier s,int now){return s==other&&now<ready;}
    private boolean outside(Vec3 p){
        return Math.pow(p.x-centre.x,2)+Math.pow(p.z-centre.z,2)>5.6*5.6;
    }
    boolean tick(int now){
        if(round==0){
            archery(now);
            if(hits>=2||now>=limit)return next(now,hits>=2);
            return false;
        }
        if(now<ready)return false;
        if(now==ready)other.setInvulnerable(false);
        float stop=round==1?.65f:.30f;
        if(hero.getHealth()<=hero.getMaxHealth()*stop||outside(hero.position()))return next(now,false);
        if(!other.isAlive()||other.getHealth()<=other.getMaxHealth()*stop||outside(other.position()))return next(now,true);
        if(now>=limit)return next(now,hero.getHealth()>other.getHealth());
        return false;
    }
    private boolean next(int now,boolean win){
        if(win)wins++;
        round++;
        hero.playSound(win?SoundEvents.PLAYER_LEVELUP:SoundEvents.WOODEN_BUTTON_CLICK_OFF,.7f,win?1.15f:.8f);
        hero.displayClientMessage(Component.literal("第"+round+"场"+(win?"获胜":"失利")+"，共 "+wins+"胜"),true);
        cleanup();marks.clear();
        if(wins>=2||round-wins>=2)return true;
        match(now);
        return false;
    }
    int wins(){return wins;}
    int left(int now){return Math.max(0,(limit-now+19)/20);}
    int gauge(){return round==0?hits*50:wins*50;}
    String hint(int now){
        if(round==0)return (hero.getVehicle()==mount?"骑射，已命中 ":"先上马，已命中 ")+hits+"/2 靶"+FieldOperation.bearing(hero,aim);
        String rule=round==1?"角力，徒手逼出圈":"对刀，击退对手";
        return rule+"，"+wins+" 胜 "+(round-wins)+" 负"+(now<ready?"，准备":"");
    }
    void cleanup(){
        if(mount!=null){
            if(hero.getVehicle()==mount)hero.stopRiding();
            battle.retireMount(mount);mount=null;
            for(Arrow a:ground.level.getEntitiesOfClass(Arrow.class,new AABB(entry,entry).inflate(88),v->v.getOwner()==hero))a.discard();
        }
        if(other!=null){other.discard();other=null;}
    }
}

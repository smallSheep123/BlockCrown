package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Ninth store, the regent's seal, and the oak road. The first two stand
 * at their surveyed doorways, including in saves with older architecture.
 * Axes, racks, seals and fallen trees are transient, never block edits. */
final class KeepOperation extends ChapterScene {
    private final List<Soldier> actors=new ArrayList<>(),line=new ArrayList<>(),reserve=new ArrayList<>();
    private final Set<Soldier> charge=new HashSet<>(),scouts=new HashSet<>(),platform=new HashSet<>();
    private final Set<Soldier> withdrawn=new HashSet<>(),wounded=new HashSet<>();
    private final Map<Soldier,Integer> blows=new HashMap<>(),prone=new HashMap<>(),paused=new HashMap<>();
    private final Map<Soldier,Integer> felling=new HashMap<>();
    private final FieldMarks[] wood=new FieldMarks[3],support=new FieldMarks[2];
    private final FieldMarks prize,deck;
    private final boolean[] cut=new boolean[2];
    private final int[] chops=new int[3];
    final Vec3[] trees=new Vec3[3],post=new Vec3[2];
    Vec3 goal,stairs,ladders,assembly;
    Soldier ruler;
    private int work,lastBash=-40,flank=-1,attack=-1,delay,deployed,standDown=-1;
    int chargeAt=-1,through,tree=-1;
    private boolean fallback,collapsed;
    private Vec3 center;
    private final int which;
    KeepOperation(Context ctx){
        super(ctx);which=ch.code;
        prize=new FieldMarks(level);deck=new FieldMarks(level);
    }
    @Override FieldPlan layout(int bx,int bz){
        var place=Realm.PLACES[mission.site];
        int x=place.bx(),z=place.bz();
        if(which==SEAL){
            var hall=Realm.quarters(ground.atlas,mission.site);
            int sign=Integer.signum(hall.hallX());
            return new FieldPlan(x+sign*19,z+hall.hallZ(),sign,0,5,true);
        }
        if(which==STORE)return new FieldPlan(x-13,z-26,1,0,6,true);
        // Stay on the road outside the north gate. Do not use the market square.
        return new FieldPlan(x,z-113,0,1,7,false);
    }
    /** Look down from the known doorway height. A heightmap would pick
     * the roof. Allow steps and lowering the court on the uphill side. */
    Vec3 floor(double side,double depth){
        if(which==OAK)return point(side,depth);
        int x=plan.bx(side,depth),z=plan.bz(side,depth);
        int bed=ground.atlas.column(x,z).bed();
        int y0=ground.atlas.column(plan.bx(0,which==SEAL?12:16),plan.bz(0,which==SEAL?12:16)).bed();
        int start=which==SEAL&&depth>=12?y0+1:bed+2;
        for(int y=start;y>=Math.min(bed-5,y0-7);y--){
            BlockPos base=new BlockPos(x,y,z);
            var state=level.getBlockState(base);
            if((state.isCollisionShapeFullBlock(level,base)||state.getBlock() instanceof StairBlock)&&
                 level.getBlockState(base.above()).isAir()&&level.getBlockState(base.above(2)).isAir())
                return new Vec3(x+.5,y+1,z+.5);
        }
        return point(side,depth);
    }
    private double depth(Vec3 p){
        return (p.x-plan.x()-.5)*plan.dx()+(p.z-plan.z()-.5)*plan.dz();
    }
    private Vec3 shift(Vec3 p,double side,double up,double distance){
        return p.add(side*plan.dz()+distance*plan.dx(),up,-side*plan.dx()+distance*plan.dz());
    }
    private void bar(FieldMarks set,Vec3 p,Block material,double span,double height,double deep){
        set.block(p,material,plan.dz()!=0?span:deep,height,plan.dz()!=0?deep:span);
    }
    private Soldier bystander(int id,Vec3 p){
        Soldier s=speaker(id+8,c.compact.decrees.effective(id/2),p,Stories.name(id+8));
        s.setYRot(plan.yaw()+180);s.setYBodyRot(plan.yaw()+180);s.setYHeadRot(plan.yaw()+180);
        actors.add(s);return s;
    }
    private Soldier guard(int role,Vec3 pos,int index){
        Soldier s=enemy(role,index,ch.foes);
        battle.reposition(s,pos,plan.yaw()+180);
        return s;
    }
    @Override void start(Vec3 entry){
        if(which==SEAL||which==STORE){
            int i=0;
            for(var ally:men)if(ally.friendly()){
                double side=(i%2==0?-1:1)*(1.6+i/2%3*1.36);
                Vec3 to=floor(side,3-i/6*1.35);
                battle.reposition(ally,to,plan.yaw());i++;
            }
        }
        if(which==STORE)granary();
        else if(which==SEAL)palace();
        else woodlot();
    }
    private void granary(){
        alarm=true;
        goal=floor(0,16);stairs=floor(0,9);ladders=floor(-6,4);
        ruler=bystander(8,floor(-2,15));
        ruler.setInvulnerable(false);ruler.friendly(false);
        ruler.setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(4));
        ruler.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        var back=shift(goal,0,0,1);
        for(int k:new int[]{-1,1}){
            bar(prize,shift(back,.72*k,0,0),SPRUCE_PLANKS,1.44,3,.24);
            for(double h:new double[]{.4,2.5})bar(prize,shift(back,.72*k,h,-.16),DARK_OAK_LOG,1.45,.22,.12);
            bar(prize,shift(back,.23*k,1.33,-.25),IRON_BLOCK,.15,.25,.19);
        }
        // Pre-granary saves still get a visible doorway and roof.
        if(!level.getBlockState(BlockPos.containing(shift(back,0,5,0))).is(DARK_OAK_PLANKS)){
            for(int k:new int[]{-1,1}){
                bar(marks,shift(back,k*3.7,-.6,0),STONE_BRICKS,4.4,5.1,.63);
                bar(marks,shift(back,k*5.8,-.6,2),SPRUCE_LOG,.51,5.1,4);
            }
            bar(marks,shift(back,0,4.51,1.8),DEEPSLATE_TILES,12.5,.6,6);
        }
        for(int k:new int[]{-1,1}){
            Vec3 near=floor(k*2.55,9),far=floor(k*5.5,9);
            marks.block(near.add(0,-.55,0),SPRUCE_LOG,.4,2.42,.4);
            marks.block(far.add(0,-.55,0),SPRUCE_LOG,.4,2.42,.4);
            marks.block(near.add(0,1.87,0),LANTERN,.72,.72,.72);
            for(double y:new double[]{.45,1.16})marks.beam(near.add(0,y,0),far,DARK_OAK_PLANKS,.25,.23);
        }
        marks.flag(ladders,ORANGE_WOOL);
        // A trestle stands to the right of the gate. The supports can
        // be hit separately and the bowmen land back on the same surface.
        Vec3 foot=floor(4,13);center=foot.add(0,2.68,0);
        for(int i=0;i<2;i++){
            post[i]=floor(4,11+i*4);
            support[i]=new FieldMarks(level);
            for(double offset:new double[]{-.68,.68}){
                Vec3 base=shift(post[i],offset,-1.4,0);
                support[i].block(base,STRIPPED_SPRUCE_LOG,.32,Math.max(1,center.y-base.y),.32);
            }
        }
        bar(deck,center.add(0,-.27,0),SPRUCE_PLANKS,2.5,.27,5.7);
        for(int d:new int[]{-1,1})bar(deck,shift(center,0,0,d*2.7),DARK_OAK_FENCE,2.4,.96,.21);
        int count=(ch.foes+2)/3;
        for(int i=0;i<ch.foes;i++){
            if(i<count)line.add(guard(1,floor((i%4-1.5)*1.3,9+i/4*1.1),i));
            else if(i<count+3){
                Soldier archer=guard(2,shift(center,0,0,(i-count-1)*1.6),i);
                archer.setNoGravity(true);platform.add(archer);reserve.add(archer);
            }else reserve.add(guard(1,floor((i%2==0?-1:1)*(1.1+i/2%2*1.52),12+i%4),i));
        }
        target(stairs,"外栏");
    }
    private void palace(){
        alarm=true;
        stairs=floor(0,7);goal=floor(0,18);
        ruler=bystander(13,floor(3,21));
        ruler.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        ruler.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        bystander(12,floor(-4,21));
        for(int d=-1;d<=1;d+=2){
            Soldier sentry=speaker(2,c.compact.decrees.effective(6),floor(-4+d,22),"宫卫");
            sentry.setYRot(plan.yaw()+180);sentry.setYBodyRot(plan.yaw()+180);
            sentry.setYHeadRot(plan.yaw()+180);
            sentry.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
            sentry.setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(6));actors.add(sentry);
        }
        bar(marks,shift(goal,0,.91,.3),STRIPPED_DARK_OAK_LOG,3.4,.18,1.33);
        for(int d:new int[]{-1,1})bar(marks,shift(goal,d*1.34,0,.3),CHISELED_SANDSTONE,.33,.92,1.16);
        bar(marks,shift(goal,0,1.1,.17),RED_WOOL,1.52,.068,.94);
        bar(prize,shift(goal,0,1.17,.17),GOLD_BLOCK,.64,.33,.56);
        bar(prize,shift(goal,0,1.5,.17),CHISELED_RED_SANDSTONE,.41,.27,.4);
        bar(prize,shift(goal,0,1.77,.17),EMERALD_BLOCK,.18,.13,.18);
        int vanguard=(ch.foes+1)/2,bows=Math.max(2,vanguard/3);
        for(int i=0;i<ch.foes;i++){
            if(i<vanguard-bows)line.add(guard(1,floor((i%5-2)*1.4,7+i/5*1.5),i));
            else if(i<vanguard)line.add(guard(2,floor((i-vanguard+(bows+1)*.5)*2.2,11),i));
            else reserve.add(guard(1,floor((i%2==0?-1:1)*(2+i%4),15+i/4%3*2),i));
        }
        target(stairs,"长阶");
    }
    private void woodlot(){
        ruler=bystander(15,point(7,14));
        for(int i=0;i<3;i++){
            Vec3 tree=trees[i]=point((i-1)*3,19+(i==1?1:0));
            FieldMarks crown=wood[i]=new FieldMarks(level);
            crown.block(tree.add(0,-.74,0),OAK_LOG,1.4,7.2+i*.35,1.4);
            for(int k=0;k<4;k++){
                double a=k*Math.PI/2+.47*i;
                Vec3 tip=tree.add(Math.sin(a)*1.65,4.55+k*.39,Math.cos(a)*1.65);
                crown.beam(tree.add(0,tip.y-tree.y,0),tip,OAK_LOG,.57,.62);
                crown.block(tip.add(0,.46,0),k%2==0?OAK_LEAVES:DARK_OAK_LEAVES,3.15,2.68,3.17);
            }
            crown.block(tree.add(0,6.76,0),OAK_LEAVES,3.87,2.55,3.6);
        }
        goal=point(0,31);marks.flag(goal,LIME_WOOL);
        deploy(Math.max(4,ch.foes-12));
        target(trees[1],"活栎树");
    }
    private void deploy(int until){
        while(deployed<Math.min(until,ch.foes)){
            int i=deployed++;
            boolean incoming=progress>0;
            Vec3 loc=incoming?point((i%2==0?-1:1)*(6+i%2),22+i%4):
                point((i%7-3)*1.65,14+i/7*1.43);
            Soldier s=guard(0,loc,i);
            line.add(s);
        }
    }

    private void quiet(Soldier s){
        battle.disengage(s);s.getNavigation().stop();
        if(s.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse h)h.getNavigation().stop();
    }
    private void walking(Soldier s,Vec3 p,double pace){
        battle.disengage(s);
        if(s.isUsingItem())s.stopUsingItem();
        if((now+s.file)%5==0)battle.move(s,p,pace);
    }
    private void defend(Soldier s){
        if(s.distanceToSqr(s.station)>2.8)walking(s,s.station,1.12);
        else quiet(s);
        if(s.getOffhandItem().is(Items.SHIELD)&&!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
        s.getLookControl().setLookAt(hero,26,26);
    }
    private boolean approached(Soldier s,double r){
        if(s.distanceToSqr(hero)<=r*r)return true;
        for(var a:men)if(a.friendly()&&a.isAlive()&&s.distanceToSqr(a)<=r*r)return true;
        return false;
    }
    @Override boolean guide(Soldier s){
        if(which==OAK)return forestGuide(s);
        if(s.friendly()){
            if(which==STORE&&scouts.contains(s)&&now-flank<500&&stage<2){
                int time=now-flank;
                Vec3 target=time<170?ladders:time<380?floor(-8,11):floor(-5,16);
                walking(s,target,1.07);
                return true;
            }
            return false;
        }
        if(which==STORE&&platform.contains(s)&&!collapsed){
            if(s.distanceToSqr(s.station)>.01){s.setPos(s.station);s.setDeltaMovement(Vec3.ZERO);}
            s.getNavigation().stop();
            return false;
        }
        if(stage==0){
            if(reserve.contains(s)||s.role!=2&&!approached(s,4)){
                defend(s);return true;
            }
            return false;
        }
        if(stage==1&&which==SEAL){
            if(attack>=0&&now-attack<40&&charge.contains(s)){
                quiet(s);
                s.getLookControl().setLookAt(hero);
                if(!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
                return true;
            }
            if(charge.contains(s)&&now-attack<130)return false;
            if(depth(s.position())<13&&!approached(s,2.1)){
                walking(s,assembly,1.19);return true;
            }
            if(depth(hero.position())<11&&!approached(s,4.6)){
                defend(s);return true;
            }
        }
        if(stage==1&&which==STORE&&depth(s.position())<11&&!approached(s,2.4)){
            walking(s,s.station,1.2);return true;
        }
        return false;
    }
    @Override LivingEntity preferred(Soldier s){
        if(s.friendly())return null;
        if(which==SEAL&&charge.contains(s)&&now-attack>=40&&now-attack<130)return hero;
        if(which==OAK){
            if(tree>=0&&held&&near(trees[tree],3.6))return hero;
            Soldier nearest=null;
            for(var cutter:felling.keySet())if(cutter.isAlive()&&
                (nearest==null||s.distanceToSqr(cutter)<s.distanceToSqr(nearest)))nearest=cutter;
            return nearest;
        }
        return null;
    }
    private boolean forestGuide(Soldier s){
        if(s.friendly()){
            if(!alarm)return battle.guideFormation(s);
            Integer i=felling.get(s);
            if(i==null)return false;
            if(s.distanceToSqr(trees[i])>8){
                walking(s,trees[i],1.18);
            }else{
                quiet(s);Vec3 p=trees[i];
                s.getLookControl().setLookAt(p.x,p.y+1,p.z);
                if((now+s.file*4)%20==0){s.motion(Motion.CHOP);s.swing(InteractionHand.MAIN_HAND);}
            }
            return true;
        }
        if(wounded.contains(s)||prone.getOrDefault(s,0)>now){
            quiet(s);s.setShiftKeyDown(true);return true;
        }
        s.setShiftKeyDown(false);
        if(!alarm){defend(s);return true;}
        return false;
    }
    @Override boolean stand(Soldier s){return wounded.contains(s)||prone.getOrDefault(s,0)>now;}
    @Override boolean repelled(Soldier s){return withdrawn.contains(s);}
    @Override boolean casualty(Soldier s){return wounded.contains(s)||super.casualty(s);}
    private void disturb(){
        if(alarm)return;
        alarm=true;stage=1;
        say("阿莉芙","绕过去只要两天！这树都长了两百年了！");
    }
    @Override float damage(LivingEntity victim,DamageSource source,float amount){
        if(which==STORE&&victim==ruler){
            float possible=ruler.getHealth()-ruler.getMaxHealth()*.10f;
            if(amount>=possible){fallback=true;ruler.motion(Motion.SHELTER);}
            return Math.min(amount,Math.max(0,possible));
        }
        if(actors.contains(victim))return 0;
        if(which==STORE&&standDown>=0&&victim instanceof Soldier s&&!s.friendly()&&men.contains(s)
                &&amount>=s.getHealth()&&source.getEntity()==hero)extra++;
        if(which!=OAK)return amount;
        if(victim==hero){delay=now+24;return amount;}
        if(!(victim instanceof Soldier s)||!men.contains(s))return amount;
        if(s.friendly()){
            felling.remove(s);paused.put(s,now+38);
            return amount;
        }
        disturb();
        if(wounded.contains(s)&&source.getEntity()!=hero)return 0;
        boolean lethal=source.is(DamageTypeTags.IS_PROJECTILE)||
            source.getEntity() instanceof LivingEntity attacker&&attacker.isPassenger();
        if(wounded.contains(s)||prone.getOrDefault(s,0)>now||lethal&&amount>=s.getHealth()){
            wounded.remove(s);prone.remove(s);
            if(dead++==0)say("寨民","你们杀人了！这笔账，红栎寨记着！");
            return Math.max(s.getHealth()+1,amount);
        }
        if(amount>=s.getHealth()){
            wounded.add(s);s.setHealth(1);s.setShiftKeyDown(true);
            s.motion(Motion.SHELTER);s.setCustomName(Component.literal("负伤"));s.setCustomNameVisible(true);
            quiet(s);return 0;
        }
        return amount;
    }
    @Override boolean bash(Soldier s){
        if(which!=OAK||s.friendly()||!men.contains(s)||casualty(s)||repelled(s)||
                routing(s)||now-lastBash<13||prone.getOrDefault(s,0)>now)return false;
        disturb();lastBash=now;
        int strikes=blows.merge(s,1,Integer::sum);
        s.knockback(.68,hero.getX()-s.getX(),hero.getZ()-s.getZ());s.motion(Motion.STAGGER);
        if(strikes>=3){withdrawn.add(s);s.setShiftKeyDown(false);}
        else prone.put(s,now+80);
        hero.swing(InteractionHand.OFF_HAND,true);
        hero.playSound(SoundEvents.SHIELD_BLOCK,.79f,.91f);
        return true;
    }
    private Soldier ahead(){
        Soldier best=null;double near=16;
        for(Soldier s:line)if(s.isAlive()&&!stand(s)&&!routing(s)&&!repelled(s)&&s.distanceToSqr(hero)<near&&
            s.position().subtract(hero.position()).normalize().dot(hero.getLookAngle())>.35&&hero.hasLineOfSight(s)){
            best=s;near=s.distanceToSqr(hero);
        }
        return best;
    }
    @Override boolean press(){
        if(which==STORE&&stage<2){
            if(stage==0&&near(ladders,3.5)&&flank<0){
                for(var s:men)if(s.friendly()&&s.isAlive()&&scouts.size()<6)scouts.add(s);
                if(!scouts.isEmpty()){
                    flank=now;hero.playSound(SoundEvents.BELL_BLOCK,.37f,1.28f);
                }
                return true;
            }
            if(stage==1)for(int i=0;i<2;i++)if(!cut[i]&&near(post[i],3.6)){
                cut[i]=true;support[i].clear();hero.swing(InteractionHand.MAIN_HAND,true);
                hero.playSound(SoundEvents.WOOD_BREAK,1,.72f);
                if(cut[0]&&cut[1])collapse();
                return true;
            }
        }
        if(which==OAK&&hero.getOffhandItem().is(Items.SHIELD)){
            Soldier enemy=ahead();
            if(enemy!=null)return bash(enemy);
        }
        return near(goal,4.2);
    }
    private void collapse(){
        collapsed=true;deck.clear();
        for(Soldier s:platform){s.setNoGravity(false);s.motion(Motion.STAGGER);}
        level.sendParticles(ParticleTypes.POOF,center.x,center.y,center.z,23,.66,.29,.77,.05);
    }
    private int opening(){
        if(routed&&stage!=2){
            stage=2;
            if(which==STORE){
                standDown=now;
                say("玛蕾克","够了，都住手。仓里就是粮，别让他们死在仓门口。");
                fallback=true;ruler.motion(Motion.SIGNAL);
            }else ruler.motion(Motion.PONDER);
            target(goal,which==STORE?"第九仓":"国印");
        }
        if(stage!=2)return RUNNING;
        if(held&&near(goal,3.65))work++;else work=0;
        if(work>=(which==STORE?100:60)){
            progress=1;breached=true;prize.clear();
            hero.playSound(which==SEAL?SoundEvents.AMETHYST_BLOCK_CHIME:SoundEvents.WOODEN_DOOR_OPEN,1,.8f);
            if(which==SEAL)say("伊莎","印给我吧。他怎么不抬头看我？");
            return SUCCESS;
        }
        return RUNNING;
    }
    private int store(){
        if(stage==0){
            boolean passed=depth(hero.position())>=11;
            if(flank>=0&&now-flank>=500&&scouts.stream().anyMatch(Soldier::isAlive))passed=true;
            if(passed||line.stream().noneMatch(Soldier::isAlive)){
                stage=1;
                for(var s:men)if(s.isAlive()&&!s.friendly()&&!platform.contains(s))
                    s.station=floor((s.file%2==0?-1:1)*(1+s.file%3),13+s.file%3);
                target(center,"木台");
            }
        }
        if(fallback){
            if(now%12==0)ruler.getNavigation().moveTo(goal.x,goal.y,goal.z,1.1);
            ruler.setShiftKeyDown(ruler.distanceToSqr(goal)<4);
        }else if(stage==1&&now%8==1){
            ruler.getLookControl().setLookAt(hero);
            if(ruler.distanceToSqr(hero)<40){
                if(ruler.distanceToSqr(hero)>6)ruler.getNavigation().moveTo(hero,1.15);
                else if(ruler.hasLineOfSight(hero)&&now%24==1){
                    ruler.stopUsingItem();ruler.motion(Motion.CUT);ruler.doHurtTarget(hero);
                }else if(!ruler.isUsingItem())ruler.startUsingItem(InteractionHand.OFF_HAND);
            }else ruler.getNavigation().stop();
        }
        if(stage==0&&flank<0&&!near(stairs,4))target(ladders,"侧矿梯");
        if(stage==1&&!collapsed)target(cut[0]?post[1]:post[0],"木台支柱");
        if(stage==1&&collapsed)target(goal,"仓前");
        return opening();
    }
    private int court(){
        if(stage==0&&line.stream().filter(s->!s.isAlive()).count()*2>=line.size()){
            stage=1;chargeAt=now+400;assembly=floor(0,15);
            target(goal,"殿门");say("亲兵","监国没发话，谁也不许让！");
            for(var s:men)if(!s.friendly()&&s.isAlive())
                s.station=floor((s.file%2==0?-1:1)*(2+s.file%4),15+s.file/3%3*2);
        }
        if(stage==1&&now>=chargeAt-40&&!routed){
            charge.clear();attack=now;chargeAt+=400;
            for(var s:men)if(!s.friendly()&&s.isAlive()&&s.role!=2&&charge.size()<4){
                charge.add(s);s.motion(Motion.BASH);
            }
            hero.playSound(SoundEvents.SHIELD_BLOCK,1,.56f);
        }
        if(stage==1&&attack>=0&&now-attack==22)hero.playSound(SoundEvents.SHIELD_BLOCK,1,.72f);
        return opening();
    }

    private int forest(){
        if(!alarm&&(now>=400||depth(hero.position())>=12||
                men.stream().anyMatch(s->s.friendly()&&s.isAlive()&&depth(s.position())>12)))disturb();
        if(progress==3){
            stage=2;
            target(goal,"穿过林口");
            if(depth(hero.position())>=23&&Math.abs(hero.getX()-goal.x)<9)through++;
            else through=0;
            if(through>=300)return SUCCESS;
            return RUNNING;
        }
        int next=-1;
        for(int i=0;i<3;i++)if(chops[i]<1600&&
                (next<0||hero.distanceToSqr(trees[i])<hero.distanceToSqr(trees[next])))next=i;
        tree=next;
        if(next<0)return RUNNING;
        target(trees[tree],"活栎树");
        if(held&&near(trees[tree],3.6)){
            disturb();
            if(now>=delay){
                chops[tree]+=2;
                if(now%14==0)hero.swing(InteractionHand.MAIN_HAND,true);
            }
            if(now%6==0)for(Soldier s:men)if(s.friendly()&&s.isAlive()&&
                    paused.getOrDefault(s,0)<=now&&felling.size()<4&&s.distanceToSqr(hero)<=625&&
                    battle.fieldOrder(s)!=6)felling.putIfAbsent(s,tree);
        }
        var it=felling.entrySet().iterator();
        while(it.hasNext()){
            var pair=it.next();int i=pair.getValue();var s=pair.getKey();
            if(!s.isAlive()||chops[i]>=1600||battle.fieldOrder(s)==6){it.remove();continue;}
            if(s.distanceToSqr(trees[i])<8)chops[i]++;
        }
        for(int i=0;i<3;i++){
            if(wood[i]==null)continue;
            if(chops[i]>=1600){
                wood[i].clear();wood[i]=null;progress++;
                final int n=i;
                felling.values().removeIf(value->value==n);
                Vec3 p=trees[i];
                marks.block(p.add(0,-.46,0),OAK_LOG,1.49,.92,1.48);
                marks.beam(p.add((i==0?-1:1)*1.7,.11,1.9),p.add((i==0?-1:1)*7.2,0,3.5),OAK_LOG,.97,.96);
                level.sendParticles(ParticleTypes.POOF,p.x,p.y+1,p.z,26,.75,.6,.85,.043);
                hero.playSound(SoundEvents.WOOD_BREAK,1,.52f);
                if(!routed)deploy(deployed+4);
            }else if(chops[i]>0&&now%16==0&&(i==tree&&held||felling.containsValue(i))){
                Vec3 p=trees[i];level.sendParticles(ParticleTypes.CRIT,p.x,p.y+1,p.z,4,.5,.3,.4,.03);
                if(near(p,10))hero.playSound(SoundEvents.WOOD_HIT,.75f,.85f);
            }
        }
        return RUNNING;
    }
    @Override int play(int enemies){
        return switch(which){case STORE->store();case SEAL->court();default->forest();};
    }
    @Override String hint(){
        String text=switch(which){
            case STORE->stage==2?"长按 R 打开第九仓":stage==1?
                collapsed?"击退守仓兵":"击退守仓兵，按 R 断柱，已断 "+((cut[0]||cut[1])?1:0)+"/2 根":
                flank<0?"突破外栏，按 R 派人走矿梯":scouts.stream().noneMatch(Soldier::isAlive)?"绕行的士兵已倒下，突破外栏":"突破外栏，绕行还需 "+Math.max(0,(519-now+flank)/20)+" 秒";
            case SEAL->stage==2?"长按 R 取回国印":stage==0?"攻上长阶":
                attack>=0&&now-attack<40?"听到敲盾声，亲兵就要冲锋了":"击退亲兵";
            default->progress>=3?"到林口后守住 "+(through/20)+"/15 秒":!alarm?
                "盾击可驱散寨民，不致死":"已砍 "+progress+"/3 棵树，按 R 盾击，树旁长按 R 砍树";
        };
        return text+FieldOperation.bearing(hero,focus);
    }
    @Override int gauge(){
        if(which==OAK)return progress>=3?through/3:tree>=0?chops[tree]/16:0;
        if(stage==2)return which==STORE?work:work*100/60;
        return fallen()*100/ch.breakAt();
    }
    @Override void cleanup(){
        for(var s:actors)s.discard();
        for(var w:wood)if(w!=null)w.clear();
        for(var p:support)if(p!=null)p.clear();
        prize.clear();deck.clear();
    }
}

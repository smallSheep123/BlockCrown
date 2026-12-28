package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.BatteryOrder;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.SiegeBallistics;
import cn.blockcrown.sim.SiegeBallistics.Magazine;
import cn.blockcrown.sim.SiegeLayout;
import cn.blockcrown.sim.SiegeTrain;
import cn.blockcrown.sim.Windlass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Crew slots are borrowed from real ranks; no invisible gunners, reserve
 * manpower or infinite ammunition. When a position is overrun the gunner
 * drops the winding bar and rejoins the ordinary combat AI. */
final class SiegeArtillery {
    static final int HULL=92;
    private final Siege wall;
    private final ServerPlayer hero;
    private final ServerLevel level;
    final List<Gun> guns=new ArrayList<>(2);
    List<Soldier> men=List.of();
    final SiegeProjectiles missiles;
    final BatterySignals signals;
    final Magazine pots,enemyPots;
    private final int assault,guard;
    private Soldier thrower;
    private LivingEntity pursued;
    private Vec3 cast;
    private int windup,seek=124,nextBlow,throwIndex;
    private String point="";
    private boolean aimingPot;
    int launched,volleys,thrown,enemyThrows,impacts,gateHits,destroyed;
    SiegeArtillery(Siege wall,Campaign c,int id,int enemy){
        this.wall=wall;hero=wall.hero;level=wall.level;
        missiles=new SiegeProjectiles(this,wall);
        signals=new BatterySignals(wall,this);
        var stock=c.domain.siegeTrain;
        var fort=c.sites.get(id);
        boolean supplied=stock.fortified(id);
        assault=wall.defending?(enemy>=18||supplied&&enemy>=12?4:0):stock.has(SiegeTrain.ENGINE)?5:0;
        guard=supplied?SiegeTrain.WALL_STONES:!wall.defending&&fort.guards()>=16&&
                (fort.work>0||fort.wall>=65&&(assault>0||fort.guards()>=18))?3:0;
        pots=new Magazine(true,wall.defending?SiegeTrain.BASE_POTS+(supplied?SiegeTrain.WALL_POTS:0):stock.has(SiegeTrain.POTS)?4:0);
        enemyPots=new Magazine(true,wall.defending?enemy>=9?3:0:fort.guards()>=5?supplied?5:2:0);
    }
    void deploy(List<Soldier> men){
        this.men=men;
        for(int i=0;i<2;i++){
            boolean outside=i==0;
            int stones=outside?assault:guard;
            if(stones==0)continue;
            var pad=SiegeLayout.station(wall.ground.atlas,wall.x,wall.z,outside,this::pad);
            if(pad==null){
                if(outside!=wall.defending)note("地面受阻，投石车无法展开");
                continue;
            }
            SiegeCart e=BlockCrown.RAM.get().create(level);
            if(e==null)continue;
            e.cargo(SiegeCart.CATAPULT);
            e.moveTo(pad.x()+.5,pad.y(),pad.z()+.5,outside?0:180,0);
            if(level.addFreshEntity(e))guns.add(new Gun(e,outside,stones));
        }
    }
    private boolean pad(SiegeLayout.Platform pad){
        int x=pad.x(),y=pad.y(),z=pad.z();
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
            var floor=new BlockPos(x+i,y-1,z+j);
            if(!level.getBlockState(floor).isCollisionShapeFullBlock(level,floor))return false;
        }
        var space=new AABB(x-.98,y,z-.98,x+1.98,y+3.24,z+1.98);
        return !level.getBlockCollisions(null,space).iterator().hasNext();
    }
    boolean outside(LivingEntity who){return who==hero?!wall.defending:wall.attacking((Soldier)who);}
    boolean attacking(SiegeCart rig){
        for(var g:guns)if(g.rig==rig)return g.outside;
        return rig==wall.cart;
    }
    boolean operator(Soldier s){
        for(var g:guns)if(g.crew==s||g.relief.runner==s||g.wind.occupied(s))return true;
        return false;
    }
    boolean crewing(Soldier s){
        if(s==thrower)return true;
        for(var g:guns)if(g.crew==s&&g.working||g.relief.runner==s||g.wind.occupied(s))return true;
        return false;
    }
    boolean throwing(Soldier s){return s==thrower;}
    private boolean within(Vec3 pos,double range){
        return hero.distanceToSqr(pos)<range*range&&Math.abs(hero.getY()-pos.y)<2.15&&
                missiles.clear(hero.getEyePosition(),pos.add(0,1.32,0));
    }
    private Gun near(){
        for(var g:guns)if(g.own()&&g.intact()&&within(g.rig.position(),4.55))return g;
        return null;
    }
    private SiegeCart sabotage(){
        if(wall.defending&&wall.cart!=null&&within(wall.cart.position(),3.7))return wall.cart;
        for(var g:guns)if(!g.own()&&g.intact()&&within(g.rig.position(),3.2))return g.rig;
        return null;
    }
    void note(String words){hero.displayClientMessage(Component.literal(words),true);}
    private String label(SiegeProjectiles.Aim shot,boolean pot){
        if(shot==null)return "准星超出射程";
        if(shot.blocked())return "己方遮挡";
        var at=shot.contact();
        String what=at.water()?"水面":at.actor()!=null?"敌兵":at.rig()!=null?at.rig()==wall.cart?"撞车":"投石车":
                wall.atDoor(at.block())?"北门":wall.ladders.contains(at.block())?"云梯":
                wall.redoubt.contains(at.block())?"拒马":stonework(at.block())?"城墙":"地面";
        boolean nearby=pot&&!at.water()&&missiles.oil.nearAllies(at.outside());
        return "距"+what+" "+shot.distance()+" 格"+(nearby?"，友军在旁":"");
    }
    private boolean stonework(BlockPos p){
        var state=level.getBlockState(p);
        return state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)&&state.isCollisionShapeFullBlock(level,p)&&
                Math.abs(p.getX()-wall.x)<55&&Math.abs(p.getZ()-wall.z)<=7&&
                p.getY()>wall.ground.atlas.column(p.getX(),p.getZ()).floor()&&p.getY()<=wall.y+25;
    }
    private boolean ready(Magazine load){
        if(load.left()==0){note("弹药耗尽");return false;}
        if(load.remaining(wall.age)>0){note("还需准备 "+((load.remaining(wall.age)+19)/20)+" 秒");return false;}
        if(hero.isPassenger()||hero.isUsingItem()){note("下马并腾出双手");return false;}
        return true;
    }
    private void shoot(Gun gun){
        if(gun!=null&&wall.fires.stalled(gun.rig)){note("投石车起火");return;}
        Magazine load=gun==null?pots:gun.ammo;
        if(!ready(load))return;
        SiegeCart launcher=gun==null?null:gun.rig;
        var hit=missiles.aimed(launcher);
        if(hit==null||hit.blocked()){note(label(hit,gun==null));return;}
        if(!missiles.launch(hit,hero,launcher))return;
        load.use(wall.age);hero.swing(InteractionHand.MAIN_HAND,true);
        if(gun==null){
            thrown++;
            if(load.left()==0)wall.voices.pots();
        }
        else{
            if(signals.directed(gun))signals.clear();
            launched++;gun.fired();
        }
        note((gun==null?"投火罐":"投石")+"，"+label(hit,gun==null)+"，剩 "+load.left()+(gun==null?" 只":" 枚"));
    }
    boolean throwPot(){
        if(pots.left()==0)return false;
        shoot(null);return true;
    }
    boolean press(){
        Gun gun=near();
        if(gun!=null){if(!gun.wind.press())shoot(gun);return true;}
        SiegeCart target=sabotage();
        if(target==null)return false;
        if(wall.age>=nextBlow){
            nextBlow=wall.age+19;
            hero.swing(InteractionHand.MAIN_HAND,true);
            int amount=hero.getMainHandItem().getItem() instanceof AxeItem?32:16;
            level.playSound(null,target.blockPosition(),SoundEvents.WOOD_BREAK,SoundSource.BLOCKS,1.2f,.72f);
            if(target==wall.cart)wall.strikeRam(amount);
            else for(Gun g:guns)if(g.rig==target)g.hurt(amount);
        }
        return true;
    }
    private void preview(){
        if(wall.gallery.handsFull()){aimingPot=false;point="";return;}
        aimingPot=hero.isShiftKeyDown()&&pots.left()>0;
        var gun=aimingPot?null:near();
        if(!aimingPot&&(gun==null||gun.ammo.left()==0||wall.fires.stalled(gun.rig))){point="";return;}
        var prediction=missiles.aimed(gun==null?null:gun.rig);
        point=label(prediction,aimingPot);
        missiles.trace(prediction);
        if(gun!=null&&!gun.pulling()&&prediction!=null&&gun.ammo.remaining(wall.age)<=SiegeBallistics.recovery(false)-SiegeBallistics.RESET){
            var a=prediction.arc();
            gun.rig.setYRot((float)Math.toDegrees(Math.atan2(-a.vx(),a.vz())));
        }
    }
    int gauge(){
        var gun=aimingPot?null:near();
        if(!aimingPot&&(gun==null||gun.ammo.left()==0))return -1;
        if(gun!=null&&gun.wind.percent()>=0)return gun.wind.percent();
        var mag=aimingPot?pots:gun.ammo;
        return 100-100*mag.remaining(wall.age)/cn.blockcrown.sim.SiegeBallistics.recovery(aimingPot);
    }
    String status(){
        boolean pot=hero.isShiftKeyDown()&&pots.left()>0;
        Gun gun=pot?null:near();
        if(!pot){
            if(gun!=null){
                String help=gun.wind.status();
                if(help!=null)return help;
            }
            String order=signals.status();
            if(order!=null)return gun!=null&&signals.directed(gun)&&gun.ammo.remaining(wall.age)==0&&
                    !wall.fires.stalled(gun.rig)?order+"。R 接管":order;
        }
        if(pot||gun!=null){
            Magazine load=pot?pots:gun.ammo;
            String name=pot?"火罐":"投石";
            if(load.left()==0)return "投石车已耗尽石弹";
            String stock="余 "+load.left()+(pot?" 只":" 枚");
            if(load.remaining(wall.age)>0)return name+"还需 "+((load.remaining(wall.age)+19)/20)+" 秒，"+stock+
                    (pot?"":"，耐久 "+gun.hp+"/"+HULL);
            return "R "+name+"，"+stock+"。"+(aimingPot==pot?point:"瞄准");
        }
        var target=sabotage();
        if(target!=null)return target==wall.cart?"R 拆毁撞车，耐久 "+wall.ramHull+"/"+Siege.RAM_HULL:"R 拆毁投石车";
        return null;
    }
    String reminder(){
        if(wall.opened)return null;
        for(var g:guns)if(g.own()&&g.relief.runner!=null)return "投石手补位，还差 "+
                (int)Math.ceil(g.relief.runner.distanceTo(g.rig))+" 格";
        int beat=wall.age%220;
        if(beat<48){
            for(Gun g:guns)if(g.own()&&g.intact()&&g.ammo.left()>0){
                String dir=g.outside?g.rig.getX()>wall.x?"东侧":"西侧":g.rig.getX()>wall.x?"沿城墙向东":"沿城墙向西";
                return dir+"投石车，靠近后 R 发射";
            }
        }
        if(beat>=48&&beat<90&&pots.left()>0)
            return "蹲下瞄准，R 投火罐，余 "+pots.left()+" 只";
        if(beat>=126&&beat<180)for(var g:guns)if(g.own()&&g.intact()&&g.ammo.left()>0&&
                g.attended()&&wall.free(g.crew)&&wall.battle.commands(g.crew))
            return wall.defending?"J 指向敌车或云梯，投石一发":"J 指向门或敌车，投石一发";
        return null;
    }
    private boolean opposing(TouchPredicate test,boolean outside,SiegeProjectiles.Aim aim){
        if(aim==null||aim.blocked()||aim.contact().water())return false;
        var contact=aim.contact();
        if(contact.actor()!=null||contact.rig()!=null)return true;
        if(contact.block()==null)return false;
        if(outside&&(wall.atDoor(contact.block())||wall.redoubt.contains(contact.block())))return true;
        if(!outside&&wall.ladders.contains(contact.block()))return true;
        return test!=null&&test.near(contact.at());
    }
    private interface TouchPredicate {boolean near(Vec3 hit);}
    private SiegeProjectiles.Aim at(Soldier owner,SiegeCart gun,Vec3 target){
        var shot=missiles.aim(owner,gun,target);
        return opposing(null,outside(owner),shot)?shot:null;
    }
    private SiegeProjectiles.Aim firingSolution(Gun gun){
        boolean attack=gun.outside;
        Soldier owner=gun.crew;
        // A live counter-battery threat may be worth a stone. A ram
        // already at the threshold, or one last shot at the door, isn't.
        double gap=wall.cart==null?-1:wall.z-wall.cartZ();
        Gun answered=null;
        for(Gun rival:guns)if(rival.outside!=attack&&rival.intact()&&
                BatteryOrder.answer(attack,wall.hits(),gap,rival.pulling(),wall.age-rival.lastShot)){
            answered=rival;
            var shot=at(owner,gun.rig,rival.rig.position().add(0,1.12,0));
            if(shot!=null&&shot.contact().rig()==rival.rig)return shot;
        }
        if(!attack&&wall.cart!=null){
            var shot=at(owner,gun.rig,wall.cart.position().add(0,1.3,1.1));
            if(shot!=null)return shot;
        }
        if(attack){
            var shot=at(owner,gun.rig,new Vec3(wall.x+.5,wall.y+1.35,wall.z+.23));
            if(shot!=null)return shot;
        }
        for(Gun rival:guns)if(rival!=answered&&rival.outside!=attack&&rival.intact()){
            var shot=at(owner,gun.rig,rival.rig.position().add(0,1.12,0));
            if(shot!=null)return shot;
        }
        if(!attack){
            Vec3 ladder=wall.ladders.exposed();
            if(ladder!=null){
                var shot=at(owner,gun.rig,ladder);
                if(shot!=null)return shot;
            }
        }
        LivingEntity mark=nearestEnemy(owner,55);
        if(mark==null)return null;
        Vec3 point=mark.getBoundingBox().getCenter().add(mark.getDeltaMovement().multiply(11,0,11));
        var shot=missiles.aim(owner,gun.rig,point);
        return opposing(p->point.distanceToSqr(p)<3.25,attack,shot)?shot:null;
    }
    private LivingEntity nearestEnemy(Soldier owner,int reach){
        LivingEntity mark=null;
        double d=reach*reach;
        for(int i=-1;i<men.size();i++){
            LivingEntity e=i<0?hero:men.get(i);
            if(!e.isAlive()||outside(e)==outside(owner))continue;
            double t=owner.distanceToSqr(e);
            if(t<d&&t>4&&owner.hasLineOfSight(e)){mark=e;d=t;}
        }
        return mark;
    }
    private SiegeProjectiles.Aim throwAt(Soldier unit){
        boolean outside=outside(unit);
        if(!outside&&wall.cart!=null){
            var hit=at(unit,null,wall.cart.position().add(0,1.8,.6));
            if(hit!=null)return hit;
        }
        if(!outside){
            Vec3 post=wall.ladders.exposed();
            if(post!=null){
                var hit=at(unit,null,post);
                if(hit!=null)return hit;
            }
        }
        for(var gun:guns)if(gun.intact()&&gun.outside!=outside){
            var hit=at(unit,null,gun.rig.position().add(0,1.3,0));
            if(hit!=null)return hit;
        }
        if(pursued==null||!pursued.isAlive()||outside(pursued)==outside)pursued=nearestEnemy(unit,26);
        if(pursued!=null){
            var hit=at(unit,null,pursued.getBoundingBox().getCenter());
            if(hit!=null)return hit;
        }
        if(outside&&!wall.opened)return at(unit,null,new Vec3(wall.x+.5,wall.y+1.3,wall.z+.1));
        return null;
    }
    private void prepare(Soldier s,int motion){
        wall.battle.disengage(s);
        if(s.isUsingItem())s.stopUsingItem();
        s.getNavigation().stop();
        s.motion(motion);
    }
    private void face(Soldier s,Vec3 point){
        float yaw=(float)Math.toDegrees(Math.atan2(s.getX()-point.x,point.z-s.getZ()));
        s.setYRot(yaw);s.setYBodyRot(yaw);s.setYHeadRot(yaw);
        s.getLookControl().setLookAt(point.x,point.y,point.z,42,38);
    }
    private void lower(){
        if(thrower!=null&&thrower.gesture()==Motion.HURL)thrower.motion(Motion.CALM);
        thrower=null;cast=null;pursued=null;
    }
    private void counterthrow(){
        if(thrower!=null){
            Soldier unit=thrower;
            if(!wall.free(unit)||unit.hurtTime>0||unit.gesture()!=Motion.HURL||wall.contested(unit,men,3)){
                lower();seek=wall.age+19;return;
            }
            face(unit,cast);
            if(wall.age<windup)return;
            // The thrower has already committed his shoulder to this line.
            // A new obstruction or a dodging target can waste the opening.
            var target=missiles.aim(unit,null,cast);
            if(opposing(p->cast.distanceToSqr(p)<2.25,outside(unit),target)&&missiles.launch(target,unit,null)){
                enemyPots.use(wall.age);enemyThrows++;
                unit.nextStrike=Math.max(unit.nextStrike,wall.age+5);
                thrower=null;cast=null;pursued=null;
            }else lower();
            seek=wall.age+38;return;
        }
        if(wall.age<seek||enemyPots.left()==0||enemyPots.remaining(wall.age)>0)return;
        seek=wall.age+18;
        int tried=0;
        for(int i=0;i<men.size()&&tried<3;i++){
            if(throwIndex>=men.size())throwIndex=0;
            Soldier s=men.get(throwIndex++);
            if(s.friendly()||!wall.free(s)||s.captain()||s.hurtTime>0||operator(s)||wall.fires.working(s)||
                    wall.gallery.working(s)||wall.axes.working(s)||wall.redoubt.guide(s)||wall.detail.postern.chosen(s)||s.inside&&!wall.opened||
                    s.impactAt>=0||wall.ladders.carrier(s)||wall.contested(s,men,3))continue;
            tried++;pursued=null;
            var target=throwAt(s);
            if(target==null)continue;
            thrower=s;windup=wall.age+SiegeBallistics.THROW;
            var a=target.arc();
            cast=new Vec3(a.x(a.ticks()),a.y(a.ticks()),a.z(a.ticks()));
            prepare(s,Motion.HURL);face(s,cast);
            level.playSound(null,s.blockPosition(),SoundEvents.FLINTANDSTEEL_USE,SoundSource.HOSTILE,.77f,.83f);
            break;
        }
    }
    void tick(){
        missiles.tick();
        signals.tick();
        if(wall.age%5==1)preview();
        for(Gun g:guns)g.tick();
        counterthrow();
    }

    void land(SiegeProjectiles.Touch touch,boolean outside,boolean pot,boolean manual,int count){
        impacts++;
        Vec3 p=touch.outside();
        String feedback="";
        if(!outside&&wall.cart!=null&&(touch.rig()==wall.cart||
                SiegeProjectiles.near(wall.cart,p,1.2)&&missiles.clear(p,wall.cart.position().add(0,1.36,0)))){
            wall.strikeRam(pot?39:55);
            if(pot&&wall.cart!=null)wall.fires.light(wall.cart,null);
            feedback=wall.cart==null?"撞车已毁":"撞车耐久 "+wall.ramHull+"/"+Siege.RAM_HULL;
        }
        for(Gun g:guns)if(g.outside!=outside&&g.intact()&&(touch.rig()==g.rig||
                SiegeProjectiles.near(g.rig,p,1.05)&&missiles.clear(p,g.rig.position().add(0,1,0)))){
            g.hurt(pot?42:49);
            if(pot&&g.intact())wall.fires.light(g.rig,g);
            feedback=g.intact()?"投石车耐久 "+g.hp+"/"+HULL:"投石车已毁";
        }
        BlockPos block=touch.block();
        if(outside&&wall.redoubt.contains(block)){
            wall.redoubt.hit(pot?26:52);
            feedback=wall.redoubt.bar.up()?"拒马耐久 "+wall.redoubt.bar.health()+"/52":"拒马已毁";
        }
        if(block!=null&&!wall.opened){
            if(outside&&wall.atDoor(block)){
                gateHits++;wall.damage(pot?9:47);
                if(!wall.opened)feedback="北门耐久 "+wall.hits()+"/"+wall.max;
            }else if(!outside&&wall.ladders.hit(block))feedback="云梯已倒";
            else if(outside&&!pot&&stonework(block)){wall.masonry();feedback="城防受损";}
        }
        if(manual&&(!wall.opened||!feedback.isEmpty()||count>0)){
            String message=feedback+(count>0?(feedback.isEmpty()?"":"，")+"命中 "+count+" 人":"");
            note(message.isEmpty()?"未击中目标":message);
        }
    }
    void clear(){
        missiles.clear();
        signals.clear();
        for(var g:guns){g.relief.clear();g.rest();g.rig.discard();g.sign.clear();}
        lower();
        for(Soldier s:men)if(s.gesture()==Motion.HURL)s.motion(Motion.CALM);
    }

    final class Gun {
        final SiegeCart rig;
        final GunRelief relief;
        final GunWindlass wind;
        final FieldMarks sign=new FieldMarks(level);
        final Magazine ammo;
        final boolean outside;
        Soldier crew;
        boolean working;
        int hp=HULL,seek;
        private SiegeProjectiles.Aim laid;
        private int trigger,winding,lastShot=-1000;
        Gun(SiegeCart rig,boolean outside,int stones){
            this.rig=rig;this.outside=outside;ammo=new Magazine(false,stones);rig.stones(stones);
            relief=new GunRelief(wall,this);
            wind=new GunWindlass(wall,this);
            if(own())sign.guide(rig.position().add(0,3.28,0),"投石车",1);
            int best=Integer.MAX_VALUE,possible=0;
            for(Soldier s:men)if(wall.attacking(s)==outside&&!s.captain()&&s.isAlive()){
                if(!outside&&!s.watchman&&!s.parapet)continue;
                possible++;
                int score=(s.parapet?110:0)+(s.role==2?32:0)+(int)Math.abs(s.getX()-rig.getX());
                if(score<best){crew=s;best=score;}
            }
            if(possible<5){crew=null;return;}
            // Only initial formation assigns an operator by repositioning.
            // Any later replacement must physically reach the crank.
            int sx=rig.getBlockX()+2,sz=rig.getBlockZ();
            Vec3 at=outside?wall.ground.nearest(sx,sz,2,false):new Vec3(sx+.5,rig.getY(),sz+.5);
            if(!outside){
                var floor=BlockPos.containing(at.add(0,-1,0));
                if(!level.getBlockState(floor).isCollisionShapeFullBlock(level,floor))at=null;
                else if(!level.getBlockState(floor.above()).isAir())at=at.add(0,1,0);
            }
            if(at==null||!beside(at)||
                    level.getBlockCollisions(null,new AABB(at.x-.31,at.y,at.z-.31,at.x+.31,at.y+1.86,at.z+.31)).iterator().hasNext()){
                crew=null;return;
            }
            wall.battle.reposition(crew,at,outside?0:180);
            crew.parapet=!outside;crew.inside=false;
            // Fire the first enemy stone while its ram is still clear of
            // the gate throat. Later shots must still clear moving troops.
            seek=wall.battle.readyAt(crew)+(own()?198:outside?14:72);
            if(!outside)placeLookout();
        }
        /** If the gun is on a different terrace, put the same flank archer
         * within walking distance at deployment. Never move an extra man or
         * reposition anyone once combat has started. */
        private void placeLookout(){
            if(wall.age!=0)return;
            int side=Integer.compare(rig.getBlockX(),wall.x),ground=0,gates=0,other=0;
            Soldier wing=null;
            for(var s:men){
                if(s==crew||wall.attacking(s)||!s.isAlive()||s.isNoAi())continue;
                if(!s.parapet){
                    if(s.inside&&s.role!=2)ground++;
                    continue;
                }
                if(s.role!=2)continue;
                int span=(s.getBlockX()-wall.x)*side;
                if(Math.abs(span)<5)gates++;
                else if(span<0)other++;
                else if(!s.auxiliary&&!s.captain()&&wall.free(s)&&
                        (!s.friendly()||wall.battle.commands(s)))wing=s;
            }
            if(wing==null||BatteryOrder.candidate(false,true,2,false,
                    wing.distanceToSqr(rig),wing.getY()-rig.getY()))return;
            int dx=SiegeLayout.wingPost(wall.x,rig.getBlockX(),ground,gates,other,this::post);
            if(dx!=0)wall.battle.reposition(wing,wall.route.deck(rig.getBlockX()+dx,rig.getBlockZ()),180);
        }
        private boolean post(int dx){
            // Inspect the complete walk to the crank, not just its end.
            int sign=Integer.signum(dx);
            Vec3 last=rig.position();
            for(int i=2;i<=Math.abs(dx);i++){
                var p=wall.route.deck(rig.getBlockX()+sign*i,rig.getBlockZ());
                if(p==null||Math.abs(p.y-last.y)>1||Math.abs(p.y-rig.getY())>1)return false;
                last=p;
            }
            if(hero.distanceToSqr(last)<2)return false;
            for(var s:men)if(s.distanceToSqr(last)<2)return false;
            return missiles.clear(last.add(0,1.5,0),rig.position().add(0,1.15,0));
        }
        private boolean beside(Vec3 at){
            return SiegeBallistics.inReach(at.x-rig.getX(),at.y-rig.getY(),at.z-rig.getZ());
        }
        boolean attended(){
            return crew!=null&&crew.isAlive()&&!crew.isNoAi()&&!crew.isPassenger()&&
                    crew.level()==level&&beside(crew.position());
        }
        boolean own(){return outside!=wall.defending;}
        boolean intact(){return hp>0&&rig.isAlive();}
        void hurt(int amount){
            hp=Math.max(0,hp-amount);
            if(hp>0)return;
            level.playSound(null,rig.blockPosition(),SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,SoundSource.BLOCKS,1.7f,.7f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DARK_OAK_PLANKS.defaultBlockState()),
                    rig.getX(),rig.getY()+1,rig.getZ(),76,.96,.62,.87,.14);
            destroyed++;working=false;relief.clear();rest();crew=null;sign.clear();rig.discard();
            if(own()){
                note("己方投石车已毁");
                wall.voices.broken();
            }
        }
        private void rest(){
            wind.clear();
            if(laid!=null)seek=Math.max(seek,wall.age+31);
            laid=null;winding=0;
            if(rig.tender()!=0)rig.tender(null);
            if(crew!=null&&(crew.gesture()==Motion.LANYARD||crew.gesture()==Motion.WINDLASS))
                crew.motion(Motion.CALM);
        }
        boolean pulling(){return laid!=null;}
        void cancelOrder(){
            if(laid!=null)rest();
            seek=Math.max(seek,wall.age+80);
        }
        private void takeCord(int motion){
            prepare(crew,motion);face(crew,rig.position().add(0,1,0));
            rig.tender(crew);
        }
        private void fired(){
            lastShot=wall.age;
            rig.stones(ammo.left());laid=null;
            if(own()&&ammo.left()==0)wall.voices.stones();
            seek=wall.age+Windlass.AUTO;
            if(crew==null||ammo.left()==0||!wall.free(crew)||crew.hurtTime>0||
                    !beside(crew.position())||wall.contested(crew,men,4.2)){rest();return;}
            winding=wall.age+SiegeBallistics.RESET;
            takeCord(Motion.WINDLASS);
            wind.arm();
        }
        private void pull(){
            if(laid==null){
                if(wall.age<seek-SiegeBallistics.PULL)return;
                laid=signals.directed(this)?signals.solution():firingSolution(this);
                if(laid==null){seek=wall.age+25+SiegeBallistics.PULL;return;}
                trigger=wall.age+SiegeBallistics.PULL;
                var a=laid.arc();
                rig.setYRot((float)Math.toDegrees(Math.atan2(-a.vx(),a.vz())));
                takeCord(Motion.LANYARD);
                level.playSound(null,rig.blockPosition(),SoundEvents.CROSSBOW_LOADING_START,
                        SoundSource.BLOCKS,1.13f,.55f);
                return;
            }
            if(crew.gesture()!=Motion.LANYARD){rest();return;}
            if(wall.age<trigger)return;
            var shot=missiles.sweep(crew,rig,laid.arc());
            boolean directed=signals.directed(this);
            boolean safe=directed?signals.matches(shot):opposing(p->laid.contact().at().distanceToSqr(p)<3.25,outside,shot);
            if(safe&&missiles.launch(shot,crew,rig)){
                ammo.use(wall.age);volleys++;fired();
                if(directed)signals.dispatched();
            }else rest();
        }
        void tick(){
            working=false;
            if(!intact()){relief.clear();if(rig.tender()!=0)rest();return;}
            if(ammo.left()==0||wall.opened){relief.clear();rest();crew=null;sign.clear();return;}
            // The same pot can kill the gunner and ignite his engine.
            // Remove the casualty before deciding who can reach the sand.
            if(crew!=null&&!attended()){
                var lost=crew;
                rest();crew=null;
                if(lost.isDeadOrDying()||wall.free(lost)&&lost.hurtTime>0)relief.casualty();
                return;
            }
            if(wall.fires.stalled(rig)){
                rest();
                if(crew==null){
                    if(wall.fires.needsRelief(rig))relief.tick();else relief.interrupt();
                }else if(wall.free(crew)&&crew.distanceToSqr(rig)<18&&!wall.contested(crew,men,4.2)){
                    working=true;
                    wall.battle.disengage(crew);crew.getNavigation().stop();
                }
                return;
            }
            if(hp<50&&wall.age%9==0)level.sendParticles(ParticleTypes.SMOKE,rig.getX(),rig.getY()+1.4,rig.getZ(),3,.21,.22,.34,.019);
            if(crew==null){relief.tick();return;}
            // A hold stops the mechanism immediately but does not dismiss a
            // surviving operator at the crank. Following the order away from
            // the emplacement really does leave it unmanned.
            if(!wall.free(crew)){rest();return;}
            if(crew.hurtTime>0||wall.contested(crew,men,4.2)){rest();return;}
            working=true;
            wall.battle.disengage(crew);crew.getNavigation().stop();
            if(winding>0){
                if(wall.age>=winding||crew.gesture()!=Motion.WINDLASS)rest();
                else{face(crew,rig.position().add(0,1,0));wind.tick();return;}
            }
            if(ammo.remaining(wall.age)>0||own()&&hero.distanceToSqr(rig)<81&&!signals.directed(this)){rest();return;}
            pull();
        }
    }
}

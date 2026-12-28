package cn.blockcrown;

import cn.blockcrown.sim.Hoarding;
import cn.blockcrown.sim.Motion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Three catches in the timber hoarding. A stone drops through the actual
 * gap between the beams. Pulls can be interrupted; a released stone keeps
 * falling if the gate opens or the operator is hit. No permanent block edits. */
final class SiegeGallery {
    private static final DustParticleOptions GOLD=new DustParticleOptions(new Vector3f(1,.77f,.23f),1.2f);
    private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(1,.23f,.10f),1.36f);
    private static final String[] NAME={"西孔","中孔","东孔"};
    private final Siege wall;
    private final FieldMarks plates;
    private final int deck;
    private final double axis;
    final Hoarding.Rack rack=new Hoarding.Rack();
    final StoneScatter scatter;
    private int sockets,seek=45,lane,flight;
    private boolean warned;
    private double lastGap,pace;
    private LivingEntity operator;
    private Vec3 chute;
    private SiegeCart stone;
    private DamageSource source;
    int impacts,hits,stopped,saved,ramHits,releases;
    SiegeGallery(Siege wall){
        this.wall=wall;plates=new FieldMarks(wall.level);scatter=new StoneScatter(wall);
        deck=wall.y+Citadel.WALK;axis=wall.x+.5;
    }
    private void tell(String words){wall.hero.displayClientMessage(Component.literal(words),true);}
    private void sound(Vec3 p,net.minecraft.sounds.SoundEvent event,float pitch){
        wall.level.playSound(null,BlockPos.containing(p),event,SoundSource.BLOCKS,1.65f,pitch);
    }
    private int lane(LivingEntity actor){return Hoarding.lane(actor.getX()-axis);}
    private double slot(int side){return axis+Hoarding.offset(side);}
    private boolean open(int side){return (sockets&1<<(side+1))!=0;}
    private boolean deck(int side,int row){
        var p=new BlockPos(wall.x+Hoarding.offset(side),deck-1,wall.z-row);
        if(!wall.level.hasChunkAt(p))return false;
        var state=wall.level.getBlockState(p);
        return (state.is(Blocks.SPRUCE_PLANKS)||state.is(Blocks.STRIPPED_DARK_OAK_LOG))&&
            wall.level.getBlockState(p.above()).isAir()&&wall.level.getBlockState(p.below()).isAir();
    }
    void deploy(){
        for(int d=-1;d<=1;d++){
            if(!deck(d,6)||!deck(d,8))continue;
            sockets|=1<<(d+1);
            var top=new Vec3(slot(d),deck+.012,wall.z-6.47);
            plates.block(top,Blocks.SPRUCE_TRAPDOOR,1.32,.50,1.77);
            plates.block(top.add(0,.094,.42),Blocks.ANVIL,.76,.17,.21);
            // Underside mouths stop just short of the load-bearing oak trusses.
            for(int row:new int[]{6,8})plates.block(new Vec3(slot(d),deck-1.08,wall.z-row+.5),
                Blocks.IRON_TRAPDOOR,1.06,.43,1);
        }
    }
    private boolean aboard(LivingEntity who){
        return who.isAlive()&&!who.isPassenger()&&who.level()==wall.level&&
            Math.abs(who.getX()-axis)<=2.93&&Math.abs(who.getY()-deck)<1.2&&
            who.getZ()>=wall.z-8.35&&who.getZ()<=wall.z-4.03;
    }
    private Vec3 mouth(int d,double row){return new Vec3(slot(d),wall.y+Hoarding.MOUTH,wall.z-row);}
    private Vec3 aimed(int d){
        return mouth(d,wall.cart==null?Hoarding.row(wall.z-wall.hero.getZ()):
            d==0?Hoarding.ramRow(wall.z-wall.cartZ(),pace):Hoarding.row(wall.z-wall.cartZ()));
    }
    private boolean incoming(SiegeProjectiles.Touch hit){
        return wall.cart!=null&&hit.actor()==null&&Math.abs(hit.at().x-axis)<.5&&
            Hoarding.entering(wall.z-wall.cartZ(),pace);
    }
    private boolean valid(Vec3 point){
        var pos=BlockPos.containing(point);
        return wall.level.hasChunkAt(pos)&&wall.level.getBlockState(pos).isAir()&&
            wall.level.getBlockState(pos.above()).isCollisionShapeFullBlock(wall.level,pos.above());
    }
    private SiegeProjectiles.Touch contact(LivingEntity who,Vec3 point){
        if(!valid(point))return null;
        return wall.artillery.missiles.falling(who,point,new Vec3(point.x,wall.y-4.5,point.z));
    }
    private boolean obstructed(SiegeProjectiles.Touch hit){
        return hit==null||hit.water()||hit.actor()!=null&&!wall.artillery.outside(hit.actor())||
            hit.rig()!=null&&hit.rig()!=wall.cart||hit.block()!=null&&hit.at().y>wall.y+2.5;
    }
    private int exposed(Vec3 p){
        int n=0;
        for(int i=-1;i<wall.artillery.men.size();i++){
            LivingEntity e=i<0?wall.hero:wall.artillery.men.get(i);
            if(!e.isAlive()||!wall.artillery.outside(e)||e.distanceToSqr(p)>12)continue;
            var mid=e.getBoundingBox().getCenter();
            if(Hoarding.damage(mid.subtract(p).horizontalDistanceSqr(),mid.y-p.y,false)>0&&
                wall.artillery.missiles.clear(p,mid))n++;
        }
        return n;
    }
    private String target(SiegeProjectiles.Touch hit){
        if(obstructed(hit))return hit!=null&&hit.actor()!=null?"己方挡住":"孔下有阻挡";
        if(hit.rig()!=null)return "撞车";
        if(incoming(hit))return "预判撞车";
        int count=exposed(hit.outside());
        return count>0?"敌军 "+count+" 人":"空地";
    }
    private boolean validCrew(Soldier s){
        return !s.friendly()&&!s.captain()&&wall.free(s)&&s.parapet&&s.hurtTime==0&&s.impactAt<0&&
            aboard(s)&&!wall.artillery.operator(s)&&!wall.artillery.crewing(s)&&!wall.fires.working(s)&&
            !wall.ladders.carrier(s)&&!wall.contested(s,wall.artillery.men,3.1);
    }
    private boolean beside(LivingEntity who,int side){
        if(!aboard(who))return false;
        if(who==wall.hero)return lane(who)==side;
        return Math.abs(who.getX()-slot(side))<2.23&&who.getZ()<=wall.z-5;
    }
    private void begin(LivingEntity who,int side,Vec3 point){
        if(!rack.begin(wall.age))return;
        // The same real stone telegraphs its landing and then falls. No
        // marker entities and no ammunition spent before the cord is free.
        var ready=BlockCrown.RAM.get().create(wall.level);
        if(ready==null){rack.cancel(wall.age);return;}
        ready.cargo(SiegeCart.BOULDER);ready.dropFloor(wall.y);
        ready.moveTo(point.x,point.y,point.z,0,0);
        if(!wall.level.addFreshEntity(ready)){rack.cancel(wall.age);return;}
        stone=ready;
        operator=who;lane=side;chute=point;
        scatter.warn(point);
        if(who instanceof Soldier s){
            wall.battle.disengage(s);
            if(s.archery!=null)s.archery.cancel(s);
            if(s.isUsingItem())s.stopUsingItem();
            s.getNavigation().stop();s.motion(Motion.LANYARD);
        }else who.swing(InteractionHand.MAIN_HAND,true);
        sound(point,SoundEvents.CHAIN_PLACE,.78f);
    }
    private boolean approaching(LivingEntity who){
        return who.isAlive()&&who.getZ()>wall.z-12&&who.getZ()<wall.z-2&&
            Math.abs(who.getX()-axis)<5.5&&Math.abs(who.getY()-wall.y)<4.6;
    }
    private void automatic(){
        seek=wall.age+10;
        double gap=wall.cart==null?-1:wall.z-wall.cartZ();
        boolean ram=gap>=0&&gap<=12;
        if(!ram){
            gap=approaching(wall.hero)?wall.z-wall.hero.getZ():-1;
            if(gap<0)for(var man:wall.artillery.men)if(man.friendly()&&approaching(man)){gap=wall.z-man.getZ();break;}
            if(gap<0)return;
        }
        // A count of remote defenders is not a crew. Only the men who still
        // hold this gallery can reach a catch, and never through a tower.
        Soldier west=null,east=null;
        for(Soldier s:wall.artillery.men){
            if(!s.parapet||!validCrew(s))continue;
            if(s.getX()<axis)west=s;else east=s;
            if(west!=null&&east!=null)break;
        }
        if(west==null&&east==null)return;
        int best=0,chosen=0;
        Vec3 point=null;
        Soldier man=null;
        for(int n=0;n<=2;n++){
            int d=n==0?0:n==1?-1:1;
            if(!open(d))continue;
            var s=d<0?west:east;
            if(s==null&&d==0)s=west;
            if(s==null||!beside(s,d))continue;
            var p=mouth(d,ram&&d==0?Hoarding.ramRow(gap,pace):Hoarding.row(gap));
            var hit=contact(s,p);
            if(obstructed(hit))continue;
            int score=hit.rig()!=null||incoming(hit)?12:exposed(hit.outside())*2;
            if(score<=best)continue;
            point=p;man=s;chosen=d;best=score;
            if(best>=12)break;
        }
        if(man!=null)begin(man,chosen,point);
    }
    boolean danger(){
        if(wall.defending||chute==null)return false;
        double x=wall.hero.getX()-chute.x,z=wall.hero.getZ()-chute.z;
        return x*x+z*z<23&&Math.abs(wall.hero.getY()-wall.y)<4;
    }
    boolean warningChanged(){
        boolean here=danger();
        if(here==warned)return false;
        warned=here;return true;
    }
    boolean deferCall(){
        // An opening supply announcement in system chat persists for 10 s.
        // If already under an armed gallery, let the first check happen.
        return danger()||(!wall.defending&&chute!=null&&wall.hero.distanceToSqr(chute.x,wall.y,chute.z)<144)||
            (!wall.defending&&sockets!=0&&releases==0&&stopped==0&&
            wall.age<=100&&approaching(wall.hero));
    }
    boolean working(Soldier s){return operator==s&&rack.pulling();}
    boolean handsFull(){return operator==wall.hero&&rack.pulling();}
    boolean available(){return sockets!=0;}
    boolean dropping(DamageSource damage){return damage!=null&&damage==source;}
    private void freeHands(){
        if(operator instanceof Soldier s&&s.gesture()==Motion.LANYARD)s.motion(Motion.CALM);
    }
    private void stop(){
        if(!rack.cancel(wall.age))return;
        if(operator==wall.hero)tell("落石中止，石料未耗");
        freeHands();stopped++;finish();
    }
    private void release(){
        var hit=contact(operator,chute);
        if(obstructed(hit)){stop();return;}
        if(stone==null||!stone.isAlive()||!rack.fire(wall.age)){stop();return;}
        freeHands();
        flight=0;releases++;
        sound(chute,SoundEvents.STONE_HIT,.61f);
    }
    private void finish(){
        scatter.clear();
        if(stone!=null)stone.discard();
        stone=null;operator=null;chute=null;
    }
    private void land(SiegeProjectiles.Touch hit){
        var p=hit.outside();
        if(obstructed(hit)){
            saved++;
            if(operator==wall.hero)tell("落石遇阻，未伤及己方");
            return;
        }
        sound(p,SoundEvents.STONE_BREAK,.61f);
        wall.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.COBBLESTONE.defaultBlockState()),
            p.x,p.y,p.z,37,.53,.3,.55,.11);
        source=operator.damageSources().thrown(stone,operator);
        int count=0;
        boolean killed=false;
        try{
            for(int i=-1;i<wall.artillery.men.size();i++){
                LivingEntity e=i<0?wall.hero:wall.artillery.men.get(i);
                if(!e.isAlive()||!wall.artillery.outside(e)||e.distanceToSqr(p)>18)continue;
                var mid=e.getBoundingBox().getCenter();
                float damage=Hoarding.damage(mid.subtract(p).horizontalDistanceSqr(),mid.y-p.y,e==hit.actor());
                if(damage>0&&(e==hit.actor()||wall.artillery.missiles.clear(p,mid))&&e.hurt(source,damage)){
                    count++;
                    if(!e.isAlive()||e.isDeadOrDying())killed=true;
                }
            }
        }finally{source=null;}
        boolean ram=hit.rig()!=null&&hit.rig()==wall.cart;
        if(ram){wall.strikeRam(36);ramHits++;}
        impacts++;hits+=count;
        if(!ram)wall.voices.landed(scatter,chute,killed);
        if(operator==wall.hero&&(!ram||wall.cart!=null))
            tell("§6"+NAME[lane+1]+"落石命中 "+count+" 人"+(ram?"，撞车耐久 "+wall.ramHull+"/"+Siege.RAM_HULL:""));
    }
    private void fall(){
        if(!stone.isAlive()||!wall.level.hasChunkAt(stone.blockPosition())){finish();return;}
        var next=new Vec3(chute.x,wall.y+Hoarding.height(++flight),chute.z);
        var hit=wall.artillery.missiles.falling(operator,stone.position(),next);
        if(hit!=null){
            stone.setPos(hit.at());land(hit);finish();
        }else if(flight>Hoarding.FALL+3)finish();
        else{
            stone.setPos(next);
            if(flight%4==3)wall.level.sendParticles(ParticleTypes.POOF,next.x+.36,next.y+.4,next.z,1,.08,.05,.1,.006);
        }
    }
    private void mark(int d,boolean safe){
        var dust=safe?GOLD:RED;
        for(int i=0;i<3;i++)wall.level.sendParticles(wall.hero,dust,true,
            slot(d),deck+.16,wall.z-5.65-i*.83,2,.075,.04,.075,.001);
    }
    void tick(){
        if(wall.cart!=null){
            double gap=wall.z-wall.cartZ();
            pace=Math.max(0,lastGap-gap);lastGap=gap;
        }
        if(stone!=null&&!rack.pulling()){fall();return;}
        if(rack.pulling()){
            if(stone==null||!stone.isAlive()||wall.opened||operator.hurtTime>0||!beside(operator,lane)||operator.isUsingItem()||
                operator instanceof Soldier s&&(!validCrew(s)||s.gesture()!=Motion.LANYARD)){
                stop();return;
            }
            if(operator instanceof Soldier s)s.getLookControl().setLookAt(chute.x,deck-.32,chute.z-.91,50,35);
            if(wall.age>=rack.due())release();
            else if(wall.defending&&wall.age%4==0)mark(lane,true);
            return;
        }
        if(wall.opened||sockets==0||rack.left()==0||rack.wait(wall.age)>0)return;
        if(wall.defending){
            if(wall.age%8==0&&aboard(wall.hero)){
                int d=lane(wall.hero);
                mark(d,open(d)&&!obstructed(contact(wall.hero,aimed(d))));
            }
        }else if(wall.age>=seek)automatic();
    }
    void press(){
        if(wall.opened||!wall.defending)return;
        if(!aboard(wall.hero)){tell("前往北门楼木廊落石");return;}
        if(rack.left()==0){tell("落石已尽");return;}
        if(operator!=null||rack.wait(wall.age)>0)return;
        int d=lane(wall.hero);
        if(!open(d)){tell("落石孔受阻");return;}
        if(wall.hero.isUsingItem()||wall.hero.hurtTime>0){tell("先收盾，站稳后拉索");return;}
        Vec3 p=aimed(d);
        var hit=contact(wall.hero,p);
        if(obstructed(hit)){tell(target(hit)+"，石料未耗");return;}
        int wait=wall.cart==null?0:Hoarding.approach(wall.z-wall.cartZ());
        if(wait>0&&exposed(hit.outside())==0){
            tell("撞车再进 "+wait+" 格可拉索");return;
        }
        begin(wall.hero,d,p);
    }
    int progress(){
        if(!wall.defending||wall.opened||!aboard(wall.hero)||!available()||
            !handsFull()&&wall.hero.isShiftKeyDown()&&wall.artillery.pots.left()>0||
            stone==null&&rack.left()==0)return -1;
        return stone!=null?100:rack.percent(wall.age);
    }
    String status(){
        if(!wall.defending)return danger()?"当心"+NAME[lane+1]+"落石，离开红圈":null;
        if(wall.opened||!aboard(wall.hero)||!available())return null;
        if(stone!=null)return NAME[lane+1]+"落石，余 "+rack.left()+" 块";
        if(rack.pulling())return NAME[lane+1]+"拉索，请站定。进度 "+rack.percent(wall.age)+"%";
        if(rack.left()==0)return "木廊落石已尽";
        int d=lane(wall.hero);
        if(!open(d))return "木廊受阻，换到邻孔";
        if(rack.wait(wall.age)>0)return NAME[d+1]+"备石还需 "+((rack.wait(wall.age)+19)/20)+" 秒";
        var hit=contact(wall.hero,aimed(d));
        if(obstructed(hit))return NAME[d+1]+"，"+target(hit);
        int wait=wall.cart==null?0:Hoarding.approach(wall.z-wall.cartZ());
        if(wait>0&&exposed(hit.outside())==0)
            return NAME[d+1]+"，撞车再进 "+wait+" 格，横移换孔";
        return NAME[d+1]+"，"+target(hit)+"。R 落石，余 "+rack.left()+" 块";
    }
    void clear(){
        if(rack.pulling())stop();
        finish();plates.clear();
    }
}

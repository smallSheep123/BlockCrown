package cn.blockcrown;

import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Terrain;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** The night trail and the watchman's door share the same patrol senses.
 * Nothing here advances map time or edits a saved block. */
final class TrackOperation extends ChapterScene {
    private static final int LIGHT=1,AMBUSH=2,BADGE=4;
    private static final int[] STEP={14,30,46,63,79,96,112};
    final ChapterPatrol patrol;
    final WatchPost watch;
    private final TrailTickets tickets;
    private final TrailRoad road;
    private final FieldMarks prints;
    private final int roll;
    private ItemStack shield;
    Vec3 junction,hoof,herd,saddle,trace;
    private int wrong,lastPress=-20,linger;
    private boolean lit,showing,missed,warned;

    TrackOperation(Context ctx){
        super(ctx);
        patrol=new ChapterPatrol(this);
        tickets=new TrailTickets(hero,level);
        prints=new FieldMarks(level);
        if(ch.code==TRACK){
            road=new TrailRoad(ground.atlas,mission.site,45,false);
            watch=null;
            // A single percentile is compared to either risk. Relighting
            // the lantern or reconnecting never affords another draw.
            roll=Terrain.hash(c.seed,ch.code,mission.site)%100;
        }else if(ch.code==BELLTOWER){
            watch=new WatchPost(this);road=null;roll=0;
        }else throw new IllegalArgumentException("Unexpected night errand "+ch.code);
    }
    long sun(){
        if(watch!=null)return watch.moved?15000:c.sunTicks();
        return 14000L+Math.min(9,progress+wrong)*1000L;
    }
    @Override FieldPlan layout(int x,int z){
        return watch==null?road.plan(ground,0,0,9):watch.layout();
    }
    @Override void start(Vec3 entry){
        patrol.dark(true);
        if(watch!=null){watch.start();return;}
        extra=7;
        next();
    }
    private Vec3 at(double d,double side){return road.at(ground,d,side);}
    private void next(){
        prints.clear();showing=missed=false;herd=null;
        if(progress==7){
            stage=1;
            saddle=at(118,-1);trace=at(122,1);
            marks.block(saddle,RED_WOOL,1.32,.1,.96);
            for(int i:new int[]{-1,1}){
                marks.block(saddle.add(i*.49,.10,0),YELLOW_WOOL,.045,.035,.95);
                marks.block(saddle.add(0,.1,i*.33),BROWN_WOOL,.88,.035,.078);
            }
            marks.block(saddle.add(.1,.11,0),WHITE_WOOL,.23,.025,.28);
            marks.block(trace,COARSE_DIRT,1.52,.035,1.35);
            marks.block(trace.add(.33,.04,-.11),STRIPPED_DARK_OAK_LOG,.21,.1,.7);
            marks.block(trace.add(-.12,.04,.17),STRIPPED_DARK_OAK_LOG,.95,.1,.14);
            marks.block(trace.add(-.12,.04,-.38),STRIPPED_DARK_OAK_LOG,.95,.1,.14);
            marks.block(trace.add(-.6,.04,-.08),STRIPPED_DARK_OAK_LOG,.15,.1,.63);
            target(saddle,"R 查看鞍布");return;
        }
        int d=STEP[progress];
        boolean fork=progress==1||progress==4;
        int side=(Terrain.hash(c.seed,ch.code,progress)&1)==0?1:-1;
        junction=at(d,0);
        hoof=fork?at(d,side*2.65):junction;
        if(fork){
            herd=at(d,-side*2.65);
            if(hoof.distanceToSqr(herd)<13){
                // Even a tree or a bank pressing against both shoulders
                // must leave two independently selectable sets of prints.
                hoof=at(d-2,2);herd=at(d+2,-2);
            }
        }
        target(junction,fork?"岔路":"蹄印");
    }
    /** The rounded toe closes the end facing the village. The outbound
     * herd leaves two lighter, parallel rows with the opposite orientation. */
    private void stamp(Vec3 p,Vec3 ahead,boolean deep){
        Vec3 flank=new Vec3(ahead.z,0,-ahead.x);
        var soil=deep?BLACK_TERRACOTTA:BROWN_TERRACOTTA;
        double height=deep?.049:.024;
        for(int i:new int[]{-1,1}){
            Vec3 edge=p.add(flank.scale(i*.128));
            prints.beam(edge.subtract(ahead.scale(.155)),edge.add(ahead.scale(.125)),soil,.084,height);
        }
        Vec3 toe=p.add(ahead.scale(.13));
        prints.beam(toe.subtract(flank.scale(.148)),toe.add(flank.scale(.148)),soil,.102,height);
        if(deep)prints.beam(p.subtract(ahead.scale(.09)),p.add(ahead.scale(.08)),SOUL_SOIL,.173,.022);
    }
    private void reveal(){
        double radius=lit?15.75:7;
        if(!near(junction,radius+(showing?1.2:0))){
            if(showing){prints.clear();showing=false;}
            return;
        }
        if(showing)return;
        Vec3 out=road.heading(STEP[progress]),side=new Vec3(out.z,0,-out.x);
        for(int i=-1;i<=1;i++){
            Vec3 step=out.scale(i*.68).add(side.scale(i==0?.16:-.16)).add(0,.018,0);
            stamp(hoof.add(step),out.scale(-1),true);
            if(herd!=null)for(int j:new int[]{-1,1})stamp(herd.add(step).add(side.scale(j*.56)),out,false);
        }
        showing=true;
        if(herd!=null&&!warned){
            warned=true;
            if(companion!=null)companion.motion(Motion.SIGNAL);
            say("乌岱","看印子深的那行，那匹马背上有人。");
        }
    }
    private void lamp(){
        lit=!lit;
        if(hero.isUsingItem())hero.stopUsingItem();
        if(lit){
            shield=hero.getOffhandItem();
            hero.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.LANTERN));
            flags|=LIGHT;
        }else{
            hero.setItemSlot(EquipmentSlot.OFFHAND,shield);
            shield=null;
        }
        hero.inventoryMenu.broadcastChanges();
        patrol.light(lit);
        hero.playSound(lit?SoundEvents.FLINTANDSTEEL_USE:SoundEvents.CANDLE_EXTINGUISH,.55f,1.05f);
    }
    private void encounter(){
        if((flags&AMBUSH)!=0||progress<2||progress>4||roll>=((flags&LIGHT)!=0?70:40))return;
        flags|=AMBUSH;
        for(int i=0;i<ch.foes;i++){
            double along=62+(i%3)*5,side=(i-(ch.foes-1)*.5)*1.2;
            Soldier s=enemy(i==0?1:0,i,ch.foes);
            var a=at(along,side);var b=at(along+(i%2==0?8:-8),-side);
            battle.reposition(s,a,TrailRoad.yaw(b.subtract(a)));
            patrol.add(s,a,b);
        }
    }
    private void follow(){
        if(companion==null||!companion.isAlive()||now%10!=0)return;
        double d=companion.distanceToSqr(hero);
        if(d>10)companion.getNavigation().moveTo(hero,1.18);
        else{
            companion.getNavigation().stop();
            companion.getLookControl().setLookAt(hero,38,25);
        }
        companion.setShiftKeyDown(hero.isShiftKeyDown());
    }
    @Override int play(int enemies){
        if(watch!=null)return watch.play();
        if(wrong>=2)return FAILURE;
        if(stage==3)return SUCCESS;
        if(progress<7)reveal();
        encounter();follow();
        if(patrol.play())alarm=true;
        if((flags&AMBUSH)!=0&&(flags&BADGE)==0&&fallen()==ch.foes){
            flags|=BADGE;
            hero.displayClientMessage(Component.literal("取得大户腰牌（证力 1 点）"),true);
            hero.playSound(SoundEvents.ITEM_PICKUP,.68f,.7f);
        }
        if(now==1||now%20==0){
            tickets.begin(hero);
            if(companion!=null)tickets.keep(companion.position());
            if(progress<7)tickets.keep(junction);else{tickets.keep(saddle);tickets.keep(trace);}
            for(Soldier s:men)if(s.isAlive())tickets.keep(s.position());
            tickets.refresh();
        }
        return RUNNING;
    }
    private boolean contested(){
        return alarm&&(flags&BADGE)==0&&patrol.nearest()<14;
    }
    private boolean atSpoor(){
        return progress<7&&(near(hoof,2.15)||herd!=null&&near(herd,2.15));
    }
    @Override boolean press(){
        if(watch!=null)return true;
        if(now-lastPress<6)return true;
        lastPress=now;
        if(atSpoor()&&!contested()){
            if(herd!=null&&hero.distanceToSqr(herd)<hero.distanceToSqr(hoof)){
                if(!missed){
                    wrong++;extra=7+wrong;missed=true;
                    linger=now+70;
                    hero.playSound(SoundEvents.HORSE_STEP,.6f,.65f);
                    target(hoof,"另一行蹄印");
                }
            }else{
                progress++;linger=0;
                hero.playSound(SoundEvents.HORSE_STEP,.65f,1.1f);
                next();
            }
        }else if(stage==1&&near(saddle,2.7)&&!contested()){
            stage=2;
            hero.displayClientMessage(Component.literal("找到赫连生的鞍布"),true);
            target(trace,"R 查看勒痕");
        }else if(stage==2&&near(trace,2.7)&&!contested())stage=3;
        else lamp();
        return true;
    }
    @Override boolean guide(Soldier s){return patrol.walk(s);}
    @Override float damage(LivingEntity victim,DamageSource source,float amount){
        if(source.getEntity()==hero&&amount>0&&victim instanceof Soldier s&&s!=companion)alarm=true;
        if(watch!=null||victim==companion)return 0;
        return amount;
    }
    @Override int gauge(){return watch==null?-1:watch.gauge();}
    @Override String hint(){
        String arrow=FieldOperation.bearing(hero,focus);
        if(watch!=null)return watch.hint()+arrow;
        String light=lit?"R 熄灯":"R 提灯";
        String act;
        if(contested())act="打手就在附近，"+light;
        else if(now<linger)act="跟错蹄印，多花 1 小时";
        else if(stage>0)act=stage==1?"R 查看鞍布":"R 查看勒痕";
        else if(atSpoor())act="R 辨认蹄印";
        else if((flags&AMBUSH)!=0&&(flags&BADGE)==0&&patrol.nearest()<19)act=lit?"有打手，按 R 熄灯":"有打手，潜行绕过";
        else if(herd!=null&&showing)act="找往回走的单行深蹄印";
        else act=light;
        return ((20+progress+wrong)%24)+" 时，已辨 "+progress+"/7 处蹄印，"+act+arrow;
    }
    @Override void cleanup(){
        if(watch!=null)watch.cleanup();
        prints.clear();tickets.clear();patrol.clear();
        // Battle.restore owns the original inventory. There is deliberately
        // no inventory write on a disconnect or a failed dimension transfer.
    }
}

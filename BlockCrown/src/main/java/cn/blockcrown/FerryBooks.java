package cn.blockcrown;

import cn.blockcrown.sim.FerryPlan;
import cn.blockcrown.sim.Motion;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** The same office in daylight and at night. All interaction distances,
 * page order, alert thresholds and the wet-ink timer live on the server. */
final class FerryBooks extends ErrandOperation {
    private static final DustParticleOptions INK_SPARK=new DustParticleOptions(new Vector3f(.56f,.075f,.055f),.39f);
    private static final String[] TITLES={"仓房出货账","渡口过车账","收货账"};
    private static final String[] PAPER={"墨色如一","纸边有水渍","第七行墨新"};
    private static final String[] PAGES={
        "第五辆，麦二十袋，吃水一掌。\n第六辆，麦二十袋，吃水一掌。\n第七辆，麦二十袋，吃水一掌。\n副署：无。",
        "第五辆，麦二十袋，吃水一掌。\n第六辆，麦二十袋，吃水一掌二指。车夫说，路上淋了雨。\n第七辆，麦二十袋，吃水：\n副署：赫罗。旁有值夜人小字：“没见着的，我不填。”",
        "第五辆，麦二十袋，吃水一掌。\n第六辆，麦二十袋，吃水一掌二指。\n第七辆，麦二十袋，吃水半掌。\n副署：无。纸面有刮痕。"
    };
    final Vec3[] books=new Vec3[3];
    Vec3 stamp,bridge,counter;
    Soldier clerk;
    boolean dream,key,tried,mused;
    int picked=-1,opened=-1,thought,wet;
    private net.minecraft.world.entity.Display.BlockDisplay hanging;
    FerryBooks(Context ctx){super(ctx);}
    @Override void arrange(){
        counter=yard.at(2,4);
        if(ch.code==INK){
            pose(companion,yard.at(2,-1),6);
            yard.seat(companion.position());companion.seated(true);
            clerk=civilian(7,yard.at(2,8),"账房");
            yard.seat(clerk.position());pose(clerk,clerk.position(),90);clerk.seated(true);
            Vec3 desk=yard.fixed(1.8,6.52);yard.table(desk,2.31);
            yard.ledger(desk.add(0,.935,-.62),BLUE_TERRACOTTA);
            marks.block(desk.add(.02,.95,.06),BONE_BLOCK,.71,.046,.46);
            stamp=desk.add(-.27,.95,.71);
            marks.block(stamp,DARK_OAK_PLANKS,.37,.083,.34);
            marks.block(stamp.add(0,.08,0),RED_CONCRETE,.30,.046,.28);
            marks.block(stamp.add(.33,.01,0),DARK_OAK_PLANKS,.29,.05,.29);
            guide(counter,"账房","R 与账房交谈");
            return;
        }
        var ferry=ground.atlas.ferry(FerryPlan.SAIL);
        bridge=ground.required(ferry.x,ferry.z+2);
        pose(companion,exit,-90);
        Vec3 bed=yard.fixed(-2.9,6.89);
        marks.block(bed,SPRUCE_PLANKS,2.02,.39,1.04);
        marks.block(bed.add(0,.39,0),BROWN_WOOL,2.01,.15,1.02);
        marks.block(bed.add(.72,.54,0),WHITE_WOOL,.52,.09,1);
        clerk=civilian(7,yard.at(-3,7),"账房");
        clerk.setCustomNameVisible(false);clerk.setNoAi(true);
        clerk.setPose(Pose.SLEEPING);
        Vec3 peg=yard.fixed(-4.22,7).add(0,1.32,0);
        hanging=marks.strip(peg,GOLD_BLOCK,.1,.43,.12);
        closeDoor();
        for(int i=0;i<3;i++){
            Vec3 desk=yard.fixed(-2.58+2.67*i,6.74);
            if(i==0)desk=yard.fixed(-2.75,4.1);
            yard.table(desk,1.02);
            books[i]=desk.add(0,.94,0);
            yard.ledger(books[i],i==0?RED_TERRACOTTA:i==1?BLUE_TERRACOTTA:BROWN_TERRACOTTA);
        }
        patrol.dark(true);
        guard(0,yard.at(-6,-3),yard.at(-7,10),yard.at(7,10),yard.at(7,-4));
        guide(window,"后窗","找后窗或里间窗缝进入账房");
    }
    @Override void advance(){
        if(ch.code==INK)ink();else ledger();
    }
    private void ink(){
        // A rigid body anchors the chair. Only the head follows the customer.
        if(now%3==0){
            clerk.setYBodyRot(90);clerk.setYRot(90);
            if(clerk.distanceToSqr(hero)<52)clerk.getLookControl().setLookAt(hero,28,23);
        }
        if(now==16)show(companion,"我坐门口等你。有话直接问他，我不插嘴。");
        if(now==70&&stage==0)show(clerk,"钱数对了。把门带上，要问什么快问，我可不说第二遍。");
        if(stage<2){
            guide(counter,"账房",stage==0?"R 询问第七辆车":"R 追问记车的用处");
            return;
        }
        if(stage==2){
            if(now==wet-1640)note("账房把渡账推到你面前，印泥盒还敞着。");
            if(now==wet-1560)show(clerk,"原账你拿走吧。有人来查，我就说不知道塞哪儿了。");
            guide(null,"","已拿到渡账，可以离开");
            if(now>=wet){
                note("墨干了。账房合上印泥盒，又低头去写他的账。");end(SUCCESS,50);return;
            }
            if(yard.depth(hero.position())<=0){
                show(clerk,"慢走。出了这个门，我可没见过你。");end(SUCCESS,50);return;
            }
            if(now%20==0)level.sendParticles(INK_SPARK,stamp.x,stamp.y+.14,stamp.z,1,.033,.009,.033,0);
        }
    }
    private void ask(){
        if(stage==0&&near(counter,3)){
            caption("你","第七辆车，是谁叫你记的？");
            show(clerk,"鸦岭关来了个人，纸上副署都签好了。他叫我添一行，第七辆，麦二十袋。我问他车呢，他说你只管写，写上就有了。");
            stage=1;locked=now+18;
        }else if(stage==1&&near(counter,3)){
            caption("你","没有的车，写它干什么？");
            show(clerk,"收钱啊。各镇的守关费按车数摊，多写一辆，就多收一辆的钱。吃水那格是空的，值夜的不肯填，我也不敢替他填。");
            stage=2;wet=now+1800;limit=wet+100;locked=now+22;
        }else if(stage==2&&near(stamp,1.92)&&now<wet){
            caption("你","光说不行，你按个手印。");
            show(clerk,"就这一回。拿了就赶紧走，别让人看出是我按的。");
            clerk.motion(Motion.CRAFT);sound(SoundEvents.BOOK_PAGE_TURN);
            marks.block(stamp.add(.24,.063,-.55),RED_WOOL,.09,.01,.081);
            note("账房在供词末尾按下红手印，印泥还没干。");
            stage=3;progress=1;end(SUCCESS,60);
        }
    }
    private int nearby(){
        int found=-1;double best=1.95*1.95;
        Vec3 hand=hero.position().add(0,.94,0);
        for(int i=0;i<books.length;i++){
            double d=hand.distanceToSqr(books[i]);
            if(d<best){found=i;best=d;}
        }
        return found;
    }
    private void enter(boolean back){
        entered=true;stage=1;opened=-1;reset();
        move(back?yard.at(1,8):landing,back?90:-90);sound(SoundEvents.WOODEN_TRAPDOOR_OPEN);
    }
    private void ledger(){
        if(now==18)show(companion,"账房睡在里间，巡夜的绕着院子转。后窗那边没灯，钥匙挂在他床头。桌上有好几本账，看清楚再拿，别让我白等一夜。");
        if(!alarm&&detected()){
            // Being spotted at the sill is different from running off with
            // a book. Remember where the player was before dropping it.
            boolean inside=yard.inside(hero.position()),carrying=picked>=0;
            picked=-1;progress=0;stage=4;
            clerk.setPose(Pose.STANDING);clerk.setNoAi(false);
            caption("巡夜人",inside?"账房里有人！快来！":carrying?"有人拿着账跑了！快来！":"院子里有人！快来！");
            show(clerk,"我的账！快看看账少了没有！");
            show(companion,inside?"还管什么账，往渡口跑！我去解缆绳！":
                carrying?"账本掉了就掉了，往渡口跑！我去解缆绳！":"别进去了，往渡口跑！我去解缆绳！");
        }
        if(alarm){
            guide(bridge,"渡口","奔向渡口，还剩 "+((seconds-now+19)/20)+" 秒");
            if(near(bridge,5)){show(companion,"坐稳了，别出声。他们的灯照不到河上。");end(FAILURE,39);}
            return;
        }
        if(stage==0){
            keepOut();
            if(near(slot,2.06)){
                if(!dream){dream=true;show(clerk,"……第六辆……二十袋……");}
                guide(slot,"窗缝","蹲下长按 R 勾钥匙");
                if(key){guide(door,"前门","R 用钥匙开门");reset();return;}
                if(held&&!hero.isShiftKeyDown()){wake();return;}
                if(working(1,slot,2.06,60,false)){
                    key=true;hanging.discard();cue("钥匙拿到了。");sound(SoundEvents.CHAIN_BREAK);
                }
            }else if(near(window,2.2)){
                guide(window,"后窗","站定长按 R 撬窗");
                if(working(2,window,2.2,120,true)){cue("窗闩撬开了。");enter(true);}
            }else{
                reset();
                if(key)guide(door,"前门","R 用钥匙开门");
                else{
                    boolean sideWindow=hero.distanceToSqr(slot)<hero.distanceToSqr(window);
                    guide(sideWindow?slot:window,sideWindow?"里间窗缝":"后窗","撬后窗或勾钥匙进入账房");
                }
            }
        }else if(stage==1){
            int i=nearby();
            if(!mused&&flags==7&&now>=thought){
                mused=true;caption("你","这两本都填满了，却没人签字。签了字的那本，倒空着一格。");
            }
            if(i<0){
                reset();opened=-1;
                int next=0;
                while(next<2&&(flags&(1<<next))!=0)next++;
                guide(books[next],"账本","找出第七辆的账，已看 "+Integer.bitCount(flags)+"/3 本");
            }else{
                guide(books[i],TITLES[i],"按 R 翻看，长按 R 拿走");
                if(opened==i&&working(3+i,books[i],2.39,60,false)){
                    picked=i;opened=-1;cue(TITLES[i]);stage=2;openDoor();sound(SoundEvents.BOOK_PAGE_TURN);
                    if(flags==7&&!mused){mused=true;caption("你","这两本都填满了，却没人签字。签了字的那本，倒空着一格。");}
                }else if(opened!=i)reset();
            }
            if(yard.depth(hero.position())<=0){entered=false;stage=0;opened=-1;reset();}
        }else if(stage==2){
            guide(exit,"老温","带着"+TITLES[picked]+"离开院子");
            if(near(exit,2.55)&&hero.distanceToSqr(door)>18*18){
                if(picked==1){
                    secured();end(SUCCESS,75);
                }else if(tried){
                    extra=2;show(companion,"又拿错了。别再折回去了，巡夜的这会儿正起疑，再进去非叫人撞见不可。");end(FAILURE,55);
                }else{
                    show(companion,"不是这本。格子全填满了，底下却没人签字。放回去，再跑一趟吧，脚步轻点。");
                    tried=true;entered=false;stage=0;picked=-1;closeDoor();
                }
            }
        }
    }
    private void secured(){
        progress=3;
        show(companion,"有个空格，还有赫罗的签名，就是这本。慢慢走，别跑，一跑人家准盯上你。");
    }
    private void wake(){if(!discovered){show(clerk,"谁在窗户外头？来人啊！");discovered=true;}}
    @Override void interact(){
        if(ch.code==INK){ask();return;}
        if(alarm)return;
        if(stage==0&&key&&near(door,2.72)){enter(false);return;}
        if(stage==0&&!key&&near(slot,2.06)&&!hero.isShiftKeyDown()){wake();return;}
        if(stage==1){
            int i=nearby();if(i<0)return;
            sound(SoundEvents.BOOK_PAGE_TURN);opened=i;
            if(flags!=7){flags|=1<<i;if(flags==7)thought=now+190;}
            caption(TITLES[i]+"（"+PAPER[i]+"）",PAGES[i]);
        }
    }
    @Override void leave(boolean down){
        if(conclusion!=RUNNING)return;
        if(ch.code==INK){
            show(clerk,stage<2?"钱先放我这儿。你想好了再来问。":"慢走。出了这个门，我可没见过你。");return;
        }
        if(down||alarm&&now>=seconds){
            alarm=true;extra=1;progress=0;
            caption("巡夜人","站住！手伸出来，让我看看。");
            note("账一本没少。你在柴房里关了两个时辰，后来老温来把你领走了。");
        }else if(alarm)show(companion,"坐稳了，别出声。他们的灯照不到河上。");
        else if(picked==1&&battle.chapter().atBanner())secured();
        else if(picked>=0)show(companion,"这本先放回去，别叫人看出来。改天夜里再来吧。");
        else show(companion,"人家没发觉就好。账还在屋里，改天夜里再来吧。");
    }
}

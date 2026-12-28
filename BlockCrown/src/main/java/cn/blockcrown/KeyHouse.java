package cn.blockcrown;

import cn.blockcrown.sim.ChapterTasks;
import cn.blockcrown.sim.Motion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.FieldMission.*;
import static net.minecraft.world.level.block.Blocks.*;

/** The lock belongs to the existing hall, not to an instance of a new town.
 * Finding the seal, handing over keys and distributing grain are separate facts. */
final class KeyHouse extends ErrandOperation {
    private static final String[] FAMILY={"井口","柴市","铁炉","北坡","磨房","皮匠","灯油","石阶","城门"};
    private static final String[] WORDS={"","哎哟，还烫着呢。","这齿口锉得细，手艺不错。","我家住得远，要开仓可得早点来喊我。",
        "我拴在腰带上，睡觉也不摘。","我回去拿块皮子，给它缝个套。","半夜来敲门也行，我睡得浅。","上回断粮，挨饿的也是我们这九家。","我是最后一个吧？九把，齐了。"};
    private static final String[] GRAIN={"满的。","这垛也是满的。","都堆到房梁了，还是满的。"};
    final Vec3[] piles=new Vec3[3];
    final Soldier[] folk=new Soldier[9];
    private final Display.BlockDisplay[] keys=new Display.BlockDisplay[9];
    private boolean shift,vent,heldPass;
    private int next,locks;
    private Vec3 chair,desk;
    KeyHouse(Context ctx){super(ctx);}
    @Override void arrange(){
        closeDoor();
        if(ch.code==KEYS){assemble();return;}
        patrol.dark(true);patrol.speed(.71);
        // The vent opens onto the north alley. The south pair never patrol it.
        slot=yard.at(-5,7);yard.grate(yard.fixed(-4.5,7));
        guard(0,yard.at(4,-2),yard.at(-3,-2),yard.at(-4,-4),yard.at(4,-4));
        guard(1,yard.at(11,-3),yard.at(1,-3),yard.at(6,-5));
        guard(2,yard.at(-7,12),yard.at(-7,-1),yard.at(-6,7));
        guard(3,yard.at(-9,5),yard.at(-5,12),yard.at(-7,1));
        for(int k=4;k<ch.foes;k++){
            int s=(k%2==0?1:-1);
            guard(k,yard.at(s*9,1+(k-4)*2),yard.at(s*5,-3),yard.at(2*s,-4));
        }
        piles[0]=yard.fixed(-2.96,3);piles[1]=yard.fixed(2.96,4);piles[2]=yard.fixed(0,8.12);
        for(Vec3 stack:piles)yard.bags(stack);
        pose(companion,exit,180);
        guide(door,"侧门","按 R 走侧门，也能从北侧通风口进");
    }
    private void enter(boolean vent){
        this.vent=vent;stage=1;entered=true;
        sound(SoundEvents.WOODEN_TRAPDOOR_OPEN);
        move(vent?yard.at(-3,7):landing,vent?0:-90);
        reset();locked=now+12;
    }
    private void escape(){
        entered=false;stage=2;
        move(vent?slot:door,vent?180:90);
        sound(SoundEvents.WOODEN_TRAPDOOR_CLOSE);
    }
    private Vec3 back(){return vent?yard.at(-3,7):yard.at(0,2);}
    private int closest(){
        int which=-1;double distance=2.33*2.33;
        for(int k=0;k<3;k++)if((flags&(1<<k))==0){
            double d=hero.position().distanceToSqr(piles[k]);
            if(d<distance){distance=d;which=k;}
        }
        return which;
    }
    private void stealth(){
        if(now==18)show(companion,"守仓的有四个。等他们换岗，侧门会空九十个数。不想等就爬北边的通风口，慢些，但能少躲两个人。灯给我，你别带。");
        if(now==2400&&!alarm){
            shift=true;
            caption("守军甲","换岗了，换岗了。我手都冻僵了。");
            caption("守军乙","钥匙呢？");
            caption("守军甲","还是那八把，你回回都问。");
        }
        if(now>=4200)shift=false;
        patrol.shift(shift&&!alarm);patrol.shelter(entered&&!alarm);
        if(!alarm&&detected()){
            caption("守军",yard.inside(hero.position())?"仓里有人！快关门！":
                stage==2?"有人从仓里跑出来了！快追！":"站住！谁在仓外头？");
            show(companion,"往我这边跑！别回头！");
            stage=3;
        }
        if(alarm){
            if(entered&&!yard.inside(hero.position()))entered=false;
            guide(exit,"赫娅","冲出仓区，还剩 "+Math.max(0,(seconds-now+19)/20)+" 秒");
            if(near(exit,4.3)){
                note("守军举着火把追到仓区边上，停下了。");
                if(progress>=3)note("封条跑丢了，手上还沾着麦灰。");
                end(FAILURE,50);
            }
            return;
        }
        if(stage==0){
            keepOut();
            if(near(slot,2.4)){
                guide(slot,"通风口","长按 R 爬进通风口");
                if(working(1,slot,2.4,200,false))enter(true);
            }else{
                reset();String time=shift?"换岗还剩 "+((4219-now)/20)+" 秒":now<2400?"再过 "+((2419-now)/20)+" 秒换岗":"换岗已过";
                boolean north=hero.distanceToSqr(slot)<hero.distanceToSqr(door);
                guide(north?slot:door,north?"通风口":"侧门",time+"，按 R 走侧门，或去北侧通风口");
            }
        }else if(stage==1){
            if(!yard.inside(hero.position())){move(landing,-90);return;}
            if(progress>=3){
                guide(back(),"出口","原路离开，按 R "+(vent?"钻过通风口":"推门"));
                if(now==next)cue("你从袋口揭下一张封条。");
                return;
            }
            int i=closest();
            if(i<0){reset();int k=Integer.numberOfTrailingZeros((~flags)&7);
                guide(piles[k],"粮垛","长按 R 摸粮垛，已查 "+progress+"/3 堆");return;
            }
            guide(piles[i],"粮垛","长按 R 摸粮垛，已查 "+progress+"/3 堆");
            if(working(i+2,piles[i],2.33,40,false)){
                flags|=1<<i;sound(SoundEvents.WOOL_BREAK);cue(GRAIN[progress++]);
                if(progress==3){next=now+26;locked=now+36;}
            }
        }else{
            guide(exit,"赫娅","按原路离开");
            if(near(exit,3.7)){show(companion,"手给我看看。是麦灰。够了，快走。");end(SUCCESS,50);}
        }
    }
    private void assemble(){
        heldPass=ChapterTasks.heldPass(c);
        desk=yard.at(-2,-2);chair=yard.at(-4,-2);
        yard.table(desk,2.42);yard.seat(chair);
        for(int k=0;k<9;k++){
            Vec3 p=desk.add((k%3-1)*.30,.944,(k/3-1)*.59);
            keys[k]=marks.strip(p,GOLD_BLOCK,.18,.047,.08);
            Vec3 place=k==0?yard.at(0,-3):yard.at(2+(k-1)%4*2,k>4?-5:-2);
            if(!heldPass&&k>0)place=yard.at((k%2==0?1:-1)*(4+k),k>4?-3:-1);
            folk[k]=civilian(1+(k%3),place,FAMILY[k]+"户");
        }
        Vec3 scale=desk.add(0,.96,-1.05);
        marks.block(scale,STRIPPED_DARK_OAK_LOG,.1,1.2,.1);
        marks.block(scale.add(0,1.05,0),GOLD_BLOCK,1.14,.079,.068);
        for(int j:new int[]{-1,1}){
            marks.block(scale.add(j*.52,.49,0),CHAIN,.04,.56,.04);
            marks.block(scale.add(j*.52,.45,0),IRON_BLOCK,.32,.05,.32);
        }
        pose(companion,yard.at(-2,-4),-90);
        if(!heldPass)for(int sign:new int[]{-1,1}){
            Soldier guard=civilian(0,yard.at(16*sign,-3),"守卫");
            guard.uniform(1,side,false);guard.arms(1,false,false,false);guard.setCustomNameVisible(false);
        }
        guide(folk[0].position(),"井口户",heldPass?"按 R 约定五户开仓，蹲下按 R 声明粮归九户":"按 R 将第一把钥匙交给井口户");
    }
    private void pass(){
        if(now==19)show(companion,heldPass?"九户都到了，一户一把。第一把你来交，当面把开仓的规矩说清楚。剩下八把我发。":
            "关上换了旗，锁还是原来的。大家分头来的，别凑成一堆。第一把你来交，把话说清楚。");
        // Handing out another key takes less than the five-second recall.
        // Hold the line while the player calls everyone back at the blue flag.
        if(progress==0||battle.chapter().atBanner())return;
        if(progress<9){
            Soldier nextHouse=folk[progress];
            if(now%9==0){
                companion.getNavigation().moveTo(nextHouse,1.21);
                if(companion.distanceToSqr(nextHouse)>8)nextHouse.getNavigation().moveTo(companion,.91);
            }
            guide(nextHouse.position(),FAMILY[progress]+"户","赫娅已发钥匙 "+progress+"/9 把");
            if(now<next||companion.distanceToSqr(nextHouse)>6&&now<next+96)return;
            String words=WORDS[progress];
            hand();
            show(nextHouse,words);return;
        }
        if(now<next)return;
        if(!heldPass){
            show(companion,"钥匙都收好，别在这儿试锁。今晚全去雪脂村，路上别耽搁。");
            for(int i=0;i<folk.length;i++){
                Vec3 p=yard.at((i%2==0?1:-1)*(15+i),-3);
                folk[i].getNavigation().moveTo(p.x,p.y,p.z,1.11);
            }
            note("九个人分头钻进巷子，很快都不见了。");end(SUCCESS,105);return;
        }
        if(locks<5){
            Soldier holder=folk[locks];
            Vec3 p=yard.at(locks%3-1,-1-locks/3);
            holder.getNavigation().moveTo(p.x,p.y,p.z,1.25);
            if(holder.distanceToSqr(p)>3.4&&now<next+60)return;
            holder.motion(Motion.CRAFT);sound(SoundEvents.CHAIN_PLACE);
            guide(door,"仓门","已开锁 "+(++locks)+"/5");next=now+15;return;
        }
        if(stage<2){
            for(var panel:doors)panel.setPos(panel.position().add(0,0,.40));
            sound(SoundEvents.WOODEN_DOOR_OPEN);
            show(companion,"五把钥匙，开了。少一把都打不开，我试过。行了，关上吧，今天不取粮。");
            stage=2;next=now+93;return;
        }
        for(var panel:doors)panel.setPos(panel.position().add(0,0,-.4));
        sound(SoundEvents.WOODEN_DOOR_CLOSE);
        marks.block(door.add(.20,1.8,0),CHAIN,.18,.32,.18);
        pose(companion,chair,0);companion.seated(true);
        note("赫娅把空钥匙圈挂到门钉上，搬来一张凳子，在秤旁坐下。");
        end(SUCCESS,78);
    }
    private void hand(){
        companion.motion(Motion.GREET);
        keys[progress].discard();
        Soldier taker=folk[progress++];
        taker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.TRIPWIRE_HOOK));
        sound(SoundEvents.CHAIN_STEP);stage=1;next=now+(progress==1?113:66);
        if(progress==9)guide(door,"仓前","九户都领到了钥匙");
        else guide(folk[progress].position(),FAMILY[progress]+"户","赫娅已发钥匙 "+progress+"/9 把");
        battle.objectiveChanged();
    }
    @Override void advance(){if(ch.code==KEYS)pass();else stealth();}
    @Override void interact(){
        if(ch.code==KEYS){
            if(progress!=0||!near(folk[0].position(),3.5))return;
            boolean all=!heldPass||hero.isShiftKeyDown();
            hand();
            caption("你",all?"这把钥匙你家收着。仓里的粮，归你们九户。":"五户到齐才能开仓。少一户，谁来都不开，我来也不开。");
            show(folk[0],all?"那我先替大伙儿收着。":"您来也不开？这话我可记住了。");
            return;
        }
        if(stage==0&&!alarm&&near(door,2.15))enter(false);
        else if(entered&&near(back(),2.4)&&(progress>=3||alarm))escape();
    }
    @Override void leave(boolean down){
        if(conclusion!=RUNNING)return;
        if(ch.code==KEYS){
            show(companion,progress==9?"九把都发完了。你先走吧，剩下的我来。":
                progress==0?"一把还没发呢，先都放我这儿。改天人齐了再来。":
                "发出去的先还给我。少发一把，这仓就还是一个人说了算。");
            return;
        }
        if(down)alarm=true;
        if(!alarm){
            show(companion,stage==2&&progress==3?"手给我看看。是麦灰。够了，快走。":
                "没惊动人就好。仓又不会长腿，改天夜里再来。");
            return;
        }
        note(down||now>=seconds?"守军把你拖出仓区，扔在雪地里。天太黑，没人看清你的脸。":"守军举着火把追到仓区边上，停下了。");
        if(progress>=3)note("封条跑丢了，手上还沾着麦灰。");
    }
}

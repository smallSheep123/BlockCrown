package cn.blockcrown;

import cn.blockcrown.sim.Motion;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static cn.blockcrown.sim.FieldMission.SUCCESS;

/** The three memories were written for the same path. They only advance on
 * deliberate interactions. Walking past the remains cannot answer for the player. */
final class BirchInn extends ErrandOperation {
    private static final String[] SITES={"焦梁","马槽","后门"};
    private static final String[] MEMORY={
        "别站梁底下。外面烧透了，里头还是白的。火从屋顶烧下来，有人往茅草上扔了火把。有年大雪封路，我在这儿睡过一夜。赛尔把皮袄给了我，天亮又带我认这条道。",
        "缰绳是割断的。有人舍不得马，先把马放了。我头一回跟赛尔出门，就在这种槽边追过一个偷马的孩子。赛尔放他走了，回去说是我跟丢的。",
        "门闩没坏，是从外头插上的。里面的人想跑，出不来。槽后面有个递草料的口子，缩着身子能钻出去一个。你看，木刺上还挂着一截红线。"
    };
    final Vec3[] stops=new Vec3[3];
    private Soldier kin;
    private int spoke,asked;
    private Vec3 home;
    BirchInn(Context ctx){super(ctx);}
    @Override void arrange(){
        stops[0]=yard.at(-6,-6);stops[1]=yard.at(-7,2);stops[2]=yard.at(-6,10);
        yard.ruins(stops[0],stops[1],stops[2]);
        home=yard.at(-11,13);
        pose(companion,stops[0].add(0,0,1),90);
        guide(stops[0],SITES[0],"走近按 R 查看焦梁");
    }
    private void next(){
        int index=Math.min(2,progress);
        Vec3 p=stops[index];
        if(now%9==0){
            if(companion.distanceToSqr(hero)>3*3)
                companion.getNavigation().moveTo(hero,1.1);
            else companion.getNavigation().stop();
        }
        if(now%12==0&&c.war.burned(c,9)){
            Vec3 smoke=stops[0].add(-9,0,-11);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,smoke.x,smoke.y+1,smoke.z,5,2,.8,2,.018);
        }
        if(progress<3){
            guide(p,SITES[index],"第 "+(index+1)+"/3 处，按 R 查看"+SITES[index]);return;
        }
        if(now<spoke){guide(null,"","听苔雁说完");return;}
        if(kin==null){
            kin=civilian(1,home,"遗属");kin.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BRUSH));
            kin.getNavigation().moveTo(hero,1.0);stage=1;
        }
        if(stage==1){
            if(now%10==0)kin.getNavigation().moveTo(hero,1.05);
            if(kin.distanceToSqr(hero)<12||now>spoke+110){
                kin.getNavigation().stop();kin.motion(Motion.GREET);
                show(kin,"你们认得这条道？");asked=now;stage=2;
            }
            guide(kin.position(),"遗属","有人走来");return;
        }
        if(stage==2){
            kin.getLookControl().setLookAt(hero,28,20);
            guide(kin.position(),"遗属","按 R 路过，蹲下按 R 来看看");
        }else{
            guide(null,"","白桦驿");
            if(now>=asked+56){
                note("遗属提着扫帚，往焦梁那边去了。苔雁一直低着头。");
                kin.getNavigation().moveTo(stops[0].x,stops[0].y,stops[0].z,.84);
                companion.motion(Motion.PONDER);
                end(SUCCESS,88);
            }
        }
    }
    @Override void advance(){
        if(now==18)show(companion,"先看梁，再看马槽，最后去后门。脚底下当心，别乱踩。");
        next();
    }
    @Override void interact(){
        if(progress<3&&near(stops[progress],3.35)){
            String words=MEMORY[progress];
            show(companion,words);companion.motion(Motion.SIGNAL);
            progress++;locked=now+20;spoke=now+Math.max(115,3*words.length());
        }else if(stage==2&&near(kin.position(),4.1)&&now>=asked+10){
            boolean visit=hero.isShiftKeyDown();
            extra=visit?2:1;
            caption("你",visit?"来看看。":"路过。");
            show(kin,visit?"看吧。我扫了三回，地上还是黑的。":"那就快走吧。这条道，本地人都不走了。");
            asked=now;stage=3;
        }
    }
    @Override void leave(boolean down){
        if(conclusion==RUNNING)show(companion,"今天就到这儿吧。梁在那儿，跑不了。");
    }
}

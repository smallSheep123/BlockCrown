package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;
import java.util.ArrayList;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.*;

/** Screen captures of the actual renderer and packets, not prerendered character art.
 * A temporary parade in an explicitly selected development world. */
final class SurveyGestures {
    private static int stage,age,row,fov,beat;
    private static long witnessed;
    private static float pitch;
    private static final List<Soldier> cast=new ArrayList<>(); // server thread only
    private static void actors(net.minecraft.server.level.ServerPlayer p,int index){
        for(var s:cast)s.discard();cast.clear();
        if(index>=6)return;
        var level=p.serverLevel();
        var ground=new FieldGround(level,CampaignData.get(p).state.seed);
        for(int n=0;n<4;n++){
            int identity=8+4*index+n;
            boolean officer=identity<24;
            double dx=(n-1.5)*1.81;
            var loc=ground.required(p.getBlockX(),p.getBlockZ()+5);
            var s=BlockCrown.SOLDIER.get().create(level);
            float angle=180-(float)Math.toDegrees(Math.atan2(dx,5));
            s.moveTo(p.getX()+dx,loc.y,loc.z,angle,0);s.setYRot(angle);s.setYHeadRot(angle);s.setYBodyRot(angle);
            s.setNoGravity(true);s.setNoAi(true);s.setInvulnerable(true);
            s.uniform(officer?1:0,officer?(identity-8)/2:identity-24,officer);
            s.occupation(officer?5:6);s.identity(identity);
            s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(officer?Items.IRON_SWORD:Portraits.keepsake(identity-24)));
            level.addFreshEntity(s);cast.add(s);
        }
    }
    static void tick(Minecraft mc){
        age++;
        if(age>720){trace("GESTURES_TIMEOUT "+stage+" / "+row);mc.stop();return;}
        if(stage==0&&mc.screen instanceof CampaignScreen&&age>30){
            var city=Realm.PLACES[1];
            Net.send("foot",city.bx(),city.bz()-93);stage=1;age=0;return;
        }
        if(stage==4&&mc.screen instanceof CampaignScreen){
            trace("GESTURES_END faces="+Long.bitCount(witnessed)+" errors="+errors);
            Survey.complete(mc);return;
        }
        if(!live(mc))return;
        if(stage==1){
            if(age<50)return;
            mc.options.hideGui=true;fov=mc.options.fov().get();mc.options.fov().set(51);
            stage=2;age=0;
        }
        if(stage==2){
            if(age==1){int index=row;drive(mc,p->actors(p,index));}
            if(age<10)return;
            int group=row;
            var members=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(8),
                    s->s.face()>=8+group*4&&s.face()<12+group*4);
            if(members.size()!=4)return;
            pitch=(float)Math.toDegrees(Math.atan2(mc.player.getEyeY()-members.get(0).getY()-1.23,5));
            look(mc,0,pitch);
            if(age<24)return;
            drive(mc,p->{for(var s:cast)s.motion(Motion.GREET);});
            stage=3;age=beat=0;return;
        }
        if(stage==3){
            look(mc,0,pitch);
            if(age==8){
                int group=row;
                int count=0;
                for(var s:mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(8))){
                    if(s.face()<8+group*4||s.face()>=12+group*4)continue;
                    if(s.gesture()==Motion.GREET&&s.gestureTime(s.tickCount)<Motion.duration(Motion.GREET)){
                        witnessed|=1L<<s.face();count++;
                    }
                }
                check(count==4,"gesture not observed in row "+row+" count="+count);
            }
            if(age%3==1&&age<36)capture("motion-"+row+"-"+(beat++));
            if(age>40){
                if(++row==6){
                    drive(mc,p->actors(p,6));mc.options.hideGui=false;mc.options.fov().set(fov);
                    check(Long.bitCount(witnessed)==24,"missing identity");
                    stage=4;Net.send("open",0,0);
                }else stage=2;
                age=0;
            }
        }
    }
}

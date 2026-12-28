package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.*;

/** Six real F5 outfits, each equipped by the normal server command on the same character.
 * Only ownership, colours and money are staged. The unmodified career run covers their acquisition. */
final class SurveyKit {
    private static final int[][] KNOWNS={{0,0,0,0,0},{1,1,1,0,5},{2,2,2,1,11},{3,3,2,2,14},{4,4,3,3,19},{5,5,3,3,18}};
    private static final String[] NAMES={"linen","quilt","mail","scales","plate","royal"};
    private static int number,age,time,fov;
    private static boolean waiting;
    private static CameraType original;
    private static HumanoidArm hand;
    static void tick(Minecraft mc){
        if(++time>2400){trace("OUTFIT_TIMEOUT "+number);mc.stop();return;}
        if(!waiting){
            if(!(mc.screen instanceof CampaignScreen))return;
            if(number==KNOWNS.length){
                trace("KIT_END photos=24 errors="+SurveyTowns.errors);
                Survey.complete(mc);return;
            }
            int id=number;
            if(++age==8){
                if(number==0){original=mc.options.getCameraType();fov=mc.options.fov().get();}
                check(Armoury.colors(mc.player)==-2,"not undressed on return");
                drive(mc,p->{
                    var c=CampaignData.get(p).state;
                    c.gold=2900;c.gear.color=id==5?cn.blockcrown.sim.Dominion.CROWN:0;
                    c.gear.grant(0,5);c.gear.grant(1,5);
                    check(!p.getPersistentData().contains(Battle.BACKUP)&&c.x==72&&c.y==147,"failed to restore");
                });
            }
            if(age==18)for(int i=0;i<4;i++)Net.send("wear",i,KNOWNS[id][i]);
            if(age==32){
                var site=Realm.PLACES[1];
                Net.send("foot",site.bx()+2,site.bz()-88);
                waiting=true;age=0;
            }
            return;
        }
        if(!live(mc))return;
        age++;
        if(age==7){
            mc.options.hideGui=true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.fov().set(52);
        }
        if(age<71)look(mc,-175,-10);else if(age<114)look(mc,5,10);else look(mc,4,-14);
        if(age==60){
            var line=KNOWNS[number];
            for(int k=0;k<4;k++)check(Armoury.get(mc.player,k)==line[k],"wrong slot="+k+" set="+number);
            int armour=mc.player.getArmorValue();
            trace("KIT "+NAMES[number]+" armour="+armour+" face="+mc.player.getModelName());
            check(armour==line[4],"wrong armour for "+NAMES[number]+" expected "+line[4]);
            check(Armoury.colors(mc.player)==(number==5?cn.blockcrown.sim.Dominion.CROWN:0),"colour");
            capture("dress-"+NAMES[number]);
        }
        if(age==71)mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if(age==110)capture("back-"+NAMES[number]);
        if(age==114){
            hand=mc.player.getMainArm();
            mc.player.setMainArm(HumanoidArm.RIGHT);
            mc.options.fov().set(71);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui=false;
        }
        if(age==135||age==162){
            var expect=age==135?HumanoidArm.RIGHT:HumanoidArm.LEFT;
            check(mc.player.getMainArm()==expect&&mc.player.getMainHandItem().isEmpty(),"hand "+expect);
            capture((age==135?"hand-":"left-")+NAMES[number]);
        }
        if(age==140)mc.player.setMainArm(HumanoidArm.LEFT);
        if(age>170){
            mc.player.setMainArm(hand);
            mc.options.setCameraType(original);mc.options.fov().set(fov);mc.options.hideGui=false;
            Net.send("open",0,0);age=0;number++;waiting=false;
        }
    }
}

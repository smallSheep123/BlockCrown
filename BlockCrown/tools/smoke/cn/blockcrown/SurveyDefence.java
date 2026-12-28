package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.client.CampaignScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import static cn.blockcrown.Survey.*;

/** Exercise the server siege from the other side and verify the same city is still ours. */
final class SurveyDefence {
    static int stage,tick;
    private static void nextStep(){tick=0;stage++;}
    static void tick(Minecraft mc){
        tick++;
        if(tick>2100){trace("DEFEND TIMEOUT "+stage);mc.options.hideGui=false;mc.stop();return;}
        if(stage==0&&tick>31&&mc.screen instanceof CampaignScreen){
            SurveyTowns.drive(mc,p->{
                Campaign c=CampaignData.get(p).state;
                c.command("oath",0,0);
                c.command("council",301,Council.page(c,301).options()[0].packet());c.career.rank=6;c.renown=90;c.gold=740;
                c.sites.get(1).lord=Dominion.HOLDER;
                c.gear.worn=new int[]{3,3,2,2,0};c.gear.color=0;
                p.getInventory().setItem(4,new ItemStack(Items.APPLE,13));
                c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                var foe=Dominion.lord(c,4);foe.count=14;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                trace("defend "+c.defence()+" guardians "+c.sites.get(1).guards()+" soldiers "+c.count());
                Net.sendView(p,c,0);
            });nextStep();return;
        }
        if(stage==1){
            if(tick==27){capture("defence-call");Net.send("fight",0,0);}
            if(tick>28&&live(mc))nextStep();
            return;
        }
        if(stage==2){
            if(mc.screen instanceof CampaignScreen&&tick>40){
                mc.options.hideGui=false;
                SurveyTowns.drive(mc,p->{
                    Campaign c=CampaignData.get(p).state;
                    int x=Realm.PLACES[1].bx(),z=Realm.PLACES[1].bz()-60;
                    boolean open=p.getServer().getLevel(Battle.DIM).getBlockState(new BlockPos(x,Terrain.atlas(c.seed).column(x,z).floor()+1,z)).isAir();
                    boolean restored=p.getInventory().getItem(4).getCount()==13&&!p.getPersistentData().contains(Battle.BACKUP);
                    var seat=c.sites.get(1);
                    boolean ok=open&&restored&&c.victories==1&&seat.lord==Dominion.HOLDER&&c.encounter<0&&c.domain.besieger(c,1)<0;
                    trace("DEFENCE_END success="+ok+" door="+open+" backpack="+restored+" wall="+seat.wall+" remaining="+seat.guards()+" "+c.message);
                });
                nextStep();return;
            }
            if(!live(mc))return;
            if(tick%60==20)SurveyFight.report(mc,tick,true);
            if(tick==54)look(mc,180,49);
            if(tick==86)capture("defence-watch");
            if(tick==96)mc.options.hideGui=true;
            if(tick==108)look(mc,180,65);
            if(tick==123)capture("defence-hoarding");
            if(tick==150){mc.options.hideGui=false;look(mc,180,75);}
            if(tick>=152&&tick%16==0)Net.send("bash",0,0);
            if(tick==194)capture("defence-stone");
            if(tick==287)capture("defence-gate");
            if(tick==524)capture("defence-charge");
            if(tick==1250){capture("defence-blocked");Net.send("open",0,0);Net.send("open",0,0);}
            return;
        }
        if(stage==3&&tick>=40){capture("defence-result");Survey.complete(mc);}
    }
}

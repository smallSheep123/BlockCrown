package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import static cn.blockcrown.Survey.*;

/** Isolated test. Leave while the shutters are still closed, then re-open that exact save. */
final class SurveyReturn {
    private static int phase,age;
    private static volatile boolean pass=true;
    private static double x,y,z;
    private static int before,silver;
    private static void step(){phase++;age=0;trace("recovery phase "+phase);}
    static void confirmScratch(Minecraft mc,String scratch){
        if(scratch==null||!scratch.equals(Survey.scratch))return;
        if(mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen screen){
            var title=screen.getTitle().getString();
            var buttons=screen.children().stream().filter(a->a instanceof net.minecraft.client.gui.components.Button)
                    .map(a->(net.minecraft.client.gui.components.Button)a).toList();
            trace("reload prompt "+title+" "+buttons.stream().map(b->b.getMessage().getString()).toList());
            // This prompt uses the language of the test installation. Accept only
            // the experimental-world warning for the fresh Survey save opened above.
            if(scratch==null||!scratch.matches("Survey[0-9]+")||buttons.size()!=2)return;
            var proceed=buttons.get(0);
            String accept=proceed.getMessage().getString(),cancel=buttons.get(1).getMessage().getString();
            boolean en=title.equals("Worlds using Experimental Settings are not supported")
                    &&accept.equals("Proceed")&&cancel.equals("Cancel");
            boolean zh=title.equals("不支持使用实验性设置的世界")&&accept.equals("继续")&&cancel.equals("取消");
            if((en||zh)&&proceed.active)proceed.onPress();
        }
    }
    static void tick(Minecraft mc,String scratch){
        age++;
        if(age>850){trace("RECOVERY TIMEOUT "+phase+" "+mc.screen);mc.options.hideGui=false;mc.stop();return;}
        switch(phase){
            case 0->{
                if(!(mc.screen instanceof CampaignScreen)||age<30)return;
                SurveyTowns.drive(mc,p->{
                    x=p.getX();y=p.getY();z=p.getZ();
                    var c=CampaignData.get(p).state;
                    c.renown=65;c.xp=80;c.gold=830;c.troops=new int[]{5,6,4,2};
                    c.company.wounded[2]=2;c.company.prisoners=2;c.command("issue",2,1);
                    c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                    c.command("invest",0,0);c.command("storm",0,0);
                    before=c.encounter;silver=c.gold;
                    p.getInventory().setItem(6,new ItemStack(Items.EMERALD,11));
                    p.getInventory().selected=6;p.experienceLevel=17;p.totalExperience=278;p.experienceProgress=.3125f;
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,4300,1));
                    p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,4500,0));
                    CampaignData.get(p).setDirty();
                    pass&=before>=0&&c.domain.siege==1;
                    var data=new CampaignData(Campaign.create(6810));
                    String longText="驿".repeat(32000);
                    data.state.log.add(longText);
                    CompoundTag record=data.save(new CompoundTag());
                    pass&=CampaignData.load(record).state.log.contains(longText);
                    trace("large save="+record.getByteArray("state").length+" siege="+c.domain.siege+" encounter="+before+" success="+pass);
                    Net.sendView(p,c,0);
                });
                step();
            }
            case 1->{
                if(age==25)Net.send("fight",0,0);
                if(live(mc))step();
            }
            case 2->{
                if(age==38)SurveyTowns.drive(mc,p->{
                    var t=p.getPersistentData().getCompound(Battle.BACKUP);
                    int shutters=t.getLongArray("shutter").length;
                    pass&=shutters>=47&&p.getActiveEffects().isEmpty()&&p.getAbsorptionAmount()==0;
                    trace("before quit shutters="+shutters+" survival effects suspended="+p.getActiveEffects().isEmpty()+" success="+pass);
                });
                if(age>73&&live(mc)){
                    step();
                    mc.level.disconnect();
                    mc.clearLevel();
                    mc.setScreen(new TitleScreen());
                }
            }
            case 3->{
                if(mc.screen instanceof TitleScreen title&&mc.getOverlay()==null&&age>58){
                    if(scratch==null||!scratch.matches("Survey[0-9]+"))throw new IllegalStateException("Not a scratch save");
                    step();mc.createWorldOpenFlows().loadLevel(title,scratch);
                }
            }
            case 4->{
                if(age%20==0)confirmScratch(mc,scratch);
                if(age%100==0)trace("waiting for restored game "+mc.screen);
                if(age>80&&mc.screen==null&&mc.player!=null&&mc.level!=null&&mc.level.dimension()==Level.OVERWORLD){
                    SurveyTowns.drive(mc,p->{
                        var c=CampaignData.get(p).state;
                        var h=p.getInventory().getSelected();
                        boolean kit=h.is(Items.EMERALD)&&h.getCount()==11&&p.getInventory().selected==6&&p.experienceLevel==17&&
                                p.totalExperience==278&&Math.abs(p.experienceProgress-.3125f)<.01&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL;
                        boolean at=p.distanceToSqr(x,y,z)<1&&!p.getPersistentData().contains(Battle.BACKUP);
                        boolean effects=p.hasEffect(MobEffects.MOVEMENT_SPEED)&&p.hasEffect(MobEffects.ABSORPTION)&&p.getAbsorptionAmount()==4;
                        boolean progress=c.encounter==before&&c.domain.siege==1&&c.gold==silver&&c.company.uses(2)&&
                                c.company.injured()==2&&c.company.prisoners==2&&c.paused;
                        boolean door=true;
                        var fort=Realm.PLACES[1];
                        for(int i=0;i<4;i++){
                            int bx=fort.bx()+(i==1?60:i==3?-60:0),bz=fort.bz()+(i==0?-60:i==2?60:0);
                            int by=Terrain.atlas(c.seed).column(bx,bz).floor()+1;
                            door&=p.getServer().getLevel(Battle.DIM).getBlockState(new BlockPos(bx,by,bz)).isAir();
                        }
                        trace("after reload items="+kit+" location="+at+" effects="+effects+" siege="+progress+" door="+door+
                                " exp="+p.totalExperience+" silver="+c.gold+" selected="+h);
                        pass&=kit&&at&&effects&&progress&&door;
                    });step();
                }
            }
            case 5->{if(age==30)Net.send("open",0,0);if(mc.screen instanceof CampaignScreen&&age>60){capture("return");step();}}
            case 6->{if(age>32){trace("RECOVERY_END success="+pass);Survey.complete(mc);}}
        }
    }
}

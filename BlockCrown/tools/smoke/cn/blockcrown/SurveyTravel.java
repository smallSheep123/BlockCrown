package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyTowns.drive;
import static cn.blockcrown.SurveyTowns.check;

/** Interact through map controls, never a direct field entry packet. */
final class SurveyTravel {
    private static int stage,age,seen;
    private static int expectedX,expectedZ;
    private static volatile ListTag inventory;
    private static volatile boolean checked;
    private static int scale;
    private static final double ZOOM=24;
    static void move(){stage++;age=0;seen=0;trace("mouse step "+stage);}
    static void keyM(){KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_M));}
    // A Forge chord must leave the unmodified chart shortcut free. Restore the
    // original binding in the same tick, including when a check fails.
    private static void checkBinding(Minecraft mc,CampaignScreen chart,boolean close){
        for(KeyMapping map:mc.options.keyMappings){
            if(!map.getName().equals("key.blockcrown.map"))continue;
            var key=map.getKey();
            var modifier=map.getKeyModifier();
            try{
                if(!close){
                    map.setKeyModifierAndCode(KeyModifier.CONTROL,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_P));
                    check(chart.keyPressed(GLFW.GLFW_KEY_P,0,0)&&mc.screen==chart,"Ctrl+P stole P");
                    chart.showPage(0);
                    map.setKeyModifierAndCode(KeyModifier.ALT,InputConstants.Type.MOUSE.getOrCreate(3));
                    chart.mouseClicked(3,3,3);
                    check(mc.screen==chart,"Alt+Mouse4 stole Mouse4");
                }
                map.setKeyModifierAndCode(KeyModifier.SHIFT,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F7));
                boolean handled=chart.keyPressed(GLFW.GLFW_KEY_F7,0,close?GLFW.GLFW_MOD_SHIFT:0);
                check(handled&&(close?mc.screen==null:mc.screen==chart),close?"Shift+F7 did not close":"Shift+F7 stole F7");
                trace("TRAVEL_KEYS "+(close?"Shift+F7 close":"Ctrl+P, Alt+Mouse4, Shift+F7 pass-through"));
            }finally{
                map.setKeyModifierAndCode(modifier,key);
            }
            return;
        }
        check(false,"map binding missing");
    }
    static void point(CampaignScreen chart,boolean own,int button){
        double w=chart.width,h=chart.height;
        double mx=w/2,my=42+(h-81)/2;
        double pixels=ZOOM*Math.min((w-8)/Terrain.W,(h-81)/Terrain.H);
        int ch=(int)Math.round(pixels*Terrain.H),cw=(int)Math.round(pixels*Terrain.W);
        if(own){mx-=18;my-=3;}
        else{
            var start=Realm.PLACES[0];
            int left=4+(int)Math.round((w-8)/2-(start.x()+.5)*cw/Terrain.W);
            int top=42+(int)Math.round((h-81)/2-(start.y()+.5)*ch/Terrain.H);
            mx=left+(77.3125+.5)*cw/Terrain.W;
            my=top+(142.25+.5)*ch/Terrain.H;
            expectedX=Terrain.blockX(77.3125);expectedZ=Terrain.blockZ(142.25);
            trace("aim "+expectedX+" "+expectedZ+" at "+mx+" "+my);
        }
        check(chart.mouseClicked(mx,my,button),"mouse down");
        check(chart.mouseReleased(mx,my,button),"mouse up");
        move();
    }
    static void zoom(CampaignScreen chart){
        chart.showPage(0);
        chart.mouseScrolled(chart.width*.5,chart.height*.5,14);
        chart.keyPressed(GLFW.GLFW_KEY_F,0,0);
    }
    static void tick(Minecraft mc){
        age++;
        if(age>450){trace("TRAVEL_TIMEOUT "+stage);mc.stop();return;}
        if(stage==6){
            if(age==4&&mc.screen==null)keyM();
            if(age>=9&&mc.screen instanceof CampaignScreen chart){
                check(chart.keyPressed(GLFW.GLFW_KEY_M,0,0)&&mc.screen==null,"M did not close after rebind");
                trace("TRAVEL_END errors="+SurveyTowns.errors);Survey.complete(mc);
            }
            return;
        }
        if(stage==1||stage==3){
            if(!live(mc))return;
            int t=++seen;
            if(t==29){
                int bx=mc.player.getBlockX(),bz=mc.player.getBlockZ();
                trace("arrived "+bx+" "+bz+" requested "+expectedX+" "+expectedZ+" armor="+mc.player.getArmorValue());
                check(Math.abs(bx-expectedX)<=1&&Math.abs(bz-expectedZ)<=1,"projection");
                check(mc.player.getArmorValue()==19,"armour is not live");
                check(!mc.player.getInventory().contains(new ItemStack(Items.APPLE)),"backpack leak");
                check(mc.gameMode.getPlayerMode()==GameType.ADVENTURE,"adventure guard");
            }
            if(t==64){
                capture(stage==1?"mouse-local":"mouse-remote");
                if(stage==1)drive(mc,p->{
                    var g=new FieldGround(p.serverLevel(),CampaignData.get(p).state.seed);
                    var at=g.required(Realm.PLACES[0].bx(),Realm.PLACES[0].bz()+7);
                    p.teleportTo(at.x,at.y,at.z);
                });
            }
            if(t==96){keyM();move();}
            return;
        }
        if(!(mc.screen instanceof CampaignScreen chart))return;
        int t=++seen;
        if(stage==0){
            if(t==10){
                scale=mc.options.guiScale().get();
                capture("road-atlas");
                drive(mc,p->{
                    var c=CampaignData.get(p).state;
                    c.gold=1750;
                    p.getInventory().setItem(7,new ItemStack(Items.APPLE,7));p.getInventory().selected=7;
                    p.experienceLevel=13;p.totalExperience=205;p.experienceProgress=.375f;
                    p.getFoodData().setFoodLevel(16);
                    inventory=p.getInventory().save(new ListTag());
                });
                chart.keyPressed(GLFW.GLFW_KEY_I,0,0);
            }
            if(t==31){capture("road-linen");Net.send("wear",0,4);Net.send("wear",1,4);
                Net.send("wear",2,3);Net.send("wear",3,3);Net.send("wear",4,2);}
            if(t==59){capture("road-plate");chart.mouseClicked(chart.width*.5+209,chart.height*.5-118,0);}
            if(t==76){capture("road-ash-lance");zoom(chart);}
            if(t==100){
                expectedX=Realm.PLACES[0].bx();expectedZ=Realm.PLACES[0].bz();
                capture("road-mouse-focus");point(chart,true,0);
            }
            return;
        }
        if(stage==2||stage==4){
            if(t==7)drive(mc,p->{
                var c=CampaignData.get(p).state;
                trace("returned "+c.x+" "+c.y+" xp="+p.experienceLevel+" slot="+p.getInventory().selected+
                      " pack="+inventory.equals(p.getInventory().save(new ListTag()))+" mode="+p.gameMode.getGameModeForPlayer()+" food="+p.getFoodData().getFoodLevel());
                check(c.x==Realm.PLACES[0].x()&&c.y==Realm.PLACES[0].y()+7./Terrain.SCALE,"physical walk or survey changed army unexpectedly");
                check(inventory.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==7,"inventory not restored");
                check(p.experienceLevel==13&&p.totalExperience==205&&p.experienceProgress==.375f,"XP not restored");
                check(p.getFoodData().getFoodLevel()==16,"hunger not restored");
                check(p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL,"wrong realm");
                check(!p.getPersistentData().contains(Battle.BACKUP),"stale trip");
            });
            if(t==20){
                zoom(chart);
                // Pan just the seven walked blocks back to the plaza.
                double pixels=ZOOM*Math.min((chart.width-8.)/Terrain.W,(chart.height-81.)/Terrain.H);
                double pan=7.*Math.round(pixels*Terrain.H)/(Terrain.H*Terrain.SCALE);
                chart.mouseClicked(chart.width/2,chart.height/2,2);
                chart.mouseDragged(chart.width/2,chart.height/2+pan,2,0,pan);
                chart.mouseReleased(chart.width/2,chart.height/2,2);
            }
            if(t==37)point(chart,false,stage==2?0:1);
            return;
        }
        if(stage==5){
            if(t==13)drive(mc,p->{
                var c=CampaignData.get(p).state;
                trace("march to "+c.targetX+" "+c.targetY+" path="+c.path.size()+" from="+c.x+" "+c.y);
                check(c.targetX==77&&c.targetY==142&&!c.path.isEmpty(),"right click did not march");
                checked=true;
            });
            if(t==18)chart.keyPressed(GLFW.GLFW_KEY_SPACE,0,0);
            if(t==23){capture("road-mouse-march");chart.keyPressed(GLFW.GLFW_KEY_J,0,0);}
            if(t==32){mc.options.guiScale().set(4);mc.resizeDisplay();}
            if(t==54){trace("compact "+chart.width+"x"+chart.height);capture("road-small-duty");chart.showPage(7);}
            if(t==63){capture("road-small-seal");chart.showPage(5);}
            if(t==74){capture("road-small-kit");chart.showPage(1);}
            if(t==87){capture("road-small-army");chart.showPage(0);}
            if(t==101){
                capture("road-small-map");
                // Exercise compact layouts without changing the desktop resolution.
                chart.resize(mc,384,288);
            }
            if(t==105)check(chart.mouseClicked(chart.width-64,27,0),"full map");
            if(t==110){
                trace("compact chart "+chart.width+"x"+chart.height);
                capture("compact-overview");chart.showPage(12);
            }
            if(t==121){capture("compact-dialogue");chart.showPage(20);}
            if(t==131){capture("compact-noble");chart.showPage(9);}
            if(t==139)chart.keyPressed(GLFW.GLFW_KEY_LEFT,0,0);
            if(t==149){capture("compact-atlas");chart.showPage(7);}
            if(t==157)check(chart.mouseClicked(308,76,0),"compact diplomacy");
            if(t==167){capture("compact-treaties");check(chart.mouseClicked(341,235,0),"compact nations page");}
            if(t==177){
                capture("compact-kingdoms");
                chart.resize(mc,320,240);chart.showPage(9);
            }
            if(t==190){capture("tiny-atlas");chart.showPage(20);}
            if(t==201){capture("tiny-dialogue");chart.showPage(0);}
            if(t==211){
                capture("tiny-map");mc.options.guiScale().set(scale);mc.resizeDisplay();
                checkBinding(mc,chart,false);
            }
            if(t==226){
                capture("map-serif");
                check(chart.mouseClicked(10,8,0),"font control");
            }
            if(t==242)capture("map-pixel");
            if(t>250&&checked){checkBinding(mc,chart,true);move();}
        }
    }
}

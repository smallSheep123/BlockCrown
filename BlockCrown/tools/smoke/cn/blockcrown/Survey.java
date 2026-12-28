package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.item.*;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EquipmentSlot;
import org.lwjgl.glfw.GLFW;

/** Isolated worlds only. Driven by the explicit development flag in Smoke. */
public final class Survey {
    private static int step,age,total,snapshots;
    private static final long SEED=143748L;
    static String scratch;
    // One JVM can exercise distinct scenarios. They share code, never worlds.
    private static final String[] route=System.getProperty("blockcrown.survey","field").split("[+]");
    private static int index;
    private static String mode=route[0];
    private static boolean closing;
    static void complete(Minecraft mc){
        if(closing)return;
        trace("COMPLETED "+mode+" in "+total+" ticks");
        if(index+1==route.length){mc.stop();return;}
        closing=true;
    }
    private static void reset(Minecraft mc){
        if(mc.level!=null)mc.level.disconnect();
        mc.clearLevel();
        mc.setScreen(new TitleScreen());
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        mc.options.hideGui=false;
        net.minecraft.client.KeyMapping.releaseAll();
        total=step=age=snapshots=frame=0;
        closing=false;mode=route[++index];
        System.setProperty("blockcrown.survey",mode);
        SurveyTowns.errors=0;
    }
    private static long started;
    static void trace(String text){System.out.println("[SURVEY] "+text);}
    static void next(){age=0;trace("step "+(++step));}
    static void capture(String key){
        Minecraft mc=Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory,"v3-"+key+".png",mc.getMainRenderTarget(),m->trace(m.getString()));snapshots++;
    }
    // Optional silent reel of the scratch encounters. Limit the source to
    // the generated field. Never record a menu or the surrounding desktop.
    private static final boolean filming=Boolean.getBoolean("blockcrown.reel");
    private static int strip;
    private static void reel(Minecraft mc){
        if(!filming||strip>=240||!live(mc)||mc.getOverlay()!=null)return;
        boolean view=switch(mode){
            case "skirmish"->mc.options.hideGui;
            case "escort"->mc.options.hideGui&&mc.getCameraEntity()!=mc.player;
            case "cover","echoes","ward","captain"->true;
            default->false;
        };
        if(view){
            String file=String.format(java.util.Locale.ROOT,"v3-reel-%s-%03d.png",mode,strip++);
            Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),ignored->{});
        }
    }
    static void look(Minecraft mc,float yaw,float pitch) {
        mc.player.setYRot(yaw);mc.player.setYHeadRot(yaw);mc.player.setXRot(pitch);
    }
    static void enter(int x,int z){
        trace("enter "+x+" "+z);started=System.nanoTime();Net.send("foot",x,z);next();
    }
    static void view(Minecraft mc,int dx,int dz){
        var city=Realm.PLACES[1];
        int x=city.bx()+dx,z=city.bz()+dz;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var p=server.getPlayerList().getPlayers().get(0);
            var ground=new FieldGround(p.serverLevel(),SEED);
            var at=ground.required(x,z);
            p.teleportTo(at.x,at.y,at.z);
        });
    }
    static void exit(){Net.send("open",0,0);next();}
    static boolean live(Minecraft mc){return mc.level!=null&&mc.level.dimension()==Battle.DIM&&mc.player!=null&&mc.screen==null;}
    static void report(Minecraft mc) {
        var p=mc.player;
        var col=Terrain.atlas(SEED).column(p.getBlockX(),p.getBlockZ());
        trace("ground "+p.blockPosition()+" footY="+(col.floor()+1)+" time="+(System.nanoTime()-started)/1000000+"ms fps="+mc.getFps());
    }
    static void company(Minecraft mc,boolean nobles){
        var serv=mc.getSingleplayerServer();
        serv.execute(()->{
            var p=serv.getPlayerList().getPlayers().get(0);
            var level=p.serverLevel();
            for(var actor:level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(18)))actor.discard();
            var ground=new FieldGround(level,SEED);
            int total=nobles?8:7;
            for(int i=0;i<total;i++){
                int x=p.getBlockX()+2*i-(total-1),z=p.getBlockZ()+(nobles?9:7);
                var at=ground.required(x,z);
                Soldier man=BlockCrown.SOLDIER.get().create(level);
                float yaw=180-(i-(total-1)/2f)*11;
                man.moveTo(at.x,at.y,at.z,yaw,0);
                man.setYHeadRot(yaw);man.setYBodyRot(yaw);
                man.setNoAi(true);
                man.setInvulnerable(true);
                man.uniform(i%4,nobles?i/2:0,nobles);
                man.occupation(nobles?5:i==4?2:i==5?3:i==6?4:0);
                man.identity(nobles?i+8:i);
                man.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(nobles?Items.IRON_SWORD:i==0?Items.WOODEN_SWORD:
                    i==1?Items.IRON_SWORD:i==2?Items.BOW:i==3?Armoury.LANCE.get():i==4?Items.EMERALD:i==5?Items.PAPER:Items.BREAD));
                if(!nobles&&i==1)man.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
                level.addFreshEntity(man);
            }
            trace("parade "+nobles+" armor="+p.getArmorValue());
        });
    }
    private static int frame;
    static void court(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen chart)){
            if(step==3&&age>19)mc.stop();
            return;
        }
        int count=++frame;
        if(count==34){capture("four");chart.showPage(6);}
        if(count==48){capture("oath");Net.send("oath",0,0);}
        if(count==70){
            capture("letter");
            Campaign c=(Campaign)SurveyFaces.read(chart,"c");
            Net.send("council",301,cn.blockcrown.sim.Council.page(c,301).options()[0].packet());
            chart.showPage(6);
        }
        if(count==85){capture("service");chart.mouseClicked(chart.width/2+56,chart.height/2-105,0);}
        if(count==98){capture("lords");chart.showPage(7);}
        if(count==110){capture("dominion");chart.mouseClicked(chart.width/2+130,chart.height/2-105,0);}
        if(count==124){capture("diplomacy");chart.showPage(0);chart.keyPressed(GLFW.GLFW_KEY_V,0,0);}
        if(count==150){capture("raised");chart.keyPressed(GLFW.GLFW_KEY_E,0,0);}
        if(count==169){capture("turned");chart.keyPressed(GLFW.GLFW_KEY_V,0,0);chart.showPage(1);}
        if(count==181){capture("army");chart.showPage(2);}
        if(count==197){capture("buy");chart.showPage(3);}
        if(count==210){capture("quest");chart.showPage(4);}
        if(count==228){capture("log");chart.showPage(0);}
        if(count==233)chart.mouseClicked(chart.width-63,28,0);
        if(count==245){
            capture("overview");
            SurveyTowns.drive(mc,p->{
                var c=CampaignData.get(p).state;
                c.gold=650;c.xp=50;
                c.troops=new int[]{4,5,3,1};
                c.company.wounded=new int[]{2,1,0,1};c.company.prisoners=5;
                c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                Net.sendView(p,c,0);
            });
            chart.showPage(1);
        }
        int panel=Math.min(254,Math.max(207,chart.width/3));
        int left=chart.width-panel+4,top=64+Math.max(2,(chart.height-77-312)/2);
        int third=(panel-20)/3;
        if(count==258)chart.mouseClicked(left+third+22,top+7,0);
        if(count==270){
            capture("issue-start");
            int height=Math.min(312,chart.height-81);
            int pitch=Math.min(38,(height-73)/4);
            chart.mouseClicked(left+panel-41,top+32+pitch+pitch/2,0);
        }
        if(count==283){capture("issue");chart.mouseClicked(left+third*2+29,top+8,0);}
        if(count==294){
            capture("casualties");
            SurveyTowns.drive(mc,p->{
                var c=CampaignData.get(p).state;
                trace("issue="+c.company.issued+" wages="+c.wages()+" silver="+c.gold+" xp="+c.xp);
            });
            Net.send("treat",0,0);Net.send("ransom",0,0);
        }
        if(count==309){
            capture("discharged");
            SurveyTowns.drive(mc,p->{
                var c=CampaignData.get(p).state;
                trace("issue_end success="+(c.company.issued==2&&c.gold==578&&c.count()==17&&c.company.prisoners==0&&c.company.injured()==0)+" silver="+c.gold+" men="+c.count());
            });
        }
        if(count==316)chart.showPage(9);
        if(count==329){capture("gazetteer");chart.keyPressed(GLFW.GLFW_KEY_LEFT,0,0);}
        if(count==342){capture("south");chart.showPage(12);}
        if(count==354){capture("correspondent");chart.showPage(20);}
        if(count==366){capture("peer");chart.keyPressed(GLFW.GLFW_KEY_LEFT,0,0);}
        if(count==378){capture("chancellor");chart.mouseClicked(chart.width/2-147,chart.height/2-138,0);}
        if(count==390)capture("roster");
        if(count>400){trace("COURT_END photos="+snapshots);complete(mc);}
    }
    // These scenarios stay at step 2 while their own state machines run.
    // The overall per-world tick limit still applies.
    private static boolean testedPick;
    private static boolean ownsClock(String test){
        return switch(test){
            case "relay" -> true;
            case "roads","tourdesk" -> true;
            case "charters" -> true;
            case "courtship","homestead","doorstep","single","residents" -> true;
            case "portwatch" -> true;
            case "towns","fronts","defend","return","villages","life","tales","travel",
                 "harbour","civic","gestures","drill","kit","colours","liveries","faces",
                 "greetings","arrows","echoes","school","skirmish","cover","escort",
                 "firecrew","reliefwatch","columncontact","blockade",
                 "company","ward","captain","footwork","thread","offices","chapters","council","mission","career","roster","kin","talents","enterprise","shore","generations","home","fair","diplomacy","plain80","brigade80","legibility","professions","quarters","volley","toll","words","wallvoices","grapple","shelter","windlass","fieldmarks","vista","brand","counters","stairs","cargo","matters","deckfire","latch","wreck","oaths","marketaccess","returnmarch","wages","rolls","table","beacon","courage","intercept","shielddeck","gunners","trades","gatehouse","gangway","postern","wishes","hoarding","ties","mantlet","exchange","march","ramparttalk","orders","oar","hail","rampart","commissions","quay","entourage","column","ladders","brief","tack","attrition","index","woodline","payroll","helm","breach","wagon","parole","restitution","transit","spotter","specialists","armour","battery","training","fortsupply","smith","governor","raid","seahelp","barracks","redoubt","patrol","signals","wards","family","receipts","lineup","tourney","cavalry","parley","sortie","engines","naval","ranks","withdraw","repost","reports","waymarks","growth","reunions","dispatch","service","comrades","writs","supply","sagas","trail","shoal","sail","traces","crosscheck","warrants","alarm","captured","depart","blueflag","recalled","archives","witnesses","track","escapes","oaks","crossroads","cavalcade" -> true;
            default -> test.startsWith("fight")||test.startsWith("ride");
        };
    }
    static void tick(Minecraft mc){
        if(closing){reset(mc);return;}
        if(total==0){
            System.setProperty("blockcrown.survey",mode);
            strip=0;trace("BEGIN_TEST "+mode);
        }
        if(++total>(SurveySagas.owns(mode)?32000:mode.equals("life")?16000:mode.equals("villages")?13000:7900)||age>600&&step>1&&!ownsClock(mode)){
            trace("TIMEOUT "+mode+" step="+step+" "+mc.screen);
            mc.stop();
            return;
        }
        age++;
        if(step==0){
            if(mc.screen instanceof TitleScreen&&mc.getOverlay()==null&&age>29){
                next();
                var settings=new LevelSettings("Marches Test",GameType.SURVIVAL,false,Difficulty.NORMAL,false,new GameRules(),WorldDataConfiguration.DEFAULT);
                scratch="Survey"+System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(scratch,settings,
                    new WorldOptions(mode.equals("brand")?143752L:mode.equals("sail")||mode.equals("tack")?143749L:SEED,false,false),r->r.registryOrThrow(Registries.WORLD_PRESET).get(WorldPresets.FLAT).createWorldDimensions());
            }
            return;
        }
        if(step==1){
            if(mc.player!=null&&mc.screen==null&&mc.player.onGround()&&age>42){
                next();if(!mode.equals("ledger"))Net.send("open",0,0);
            }
            return;
        }
        reel(mc);
        if(mode.equals("offices")){
            if(!testedPick){SurveyGreetingPick.check(mc.level);testedPick=true;}
            SurveyOffices.tick(mc);return;
        }
        if(SurveySagas.owns(mode)){SurveySagas.tick(mc,mode);return;}
        if(mode.equals("mission")){SurveyMission.tick(mc);return;}
        if(mode.equals("chapters")){SurveyChapters.tick(mc);return;}
        if(mode.equals("council")){SurveyCouncil.tick(mc);return;}
        if(mode.equals("waymarks")){SurveyWaymarks.tick(mc);return;}
        if(mode.equals("growth")){SurveyGrowth.tick(mc);return;}
        if(mode.equals("reunions")){SurveyChapters.reunions(mc);return;}
        if(mode.equals("dispatch")){SurveyDispatch.tick(mc);return;}
        if(mode.equals("engines")){SurveyEngines.tick(mc);return;}
        if(mode.equals("sortie")){SurveySortie.tick(mc);return;}
        if(mode.equals("cavalry")){SurveyCavalry.tick(mc);return;}
        if(mode.equals("enterprise")){SurveyEnterprise.tick(mc);return;}
        if(mode.equals("tourney")){SurveyTourney.tick(mc);return;}
        if(mode.equals("lineup")){SurveyLineup.tick(mc);return;}
        if(mode.equals("receipts")){SurveyReceipts.tick(mc);return;}
        if(mode.equals("family")){SurveyFamily.tick(mc);return;}
        if(mode.equals("wards")){SurveyWards.tick(mc);return;}
        if(mode.equals("signals")){SurveySignals.tick(mc);return;}
        if(mode.equals("patrol")){SurveyPatrol.tick(mc);return;}
        if(mode.equals("redoubt")){SurveyRedoubt.tick(mc);return;}
        if(mode.equals("barracks")){SurveyBarracks.tick(mc);return;}
        if(mode.equals("seahelp")){SurveySeaHelp.tick(mc);return;}
        if(mode.equals("raid")){SurveyRaid.tick(mc);return;}
        if(mode.equals("governor")){SurveyGovernor.tick(mc);return;}
        if(mode.equals("smith")){SurveySmith.tick(mc);return;}
        if(mode.equals("fortsupply")){SurveyFortSupply.tick(mc);return;}
        if(mode.equals("training")){SurveyTraining.tick(mc);return;}
        if(mode.equals("battery")){SurveyBattery.tick(mc);return;}
        if(mode.equals("armour")){SurveyArmour.tick(mc);return;}
        if(mode.equals("specialists")){SurveySpecialists.tick(mc);return;}
        if(mode.equals("spotter")){SurveySpotter.tick(mc);return;}
        if(mode.equals("transit")){SurveyTransit.tick(mc);return;}
        if(mode.equals("restitution")){SurveyRestitution.tick(mc);return;}
        if(mode.equals("parole")){SurveyParole.tick(mc);return;}
        if(mode.equals("wagon")){SurveyWagon.tick(mc);return;}
        if(mode.equals("breach")){SurveyBreach.tick(mc);return;}
        if(mode.equals("helm")){SurveyHelm.tick(mc);return;}
        if(mode.equals("woodline")){SurveyWoodline.tick(mc);return;}
        if(mode.equals("payroll")){SurveyPayroll.tick(mc);return;}
        if(mode.equals("attrition")){SurveyAttrition.tick(mc);return;}
        if(mode.equals("index")){SurveyIndex.tick(mc);return;}
        if(mode.equals("tack")){SurveyTack.tick(mc);return;}
        if(mode.equals("brief")){SurveyBrief.tick(mc);return;}
        if(mode.equals("ladders")){SurveyLadders.tick(mc);return;}
        if(mode.equals("column")){SurveyColumn.tick(mc);return;}
        if(mode.equals("entourage")){SurveyEntourage.tick(mc);return;}
        if(mode.equals("quay")){SurveyQuay.tick(mc);return;}
        if(mode.equals("commissions")){SurveyCommissions.tick(mc);return;}
        if(mode.equals("rampart")){SurveyRampart.tick(mc);return;}
        if(mode.equals("hail")){SurveyHail.tick(mc);return;}
        if(mode.equals("oar")){SurveyOar.tick(mc);return;}
        if(mode.equals("orders")){SurveyOrders.tick(mc);return;}
        if(mode.equals("ramparttalk")){SurveyRampartTalk.tick(mc);return;}
        if(mode.equals("march")){SurveyMarch.tick(mc);return;}
        if(mode.equals("exchange")){SurveyExchange.tick(mc);return;}
        if(mode.equals("mantlet")){SurveyMantlet.tick(mc);return;}
        if(mode.equals("ties")){SurveyTies.tick(mc);return;}
        if(mode.equals("residents")){SurveyResidents.tick(mc);return;}
        if(mode.equals("single")){SurveySingle.tick(mc);return;}
        if(mode.equals("doorstep")){SurveyDoorstep.tick(mc);return;}
        if(mode.equals("homestead")){SurveyHomestead.tick(mc);return;}
        if(mode.equals("courtship")){SurveyCourtship.tick(mc);return;}
        if(mode.equals("hoarding")){SurveyHoarding.tick(mc);return;}
        if(mode.equals("wishes")){SurveyWishes.tick(mc);return;}
        if(mode.equals("postern")){SurveyPostern.tick(mc);return;}
        if(mode.equals("gangway")){SurveyGangway.tick(mc);return;}
        if(mode.equals("gatehouse")){SurveyGatehouse.tick(mc);return;}
        if(mode.equals("trades")){SurveyTrades.tick(mc);return;}
        if(mode.equals("gunners")){SurveyGunners.tick(mc);return;}
        if(mode.equals("shielddeck")){SurveyShieldDeck.tick(mc);return;}
        if(mode.equals("intercept")){SurveyInterception.tick(mc);return;}
        if(mode.equals("courage")){SurveyCourage.tick(mc);return;}
        if(mode.equals("rolls")){SurveyRolls.tick(mc);return;}
        if(mode.equals("table")){SurveyTable.tick(mc);return;}
        if(mode.equals("beacon")){SurveyBeacon.tick(mc);return;}
        if(mode.equals("wages")){SurveyWages.tick(mc);return;}
        if(mode.equals("returnmarch")){SurveyReturnMarch.tick(mc);return;}
        if(mode.equals("marketaccess")){SurveyMarketAccess.tick(mc);return;}
        if(mode.equals("wreck")){SurveyWreck.tick(mc);return;}
        if(mode.equals("oaths")){SurveyOaths.tick(mc);return;}
        if(mode.equals("latch")){SurveyLatch.tick(mc);return;}
        if(mode.equals("deckfire")){SurveyDeckFire.tick(mc);return;}
        if(mode.equals("matters")){SurveyMatters.tick(mc);return;}
        if(mode.equals("cargo")){SurveyCargo.tick(mc);return;}
        if(mode.equals("stairs")){SurveyStairs.tick(mc);return;}
        if(mode.equals("brand")){SurveyBrand.tick(mc);return;}
        if(mode.equals("counters")){SurveyCounters.tick(mc);return;}
        if(mode.equals("vista")){SurveyVista.tick(mc);return;}
        if(mode.equals("fieldmarks")){SurveyFieldMarks.tick(mc);return;}
        if(mode.equals("relay")){SurveyRelay.tick(mc);return;}
        if(mode.equals("roads")){SurveyRoads.tick(mc);return;}
        if(mode.equals("tourdesk")){SurveyTourneyDesk.tick(mc);return;}
        if(mode.equals("windlass")){SurveyWindlass.tick(mc);return;}
        if(mode.equals("shelter")){SurveyShelter.tick(mc);return;}
        if(mode.equals("grapple")){SurveyGrapple.tick(mc);return;}
        if(mode.equals("words")){SurveyWords.tick(mc);return;}
        if(mode.equals("wallvoices")){SurveyWallVoices.tick(mc);return;}
        if(mode.equals("firecrew")){SurveyFirecrew.tick(mc);return;}
        if(mode.equals("reliefwatch")){SurveyReliefWatch.tick(mc);return;}
        if(mode.equals("columncontact")){SurveyColumnContact.tick(mc);return;}
        if(mode.equals("blockade")){SurveyBlockade.tick(mc);return;}
        if(mode.equals("toll")){SurveyToll.tick(mc);return;}
        if(mode.equals("volley")){SurveyVolley.tick(mc);return;}
        if(mode.equals("charters")){SurveyCharters.tick(mc);return;}
        if(mode.equals("portwatch")){SurveyPortwatch.tick(mc);return;}
        if(mode.equals("quarters")){SurveyQuarters.tick(mc);return;}
        if(mode.equals("professions")){SurveyProfessions.tick(mc);return;}
        if(mode.equals("legibility")){SurveyLegibility.tick(mc);return;}
        if(mode.equals("plain80")){SurveyRegiment.tick(mc);return;}
        if(mode.equals("brigade80")){SurveyRegiment.tick(mc);return;}
        if(mode.equals("diplomacy")){SurveyDiplomacy.tick(mc);return;}
        if(mode.equals("home")){SurveyStay.tick(mc);return;}
        if(mode.equals("fair")){SurveyFair.tick(mc);return;}
        if(mode.equals("generations")){SurveyGenerations.tick(mc);return;}
        if(mode.equals("shore")){SurveyShore.tick(mc);return;}
        if(mode.equals("talents")){SurveyTalents.tick(mc);return;}
        if(mode.equals("kin")){SurveyKin.tick(mc);return;}
        if(mode.equals("parley")){SurveyParley.tick(mc);return;}
        if(mode.equals("naval")){SurveyNaval.tick(mc);return;}
        if(mode.equals("roster")){SurveyRoster.tick(mc);return;}
        if(mode.equals("withdraw")){SurveyRanks.withdraw(mc);return;}
        if(mode.equals("reports")){SurveyReports.tick(mc);return;}
        if(mode.equals("repost")){SurveyRepost.tick(mc);return;}
        if(mode.equals("ranks")){SurveyRanks.tick(mc);return;}
        if(mode.equals("career")){SurveyCareer.tick(mc);return;}
        if(mode.equals("comrades")){SurveyComrades.tick(mc);return;}
        if(mode.equals("writs")){SurveyWrits.tick(mc);return;}
        if(mode.equals("supply")){SurveySupply.tick(mc);return;}
        if(mode.equals("ledger")){SurveyLedger.tick(mc);return;}
        if(mode.equals("service")){SurveyService.tick(mc);return;}
        if(mode.equals("lance")||mode.equals("brace")){SurveyLance.tick(mc,mode.equals("brace"));return;}
        if(mode.equals("gestures")){SurveyGestures.tick(mc);return;}
        if(mode.equals("skirmish")){SurveySkirmish.tick(mc);return;}
        if(mode.equals("sight")){SurveySight.tick(mc);return;}
        if(mode.equals("escort")){SurveyEscort.tick(mc);return;}
        if(mode.equals("ward")){SurveyWard.tick(mc);return;}
        if(mode.equals("captain")){SurveyCaptain.tick(mc);return;}
        if(mode.equals("company")){SurveyCompany.tick(mc);return;}
        if(mode.equals("footwork")){SurveyFootwork.tick(mc);return;}
        if(mode.equals("continuity")){SurveyContinuity.tick(mc);return;}
        if(mode.equals("cover")){SurveyCover.tick(mc);return;}
        if(mode.equals("school")){SurveySchool.tick(mc);return;}
        if(mode.equals("arrows")){SurveyArchery.tick(mc);return;}
        if(mode.equals("echoes")){SurveyAftermath.tick(mc);return;}
        if(mode.equals("drill")){SurveyTactics.tick(mc);return;}
        if(mode.equals("harbour")){SurveyHarbour.tick(mc);return;}
        if(mode.equals("civic")){SurveyCivic.tick(mc);return;}
        if(mode.equals("tales")||mode.equals("thread")){SurveyTales.tick(mc);return;}
        if(mode.equals("kit")){SurveyKit.tick(mc);return;}
        if(mode.equals("colours")){SurveyColours.tick(mc);return;}
        if(mode.equals("liveries")){SurveyLiveries.tick(mc);return;}
        if(mode.equals("faces")){SurveyFaces.tick(mc);return;}
        if(mode.equals("greetings")){SurveyGreetings.tick(mc);return;}
        if(mode.equals("life")){SurveyLife.tick(mc);return;}
        if(mode.startsWith("ride")){SurveyRide.tick(mc,mode.equals("ridehud"));return;}
        if(mode.equals("villages")){SurveyVillages.tick(mc);return;}
        if(mode.equals("return")){SurveyReturn.tick(mc,scratch);return;}
        if(mode.equals("defend")){SurveyDefence.tick(mc);return;}
        if(mode.startsWith("fight")){SurveyFight.tick(mc,mode);return;}
        if(mode.equals("travel")){SurveyTravel.tick(mc);return;}
        if(mode.equals("towns")||mode.equals("fronts")){SurveyTowns.tick(mc);return;}
        if(mode.equals("court")){court(mc);return;}
        if(age==20&&live(mc))report(mc);
        switch(step){
            case 2 -> {
                if(!(mc.screen instanceof CampaignScreen screen))return;
                if(age==36){capture("map");screen.showPage(5);}
                if(age==52){
                    capture("kit-before");
                    var serv=mc.getSingleplayerServer();
                    serv.execute(()->CampaignData.get(serv.getPlayerList().getPlayers().get(0)).state.gold=1700);
                }
                if(age==59){
                    Net.send("wear",0,4);Net.send("wear",1,4);
                    Net.send("wear",2,3);Net.send("wear",3,3);Net.send("wear",4,2);
                }
                if(age==85){capture("kit-after");screen.showPage(0);}
                if(age>=97)enter(Terrain.blockX(72),Terrain.blockZ(147));
            }
            case 3 -> {
                if(!live(mc))return;
                if(age==90){capture("village");report(mc);look(mc,180,-4);}
                if(age==125)capture("village-reverse");
                if(age==130){
                    mc.options.hideGui=true;
                    SurveyTowns.drive(mc,p->{
                        var v=Realm.PLACES[0];var map=Terrain.atlas(SEED);
                        p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
                        p.teleportTo(v.bx()-61,map.grade(0)+25,v.bz()-52);
                    });
                }
                if(age>140)look(mc,-48,20);
                if(age==213)capture("harvest");
                if(age>=218){
                    mc.options.hideGui=false;
                    SurveyTowns.drive(mc,p->{p.getAbilities().mayfly=false;p.getAbilities().flying=false;p.onUpdateAbilities();});
                    exit();
                }
            }
            case 4 -> {
                if(mc.screen instanceof CampaignScreen&&age>30) {
                    int row=143,x=Terrain.atlas(SEED).crossingX(row);
                    enter(Terrain.blockX(x)-42,Terrain.blockZ(row));
                }
            }
            case 5 -> {
                if(!live(mc))return;
                if(age<80)look(mc,-90,2);
                if(age>=110){report(mc);capture("bridge");exit();}
            }
            case 6 -> {
                if(mc.screen instanceof CampaignScreen&&age>26)enter(Terrain.blockX(120),Terrain.blockZ(72)-101);
            }
            case 7 -> {
                if(!live(mc))return;
                if(age==35)mc.options.hideGui=true;
                if(age<119)look(mc,0,-16);
                if(age==120){report(mc);capture("gate");}
                if(age==125)view(mc,0,-74);
                if(age>136&&age<169)look(mc,-8,-26);
                if(age==170)capture("arch");
                if(age==176)view(mc,0,-40);
                if(age>182&&age<217)look(mc,158,-20);
                if(age==218)capture("court");
                if(age==222)view(mc,-34,-30);
                if(age>230&&age<274)look(mc,-26,-9);
                if(age==275)capture("town");
                if(age==282){
                    var server=mc.getSingleplayerServer();
                    var b=Realm.PLACES[1];
                    server.execute(()->{
                        var p=server.getPlayerList().getPlayers().get(0);
                        int prev=-9999;
                        for(int d=-88;d<=88;d++){
                            int y=Terrain.atlas(SEED).column(b.bx(),b.bz()+d).floor();
                            var pos=new net.minecraft.core.BlockPos(b.bx(),y+1,b.bz()+d);
                            int dy=p.level().getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.StairBlock?1:0;
                            for(int i=dy;i<3+dy;i++)if(!p.level().getBlockState(pos.above(i)).getCollisionShape(p.level(),pos.above(i)).isEmpty())
                                trace("OBSTRUCTION "+d+" "+p.level().getBlockState(pos.above(i)));
                            if(prev>-9999&&Math.abs(y-prev)>1)trace("DROP "+d+" "+prev+" "+y);
                            prev=y;
                        }
                        trace("INSPECT complete");
                    });
                }
                if(age==292)view(mc,0,-76);
                if(age==300)company(mc,false);
                if(age>=295)look(mc,0,6);
                if(age==338)capture("military");
                if(age==347)company(mc,true);
                if(age==390)capture("court-lords");
                if(age>399){mc.options.hideGui=false;exit();}
            }
            case 8 -> {
                if(mc.screen instanceof CampaignScreen&&age>30){
                    var map=Terrain.atlas(SEED);int bx=40,bz=40;
                    outer:for(int y=8;y<67;y++)for(int x=48;x<160;x++){
                        if(map.node(x,y)<331||map.node(x,y+4)>map.node(x,y)-130)continue;
                        int u=Terrain.blockX(x),v=Terrain.blockZ(y);
                        int h=map.column(u,v).floor();
                        boolean ok=true;
                        for(int d=2;d<78;d+=2)if(map.column(u,v+d).floor()>h-d*.44+.8){ok=false;break;}
                        if(ok){bx=x;bz=y;break outer;}
                    }
                    enter(Terrain.blockX(bx),Terrain.blockZ(bz));
                }
            }
            case 9 -> {
                if(!live(mc))return;
                if(age==35)mc.options.hideGui=true;
                if(age<80)look(mc,0,16);
                if(age>117){report(mc);capture("summit");mc.options.hideGui=false;exit();}
            }
            case 10 -> {
                if(mc.screen instanceof CampaignScreen&&age>26){Net.send("inspect",0,0);next();}
            }
            case 11 -> {
                if(live(mc)&&age>106){capture("caravan");exit();}
            }
            case 12 -> {
                if(mc.screen instanceof CampaignScreen&&age>36){
                    var server=mc.getSingleplayerServer();
                    server.execute(()->{
                        var p=server.getPlayerList().getPlayers().get(0);
                        Campaign c=CampaignData.get(p).state;
                        trace("END "+c.x+","+c.y+" main="+(p.level()==server.overworld())+" restored="+!p.getPersistentData().contains(Battle.BACKUP)+" photos="+snapshots);
                    });
                    next();
                }
            }
            case 13 -> {if(age>28)complete(mc);}
        }
    }
}

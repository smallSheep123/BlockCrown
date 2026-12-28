package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Continue the real red-thread trip through two assignments. This script sends
 * player orders only. No campaign writes, encounter placement, teleports or kit. */
final class SurveyFirstMarch {
    private static int stage,age,commanded,field,homeDay,paid,settled;
    private static boolean opening,action;
    private static volatile boolean checked;
    private static String oath,roll;
    private static volatile String failure;
    private static void expect(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void go(){stage++;age=0;}
    private static void order(String op,int a,int b){
        Net.send(op,a,b);
        trace("THREAD_ORDER "+op+" "+a+" "+b);
        go();
    }
    private static boolean tab(CampaignScreen map,String name){
        return read(map,"tab").equals(read("CampaignScreen",name));
    }
    private static void open(CampaignScreen map,String name,int key){
        if(!tab(map,name)){
            expect(map.keyPressed(key,0,0),"could not open "+name);
            map.keyReleased(key,0,0);
        }
        go();
    }
    private static void click(CampaignScreen map,int x,int y,String label){
        expect(map.mouseClicked(x,y,0),"button "+label);
        map.mouseReleased(x,y,0);
        trace("THREAD_CLICK "+label+" at="+x+","+y);
    }
    /** Wait for draw() to repopulate the button list each time the page changes. */
    private static boolean page(CampaignScreen map,int target){
        if(!tab(map,"SERVICE")){
            expect(map.keyPressed(GLFW_KEY_J,0,0),"military book");
            map.keyReleased(GLFW_KEY_J,0,0);
            age=0;
            return false;
        }
        var book=read(map,"court");
        if((int)read(book,"rolePage")==target)return true;
        int cell=((int)read(book,"w")-14)/4;
        click(map,(int)read(book,"x")+7+target*cell+cell/2,(int)read(book,"y")+32,"tab-"+target);
        age=0;
        return false;
    }
    private static void choose(CampaignScreen map,String label,boolean reply){
        var book=read(map,"court");
        click(map,(int)read(book,"x")+(int)read(book,"w")/4,(int)read(book,"end")-(reply?11:29),label);
        go();
    }
    private static void council(Campaign c,int id,int action){
        var sheet=Council.page(c,id);
        for(var o:sheet.options())if((o.packet()&31)==action&&o.available()){
            expect(!o.label().isBlank()&&sheet.title().equals(SurveyVoices.rollTitle(id)),"unidentified military choice");
            if(id==MusterRoll.OATH)oath=o.label();
            else if(id==MusterRoll.ROLL)roll=o.label();
            order("council",id,o.packet());
            return;
        }
        throw new AssertionError("stale choice "+id+"/"+action);
    }
    private static void fight(CampaignScreen map,boolean auto){
        Campaign c=(Campaign)read(map,"c");
        String label=auto?c.roll.tactic(c):SurveyCopy.text("CampaignScreen","亲自上阵");
        var button=SurveyChapters.battleButton(map,c,label);
        if(button==null)return;
        capture(auto?"thread-deserters":"thread-ambush");
        click(map,button.x()+button.w()/2,button.y()+button.h()/2,label);
        go();
    }
    private static void field(Minecraft mc){
        var soldiers=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(70));
        if(soldiers.isEmpty()||mc.getOverlay()!=null)return;
        long team=soldiers.stream().filter(Soldier::friendly).count();
        long foes=soldiers.size()-team;
        if(!opening){
            if(team<9||foes<3)return;
            expect(team==9&&foes==3,"initial units");
            opening=true;
            trace("THREAD_DEPLOY allies="+team+" enemies="+foes+" at="+mc.player.blockPosition());
        }
        field++;
        if(field==16){
            capture("thread-formed");
            var keys=(KeyMapping)read("ClientEvents","CHARGE");
            expect(!keys.isUnbound(),"unbound command");
            KeyMapping.click(keys.getKey());commanded++;
        }
        if(!action&&soldiers.stream().anyMatch(s->Motion.delay(s.gesture())>0)){
            action=true;capture("thread-blades");
        }
    }
    private static void confirm(Minecraft mc){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try{
                var player=server.getPlayerList().getPlayers().get(0);
                var data=CampaignData.get(player);
                var saved=CampaignData.load(data.save(new net.minecraft.nbt.CompoundTag())).state;
                var life=saved.career;
                var link=saved.tales.links[0];
                var note=Aftermath.journal(saved,0);
                expect(life.rank==1&&life.annals==0&&life.merit>=12&&saved.roll.battles==2&&life.missions==2&&saved.battles==2&&saved.victories==2,"career");
                expect(life.personalKills+life.parries+life.replies+life.lanceHits+life.covered==0,"false personal credit");
                expect(saved.tales.with(0)&&link.outcome==Tales.PUBLIC&&link.trust==8&&
                    link.aftermath.choice==Tales.AID&&link.aftermath.echoed>link.aftermath.answered&&
                    note!=null&&note.event().contains(SurveyCopy.text("Career","粮道伏兵"))&&note.quote().equals(SurveyVoices.echo()),"old and new story");
                expect(!player.getPersistentData().contains(Battle.BACKUP)&&player.level()==server.overworld(),"return");
                trace("THREAD_SAVE rank="+life.position()+" merit="+life.merit+" renown="+saved.renown+
                    " stories="+life.annals+" day="+saved.day()+" silver="+saved.gold+" trust="+link.trust+
                    " alive="+saved.count()+" pages="+saved.chronicle.pages.size()+" quote="+note.quote());
                checked=true;
            }catch(AssertionError|RuntimeException e){failure=e.toString();}
        });
    }
    // Only the scratch level created by this driver, never a save selected by name.
    private static String fresh,history;
    private static String history(Campaign c){
        return Net.SNAPSHOT.toJson(new Object[]{c.chronicle,c.career,c.tales,c.troops,c.cargo,c.roll,c.stories,c.compact,c.war,c.fronts,
            c.battles,c.victories,c.gold,c.renown,c.time,c.morale,c.x,c.y});
    }
    private static void leave(Minecraft mc,Campaign c){
        var server=mc.getSingleplayerServer();
        String dir=server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
            .toAbsolutePath().normalize().getFileName().toString();
        expect(dir.equals(scratch)&&dir.matches("Survey[0-9]+"),"not this test world");
        fresh=dir;history=history(c);
        trace("THREAD_CLOSING pages="+c.chronicle.pages.size()+" silver="+c.gold+
            " decisions="+c.career.annals+" playerOrders="+commanded);
        go();
        mc.level.disconnect();mc.clearLevel();
        mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
    }
    private static void reload(Minecraft mc){
        expect(fresh!=null&&fresh.equals(scratch)&&fresh.matches("Survey[0-9]+"),"stale test world");
        if(stage==21){
            if(mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen title&&mc.getOverlay()==null&&age>58){
                go();mc.createWorldOpenFlows().loadLevel(title,fresh);
            }
            return;
        }
        if(age%20==0)SurveyReturn.confirmScratch(mc,fresh);
        if(age<80||mc.screen!=null||mc.getOverlay()!=null||mc.player==null||!mc.player.onGround()||
            mc.level==null||mc.level.dimension()!=net.minecraft.world.level.Level.OVERWORLD)return;
        var openMap=(KeyMapping)read("ClientEvents","MAP");
        expect(!openMap.isUnbound(),"map binding");
        KeyMapping.click(openMap.getKey());
        go();
    }
    private static void letter(CampaignScreen map,Campaign c,String title,String choice,String photo){
        var book=read(map,"court");
        expect(tab(map,"SERVICE")&&(int)read(book,"rolePage")==3,"not in annals");
        var pages=c.chronicle.pages;
        int page=(int)read(book,"folio");
        expect(page>=0&&page<pages.size(),"annals range");
        var entry=pages.get(page);
        if(!entry.title.equals(title)){
            expect(page+1<pages.size(),"missing entry "+title);
            expect(map.mouseScrolled(map.width/2.,map.height/2.,-1),"journal scrolling");
            expect((int)read(book,"folio")==page+1,"journal stuck");
            age=0;
            return;
        }
        expect(entry.answerRole==Chronicle.CHOICE&&entry.answer.equals(choice),"different letter choice");
        capture(photo);
        trace("THREAD_JOURNAL page="+page+" day="+entry.day+" title="+title+" answer="+entry.answer);
        go();
    }
    private static void run(Minecraft mc){
        if(++age>1400)throw new AssertionError("timeout");
        if(failure!=null)throw new AssertionError(failure);
        if(stage==21||stage==22){reload(mc);return;}
        if(stage==9&&live(mc)){field(mc);return;}
        if(!(mc.screen instanceof CampaignScreen map)||mc.getOverlay()!=null||age<10)return;
        Campaign c=(Campaign)read(map,"c");
        var life=c.career;
        var link=c.tales.links[0];
        switch(stage){
            case 0->{
                expect(SurveyTowns.errors==0&&c.here==10&&c.battles==0&&c.tales.with(0)&&
                    c.count()==3&&c.cargo[3]==0&&life.rank==0,"expected completed parcel");
                paid=c.gold;
                order("buy",3,1);
            }
            case 1->{if(c.cargo[3]==1&&page(map,0)){
                trace("THREAD_WOOL site="+c.sites.get(c.here).name+" price="+(paid-c.gold));
                capture("thread-oath");choose(map,"oath",false);
            }}
            case 2->{if(life.rank==0&&c.roll.urgent()==301&&tab(map,"REALM"))go();}
            case 3->{
                capture("thread-roll");council(c,301,1);
            }
            case 4->{if(life.rank==1&&life.story==0&&!c.roll.falseName())order("hire",6,0);}
            case 5->{if(c.count()==9)order("buy",0,10);}
            case 6->{if(c.cargo[0]>=18&&page(map,0))choose(map,"patrol-1",false);}
            case 7->{if(c.encounter>=0){
                var party=c.parties.get(c.encounter);
                expect(c.encounter==life.duty&&life.missions==0&&party.kind==Dominion.SORTIE&&!party.expedition&&
                    party.name.equals(SurveyCopy.text("Career","粮道伏兵"))&&party.count==3,"unexpected patrol");
                trace("THREAD_PATROL money="+c.gold+" food="+c.cargo[0]+" count="+c.count()+" time="+c.time);
                go();
            }}
            case 8->{fight(map,false);}
            case 9->{if(c.battles==1){
                expect(opening&&action&&commanded==1&&c.victories==1&&life.rank==1&&c.roll.urgent()==302&&c.tales.waiting()==0,"active battle");
                trace("THREAD_WIN rank="+life.position()+" merit="+life.merit+" renown="+c.renown+
                    " dead="+link.aftermath.dead+" wounded="+link.aftermath.injured+" story="+life.story);
                open(map,"PEOPLE",GLFW_KEY_P);
            }}
            case 10->{
                expect(tab(map,"PEOPLE")&&c.cargo[3]==1&&link.aftermath.choice==0,"missing question");
                capture("thread-ask");
                SurveyTales.answer(map,3);
                go();
            }
            case 11->{if(link.aftermath.choice==Tales.AID){
                expect(c.cargo[3]==0&&link.trust==8&&c.roll.urgent()==302,"decision, wool or simultaneous story");
                capture("thread-letter");open(map,"SERVICE",GLFW_KEY_J);
            }}
            case 12->{
                if(!page(map,0))return;
                capture("thread-scouts");council(c,302,2);
            }
            case 13->{if(life.merit==7&&Council.page(c,302).options().length==0)order("visit",10,0);}
            case 14->{if(c.paused&&c.here==10){
                homeDay=c.day();
                order("wait",24,0);
            }}
            case 15->{if(c.paused&&c.day()>homeDay&&page(map,0))choose(map,"patrol-2",false);}
            case 16->{if(c.encounter>=0&&++settled>=10){
                var foe=c.parties.get(c.encounter);
                expect(c.encounter==life.duty&&life.missions==1&&foe.kind==Dominion.SORTIE&&!foe.expedition&&
                    foe.name.equals(SurveyCopy.text("Career","逃兵团")),"second patrol");
                trace("THREAD_SECOND day="+c.day()+" allies="+c.count()+" enemies="+foe.count+" at="+c.x+","+c.y);
                fight(map,true);
            }}
            case 17->{if(c.battles==2&&c.encounter<0){
                expect(c.victories==2&&link.aftermath.echoed>=0,"echo");
                open(map,"PEOPLE",GLFW_KEY_P);
            }}
            case 18->{
                expect(tab(map,"PEOPLE")&&(int)read(read(map,"people"),"id")==0,"return to Sang He");
                expect(c.tales.scene(c,0).speech().equals(SurveyVoices.echo()),"spoken echo");
                capture("thread-echo");confirm(mc);go();
            }
            case 19->{if(checked)open(map,"SERVICE",GLFW_KEY_J);}
            case 20->{
                if(!page(map,0))return;
                capture("thread-duty");
                leave(mc,c);
            }
            case 23->{
                expect(history.equals(history(c)),"campaign changed across disk reload");
                expect(c.paused&&c.battles==2&&c.tales.with(0)&&c.tales.waiting()<0&&
                    c.tales.links[0].aftermath.choice==Tales.AID,"companion state after reload");
                trace("THREAD_REOPEN correct=true historyLength="+history.length()+
                    " rank="+life.position()+" letters="+life.annals+" trust="+link.trust+" pages="+c.chronicle.pages.size());
                open(map,"PEOPLE",GLFW_KEY_P);
            }
            case 24->{
                expect(tab(map,"PEOPLE")&&(int)read(read(map,"people"),"id")==0&&
                    c.tales.scene(c,0).speech().equals(SurveyVoices.echo()),"no reply after reload");
                open(map,"SERVICE",GLFW_KEY_J);
            }
            case 25->{if(page(map,3))go();}
            case 26->letter(map,c,SurveyVoices.rollTitle(MusterRoll.ROLL),roll,"thread-later");
            case 27->letter(map,c,SurveyVoices.rollTitle(MusterRoll.OATH),oath,"thread-earlier");
            case 28->{
                expect(history.equals(history(c)),"reading altered the story");
                SurveyTales.reunion(c);
            }
        }
    }
    static void tick(Minecraft mc){
        try{run(mc);}
        catch(AssertionError|RuntimeException ex){
            trace("THREAD_ERROR step="+stage+" age="+age+" "+ex);
            ex.printStackTrace();mc.stop();
        }
    }
}

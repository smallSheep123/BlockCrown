package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Oarsman.PAGE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/** Four outcomes from one actual boarding. The only synthetic battle input is
 * the end of the hand-to-hand exchange. No oarsman flags or prices are written. */
final class SurveyOar {
    private static final int CHIEF=10,BELL=25,WHARF=30,PIER=35,DAY=Campaign.PER_DAY;
    private enum Stop {
        BOARD, REREAD, VISIT, WAIVER, SHIP, FORTNIGHT, BRANCH, TWO_DAYS, THIRD_DAY, ESCAPE, RESTORE
    }
    private static CompoundTag opening,landing;
    private static volatile String failure;
    private static volatile int loads;
    private static Campaign previous;
    private static int seen,leaves,signatures,repairs,portraits,links;
    private static String title,unchanged;

    private static void order(Campaign c,int action){
        var q=c.naval.offer(c,action);
        check(q.enabled(),"naval order "+action+" "+q.block());
        c.command("naval",action,q.stamp());
        check(c.naval.valid(c),"naval state after "+action);
    }
    private static void meet(Campaign c){
        travel(c,c.household.place(c,1));
        var officer=Dominion.lord(c,2);
        officer.x=c.x;officer.y=c.y;
        check(Audience.close(c,officer)&&c.household.present(c,1),"no meeting at the dock");
    }
    private static void board(Campaign c){
        c.renown=40;c.gold=620;c.audience.bonds[2].trust=12;meet(c);
        var pay=c.stories.page(c,CHIEF).options()[1];
        check(pay.available(),pay.blocked());
        c.command("story",CHIEF,pay.packet());
        check(c.stories.choice(CHIEF,1)==2&&!c.stories.failed(CHIEF,1),"fleet not underway");
        var hello=Council.page(c,711).options()[0];
        check(hello.available(),hello.blocked());
        c.command("council",711,hello.packet());
        travel(c,WHARF);c.command("speed",4,0);c.command("wait",20,0);
        for(int t=0;t<500&&c.time<260;t++)c.tick();
        order(c,Naval.BUY);order(c,Naval.patrol(PIER,4));
        for(int t=0;t<900&&!c.mission.active()&&c.naval.sailing();t++)c.tick();
        check(c.mission.type==FieldMission.NAVAL&&c.naval.contact()==4,"wrong ship");
        var duel=new NavalDuel(c);boolean fired=false;
        for(int t=0;t<900&&!duel.ended()&&!duel.boarded();t++){
            boolean fire=duel.canFire()&&!fired;
            fired|=fire;
            duel.step(0,1,fire||duel.close()&&t%3==0,3);
        }
        check(duel.boarded(),"sank the raider");
        duel.step(0,0,false,0);
        check(duel.phase()==NavalDuel.Phase.WON,"lost boarding");
        duel.account(c,c.mission.serial);
        c.mission.settle(c,FieldMission.SUCCESS,duel.own.hp(),true,new int[4],0,duel.merchant.hp(),new int[4]);
        check(c.naval.sailing()&&Council.page(c,PAGE)==null&&!c.relations.oar.listed(c,CHIEF),"early decision");
        if(c.paused)c.command("pause",0,0);
        for(int i=0;i<1500&&c.naval.sailing()&&!c.paused;i++)c.tick();
        check(c.here==PIER&&c.naval.moored()==PIER&&c.naval.victories()==1&&c.naval.hp()<c.naval.maxHull()&&
            c.relations.oar.ready(c,CHIEF)&&!c.relations.oar.listed(c,BELL)&&sheet(c).options().length==3,
            "not on shore "+c.message);
        Survey.trace("OAR_BOARD raider=4 port="+c.here+" hull="+c.naval.hp()+" silver="+c.gold);
    }
    private static String stamp(Campaign c){
        return c.time+"/"+c.here+"/"+c.gold+"/"+c.sites.get(PIER).cash+"/"+c.naval.moored()+"/"+c.naval.hp()+"/"+
            c.stories.stage(CHIEF)+"/"+c.audience.bonds[2].trust+"/"+c.household.fondness(1)+"/"+
            c.honour.value(c,Honour.CARE)+"/"+c.company.prisoners+"/"+c.count()+"/"+c.compact.copies+"/"+
            c.chronicle.pages.size()+"/"+Net.JSON.toJson(c.relations.oar)+"/"+Net.JSON.toJson(Council.page(c,PAGE));
    }
    private static void server(ServerPlayer p,Stop stop){
        try{
            var server=p.getServer();
            check(server!=null&&"oar".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not the survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.seed==143748L&&data.state.paused&&data.state.encounter<0&&
                !data.state.mission.active(),"unsafe survey stage");
            var saved=data.save(new CompoundTag());
            if(stop==Stop.BOARD){
                check(data.state.time==60&&data.state.naval.boat()==0&&Council.page(data.state,PAGE)==null,"not a new save");
                opening=saved.copy();
            }
            var c=CampaignData.load(stop==Stop.RESTORE?opening.copy():stop==Stop.BRANCH?landing.copy():saved).state;
            switch(stop){
                case BOARD->board(c);
                case VISIT->meet(c);
                case WAIVER->{meet(c);c.audience.bonds[2].trust=9;}
                case SHIP->{
                    travel(c,WHARF);order(c,Naval.FETCH);
                    var offer=c.naval.offer(c,Naval.REPAIR);
                    check(offer.enabled()&&offer.cost()==0&&c.relations.oar.freeRepair(c,WHARF),"missing shipyard credit");
                }
                case FORTNIGHT->{
                    int left=number(c.relations.oar,"ended")+13-c.day();
                    check(left>=0,"missed the thirteenth day");
                    c.time+=left*DAY;meet(c);
                    check(!c.relations.oar.ready(c,CHIEF),"second meeting too early");
                    c.time+=DAY;check(c.relations.oar.ready(c,CHIEF),"missing return");
                }
                case TWO_DAYS->{
                    c.time+=2*DAY;meet(c);
                    check(!c.relations.oar.listed(c,BELL)&&!c.relations.oar.ready(c,CHIEF)&&
                        sheet(c).options().length==0,"premature sighting");
                }
                case THIRD_DAY->{
                    c.time+=DAY;
                    check(c.relations.oar.ready(c,BELL)&&sheet(c).options().length==
                        (c.relations.oar.ready(c,CHIEF)?2:1),"third-day sighting absent");
                }
                case ESCAPE->{
                    ParleyStage.oarsmanDays(c,27);
                    check(sheet(c).subtitle().contains("1 天"),"missing last day");
                    ParleyStage.oarsmanDays(c,1);
                    check(sheet(c).options().length==0&&sheet(c).speaker()==-1&&
                        !sheet(c).subtitle().contains("天"),"escort did not expire");
                }
                default->{}
            }
            check(c.paused&&c.encounter<0&&!c.mission.active()&&!c.naval.sailing(),"unsettled port "+stop);
            var tag=new CampaignData(c).save(new CompoundTag());
            if(stop==Stop.BOARD)landing=tag.copy();
            var copy=CampaignData.load(tag);
            check(stamp(c).equals(stamp(copy.state)),"oarsman changed on reload "+stop);
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),copy);
            check(CampaignData.get(p)==copy,"reloaded world not installed");
            copy.setDirty();loads++;
            Net.sendView(p,copy.state,0);
        }catch(AssertionError|RuntimeException fault){failure=fault.toString();}
    }
    private static void stage(Stop stop){
        act("stage "+stop,v->{previous=v.c;SurveyTowns.drive(v.mc,p->server(p,stop));});
        waitFor("load "+stop,v->{
            check(failure==null,failure);
            if(v.c==previous)return false;
            if(stop==Stop.REREAD)check(stamp(previous).equals(stamp(v.c)),"choice lost on load");
            if(stop==Stop.BOARD)title=sheet(v.c).title();
            unchanged=stamp(v.c);
            return true;
        });
    }
    private static Council.Sheet sheet(Campaign c){
        var s=Council.page(c,PAGE);check(s!=null,"missing 823");return s;
    }
    private static void fresh(View v){check(unchanged.equals(stamp(v.c)),"reading changed the campaign");}
    private static String kind(View v){return read(v.council,"view").toString();}
    private static void chapter(View v){
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&number(v.council,"section")==2&&
            Integer.valueOf(PAGE).equals(read(v.council,"selected"))&&kind(v).equals("LETTER"),"not in 823");
        v.require(title);fresh(v);
    }
    private static void directory(int key){
        act("P "+key,v->{fresh(v);press(v.map,GLFW_KEY_P);});
        act("directory",v->v.click("名录"));
        act("who "+key,v->v.click(key==BELL?"亲友":"领主"));
    }
    private static void open(int key,boolean viaPerson,String name){
        directory(key);
        act("open "+key,v->{
            fresh(v);v.button(title);v.button("同袍");
            check(v.c.relations.oar.listed(v.c,key),"no address "+key);
            if(key==BELL&&v.c.relations.oar.ready(v.c,key))v.require(Household.name(1)+"（可交谈）");
            if(name!=null)photo(name);
            if(!viaPerson){v.click(title);return;}
            String person=key==BELL?Household.name(1):Dominion.LORDS[2];
            String role=key==BELL?Household.trade(1):Stories.role(v.c,key);
            v.click(v.find(role+" "+person)!=null?role+" "+person:person);
        });
        if(viaPerson)act("profile "+key,v->{
            fresh(v);check(number(v.people,"id")== (key==BELL?1:2)&&!(boolean)read(v.people,"index"),"wrong person");
            v.button("名录");v.button(key==BELL?Council.TABS[Council.KINSHIP]:"交涉");
            v.button("<");v.button(">");v.button("×");
            if(name!=null)photo(name+"-person");
            v.click(title);
        });
        act("mounted letter",v->{chapter(v);links++;});
    }

    private static void next(View v){v.click(v.find("下页")!=null?"下页":">");leaves++;}
    private static String compact(String s){return s.replaceAll("\\s+","");}
    /** Collect only typeset body rows, not the table of contents, buttons or
     * repeated status line, so a clipped final sentence cannot pass. */
    private static void readAll(int expected,String image){
        readAll(expected,image,false);
    }
    private static void readAll(int expected,String image,boolean reply){
        var words=new StringBuilder();
        int[] nextLeaf={0};
        waitFor("read "+image,v->{
            chapter(v);
            var s=sheet(v.c);
            var shown=(Council.Sheet)read(v.council,"document");
            int actor=shown.speaker(),leaf=number(v.council,"leaf");
            check(actor==expected&&(reply||actor==s.speaker())&&Arrays.equals(shown.lines(),s.lines())&&
                Arrays.equals(shown.options(),s.options()),"unexpected speaker or altered entry "+actor+" for "+image);
            if(!reply&&Arrays.stream(Oarsman.stage(null,v.c,0).words()).allMatch(w->w==null)){
                check(read(v.council,"reading")==null,"old verdict replayed "+image);
                if(actor>=0)check("".equals(read("ConversationPortrait","sentence")),"visitor speaking from the archive");
            }
            if(nextLeaf[0]==0&&leaf>0){v.click(v.find("上页")!=null?"上页":"<");leaves++;return false;}
            check(leaf==nextLeaf[0]++,"skipped page "+leaf+" for "+image);
            boolean narrow=(boolean)read(v.council,"narrow"),tight=(boolean)read(v.council,"tight");
            int x=narrow?number(v.council,"x"):number(v.council,"split")+8;
            int w=number(v.council,"right")-x;
            if(actor>=0){
                int cw=tight?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
                x+=cw+9;
                var body=(Soldier)read("ConversationActor","current");
                int face=actor==BELL?Soldier.HOUSE_FACE+1:CHIEF;
                check(body!=null&&body.face()==face&&body.getId()<0&&body.level()==v.mc.level&&
                    v.mc.level.getEntity(body.getId())==null,"wrong portrait "+actor);
                v.require(actor==BELL?Household.name(1):Stories.name(CHIEF));portraits++;
            }
            if(image!=null&&leaf==0)photo(image);
            for(var row:v.ink)if(row.box().x()==x+1)words.append(row.text());
            if(leaf+1<number(v.council,"leaves")){next(v);return false;}
            String original=compact(s.subtitle()+String.join("",s.lines()));
            check(compact(words.toString()).contains(original),"lost text "+image+" ["+original+"] in "+words);
            Survey.trace("OAR_READ image="+image+" speaker="+actor+" letters="+original.length()+
                " pages="+(1+leaf)+" size="+v.map.width+"x"+v.map.height+" serif="+serif());
            seen++;return true;
        });
    }
    private static Stories.Option option(Campaign c,int which){
        return Arrays.stream(sheet(c).options()).filter(o->(o.packet()&31)==which).findFirst()
            .orElseThrow(()->new AssertionError("missing action "+which));
    }
    private static void review(int which){
        waitFor("offer "+which,v->{
            fresh(v);
            var op=option(v.c,which);
            check(op.available(),"blocked "+which+" "+op.blocked());
            if(kind(v).equals("LETTER")){
                // A letter that fits with its choices needs no intermediate menu.
                // The separate button counts available answers, including a paid one only if affordable.
                long count=Arrays.stream(sheet(v.c).options()).filter(Stories.Option::available).count();
                String reply="答复 "+count+" 项";
                if(v.find(reply)!=null){v.click(reply);return false;}
                check(number(v.council,"leaves")==1,"missing "+reply+" for multi-page letter "+v.ink);
            }else{
                check(kind(v).equals("ACTIONS"),"wrong menu");
                if(v.find(op.label())==null&&number(v.council,"choicePage")+1<number(v.council,"choicePages")){
                    next(v);return false;
                }
            }
            v.option(op.label()).hit(v.map);return true;
        });
        var words=new StringBuilder();
        waitFor("review "+which,v->{
            fresh(v);var op=option(v.c,which);
            check(kind(v).equals("CHECK")&&op.equals(read(v.council,"review")),"wrong review");
            for(var i:v.ink)words.append(i.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){next(v);return false;}
            check(compact(words.toString()).contains(compact(op.label()+op.hint())),"fee or terms missing "+op);
            v.button("确认执行");return true;
        });
    }
    private static void sign(int which,int silver,int trust){
        review(which);
        act("accept "+which,v->{
            fresh(v);previous=v.c;
            var button=v.button("确认执行");button.hit(v.map);button.hit(v.map);
        });
        waitFor("receipt "+which,v->{
            var c=v.c;
            if(c==previous)return false;
            check(c.gold==previous.gold+silver&&c.audience.bonds[2].trust==previous.audience.bonds[2].trust+trust&&
                c.sites.get(PIER).cash==previous.sites.get(PIER).cash-(which==3?silver:0)&&
                c.household.fondness(1)==previous.household.fondness(1)&&
                c.company.prisoners==previous.company.prisoners&&c.count()==previous.count()&&
                c.stories.stage(CHIEF)==1&&c.compact.copies==previous.compact.copies,"unexpected account "+which);
            if(which==2)check(c.relations.oar.spared()&&c.honour.value(c,Honour.CARE)==previous.honour.value(previous,Honour.CARE)+1,
                "not spared");
            check(v.find("确认执行")==null&&Arrays.stream(sheet(c).options()).noneMatch(o->(o.packet()&31)==which)&&
                Arrays.asList(sheet(c).lines()).contains(c.message),"stale terms or missing reply "+which+" "+c.message);
            unchanged=stamp(c);chapter(v);signatures++;
            if(which>=4){
                var show=Oarsman.stage(previous,c,which);
                int speaker=which==8?BELL:CHIEF;
                var actor=(Soldier)read("ConversationActor","current");
                var shown=(Council.Sheet)read(v.council,"document");
                check(show.focus()>=0&&shown.speaker()==speaker&&show.sheet().speaker()==speaker&&
                    actor!=null&&actor.face()==(which==8?Soldier.HOUSE_FACE+1:CHIEF),"missing reply actor "+which);
                String line=show.words()[show.focus()];
                check(shown.lines()[show.focus()].equals(c.message)&&line!=null&&!line.isBlank()&&
                    line.equals(read(v.council,"voice"))&&line.equals(read("ConversationPortrait","sentence")),
                    "wrong words or unfocused reply "+which+" page "+number(v.council,"leaf"));
                Survey.trace("OAR_VOICE action="+which+" speaker="+speaker+" page="+(number(v.council,"leaf")+1)+
                    "/"+number(v.council,"leaves")+" letters="+line.length());
                if(which==5)photo("waiver-reply");
            }
            Survey.trace("OAR_SIGN action="+which+" silver="+c.gold+" port="+c.sites.get(PIER).cash+" trust="+c.audience.bonds[2].trust);
            return true;
        });
    }
    private static void repair(){
        // Pick the market just as on the map. The ordinary title bar is
        // outside the bounds observed by the book reader.
        act("open market",v->{
            fresh(v);
            var tabs=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(b->b.y()==21&&b.h()==18).sorted(java.util.Comparator.comparingInt(Box::x)).toList();
            check(tabs.size()==10,"missing map tabs");tabs.get(2).hit(v.map);
        });
        act("harbour",v->{check(tab(v.map,"TRADE"),"not the market");v.click("海务");});
        act("workshop",v->v.click("船坞"));
        act("read voucher",v->{
            fresh(v);previous=v.c;
            v.require(NavalText.VOUCHER);photo("voucher");v.click("免费修补");
        });
        waitFor("shipwright",v->{
            if(previous==v.c)return false;
            var n=v.c.naval;
            String words=n.calls.speech(v.c);
            check(words.startsWith("修船匠：")&&words.equals(read(read(v.map,"harbour"),"words"))&&
                n.hp()==n.maxHull()&&v.c.gold==previous.gold&&!v.c.relations.oar.freeRepair(v.c,WHARF)&&
                v.find("免费修补")==null,"bad slip "+words);
            Survey.trace("OAR_REPAIR hp="+previous.naval.hp()+"->"+n.hp()+" silver="+v.c.gold+" port="+v.c.here);
            repairs++;photo("shipwright");v.click("×");return true;
        });
    }
    private static void plan(){
        seen=leaves=signatures=repairs=portraits=links=loads=0;
        opening=landing=null;failure=null;previous=null;
        stage(Stop.BOARD);
        size(true,false);
        open(CHIEF,false,"directory-small");
        readAll(-1,"pier-small");
        size(false,false);
        act("pier",v->{chapter(v);photo("pier");});
        review(1);
        act("cancel escort",v->{fresh(v);v.click("返回选项");});
        sign(1,0,0);
        stage(Stop.REREAD);
        open(CHIEF,true,null);
        readAll(-1,"escort");
        stage(Stop.VISIT);
        size(true,true);
        open(CHIEF,true,"mode-small");
        readAll(CHIEF,"meeting-small");
        size(false,false);
        act("settlement",v->{chapter(v);photo("meeting");});
        sign(4,-80,0);
        stage(Stop.REREAD);
        stage(Stop.TWO_DAYS);
        stage(Stop.THIRD_DAY);
        open(BELL,true,"bell");
        readAll(BELL,"rope");
        sign(8,0,0);
        readAll(BELL,"letter-fresh",true);
        stage(Stop.REREAD);
        readAll(-1,"letter");
        stage(Stop.SHIP);
        repair();
        stage(Stop.FORTNIGHT);
        open(CHIEF,true,null);
        readAll(CHIEF,null);
        sign(7,0,0);
        stage(Stop.REREAD);
        readAll(-1,"fortnight");
        stage(Stop.BRANCH);
        open(CHIEF,false,null);
        sign(3,40,0);
        stage(Stop.TWO_DAYS);
        stage(Stop.THIRD_DAY);
        open(CHIEF,true,null);
        readAll(CHIEF,"port");
        sign(7,0,-1);
        open(BELL,true,null);
        readAll(BELL,null);
        sign(8,0,0);
        stage(Stop.REREAD);
        readAll(-1,"port-return");
        stage(Stop.BRANCH);
        size(true,false);
        open(CHIEF,true,null);
        sign(2,0,0);
        stage(Stop.TWO_DAYS);
        directory(BELL);
        act("too early",v->{fresh(v);check(v.find(title)==null,"two-day rumour");press(v.map,GLFW_KEY_P);});
        stage(Stop.THIRD_DAY);
        open(CHIEF,false,null);
        sign(7,0,0);
        open(BELL,true,"bell-small");
        readAll(BELL,"released-small");
        sign(8,0,0);
        stage(Stop.REREAD);
        open(BELL,false,null);
        size(false,false);
        readAll(-1,"released");
        stage(Stop.BRANCH);
        open(CHIEF,false,null);
        sign(1,0,0);
        stage(Stop.ESCAPE);
        readAll(-1,"escape");
        stage(Stop.TWO_DAYS);
        stage(Stop.THIRD_DAY);
        open(BELL,true,null);
        readAll(CHIEF,"escape-reunion");
        // Both replies share an address. Take the second offer first, then
        // reload and check that only the other speaker is still available.
        sign(8,0,0);
        stage(Stop.REREAD);
        readAll(CHIEF,null);
        sign(7,0,0);
        stage(Stop.REREAD);
        open(BELL,false,null);
        readAll(-1,"escape-return");
        act("escaped accounts sealed",v->check(sheet(v.c).options().length==0&&
            !v.c.relations.oar.ready(v.c,CHIEF)&&!v.c.relations.oar.ready(v.c,BELL),"replayed encounter"));
        stage(Stop.BRANCH);
        open(CHIEF,false,null);
        sign(1,0,0);
        stage(Stop.WAIVER);
        size(true,true);
        open(CHIEF,true,null);
        sign(5,0,1);
        readAll(CHIEF,"waiver-fresh",true);
        stage(Stop.REREAD);
        readAll(-1,"waiver-sealed");
        stage(Stop.FORTNIGHT);
        open(CHIEF,true,null);
        readAll(CHIEF,"waiver-visit");
        sign(7,0,0);
        stage(Stop.REREAD);
        size(false,false);
        open(BELL,false,null);
        sign(8,0,0);
        stage(Stop.REREAD);
        readAll(-1,"waiver-return");
        stage(Stop.RESTORE);
        act("restored",v->{
            check(v.c.time==60&&v.c.naval.boat()==0&&Council.page(v.c,PAGE)==null&&
                signatures==17&&repairs==1&&leaves>0&&portraits>=4,"incomplete outcomes");
            press(v.map,GLFW_KEY_P);
            opening=landing=null;
        });
        act("empty register",v->v.click("领主"));
        act("no invitation",v->check(v.find(title)==null,"unearned letter"));
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"oar",SurveyOar::plan,()->"links="+links+" sheets="+seen+" portraits="+portraits+
            " signs="+signatures+" repairs="+repairs+" turns="+leaves+" reloads="+loads);
    }
}

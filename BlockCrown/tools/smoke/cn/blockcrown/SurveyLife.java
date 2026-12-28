package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;

/** One fresh, fixed-seed campaign. Decisions use the same options as RuleChecks.service.
 * Only Net.send changes the game. A new, stopped client snapshot acknowledges each order. */
final class SurveyLife {
    private static final int FOUND=220,NAME=221,LAW=222;
    private static final long SEED=143748L;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private record Order(String op,int a,int b){
        int sheet(){return op.equals("council")?a:0;}
        public String toString(){return op+" "+a+" "+(sheet()>0?(b&31):b);}
    }
    private static Stories.Option option(Campaign c,int id,int action){
        var page=Council.page(c,id);
        check(page!=null,"missing sheet "+id+" "+c.message);
        for(var row:page.options())if((row.packet()&31)==action)return row;
        throw new AssertionError("missing option "+id+"/"+action+" "+Arrays.toString(page.lines()));
    }
    private static Order pick(Campaign c,int id,int action){
        var row=option(c,id,action);
        check(row.available(),"blocked "+id+"/"+action+" "+row.blocked());
        return new Order("council",id,row.packet());
    }
    private enum Stage { START, SERVICE, FIEF, DUTY, MATERIALS, MUSTER, REBEL, SIEGE, STORM, POST, FOUNDING, RULE, DIPLOMACY, NEGOTIATE, DECLARE, END }

    /** Read-only itinerary. No simulation ticks, scripted rewards or signatures from an older run. */
    private static final class Route {
        final ArrayDeque<Order> orders=new ArrayDeque<>();
        Stage stage=Stage.START;
        int destination=-1,fief=-1,town=-1,old=-1,centre,rankMask=1,answers,victories;
        void add(String op,int a,int b){orders.add(new Order(op,a,b));}
        void add(String op){add(op,0,0);}
        void march(int to){destination=to;add("visit",to,0);}
        void duty(Campaign c){
            if(c.career.lastDuty==c.day())add("wait",24-c.hour(),0);
            add("patrol");
        }
        int nearestTown(Campaign c){
            int best=-1;double distance=Double.MAX_VALUE;
            for(int i=0;i<c.sites.size();i++){
                var s=c.sites.get(i);
                double d=Math.hypot(c.x-s.x,c.y-s.y);
                if(s.faction==old&&s.town&&d<distance){best=i;distance=d;}
            }
            check(best>=0,"no town in realm "+old);
            return best;
        }
        Order next(Campaign c){
            check(c.seed==SEED&&c.paused&&!c.mission.active(),"unexpected session");
            if(c.encounter>=0){
                var foe=c.parties.get(c.encounter);
                boolean flee=foe.kind==NOBLE&&foe.count>c.count()&&c.domain.siege<0;
                return new Order(flee?"flee":"auto",0,0);
            }
            if(c.domain.siege<0&&(c.career.realm!=FREE||c.roll.urgent()==OATH)){
                int id=c.roll.urgent();
                if(id>=0){
                    int action=switch(id){
                        case ROLL,CHEERS,GRANT,BANNER->2;
                        case REAR->3;
                        case 350,351,352->6;
                        default->1;
                    };
                    if(option(c,id,action).available())return pick(c,id,action);
                }
                if(c.company.prisoners>0)return new Order("pardon",0,0);
            }
            if(destination>=0){
                if(c.here==destination)destination=-1;
                else if(c.resumeX>=0)return new Order("resume",c.resumeX,c.resumeY);
                else if(!c.path.isEmpty())return new Order("pause",0,0);
                else throw new AssertionError("route interrupted to "+destination+" "+c.message);
            }
            while(orders.isEmpty())switch(stage){
                case START->{
                    check(c.day()==1&&c.here==0&&c.career.realm==FREE&&c.career.rank==0&&
                        c.domain.held(c)==0&&c.battles==0&&c.gold==200,"not a fresh start");
                    old=c.sites.get(c.here).faction;
                    add("speed",4,0);add("oath");add("hire",6,0);add("buy",0,10);
                    stage=Stage.SERVICE;
                }
                case SERVICE->{
                    check(c.career.realm==old&&c.career.rank>=1,"no enlistment");
                    int home=Dominion.closest(c,c.x,c.y,old,false);
                    check(home>=0,"no allied settlement");
                    if(c.here!=home){march(home);break;}
                    if(c.career.rank==5&&c.renown>=40&&c.gold>=720){
                        add("grant");stage=Stage.FIEF;break;
                    }
                    if(c.foodDays()<3)add("buy",0,12);
                    if(c.count()<7)add("hire",4,0);
                    if(c.troops[0]>0&&c.xp>=8&&c.gold>=80&&c.troops[1]<5)add("upgrade",1,1);
                    duty(c);
                }
                case FIEF->{
                    fief=c.domain.home(c);
                    check(c.career.rank==6&&fief>=0&&c.career.grant==fief&&!c.sites.get(fief).town,"no village");
                    if(c.here!=fief)march(fief);
                    // A named cohort member may be the only militia left.
                    // Use the same eligibility and bunk limits as the duty ledger.
                    int transfer=-1;
                    for(int arm=0;arm<c.troops.length;arm++)if(c.roll.ordinary(c,arm)>0){transfer=arm;break;}
                    check(transfer>=0&&c.freeBunks(c.sites.get(fief))>0,"no eligible garrison transfer");
                    add("garrison",transfer,1);add("garrison",transfer,-1);add("tax",2,0);add("works");
                    stage=Stage.DUTY;
                }
                case DUTY->{
                    if(c.here!=fief){march(fief);break;}
                    if(c.gold<1350||c.renown<64||c.day()<=c.career.yearOfSeal){
                        if(c.foodDays()<2)add("buy",0,10);
                        duty(c);
                    }else{add("treat");stage=Stage.MATERIALS;}
                }
                case MATERIALS->{
                    if(c.load()+11>c.capacity())add("sell",0,c.load()+11-c.capacity());
                    add("buy",2,8);add("buy",5,3);add("works");add("hire",8,0);
                    var watch=c.sites.get(fief).watch;
                    for(int arm=0;arm<watch.length;arm++)for(int n=watch[arm];n>1;n--)add("garrison",arm,-1);
                    add("buy",0,30);add("upgrade",1,5);add("issue",1,1);
                    town=nearestTown(c);stage=Stage.MUSTER;
                }
                case MUSTER->{
                    while(c.count()<21&&centre<c.sites.size()){
                        int i=centre++;var s=c.sites.get(i);
                        if(i==town||s.faction!=old||s.recruits==0||c.domain.besieger(c,i)>=0)continue;
                        march(i);add("hire",8,0);break;
                    }
                    if(orders.isEmpty()){
                        march(town);add("hire",8,0);add("upgrade",1,6);add("treat");
                        stage=Stage.REBEL;
                    }
                }
                case REBEL->{
                    check(c.here==town&&c.sites.get(town).faction==old&&c.domain.held(c)==1,"muster failed");
                    add("rebel");add("crown");stage=Stage.SIEGE;
                }
                case SIEGE->{
                    check(!option(c,FOUND,1).available(),"one village allowed a kingdom");
                    add("invest");add("ram",1,0);stage=Stage.STORM;
                }
                case STORM->{
                    check(c.domain.siege==town&&c.domain.ram>0,"siege interrupted");
                    if(c.domain.ram!=2)add("wait",3,0);
                    else{add("storm");stage=Stage.POST;}
                }
                case POST->{
                    check(c.domain.siege<0&&c.here==town&&c.career.rank==6&&
                        c.sites.get(town).lord==HOLDER&&c.sites.get(town).faction==CROWN,"storm failed");
                    for(int arm=0;arm<c.troops.length;arm++)
                        for(int n=c.roll.ordinary(c,arm);n>0;n--)add("garrison",arm,1);
                    if(c.company.injured()>0)add("treat");
                    else stage=Stage.FOUNDING;
                }
                case FOUNDING->{stage=Stage.RULE;return pick(c,FOUND,1);}
                case RULE->{
                    check(c.career.rank==7,"no crown");
                    // Only succession offers a choice of names. A new independent court has its own.
                    if(Council.page(c,NAME)!=null)return pick(c,NAME,2);
                    check(c.compact.decrees.name().equals("金穗王国"),"wrong realm");
                    stage=Stage.DIPLOMACY;return pick(c,LAW,2);
                }
                case DIPLOMACY->{
                    stage=Stage.NEGOTIATE;
                    return pick(c,Relations.DRAFT+old,4); // include commerce
                }
                case NEGOTIATE->{
                    PeaceTerms truce=c.relations.peace;
                    int amount=truce.indemnity(old);
                    if(truce.value(c,old)<50&&amount<600&&amount+120+truce.fee(c,old)<=c.gold)
                        return pick(c,Relations.DRAFT+old,2);
                    stage=Stage.DECLARE;
                    return pick(c,Relations.DRAFT+old,1);
                }
                case DECLARE->{
                    if(!c.domain.hostile(CROWN,old))add("treaty",old,1);
                    stage=Stage.END;
                }
                case END->{verify(c);return null;}
            }
            return orders.remove();
        }

        void accepted(Campaign p,Order order,Campaign c){
            int rank=c.career.rank;
            check(c.time>=p.time&&rank>=p.career.rank&&rank<=p.career.rank+1,"clock or rank jumped");
            if(rank!=p.career.rank){
                check(order.sheet()!=0&&c.roll.battles>=Career.BATTLES[rank]&&
                    c.career.merit>=Career.NEED[rank]&&c.renown>=Career.STANDING[rank],"unearned rank "+rank);
                rankMask|=1<<rank;
            }
            switch(order.op){
                case "speed"->check(c.speed==4,"speed");
                case "oath"->check(c.career.realm==FREE&&c.roll.urgent()==OATH,"unconfirmed oath");
                case "grant"->check(rank==5&&c.domain.held(c)==0&&c.roll.urgent()==GRANT,"unconfirmed grant");
                case "rebel"->check(rank==6&&c.career.realm==old&&c.roll.urgent()==BANNER,"unconfirmed rebellion");
                case "council"->{
                    answers++;
                    if(order.a==Relations.DRAFT+old){
                        var terms=p.relations.peace;
                        if((order.b&31)==1){
                            boolean accepted=terms.value(p,old)>=50;
                            int expense=terms.fee(p,old)+(accepted?terms.indemnity(old):0);
                            check(c.gold==p.gold-expense&&accepted!=c.domain.hostile(CROWN,old),"failed peace accounting");
                            check(accepted?c.war.truce(CROWN,old)==c.day()+112:!option(c,order.a,1).available(),"truce or waiting period");
                        }else check(c.gold==p.gold&&c.domain.hostile(CROWN,old),"a draft changed the war");
                    }
                    var sheet=Council.page(c,order.a);
                    check(sheet==null||Arrays.stream(sheet.options()).noneMatch(x->x.packet()==order.b),"signature still live");
                    switch(order.a){
                        case OATH->check(rank==1&&c.career.realm==old&&!c.roll.falseName(),"enlistment");
                        case ROLL->check(rank==1&&c.roll.battles==1,"first roll call");
                        case REAR,SHARE,ORDERS,CHEERS->check(rank==order.a-OATH,"promotion "+rank);
                        case GRANT->check(rank==6&&c.domain.held(c)==1&&c.roll.battles>=17&&c.roll.sieges>=3&&
                            c.career.distinctions>0&&c.compact.decrees.exempt(c,c.career.grant),"grant");
                        case BANNER->check(rank==6&&c.career.realm==CROWN&&c.sites.get(fief).faction==CROWN&&
                            c.domain.hostile(CROWN,old),"secession");
                        case FOUND->check(rank==7&&c.career.realm==CROWN&&c.compact.decrees.origins()==2,"founding");
                        case NAME->check(Council.page(c,NAME)==null,"unconfirmed name");
                        case LAW->check(c.compact.decrees.tax(CROWN)==85&&c.compact.decrees.trade(CROWN)==115&&
                            c.gold==p.gold,"first law");
                    }
                }
                case "auto"->{
                    check(p.encounter>=0&&c.encounter<0&&c.battles==p.battles+1&&c.victories==p.victories+1&&
                        c.roll.battles==p.roll.battles+1,"lost or unrecorded engagement");
                    victories++;
                }
                case "flee"->check(p.encounter>=0&&c.encounter<0&&c.battles==p.battles,"disengage");
                case "pardon"->check(c.company.prisoners<p.company.prisoners,"prisoners");
                case "garrison"->{
                    int arm=order.a;
                    check(p.here==c.here&&c.troops[arm]==p.troops[arm]-order.b&&
                        c.sites.get(c.here).watch[arm]==p.sites.get(p.here).watch[arm]+order.b,"troop transfer");
                }
                case "tax"->check(c.sites.get(fief).tax==2,"tax");
                case "works"->{
                    int work=c.sites.get(fief).work;
                    if(stage==Stage.DUTY)check(work==0&&p.gold==c.gold,"free works");
                    else check(work>0&&c.cargo[2]==p.cargo[2]-8&&c.cargo[5]==p.cargo[5]-3,"building materials");
                }
                case "invest"->check(c.domain.siege==town&&c.here==town,"siege");
                case "ram"->check(c.domain.ram>0&&c.domain.siege==town,"ram");
                case "storm"->check(p.domain.ram==2&&c.encounter>=0,"no assault");
                case "treaty"->check(order.b==1&&c.domain.hostile(CROWN,old)&&p.gold==c.gold,"diplomacy");
            }
        }
        void verify(Campaign c){
            var laws=c.compact.decrees;
            check(rankMask==255&&c.career.rank==7&&c.career.realm==CROWN&&c.roll.urgent()<0,"incomplete service");
            check(c.victories==victories&&victories>=18&&c.roll.battles>=17&&c.roll.sieges>=3,"unearned victories");
            check(c.domain.held(c)==2&&laws.foundingSite(fief)&&laws.foundingSite(town)&&
                c.sites.get(fief).lord==HOLDER&&c.sites.get(town).lord==HOLDER&&
                c.sites.get(town).guards()>0&&c.domain.siege<0,"lost estate");
            check(laws.name().equals("金穗王国")&&laws.tax(CROWN)==85&&laws.trade(CROWN)==115&&
                c.domain.hostile(CROWN,old),"royal court");
            check(c.gear.owns(0,5)&&c.gear.worn[0]==5&&c.gear.worn[1]==5&&c.gear.armor()<=20,"royal equipment");
            for(int key=1;key<=9;key++){
                int k=key;
                check(c.chronicle.pages.stream().filter(e->e.key==k).count()==1,"annal "+k);
            }
            check(c.chronicle.pages.stream().anyMatch(e->e.rank==7&&e.title.equals("冠石")&&e.answer.equals("自己戴上")),
                "coronation answer");
            for(int id:new int[]{OATH,ROLL,REAR,SHARE,ORDERS,CHEERS,GRANT,BANNER,CROWNED}){
                var history=Council.page(c,id);
                check(history!=null&&history.options().length==0&&history.lines().length>0,"missing history "+id);
            }
        }
    }

    private record Shot(String name,int page){}
    private final Route route=new Route();
    private final ArrayDeque<Shot> photos=new ArrayDeque<>();
    private int commands,wait,frames,pictures,checks;
    private boolean requestSent;
    private volatile boolean saving;
    private volatile Throwable problem;
    private Campaign seen;
    private Order request;
    private static SurveyLife run;

    private static String state(Campaign c){
        return "day="+c.day()+" time="+c.time+" site="+c.here+" rank="+c.career.rank+
            " realm="+c.career.realm+" wins="+c.victories+" battles="+c.roll.battles+" sieges="+c.roll.sieges+
            " merit="+c.career.merit+" fame="+c.renown+" purse="+c.gold+" troops="+Arrays.toString(c.troops)+
            " held="+c.domain.held(c);
    }

    /** Compare the actual packet on screen with the server's projection and round-trip its full
     * NBT, including AI paths omitted from the packet. Never install the decoded copy into play. */
    private void reload(Minecraft mc,Campaign c,String label){
        String expected=Net.SNAPSHOT.toJson(c);
        saving=true;checks++;
        SurveyTowns.drive(mc,p->{
            try{
                var data=CampaignData.get(p);
                check(data!=null&&data.state.paused&&expected.equals(Net.SNAPSHOT.toJson(data.state)),
                    "client/server mismatch at "+label);
                var tag=data.save(new CompoundTag());
                check(tag.getInt("version")==CampaignData.FORMAT,"ledger version");
                var copy=CampaignData.load(tag).state;
                check(Arrays.equals(tag.getByteArray("state"),Net.JSON.toJson(copy).getBytes(StandardCharsets.UTF_8)),
                    "ledger changed on reload "+label);
                if(label.equals("final"))route.verify(copy);
                trace((label.equals("final")?"LIFE_SAVE":"LIFE_RELOAD")+" success=true stage="+label+
                    " version="+tag.getInt("version")+" "+state(copy)+" pages="+copy.chronicle.pages.size()+
                    " netBytes="+expected.getBytes(StandardCharsets.UTF_8).length);
            }catch(RuntimeException|AssertionError ex){problem=ex;}
            finally{saving=false;}
        });
    }
    private void photo(String name,int page){photos.add(new Shot(name,page));}
    private void planPhoto(Campaign c,Order order){
        if(order==null){
            photo("memory",ROLL);photo("king",6);photo("annals",-1);photo("armour",5);return;
        }
        switch(order.sheet()){
            case OATH->photo("promise",OATH);
            case ROLL->photo("roll",ROLL);
            case REAR->photo("veteran",REAR);
            case SHARE->photo("squad",SHARE);
            case ORDERS->photo("orders",ORDERS);
            case CHEERS->photo("cheers",CHEERS);
            case GRANT->photo("fief",GRANT);
            case BANNER->photo("banner",BANNER);
            case FOUND->photo("founding",FOUND);
            case CROWNED->photo("coronation",CROWNED);
            case LAW->photo("first-law",LAW);
        }
        if(order.op.equals("speed"))photo("origins",INTRO);
        if(order.op.equals("grant"))photo("general",6);
        if(order.op.equals("rebel"))photo("muster",1);
        if(order.op.equals("auto")&&c.domain.siege>=0)photo("siege",0);
        if(order.sheet()==Relations.DRAFT+route.old&&(order.b&31)==1){
            photo("decree",LAW);photo("country",225);
        }
    }
    private void frame(CampaignScreen chart)throws ReflectiveOperationException{
        Shot shot=photos.element();
        Object court=read(chart,"court");
        if(++frames==1){
            // UI navigation only. Use the same page selector as CourtBook.received, including
            // pending decisions whose list positions move during a war.
            if(shot.page>=100){
                var show=court.getClass().getDeclaredMethod("servicePage",int.class);
                show.setAccessible(true);show.invoke(court,shot.page);
            }else chart.showPage(shot.page<0?6:shot.page);
        }
        if(shot.page<0&&frames==7){
            int x=(int)read(court,"x"),y=(int)read(court,"y"),cell=((int)read(court,"w")-14)/4;
            chart.mouseClicked(x+7+3*cell+cell/2,y+33,0);
        }
        if(frames<16)return;
        if(shot.page>=100){
            var council=read(court,"council");
            check(Integer.valueOf(shot.page).equals(read(council,"selected"))&&
                "LETTER".equals(read(council,"view").toString()),"wrong council page "+shot.page);
        }else if(shot.page<0)check((int)read(court,"rolePage")==3,"journal tab");
        else check((int)read(chart,"tab")==shot.page,"wrong tab "+shot.page);
        capture("life-"+shot.name);pictures++;photos.remove();frames=0;
    }

    private void advance(Minecraft mc,CampaignScreen chart)throws ReflectiveOperationException{
        if(saving){check(++wait<400,"ledger timeout");return;}
        if(problem!=null)throw new AssertionError("reload "+problem,problem);
        var c=(Campaign)read(chart,"c");
        if(!c.paused||c==seen&&requestSent){
            check(++wait<1200,"reply timeout "+request);return;
        }
        if(c!=seen){
            wait=0;
            if(seen!=null){
                check(requestSent,"unexpected second snapshot");
                route.accepted(seen,request,c);
                trace("LIFE_ACK #"+commands+" "+request+" "+state(c));
                if(request.sheet()==OATH)reload(mc,c,"oath");
                else if(request.sheet()==GRANT)reload(mc,c,"fief");
                else if(request.op.equals("auto")&&seen.domain.siege>=0)reload(mc,c,"storm");
                else if(request.sheet()==LAW){
                    trace("LIFE_REALM name="+c.compact.decrees.name()+" law="+Council.page(c,LAW).lines()[0]+
                        " village="+c.sites.get(route.fief).name+" town="+c.sites.get(route.town).name);
                }
            }
            seen=c;requestSent=false;
            request=route.next(c);
            planPhoto(c,request);
            if(request==null)reload(mc,c,"final");
            return;
        }
        if(!photos.isEmpty()){frame(chart);return;}
        if(request==null){
            if(++frames<20)return; // Let the last screenshot finish before a stand-alone run exits.
            trace("LIFE_END success=true commands="+commands+" decisions="+route.answers+
                " reloads="+checks+" photos="+pictures+" "+state(c));
            run=null;Survey.complete(mc);return;
        }
        check(++commands<=300,"itinerary stalled");
        if((int)read(chart,"tab")!=0)chart.showPage(0);
        requestSent=true;wait=0;
        Net.send(request.op,request.a,request.b);
    }
    static void tick(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen chart))return;
        if(run==null)run=new SurveyLife();
        try{run.advance(mc,chart);}
        catch(ReflectiveOperationException|RuntimeException|AssertionError ex){
            trace("LIFE_END success=false commands="+run.commands+" stage="+run.route.stage+
                " order="+run.request+" error="+ex+" "+state((Campaign)read(chart,"c")));
            ex.printStackTrace();run=null;mc.stop();
        }
    }
}

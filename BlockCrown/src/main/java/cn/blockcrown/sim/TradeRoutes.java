package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Terrain.W;

/** Signed journeys. Only these new orders own a travelling object. An old
 * StoryWork itinerary with the same number keeps its original obligations. */
public final class TradeRoutes {
    public static final int SHIP=1013, WHEAT=1221, SAIR=1322;
    private static final int PORT=4, CLIFF=23, COURT=8, SILVER=16, FARM=0, MILL=2;
    private static final int OUTBOUND=1, REST=2, MARCH=3, AMBUSH=4, SAFE=5;
    private Sailing ship;
    private SecretCargo cargo;
    private int custody,answer,followUp;
    private boolean kidnap;
    private int sailors,launchedUntil,completed,consecutive;
    private boolean fourth,riverPause,riverSigned;
    private int lockRiver,riverAccord,passUntil,patrol=-1;
    private int acted;

    public static int startSite(int code){
        return switch(code){case SHIP->PORT;case WHEAT->COURT;case SAIR->SILVER;default->-1;};
    }
    private static int mark(int code){
        return switch(code){case SHIP->1;case WHEAT->2;case SAIR->4;default->0;};
    }
    public boolean acted(int code){return (acted&mark(code))!=0;}
    public boolean active(int code){
        return switch(code){case SHIP->ship!=null;case WHEAT->cargo!=null;case SAIR->custody!=0;default->false;};
    }
    public boolean opened(){return completed>0;}
    public boolean loaded(){return cargo!=null&&cargo.loaded();}
    public boolean mill(Campaign c){return opened();}
    public boolean launched(Campaign c){return c.time<launchedUntil;}
    public boolean shipVisible(){return ship!=null;}
    public double shipX(){return ship==null?-1:ship.x;}
    public double shipY(){return ship==null?-1:ship.y;}
    public int sailorLosses(){return sailors;}
    public int patrols(){return cargo==null?0:cargo.posts.length;}
    public int seenX(int i){return i>=0&&i<patrols()?cargo.posts[i].seenX:-1;}
    public int seenY(int i){return i>=0&&i<patrols()?cargo.posts[i].seenY:-1;}
    public int raider(){return ship!=null&&ship.fighting&&ship.privateers?3:-1;}
    public boolean pauseQuestion(){return custody==REST;}
    public int engagement(int key){
        return key==10&&ship!=null&&ship.fighting?SHIP:key==13&&custody==AMBUSH?SAIR:0;
    }
    public int next(Campaign c,int code){
        if(!active(code))return -1;
        return switch(code){
            case SHIP->ship.fighting?-1:CLIFF;
            case SAIR->custody==REST||custody==AMBUSH?-1:COURT;
            case WHEAT->cargo.next();
            default->-1;
        };
    }
    public String progress(Campaign c,int code){
        if(!active(code))return "";
        return switch(code){
            case SHIP->ship.fighting?(ship.privateers?"暮砧私掠船":"海寇")+"登船，我方水手 20 人，可亲战或指挥":
                (ship.near(c)?"护送商船":"商船停航等候，跟上船标")+"。点海崖村沿岸同行";
            case SAIR->custody==REST?"歇脚时回应赛尔":custody==AMBUSH?"赛尔旧部劫人，须亲战":"押送赛尔到雾峡堡";
            case WHEAT->cargo.progress(c);
            default->"";
        };
    }
    public String blocked(Campaign c,int code){
        int start=startSite(code);
        if(start<0)return "无此行程";
        if(active(code))return "已在途中";
        if(c.encounter>=0||c.mission.active()||c.domain.siege>=0)return "先结束眼前的战斗";
        if(c.here!=start)return "请到"+c.sites.get(start).name;
        return code==WHEAT&&opened()?missing(c,ChapterTasks.FEE):"";
    }
    /** One immutable draw per choice. Asking about it, rerouting or saving
     * never advances the campaign's shared random stream. */
    private static boolean draw(Campaign c,int code,int chance){
        return (Terrain.mix(c.seed+code*0x9e3779b97f4a7c15L)>>>1)%100<chance;
    }
    public boolean start(Campaign c,int code){
        if(!blocked(c,code).isEmpty())return false;
        switch(code){
            case SHIP->{ship=Sailing.depart(c);sailors=0;}
            case WHEAT->{
                // Stories signs and pays the first trip. A repeat has no second chapter.
                if(opened())c.gold-=ChapterTasks.FEE;
                cargo=new SecretCargo(c.time+5*PER_DAY);
            }
            case SAIR->{
                custody=OUTBOUND;answer=0;
                kidnap=draw(c,code,c.stories.hiddenPath()?70:50);
                trust(c,5,-8);
            }
            default->{return false;}
        }
        acted|=mark(code);
        return true;
    }
    public boolean answer(Campaign c,int choice){
        if(custody!=REST||choice<1||choice>4||c.encounter>=0||c.mission.active()||c.domain.siege>=0)return false;
        answer=choice;custody=MARCH;
        if(choice==3)c.stories.sairTestimony(c);
        if(choice==4)trust(c,5,-3);
        String reply=switch(choice){
            case 1->"不说话也行。林子里话多的，都活不长。";
            case 2->"行，我闭嘴。可我闭不闭嘴，那把火都烧过了。";
            case 3->"钱是赤岭给的，火是我点的。进屋的有十七个，我数过。烧完再数，只有十六个。";
            default->"打吧。白桦驿那些人，连个给他们开门的都没有。";
        };
        c.chronicle.choice(c,0,"赛尔中途歇脚",reply,new String[]{"不答","喝止","追问","动手"}[choice-1]);
        c.note("赛尔说 “"+reply+"”"+(choice==3?"  赛尔证言，证力 2 点":choice==4?"  乌尔夫交情减少 1 点":""));
        // An arrival on foot can consume the entire last leg in a single report.
        prisoner(c);
        return true;
    }
    public boolean engage(Campaign c,int key){
        int code=engagement(key);
        if(code==0)return false;
        String reason=c.mission.blocked(c);
        if(!reason.isEmpty()){c.message=reason;return false;}
        return c.mission.begin(c,FieldMission.ESCORT,key,startSite(code));
    }
    /** Called by the server after removing the temporary field enemy. The
     * remaining twenty sailors are never added to or charged to the army roll. */
    public boolean battle(Campaign c,int code,int outcome,int sailorLosses){
        if(outcome<FieldMission.WITHDRAW||outcome>FieldMission.SUCCESS)return false;
        boolean won=outcome==FieldMission.SUCCESS;
        if(code==SHIP&&engagement(10)==SHIP){
            sailors=Math.min(20,Math.max(0,sailorLosses));
            if(!won){
                ship=null;trust(c,2,-3);
                c.stories.routeResult(c,code,false);
            }else{
                ship.fighting=false;ship.sail(c);
                c.note("商船守住了，20 名水手中损失 "+sailors+" 人。继续前往海崖村");
            }
            return true;
        }
        if(code==SAIR&&engagement(13)==SAIR){
            if(!won){
                custody=0;trust(c,4,-3);
                c.stories.routeResult(c,code,false);
            }else{
                custody=SAFE;
                c.note("赛尔仍在队中，继续前往雾峡堡");
                if(c.here==COURT)delivered(c);
            }
            return true;
        }
        return false;
    }
    private void delivered(Campaign c){
        custody=0;followUp=c.time+10*PER_DAY;
        trust(c,4,8);
        c.stories.routeResult(c,SAIR,true);
    }
    private void prisoner(Campaign c){
        if(custody==0||custody==REST||custody==AMBUSH||c.encounter>=0||c.domain.siege>=0)return;
        Site end=c.sites.get(COURT),start=c.sites.get(SILVER);
        double left=Math.hypot(c.x-end.x,c.y-end.y),distance=Math.hypot(start.x-end.x,start.y-end.y);
        if(custody==OUTBOUND&&(left<=distance*.56||c.here==COURT)){
            custody=REST;
            c.halt();c.note("中途歇脚，按 P 找乌尔夫，回应赛尔");
        }else if(custody==MARCH&&kidnap&&(left<=distance*.37||c.here==COURT)){
            custody=AMBUSH;
            c.halt();c.note("赛尔旧部劫人，按 P 找乌尔夫，亲战");
        }else if(c.here==COURT&&(custody==SAFE||custody==MARCH&&!kidnap))delivered(c);
    }
    private void escort(Campaign c,boolean advance){
        if(ship==null||ship.fighting||!ship.near(c)||c.encounter>=0||c.domain.siege>=0)return;
        if(advance&&!ship.path.isEmpty()){
            Position pos=c.advance(ship.x,ship.y,ship.path,c.speedBase());
            ship.x=pos.x();ship.y=pos.y();
        }
        // The player may reach the quay a fraction of a step before the
        // escort, particularly when rounding the beach or resuming a save.
        // Count a docked arrival only if both are in the same port radius.
        Site dock=c.sites.get(CLIFF);
        boolean docked=c.here==CLIFF&&ship.past&&Math.hypot(ship.x-dock.x,ship.y-dock.y)<=3.5;
        if(!ship.near(c)||!ship.path.isEmpty()&&!docked)return;
        if(!ship.past){
            if(ship.attack){
                ship.fighting=true;ship.privateers=c.domain.hostile(FrontTreaties.a(c,1),FrontTreaties.b(c,1));
                c.halt();c.note("商船遇袭，按 P 找灰帆·莫德。"+progress(c,SHIP));
            }else ship.sail(c);
        }else if(docked){
            ship=null;launchedUntil=c.time+30*PER_DAY;
            trust(c,2,sailors>10?3:8);
            c.stories.routeResult(c,SHIP,true);
        }
    }
    void arrive(Campaign c){
        if(cargo!=null)grain(c,true);
        if(custody!=0)prisoner(c);
        if(ship!=null)escort(c,false);
    }
    void tick(Campaign c){
        if(followUp>0&&c.compact.estates.sairDelivered())followUp=0;
        if(followUp>0&&c.time>=followUp&&!c.compact.absent(c,5)){
            followUp=0;
            if(answer!=4)trust(c,5,3);
            String question=answer==4?"他肋下那片淤青都发黄了，说是你打的。我问你，人已经绑在手里了，你打他图什么？":
                "上回你从我门口押走的那个人，是我姐姐的儿子。他肋下有伤，说是路上摔的。我要听你亲口说，你打了他没有？";
            String receipt=answer==4?"押送时动过手":"没有。他的伤还是我给包的。";
            c.note("乌尔夫问 “"+question+"”"+(answer==4?"":"  乌尔夫交情增加 1 点"));
            if(answer==4)c.chronicle.result(c,0,"乌尔夫《自家人》",question,receipt);
            else c.chronicle.reply(c,0,"乌尔夫《自家人》",question,receipt);
        }
        if(cargo!=null){
            if(c.time>cargo.deadline||c.here==MILL||c.here==FARM)grain(c,false);
            if(cargo!=null&&cargo.check(c))confiscate(c);
        }
        if(custody!=0)prisoner(c);
        if(ship!=null)escort(c,true);
    }
    /** Only an explicit trip to the ship's destination takes the coast road.
     * Leaving to do other work is legal; the boat waits, it never teleports. */
    List<Integer> shoreRoad(Campaign c,int tx,int ty){
        if(ship==null||ship.fighting)return null;
        Site to=c.sites.get(CLIFF);
        if(tx!=to.x||ty!=to.y)return null;
        List<Integer> path=new ArrayList<>();
        int at=Campaign.anchor(c.seed,ship.x,ship.y);
        if(at<0)return null;
        int x=at%W,y=at/W;
        if(c.x!=ship.x||c.y!=ship.y){
            var chase=c.route(c.x,c.y,x,y);
            if(chase.isEmpty()&&(c.x!=x||c.y!=y))return null;
            path.addAll(chase);
        }
        path.addAll(ship.path);
        if(!ship.past)path.addAll(c.route(ship.bay%W,ship.bay/W,tx,ty));
        return path;
    }
    private static final class Sailing {
        double x,y;
        int bay;
        boolean past,attack,fighting,privateers;
        List<Integer> path;
        static Sailing depart(Campaign c){
            Site from=c.sites.get(PORT),to=c.sites.get(CLIFF);
            Sailing s=new Sailing();
            s.x=from.x;s.y=from.y;s.attack=draw(c,SHIP,50);
            s.bay=coast(c,from,to);
            s.path=c.route(s.x,s.y,s.bay%W,s.bay/W);
            return s;
        }
        private static int coast(Campaign c,Site from,Site to){
            var atlas=Terrain.atlas(c.seed);
            int bay=-1,best=Integer.MAX_VALUE;
            // Search the sea-facing coast once when signing. A real reachable
            // shore with two adjacent columns gives the field room for a deck.
            for(int x=from.x-13;x<=to.x+5;x++)for(int z=to.y-7;z<=to.y+31;z++){
                if(!atlas.connected(x,z)||atlas.kind(x,z+1)!=Terrain.WATER)continue;
                int sides=0;
                for(int n=x-1;n<=x+1;n+=2)
                    if(atlas.connected(n,z)&&atlas.kind(n,z+1)==Terrain.WATER)sides++;
                if(sides<1)continue;
                int cost=(int)(3*(Math.hypot(x-from.x,z-from.y)+Math.hypot(x-to.x,z-to.y)))+(2-sides)*8;
                if(cost<best){best=cost;bay=x+W*z;}
            }
            if(bay>=0)return bay;
            List<Integer> road=c.route(from.x,from.y,to.x,to.y);
            return road.isEmpty()?from.x+W*from.y:road.get(road.size()/2);
        }
        void sail(Campaign c){
            past=true;Site end=c.sites.get(CLIFF);
            path=c.route(x,y,end.x,end.y);
        }
        boolean near(Campaign c){return Math.hypot(x-c.x,y-c.y)<=3.5;}
        boolean valid(){
            return point(x,y)&&tile(bay)&&steps(path)&&!(past&&fighting)&&(!fighting||attack&&path.isEmpty());
        }
    }

    private void grain(Campaign c,boolean arriving){
        if(c.time>cargo.deadline){
            Site s=c.sites.get(MILL);
            s.prosperity=Math.max(0,s.prosperity-3);
            consecutive=0;
            cargo=null;
            c.note("秘密商路逾期，石泉村繁荣减少 3 点");
            if(!opened())c.stories.routeResult(c,WHEAT,false);
        }else if(c.here==FARM&&!cargo.departed){
            cargo.collect(c,fourth);
            c.note("青禾村装麦完毕，"+progress(c,WHEAT));
        }else if(c.here==MILL&&cargo.loaded()){
            Site s=c.sites.get(MILL);
            int food=cargo.loaves,grain=cargo.wheat;
            // The village receives the very batch that travelled. Full market
            // stalls do not turn excess food into a second cash payment.
            s.stock[0]+=Math.min(food,s.space(0));
            s.stock[1]+=Math.min(grain,s.space(1));
            c.compact.localAid(c,MILL,5);
            boolean replacement=cargo.losses>0;
            trust(c,4,replacement?3:8);
            cargo=null;
            completed++;
            if(++consecutive>=3)fourth=true;
            c.note("石泉村收粮，民心增加 5 点，伊蕾娜交情增加 "+(replacement?1:2)+" 点"+(consecutive==3?"，赤岭增设巡兵":""));
            if(completed==1)c.stories.routeResult(c,WHEAT,true);
        }else if(arriving&&c.here==MILL&&cargo.losses>0){
            // The miller can only see an empty cart after arrival, once per visit.
            // The deadline itself is inclusive. At that instant at most one tick remains.
            String left=Stories.waitTime(Math.max(1,cargo.deadline-c.time));
            c.note("磨工：“你人到了，麦子呢？磨还空着，只剩"+left+"了，你快想想办法。”");
        }
    }
    private void confiscate(Campaign c){
        cargo.wheat=cargo.loaves=0;cargo.losses++;
        trust(c,0,-8);
        if(c.career.realm==0)c.career.loyalty=bound(c.career.loyalty-8);
        c.halt();
        c.note("赤岭巡兵查扣粮食，奥德里克交情减少 2 点"+(c.career.realm==0?"，忠诚降低 8 点":"")+"。"+cargo.progress(c));
        c.note("麦子叫巡兵拖走了。石泉村的磨还空着，得上别处买一批补上。");
    }
    /** The original pre-paid grain has its own seal. Only a subsequent
     * voluntary purchase can replace a confiscated load. */
    void purchase(Campaign c,int good,int bought){
        if(cargo==null||cargo.losses==0||cargo.loaded()||good>1||bought<=0||c.time>cargo.deadline)return;
        if(c.here==MILL){
            c.message="须从别处买粮运来石泉村";
            return;
        }
        if(good==1)cargo.boughtGrain+=bought;
        else cargo.boughtBread+=bought;
        cargo.boughtGrain=Math.min(cargo.boughtGrain,c.cargo[1]);
        cargo.boughtBread=Math.min(cargo.boughtBread,c.cargo[0]);
        if(cargo.boughtGrain+3*cargo.boughtBread<SecretCargo.BATCH)return;
        int loaves=Math.max(0,(SecretCargo.BATCH-cargo.boughtGrain+2)/3);
        int wheat=SecretCargo.BATCH-loaves*3;
        c.cargo[0]-=loaves;c.cargo[1]-=wheat;
        cargo.loaves=loaves;cargo.wheat=wheat;
        cargo.boughtGrain=cargo.boughtBread=0;
        c.note("已补装"+(loaves>0?"面包 "+loaves+" 份":"")+(wheat>0?"小麦 "+wheat+" 份":"")+"。"+cargo.progress(c));
    }
    public boolean canPass(Campaign c){
        if(c.encounter<0||c.encounter>=c.parties.size()||c.mission.active()||c.domain.siege>=0)return false;
        Party p=c.parties.get(c.encounter);
        return p.kind==2&&p.faction==c.compact.decrees.effective(2)&&p.count>0&&
            !c.compact.estates.deputy(c,p)&&c.stories.tasks.canPass(c);
    }
    boolean pass(Campaign c,int id,int stamp){
        if(id!=c.encounter||stamp!=c.time||!canPass(c)||!c.stories.tasks.pass(c))return false;
        c.encounter=-1;
        patrol=id;passUntil=c.time+4*PER_HOUR;
        c.halt();c.note("报乌尔夫之名，银杉巡哨放行");
        return true;
    }
    boolean passed(Campaign c,Party p){
        return c.time<passUntil&&p.kind==2&&p.faction==c.compact.decrees.effective(2)&&patrol>=0&&patrol<c.parties.size()&&
            c.parties.get(patrol)==p&&c.tracking!=patrol;
    }
    public double caravan(Campaign c,int site){
        return (site==19||site==21)&&c.stories.choice(1,4)==1&&!c.stories.failed(1,4)?.8:1.;
    }
    /** One draw per convoy leg and threatening force. The same brigands
     * cannot immediately reroll a protected shipment on every map tick. */
    boolean safeConvoy(Campaign c,Party p,Party threat){
        if(p.kind!=0)return false;
        double loss=p.faction==c.compact.decrees.effective(1)&&launched(c)?.8:1.;
        loss*=Math.min(caravan(c,p.origin),caravan(c,p.destination));
        loss*=Math.min(c.stories.tasks.caravan(p.origin),c.stories.tasks.caravan(p.destination));
        if(loss>=1)return false;
        int signature=((p.origin+1)*53+p.destination+1)*73+c.parties.indexOf(threat);
        return Terrain.hash(c.seed,signature,p.departedAt)%100>=Math.round(loss*100);
    }
    /** A shortage in one of the six northern communities is resolved once
     * per supply check. No other realm or national grain balance is changed. */
    boolean scarcity(Campaign c,int site,int stamp){
        if(site<24||site>29||c.sites.get(site).faction!=c.compact.decrees.effective(4))return true;
        double risk=c.stories.tasks.shortage(c,site);
        return risk>=1||Terrain.hash(c.seed,site,stamp)%100<Math.round(risk*100);
    }
    static String keys(Campaign c,int site){
        return site==24&&c.stories.tasks.keys()?"九户分掌钥匙，不能调粮":"";
    }
    void fought(Campaign c,int a,int b){
        if(FrontTreaties.pair(c,a,b)==1)lockRiver=c.time;
    }
    public boolean recent(Campaign c){return lockRiver>0&&c.time-lockRiver<7*PER_DAY;}
    public boolean signedAccord(Campaign c){return riverSigned||c.compact.finalPeace();}
    void ratified(){
        if(riverAccord!=0){riverSigned=true;riverPause=false;riverAccord=0;}
    }
    public void peace(Campaign c){
        if(c.compact.finalPeace())return;
        int a=FrontTreaties.a(c,1),b=FrontTreaties.b(c,1);
        riverAccord=c.day()+30;riverSigned=false;
        riverPause=c.domain.hostile(a,b)||c.war.suspended(a,b);
        if(riverPause){
            if(c.war.pause(c,a,b,30))c.fronts.openChain(c,30);
        }else c.war.peace(c,a,b,30);
    }
    public void restorePeace(Campaign c,int days){
        if(signedAccord(c))return;
        int a=FrontTreaties.a(c,1),b=FrontTreaties.b(c,1);
        int remaining=Math.min(days,riverAccord-c.day());
        if(remaining<=0)return;
        if(riverPause){
            if(c.war.pause(c,a,b,remaining))c.fronts.openChain(c,remaining);
        }else c.war.peace(c,a,b,remaining);
    }
    public boolean breach(Campaign c){
        int a=FrontTreaties.a(c,1),b=FrontTreaties.b(c,1);
        if(signedAccord(c)||c.domain.hostile(a,b)||riverAccord<=c.day()||c.war.truce(a,b)>riverAccord||
            c.compact.allied(a,b)||!c.compact.congress.warAllowed(c,a,b)||
            c.war.nations[a].exile!=0||c.war.nations[b].exile!=0||
            c.domain.lands(c,a)==0||c.domain.lands(c,b)==0)return false;
        if(riverPause){
            if(!c.war.resumeWar(c,a,b))return false;
            c.fronts.cancelChain(c);
        }else{
            if(c.war.fighting(c,a)>=2||c.war.fighting(c,b)>=2)return false;
            c.war.liftTruce(c,a,b);
            if(!c.war.declare(c,a,b))return false;
        }
        riverAccord=0;riverPause=false;
        return true;
    }
    static boolean tile(int n){return n>=0&&n<Terrain.W*Terrain.H;}
    static boolean point(double x,double y){return Double.isFinite(x)&&Double.isFinite(y)&&Terrain.valid(round(x),round(y));}
    static boolean steps(List<Integer> route){
        if(route==null||route.size()>W*Terrain.H)return false;
        for(Integer n:route)if(n==null||!tile(n))return false;
        return true;
    }
    public boolean valid(Campaign c){
        if(custody<0||custody>SAFE||answer<0||answer>4||followUp<0||lockRiver<0||riverAccord<0||
            patrol< -1||patrol>=c.parties.size()||passUntil<0||
            sailors<0||sailors>20||launchedUntil<0||completed<0||consecutive<0||consecutive>completed||(acted&~7)!=0)return false;
        if(ship!=null&&(!acted(SHIP)||!ship.valid())||cargo!=null&&(!acted(WHEAT)||!cargo.valid()))return false;
        if(custody!=0&&(!acted(SAIR)||followUp!=0||(custody<=REST)!=(answer==0)))return false;
        return c.mission.chapter==null||c.mission.chapter.code!=SHIP&&c.mission.chapter.code!=SAIR||
            engagement(c.mission.action)==c.mission.chapter.code;
    }
}

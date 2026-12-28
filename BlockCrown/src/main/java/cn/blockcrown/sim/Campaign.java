package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Single authority for a campaign. All mutable state is plain data and survives a Gson round trip.
 * A route stores only its remaining tile centres. The clock advances on server ticks, never wall time.
 */
public final class Campaign {
    public static final String[] GOODS = {"面包", "小麦", "原木", "羊毛", "皮革", "铁锭"};
    public static final String[] UNITS = {"民兵", "步兵", "射手", "骑兵"};
    // Display banners include the local garrison in revolt. National ledgers
    // and playable oaths still end at Dominion.CROWN.
    public static final String[] FACTIONS = {"赤岭侯国","河誓同盟","银杉王廷","暮砧公国","霜隘公国","碧湾商邦","琥砂王庭","枫原诸部","金穗王国","琥珀关叛军"};
    /** Current flag only. Historical entries and ancestral seats keep their own names. */
    public String country(int side){return Statecraft.country(this,side);}
    public static final int HIRE = 10;
    public static final int[] UPGRADE = {0,16,18,32}, XP = {0,8,8,15};
    private static final int[] BASE = {4,3,4,6,9,14}, TARGET = {72,45,50,40,30,36};
    private static final int MAX_LOG = 16;
    public static final int PER_HOUR = 10, PER_DAY = 240;

    public Dominion domain=new Dominion();
    public Career career=new Career();
    public Chronicle chronicle=new Chronicle();
    public Wardrobe gear=new Wardrobe();
    public Company company=new Company();
    public Tales tales=new Tales();
    public Wagon wagon=new Wagon();
    public Audience audience=new Audience();
    public Stories stories=new Stories();
    public TradeRoutes routes=new TradeRoutes();
    public Roster roster=new Roster();
    public WarCouncil war=new WarCouncil();
    public FrontEvents fronts=new FrontEvents();
    public Compact compact=new Compact();
    public MusterRoll roll=new MusterRoll();
    public FieldMission mission=new FieldMission();
    public Naval naval=new Naval();
    public Enterprise enterprise=new Enterprise();
    public Governor governor=new Governor();
    public Smithy smithy=new Smithy();
    public Talents talents=new Talents();
    public Professions professions=new Professions();
    public Tourney tourney=new Tourney();
    public Lineup lineup=new Lineup();
    public FieldRecord fieldRecord=new FieldRecord();
    public Spoils spoils=new Spoils();
    public Honour honour=new Honour();
    public Household household=new Household();
    public Relations relations=new Relations();
    public int sales,trained;
    public long seed, random;
    public double x,y;
    public int time=60, fraction, speed=1;
    public boolean raidWatch;
    public transient boolean raidLost;
    transient HomeStay stay;
    public transient int stayEnd;
    public boolean residing(){return stayEnd>time&&!paused;}
    public void endResidence(){
        if(stay==null&&stayEnd==0)return;
        stay=null;stayEnd=0;paused=true;
    }
    public boolean paused=true;
    public int resumeX=-1,resumeY=-1,resumeCompany=-1;
    public int targetX=-1, targetY=-1, here=-1, encounter=-1, tracking=-1;
    public int waitUntil=-1, workSite=-1, lastWork=-1;
    public int questTo=-1, questReward, deadline=-1, lastQuest=-1;
    public PostTerms postTerms=new PostTerms();
    public int gold=200, morale=60, renown, xp;
    public int safeUntil=90, battles, victories;
    public static final String FIRST_CALL="第一次点名待答复";
    private static final String OWN_DEAD="本队阵亡 ";
    private int lastReportAt=-1;
    /** Orders resume in the footer as soon as the company sets out. */
    public boolean battleNotice(){
        return paused&&encounter<0&&lastReportAt==time&&message!=null&&message.contains(OWN_DEAD);
    }
    public int[] troops={3,0,0,0}, cargo={10,0,0,0,0,0};
    public String message="",playerName="旅人";
    public int storyVersion;
    public List<String> log = new ArrayList<>();
    public List<Integer> path = new ArrayList<>();
    public List<Site> sites = new ArrayList<>();
    public List<Party> parties = new ArrayList<>();

    public static final class Site {
        public String name;
        public int x,y,faction,recruits,cash;
        public boolean town;
        public int[] stock,production;
        public int lord=-1,wall,work,prosperity=60,net,tax=1,protectedUntil;
        public int premiumUntil;
        public int[] watch={0,0,0,0};
        public int guards(){return watch[0]+watch[1]+watch[2]+watch[3];}
        public int guardLimit(){return town?40:18;}
        public int freeBunks(){return Math.max(0,guardLimit()-guards());}
        public Site() {}
        Site(String name,int x,int y,int faction,boolean town,int[] stock,int[] production) {
            this.name=name; this.x=x; this.y=y;
            this.faction=faction; this.town=town;
            this.stock=stock; this.production=production;
            cash=town ? 1000 : 380;
            recruits=town ? 3 : 6;
        }
        int price(int i,int quantity,boolean buy) {
            double scarcity = Math.sqrt((double) TARGET[i]/Math.max(1,quantity));
            double value = BASE[i] * Math.max(.5,Math.min(2.0,scarcity));
            return Math.max(1,(int)Math.round(value*(buy ? 1.05 : .95)*(buy&&premiumUntil>0?1.1:1)));
        }
        public int buy(int good) { return price(good,stock[good],true); }
        public int sell(int good) { return price(good,stock[good],false); }
        public int space(int good) { return Math.max(0,TARGET[good]*4-stock[good]); }

        // Local producers suspend excess output; households ration scarce goods and release
        // a small amount of home production after a shortage. Neither rule touches cargo in transit.
        void balanceStock(int i) {
            int low=TARGET[i]/4, high=TARGET[i]*2, rate=production[i];
            if(rate>0) {
                if(stock[i]<high) stock[i]+=Math.min(rate, high-stock[i]);
                else if(stock[i]>high) stock[i]-=Math.min(stock[i]-high, 1+rate/3);
            } else if(stock[i]<low) {
                stock[i]+=Math.max(1,(low-stock[i])/3);
            } else {
                stock[i]-=Math.min(-rate,stock[i]-low);
            }
        }
    }

    public static final class Party {
        public String name;
        public int kind, faction, count;
        public double x, y;
        public int destination=-1, origin, purse=300, good=-1, freight;
        int departedAt;
        public int inactiveUntil;
        public int denUntil;
        public int hero=-1,camp=-1,readyAt;
        public boolean expedition,hardened;
        public boolean deserters;
        public int intent,rethink,recalls;
        public List<Integer> path = new ArrayList<>();
        public Party() {}
        Party(String name,int kind,int faction,int count,int origin,Site s) {
            this.name=name; this.kind=kind; this.faction=faction; this.count=count;
            x=s.x; y=s.y; this.origin=origin;
        }
    }

    public static Campaign create(long seed) {
        Campaign c=new Campaign();
        c.storyVersion=1;c.roll.start();c.seed=seed;
        c.random=seed;
        Realm.populate(c);
        c.place(0);
        WorldAI.populate(c);
        Dominion.init(c);
        WorldAI.frontier(c);
        c.roster.start(c);
        c.chronicle.add(c,Chronicle.START,"青禾村的清晨",
            "天刚亮，三个同乡已经在村口等你。车上装着十个面包，你腰里有两百银。募兵官把名册摊在木桶上，等人来报名。");
        c.note("青禾村的桑禾有事相托，点人物交谈，也可点军役入伍");
        return c;
    }
    /** An old square covered 3x3 new strategic squares. Re-chart terrain, retain player property,
     * original markets, correspondence, progress, money, inventory and the surviving roster. */
    public static Campaign migrate(Campaign old) {
        if(old==null||old.sites==null||old.sites.size()!=8)throw new IllegalArgumentException("Invalid 0.1 campaign");
        Campaign c=new Campaign();
        c.seed=old.seed;c.random=old.random;c.time=old.time;c.speed=old.speed;
        c.gold=old.gold;c.troops=old.troops.clone();c.morale=old.morale;c.cargo=old.cargo.clone();
        c.battles=old.battles;c.victories=old.victories;c.renown=old.renown;c.xp=old.xp;
        c.questTo=old.questTo;c.deadline=old.deadline;c.lastQuest=old.lastQuest;c.questReward=old.questReward;
        c.lastWork=old.lastWork;c.log=new ArrayList<>(old.log);
        Realm.populate(c);
        for(int i=0;i<old.sites.size();i++){
            Site from=old.sites.get(i),to=c.sites.get(i);
            to.stock=from.stock.clone();to.recruits=from.recruits;to.cash=from.cash;
        }
        if(old.here>=0&&old.here<8)c.place(old.here);
        else{
            int point=anchor(c.seed,old.x*3,old.y*3);
            if(point<0)c.place(WorldAI.closest(c,old.x*3,old.y*3,-1));
            else{c.x=point%Terrain.W;c.y=point/Terrain.W;c.here=c.nearestSite();}
        }
        WorldAI.populate(c);
        for(int i=0;i<Math.min(11,old.parties.size());i++){
            Party a=old.parties.get(i),b=c.parties.get(i);
            if(a.kind!=b.kind)continue;
            int anchor=anchor(c.seed,a.x*3,a.y*3);
            if(anchor<0)continue;
            b.x=anchor%Terrain.W;b.y=anchor/Terrain.W;b.count=a.count;b.purse=a.purse;
            b.good=a.good;b.freight=a.freight;b.inactiveUntil=a.inactiveUntil;
            b.origin=a.origin;b.destination=a.destination;b.path.clear();
            if(b.kind==0&&b.destination>=0&&b.destination<8){
                Site dest=c.sites.get(b.destination);b.path=c.route(b.x,b.y,dest.x,dest.y);
            }
        }
        // Merchant routes above carry their original batches. Undo any opening purchases prepared
        // by the fresh NPC templates so that an old market is not charged for those batches twice.
        for(int i=0;i<old.sites.size();i++){
            c.sites.get(i).stock=old.sites.get(i).stock.clone();c.sites.get(i).cash=old.sites.get(i).cash;
        }
        Dominion.init(c);
        WorldAI.frontier(c);
        c.safeUntil=c.time+40;c.domain.nextTreaty=c.day()+6;
        if(old.encounter>=0&&old.encounter<11&&c.parties.get(old.encounter).count>0)c.encounter=old.encounter;
        Chronicle.resume(c);
        c.note("行军图已重绘，部下和财物已移交，旧行军令已解除");
        return c;
    }
    public int day() { return time/PER_DAY+1; }
    public int hour() { return time/PER_HOUR%24; }
    public int minute() { return time%PER_HOUR*6; }
    /** The campaign starts at dawn. MC's day boundary is six hours after midnight. */
    public long sunTicks(){return (long)time*100+18000;}
    public int count() { return troops[0]+troops[1]+troops[2]+troops[3]; }
    /** Return the amount actually credited. Leave legacy totals above 100
     * intact rather than silently taking renown away when receiving a reward. */
    int gainRenown(int points){
        int awarded=Math.min(Math.max(0,points),Math.max(0,100-renown));
        renown+=awarded;
        return awarded;
    }
    public int limit() { return Math.min(40,20+renown/10+career.rank*2+talents.command()); }
    public int desertionThreshold(){return compact.decrees.commons.desertion(this)?25:20;}
    public int wages() {return wagesWith(0);}
    public int wagesWith(int extra) {
        int pay=extra+troops[0]+2*troops[1]+2*troops[2]+4*troops[3]+company.extra(this)+stories.retainer(this)+roll.cohort.wages(this);
        return pay>0&&household.travelling(5)?pay-Math.max(1,pay/20):pay;
    }
    public int guardLimit(Site s){return s.guardLimit()+(s.lord==Dominion.HOLDER&&household.garrison(this,s)?6:0);}
    public int freeBunks(Site s){return Math.max(0,guardLimit(s)-s.guards());}
    public int hirePrice(){return honour.recruitment(this);}
    public int load() { int n=0; for (int q:cargo) n+=q; return n; }
    public int capacity() { return 36+4*count()+TroopKit.HORSE_LOAD*troops[3]+(tales.with(4)?24:0)+(household.travelling(1)?16:0)+talents.pack(this)+professions.pack(); }
    public int dailyFood() { return foodFor(company.occupied(this)); }
    public int foodFor(int occupied) { return Math.max(1,(occupied+company.prisoners+3)/3-(stories.partyRole(this,4)?1:0)-(household.travelling(4)?1:0)); }
    public int foodDays() { return cargo[0]/dailyFood(); }
    public int questDays() { return questTo<0 ? 0 : Math.max(0,(deadline-time+PER_DAY-1)/PER_DAY); }
    double speedBase() {
        double mounted=troops[3]/(count()+1.0);
        return 12.4*(tales.with(1)?stories.partyRole(this,1)?1.15:1.08:1)*(1+mounted*.3)*(1-.008*company.occupied(this)-.006*company.prisoners)*(.9+morale/600.0)
                * Math.max(.35,1-Math.max(0,load()/(double)capacity()-1))*(routes.loaded()?.8:1.)*talents.pace();
    }
    public double marchSpeed() {
        if(enterprise.accompanying(this))return enterprise.pace(this);
        int tile=path.isEmpty() ? round(y)*Terrain.W+round(x) : path.get(0);
        return speedBase()*groundRate(Terrain.at(seed,tile%Terrain.W,tile/Terrain.W),true);
    }
    public double groundRate(int tile,boolean player){
        return player&&tile==Terrain.SAND&&household.travelling(6)?1:Terrain.speed(tile);
    }
    /** Passive chart encounters only. Deliberate pursuit, escorts and
     * first-person walking keep their own contact distances. */
    public double encounterRadius(){return stories.partyRole(this,6)?.9:1.15;}
    static int round(double d) { return (int)Math.round(d); }
    int next(int limit) {
        random+=0x9e3779b97f4a7c15L;
        return (int)((Terrain.mix(random) >>> 1)%limit);
    }
    void note(String text) {
        message=text;
        log.add(0,"第"+day()+"日 "+hour()+"时    "+text);
        if(log.size()>MAX_LOG) log.remove(log.size()-1);
    }
    private void place(int index) {
        Site s=sites.get(index);
        x=s.x; y=s.y; here=index;
    }
    void halt() {
        endResidence();
        tracking=-1; career.join=-1; targetX=-1; targetY=-1;
        path.clear(); waitUntil=-1; workSite=-1; paused=true;
    }

    void clearRoute(){
        resumeX=resumeY=resumeCompany=-1;
    }
    private void rememberMeeting(){
        if(tracking<0||career.join!=tracking)return;
        // Keep the original coordinates as the client's acknowledgement token. The
        // company keeps marching, so a new route is computed against its live position.
        resumeCompany=tracking;resumeX=targetX;resumeY=targetY;
    }
    private void resume(int x,int y){
        if(resumeX<0||x!=resumeX||y!=resumeY)return;
        if(resumeCompany<0){travel(x,y,-1);return;}
        if(!career.canJoin(this,resumeCompany)){
            clearRoute();note("原定会合的军团已无法接应，请在军役簿另选一支");return;
        }
        career.attach(this,resumeCompany);
    }

    /** The only public input apart from tick and the verified field-battle callback. */
    public void command(String op,int a,int b) {
        if(op==null)return;
        if(stay!=null){
            if("pause".equals(op)||"stop".equals(op)){
                endResidence();note("提前结束休整。");
            }else message="先按空格结束休整";
            return;
        }
        var conduct=honour.before(this);
        dispatch(op,a,b);
        CampaignCouncil.of(this).unseat(this);
        honour.after(this,conduct);
        if("story".equals(op)||"council".equals(op))household.observe(this);
        else if(household.growth.keeper>=0)household.growth.observe(this,household);
    }
    private void dispatch(String op,int a,int b) {
        if(mission.active()){
            mission.confirmation(this,op,a,b);
            return;
        }
        if(naval.command(this,op,a,b))return;
        if(enterprise.command(this,op,a,b))return;
        if("honour".equals(op)){if(encounter<0)honour.address(this,a,b);return;}
        if("story".equals(op)){stories.choose(this,a,b);return;}
        if("council".equals(op)){Council.choose(this,a,b);return;}
        if(encounter>=0) {
            if("auto".equals(op)) simulate();
            else if("flee".equals(op)) flee();
            else if("recognise".equals(op))relations.field.heard(this,a,b);
            else if("ulf".equals(op)&&relations.field.available(this)) routes.pass(this,a,b);
            return;
        }
        if("quote".equals(op)){
            var ticket=TradeGuide.confirm(this,a,b);
            if(ticket==null){message="报价或货量已变，未成交，请重新核价";return;}
            op=ticket.buy()?"buy":"sell";a=ticket.good();b=ticket.units();
        }
        // An accepted letter stays in the party's journal on the road.
        if("letter".equals(op)&&questTo>=0){if(b==0)postTerms.ask(this,a);return;}
        if(domain.siege>=0){
            switch(op){
                case "talk","wagon" -> {message=Tales.BESIEGED;return;}
                case "move","resume","visit","chase","work","hire","buy","sell","quest","letter","wear","attach","enrol","patrol","oath" -> {
                    message="围城期间不能离营或使用城内设施，请先解围";return;
                }
            }
        }
        if(here>=0)switch(op){
            case "work","hire","buy","sell","quest","letter" -> {
                String why=TradeGuide.block(this,here);
                if(!why.isEmpty()){message=why;return;}
            }
        }
        switch(op) {
            case "audience" -> audience.choose(this,a,b);
            case "talk" -> tales.choose(this,a,b);
            case "wagon" -> wagon.choose(this,a,b);
            case "issue","pardon","ransom","treat","ward","parole" -> company.command(this,op,a,b);
            case "wear" -> gear.equip(this,a,b);
            case "soldier" -> Barracks.command(this,a,b);
            case "lineup" -> lineup.command(this,a,b);
            case "governor" -> governor.command(this,a,b);
            case "smith" -> smithy.command(this,a,b);
            case "spoils" -> spoils.command(this,a,b);
            case "training" -> TrainingRoll.command(this,a,b);
            case "payroll" -> Payroll.command(this,a,b);
            case "tourney" -> tourney.command(this,a,b);
            case "talent" -> {if(domain.siege<0)talents.choose(this,a,b);}
            case "profession" -> professions.choose(this,a,b);
            case "visage" -> {
                if(b!=0||!Visage.valid(a))return;
                gear.visage=a;
                message=a==0?"已恢复原有皮肤":"已保存面容";
            }
            case "move" -> travel(a,b,-1);
            case "resume" -> resume(a,b);
            case "visit" -> {
                if(a>=0 && a<sites.size()) {
                    Site s=sites.get(a);
                    travel(s.x,s.y,-1);
                }
            }
            case "chase" -> {
                if(a>=0 && a<parties.size() && parties.get(a).count>0) {
                    Party p=parties.get(a);
                    travel(round(p.x),round(p.y),a);
                }
            }
            case "pause" -> {
                if(career.attached>=0)paused=!paused;
                else if(paused && path.isEmpty() && waitUntil<0 && tracking<0) waitHours(6,false);
                else paused=!paused;
            }
            case "speed" -> { if (a==1 || a==2 || a==4) speed=a; }
            case "stop" -> { clearRoute();career.detach();halt(); message="已停止行军"; }
            case "wait" -> { if (a>0 && a<=24) waitHours(a,false); }
            case "work" -> {
                if(here<0) message="请先抵达据点";
                else if(lastWork==day()) message="今天已领过工钱";
                else waitHours(6,true);
            }
            case "buy","sell" -> {
                if (here>=0 && a>=0 && a<GOODS.length && b>0 && b<=100) trade(a,b,"buy".equals(op));
            }
            case "hire" -> { if(here>=0 && a>0 && a<=100) hire(a); }
            case "upgrade" -> { if (a>0 && a<UNITS.length && b>0 && b<=100) upgrade(a,b,0); }
            case "promote" -> {
                String reason=roster.reason(this,a,b);
                if(reason.isEmpty())upgrade(b,1,a);
                else message=reason;
            }
            case "post" -> roster.post(this,a,b);
            case "quest" -> {if(b==0)acceptQuest(a);}
            case "letter" -> {if(b==0)postTerms.ask(this,a);return;}
            case "oath","patrol","road","attach","enrol","release","grant","rebel","crown","reply" -> career.command(this,op,a,b);
            default -> domain.command(this,op,a,b);
        }
        career.offer(this);
    }
    void waitHours(int hours,boolean labor) {
        if(!labor)roll.camp(this);
        halt();
        if(!domain.underArms())career.detach();
        workSite = labor ? here : -1;
        waitUntil = time+hours*PER_HOUR;
        paused=false;
        message=(labor ? "正在做工" : "原地等待")+" "+hours+" 小时";
        if(!labor)wagon.rest(this);
    }
    private void trade(int good,int requested,boolean buy) {
        var order=TradeGuide.order(this,good,requested,buy);
        if(order.units()==0){message=order.stop();return;}
        Site s=sites.get(here);
        int qty=order.units(),total=order.total(),sign=buy?1:-1;
        s.stock[good]-=sign*qty;
        cargo[good]+=sign*qty;
        gold-=sign*total;
        s.cash+=sign*total;
        if(!buy){sales+=total;professions.sold(this,total);}
        stories.trade(this,good,qty,total,buy);
        note(order.summary(good,buy));
        if(buy&&qty>0)routes.purchase(this,good,qty);
    }
    private void hire(int requested) {
        int wage=hirePrice();
        if(compact.draftFrozen(this,here)){message="当地已暂停征兵";return;}
        Site s=sites.get(here);
        int qty=Math.min(Math.min(requested,s.recruits),Math.min(limit()-company.occupied(this),gold/wage));
        if(qty<=0) {
            message=s.recruits==0 ? "暂无志愿者" : company.occupied(this)>=limit() ? "编制已满（含伤员）" : "银币不足";
            return;
        }
        roster.recruit(this,0,qty,here,Roster.HIRED); s.recruits-=qty; gold-=qty*wage;
        stories.recruited(this,qty);
        note("招募民兵 "+qty+" 人，支付 "+qty*wage+" 银");
    }
    public int trainingPrice(int to){return UPGRADE[to]-(tales.with(3)?4:0)-household.trainingDiscount(to);}
    private void upgrade(int to,int requested,int id) {
        TrainingRoll.legacy(this,to,requested,id);
    }
    int offer() {
        int offset=1+(int)((Terrain.mix(seed+31L*day()+here) >>> 1)%(sites.size()-1));
        return (here+offset)%sites.size();
    }
    int postDays(int to){
        Site s=sites.get(to);
        return 3 + (int)(Math.hypot(x-s.x,y-s.y)/240.);
    }
    int reward(int to) {
        Site s=sites.get(to);
        int pay=20+round(Math.hypot(x-s.x,y-s.y)*.22);
        return tales.with(5)?pay+pay/5:pay;
    }
    public String questText() {
        if (questTo>=0) return "送信至"+sites.get(questTo).name+"，余 "+questDays()+" 天，酬金 "+questReward+" 银";
        if (here<0) return "到据点寻找委托";
        if(lastQuest==day()) return "明日再来领取委托";
        int to=offer();
        return "送信至"+sites.get(to).name+"，限 "+postDays(to)+" 天，酬金 "+reward(to)+" 银";
    }
    public PostTerms.View post(){return postTerms.view(this);}
    private void acceptQuest(int packet) {
        if (here<0 || questTo>=0 || lastQuest==day()) { if(packet==0)message=questText(); return; }
        if(!postTerms.sign(this,packet))return;
        questTo=offer(); questReward=reward(questTo);
        deadline=time+postDays(questTo)*PER_DAY; lastQuest=day();
        postTerms.receipt(this);
    }
    void deliver() {
        tales.arrive(this);
        stories.arrive(this);
        routes.arrive(this);
        compact.congress.arrived(this);
        career.roads.arrive(this);
        if (questTo<0 || here!=questTo || time>deadline) return;
        int paid=postTerms.payment(this);
        gold+=paid; int offered=gainRenown(3);
        career.delivery(this);
        compact.localAid(this,here,5);compact.aided(here);
        postTerms.delivered(this,paid,offered);
    }

    // Route around impassable tiles when changing direction in the middle of a step.
    List<Integer> route(double px,double py,int tx,int ty) {
        int a=anchor(seed,px,py),sx=a%Terrain.W,sy=a/Terrain.W;
        List<Integer> result=Terrain.route(seed,sx,sy,tx,ty);
        if ((sx==tx && sy==ty || !result.isEmpty()) && (px!=sx || py!=sy)) result.add(0,sx+sy*Terrain.W);
        return result;
    }
    public int nearestSite() {
        return Realm.near(Terrain.blockX(x),Terrain.blockZ(y));
    }
    /** Select a legal non-water anchor at the edge of a fractional live position. */
    static int anchor(long seed,double x,double y){
        int sx=Math.max(0,Math.min(Terrain.W-1,round(x))),sy=Math.max(0,Math.min(Terrain.H-1,round(y)));
        if(Terrain.at(seed,sx,sy)!=Terrain.WATER)return sx+sy*Terrain.W;
        for(int r=1;r<8;r++){
            int result=-1;double best=Double.POSITIVE_INFINITY;
            for(int j=sy-r;j<=sy+r;j++)for(int i=sx-r;i<=sx+r;i++){
                if(Terrain.at(seed,i,j)==Terrain.WATER)continue;
                double d=Math.hypot(i-x,j-y);
                if(d<best){best=d;result=j*Terrain.W+i;}
            }
            if(result>=0)return result;
        }
        return -1;
    }
    private void travel(int tx,int ty,int follow) {
        if(!Terrain.valid(tx,ty) || Terrain.at(seed,tx,ty)==Terrain.WATER) {
            message="河面无法通行，请选择桥头或陆地";
            return;
        }
        List<Integer> steps=follow<0?routes.shoreRoad(this,tx,ty):null;
        if(steps==null)steps=route(x,y,tx,ty);
        if(steps.isEmpty() && (x!=tx || y!=ty)) { message="找不到通路"; return; }
        halt();
        career.detach();
        clearRoute();
        targetX=tx; targetY=ty; tracking=follow;
        if(follow>=0){
            relations.field.chase(follow);
            if(domain.enemy(this,parties.get(follow)))relations.pursuit(this,follow,false);
        }
        path=steps; paused=false;
        if(follow>=0) message="正在追踪"+parties.get(follow).name;
        else if(steps.isEmpty()) arrive();
        else message="正前往（"+tx+", "+ty+"）";
    }
    /** An attached soldier can walk around the camp. Until the player explicitly
     * leaves the ranks, the campaign clock and strategic position stay with the company. */
    public boolean beginWalk(int bx,int bz){
        if(career.attached>=0&&career.support(this)>0){
            paused=true;
            return true;
        }
        rememberMeeting();
        halt();career.detach();
        setFoot(bx,bz,true);
        return false;
    }
    /** Return from continuous exploration with exact sub-tile coordinates. */
    public void setFoot(int bx,int bz,boolean arrived) {
        if(career.attached>=0)return;
        x=Terrain.gridX(bx); y=Terrain.gridY(bz);
        int was=here;
        here=Realm.near(bx,bz);
        CampaignCouncil.of(this).scout(this);
        if (here>=0 && was!=here && arrived) {
            note("抵达"+sites.get(here).name);
            deliver();
        }
    }
    /** Time debited by a finished scene. It runs exactly the same world
     * simulation as a walk, without issuing a second arrival or starting a quest. */
    public void spendHours(int hours){
        if(encounter>=0||mission.active()||hours<=0)return;
        int steps=Math.min(hours,24*7)*PER_HOUR;
        for(int i=0;i<steps&&encounter<0;i++)walkClock();
    }
    private void expireMarketTerms(){
        // Only one village currently applies a temporary surcharge.
        for(Site site:sites)if(site.premiumUntil>0&&site.premiumUntil<=time)site.premiumUntil=0;
    }
    public void advanceOnFoot() {
        if(encounter>=0||career.attached>=0)return;
        walkClock();
        if(here<0&&time>=safeUntil)for(int i=0;i<parties.size();i++){
            Party p=parties.get(i);
            if(!career.passed(i,p)&&domain.enemy(this,p)&&near(p,.72)){intercept(i);break;}
        }
    }
    private void walkClock(){
        time++;
        expireMarketTerms();
        stories.tick(this);
        tales.tick(this);
        WorldAI.step(this);
        domain.maintain(this);
        routes.tick(this);
        if(time%PER_HOUR==0)household.hour(this);
        naval.watch(this);
        enterprise.watch(this);
        postTerms.expire(this,"送信逾期，没有酬金");
        if(time%PER_DAY==0)dayEnd();
        career.roads.tick(this);
    }
    public void meet(int index){
        if(encounter>=0||index<0||index>=parties.size())return;
        Party p=parties.get(index);
        var post=Blockade.post(this,p);
        if(p.count<=0||!(post==null?near(p,1.5):Blockade.near(this,post)))return;
        if(domain.enemy(this,p))intercept(index);
        else note(p.name+"，一行 "+p.count+" 人");
    }
    void landAtPort(){arrive();}
    private void arrive() {
        halt();
        here=-1;
        for(int i=0;i<sites.size();i++) {
            Site s=sites.get(i);
            if(x==s.x && y==s.y) {
                here=i;
                note("已抵达"+s.name);
                deliver();
                return;
            }
        }
        message="已到达目的地";
    }

    public void tick(){tick(false);}
    /** Preserve the selected speed and its fractional remainder on both sides of a stay. */
    public void tick(boolean slowServer) {
        if(paused||encounter>=0){endResidence();return;}
        if(stay!=null){
            HomeStay visit=stay;
            for(int count=slowServer?4:8;count>0;count--){
                step();
                if(!visit.next(this))break;
            }
            return;
        }
        fraction+=speed;
        while(fraction>=5 && !paused) {
            fraction-=5;
            step();
        }
    }
    private void step() {
        if(naval.sailing()){walkClock();naval.advance(this);return;}
        time++;
        expireMarketTerms();
        stories.tick(this);
        tales.tick(this);
        if (tracking>=0) {
            Party target=parties.get(tracking);
            if (target.count<=0||career.join==tracking&&!career.canJoin(this,tracking)) { halt(); note("追踪目标已消失或不再隶属本国"); }
            else if(path.isEmpty() || (time%5==0 && (targetX!=round(target.x) || targetY!=round(target.y)))) {
                targetX=round(target.x); targetY=round(target.y);
                path=route(x,y,targetX,targetY);
            }
        }
        if (!path.isEmpty()) {
            here=-1;
            Position p=enterprise.march(this);
            if(p==null)p=advance(x,y,path,speedBase(),true);
            talents.march(this,Math.hypot(p.x()-x,p.y()-y));
            x=p.x(); y=p.y();
        }
        WorldAI.step(this);
        if(career.attached>=0)career.follow(this);
        CampaignCouncil.of(this).scout(this);
        domain.maintain(this);
        routes.tick(this);
        if (!paused && stay==null && waitUntil<0 && path.isEmpty() && tracking<0&&career.attached<0) arrive();
        if(tracking>=0) {
            Party other=parties.get(tracking);
            if(other.count<=0) { halt(); note("追踪目标已消失"); }
            else if (near(other,1.20)) {
                if(domain.enemy(this,other))intercept(tracking);
                else if(career.join==tracking)career.link(this,tracking);
                else { halt(); note("遇见"+other.name+"，共 "+other.count+" 人"); }
            }
        }
        if (encounter<0 && here<0 && time>=safeUntil) {
            double radius=encounterRadius();
            for (int i=0;i<parties.size();i++) {
                Party p=parties.get(i);
                if (!career.passed(i,p) && domain.enemy(this,p) && near(p,radius)) { intercept(i); break; }
            }
        }
        postTerms.expire(this,"送信逾期，没有酬金");
        if(time%PER_HOUR==0)household.hour(this);
        naval.watch(this);
        enterprise.watch(this);
        if(waitUntil>=0 && time>=waitUntil) {
            if(workSite>=0 && here==workSite) {
                lastWork=day(); gold+=15;
                int food=Math.min(2,Math.max(0,capacity()-load()));
                cargo[0]+=food;
                note("短工结束，领得 15 银"+(food>0?"、"+food+" 份面包":"")+"。"+LocalTrade.paid(workSite,food));
            } else if(domain.siege<0||domain.ram!=2)message="等待结束";
            halt();
        }
        if(time%PER_DAY==0) dayEnd();
        career.roads.tick(this);
    }
    private boolean near(Party p,double distance) {
        if(Math.hypot(p.x-x,p.y-y)>distance) return false;
        return Terrain.at(seed,round((p.x+x)/2),round((p.y+y)/2))!=Terrain.WATER;
    }
    record Position(double x,double y) {}
    Position advance(double px,double py,List<Integer> route,double speed) {
        return advance(px,py,route,speed,false);
    }
    private Position advance(double px,double py,List<Integer> route,double speed,boolean player) {
        double budget=speed/PER_HOUR;
        while(budget>0 && !route.isEmpty()) {
            int tile=route.get(0), gx=tile%Terrain.W, gy=tile/Terrain.W;
            double d=Math.hypot(gx-px,gy-py);
            double cost=d/groundRate(Terrain.at(seed,gx,gy),player);
            if (cost>budget+1e-9) {
                px+=(gx-px)*budget/cost;
                py+=(gy-py)*budget/cost;
                break;
            }
            route.remove(0);
            budget-=cost; px=gx; py=gy;
        }
        return new Position(px,py);
    }
    private void dayEnd() {
        HomeStay visit=stay;
        var conduct=honour.before(this);
        war.markets(this);
        tourney.day(this);
        enterprise.day(this);
        domain.day(this);
        governor.day(this);
        honour.day(this);household.day(this);relations.day(this);
        career.day(this);
        if(tales.with(2)&&here<0&&!naval.afloat()){
            int forage=Math.min(2,Math.max(0,capacity()-load()));
            if(forage>0){cargo[0]+=forage;note("苔雁猎得野味，补充口粮 "+forage+" 份");}
        }
        int need=dailyFood(), pay=wages(), ate=Math.min(need,cargo[0]), paid=Math.min(pay,gold);
        cargo[0]-=ate; gold-=paid;
        if(naval.sailing())naval.payWages(paid);
        career.roads.consumed(ate);
        if(ate<need&&domain.siege<0&&!routes.scarcity(this,here,time)&&company.friendly(this)){
            var granary=sites.get(here);
            int supplied=Math.min(need-ate,granary.stock[0]);
            if(supplied>0){
                granary.stock[0]-=supplied;ate+=supplied;
                note(granary.name+"的九户人家接济了 "+supplied+" 份面包");
            }
        }
        if(ate<need&&stay!=null)ate+=stay.buy(this,need-ate);
        if(visit!=null)visit.day(this,paid,ate);
        boolean hungry=ate<need, poor=paid<pay;
        String arrears=roll.day(this,hungry,pay-paid);
        compact.decrees.commons.shortage(hungry);
        stories.day(this);
        if (hungry || poor) {
            morale=Math.max(0,morale-(hungry?15:0)-(poor?10:0));
            paused=true;
        } else morale+=Integer.signum(60-morale)*Math.min(3,Math.abs(60-morale));
        if(!hungry&&tales.with(6))morale=Math.min(100,morale+(stories.partyRole(this,0)?1:2));
        String warning=(hungry?"，断粮":"")+(poor?"，欠饷":"");
        if (morale<desertionThreshold()&&count()>0) {
            int id=roll.cohort.absent(this);
            if(id>=0)warning+="，一名"+UNITS[id]+"离队";
        }
        String previous=message;
        company.day(this,!hungry);
        honour.after(this,conduct);
        household.growth.observe(this,household);
        note("今日发饷 "+paid+" 银，消耗 "+ate+" 份面包"+warning+arrears);
        if(!hungry && !poor && arrears.isEmpty() && (encounter>=0 || paused)) message=previous;
    }

    void intercept(int index) {
        if(encounter>=0||parties.get(index).count<=0)return;
        // A second click on the camp (or on its wing) is still the same
        // watch. Only the real siege clock can open the next assault.
        int approached=index;
        Party contact=parties.get(index);
        // A wing standing at the same gate is not a separate, weaker
        // encounter. Use the marshal even if the wing has the lower list id.
        if(contact.kind==Dominion.NOBLE&&contact.camp<0){
            Party lead=SiegeColumn.partner(this,contact);
            if(lead!=null&&lead.camp>=0){
                contact=lead;
                index=parties.indexOf(lead);
            }
        }
        if(contact.kind==Dominion.NOBLE&&fieldRecord.repulsed()&&time<lastReportAt+6*PER_HOUR){
            Party lead=contact.camp>=0?contact:SiegeColumn.partner(this,contact);
            if(fieldRecord.heldAt(this,lead)){
                if(tracking==index||tracking==approached)halt();
                message="围军正在重整，还需 "+((lead.readyAt-time+PER_HOUR-1)/PER_HOUR)+" 小时";
                return;
            }
        }
        if(tracking<0&&targetX>=0&&!path.isEmpty()){
            resumeX=targetX;resumeY=targetY;resumeCompany=-1;
        }else rememberMeeting();
        raidWatch=Raid.watching(this,parties.get(index));
        halt();
        encounter=index;relations.interrupted();roll.startBattle(this);
        note("遭遇"+parties.get(index).name+"，可迎战或脱离");
    }
    /** Relief brings the real local watch out. Only towns also have a gate. */
    public int defence(){
        if(encounter<0||here<0||encounter>=parties.size())return -1;
        Party p=parties.get(encounter);
        Site s=sites.get(here);
        return p.kind==Dominion.NOBLE&&p.camp==here&&s.faction==compact.congress.blocs.fieldSide(this)&&
                domain.hostile(s.faction,p.faction)?here:-1;
    }
    /** Also count the companies on the final approach when the player
     * follows a column and the relief fight happens outside the walls. */
    public Party enemyWing(){
        if(encounter<0||encounter>=parties.size())return null;
        Party p=parties.get(encounter);
        if(defence()>=0)return SiegeColumn.arrived(this,p);
        Party host=career.vanguard(this)>0?parties.get(career.attached):null;
        return SiegeColumn.supporting(this,p,host);
    }
    public int opposition(){
        return encounter<0||encounter>=parties.size()?0:parties.get(encounter).count+SiegeColumn.size(enemyWing());
    }
    void withdrawFrom(int site){
        int safe=-1;double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<sites.size();i++){
            if(i==site||domain.besieger(this,i)>=0)continue;
            Site s=sites.get(i);
            double range=Math.hypot(s.x-x,s.y-y)+(s.faction==career.realm?0:domain.hostile(career.realm,s.faction)?1600:800);
            if(range<best){best=range;safe=i;}
        }
        place(safe>=0?safe:WorldAI.closest(this,x,y,site));
    }
    private record Escape(int silver,int morale,boolean light,boolean scout){}
    private Escape escape(){
        if(mission.active()||encounter<0||encounter>=parties.size()||parties.get(encounter).kind==Dominion.GATE)
            return new Escape(0,0,false,false);
        Party p=parties.get(encounter);
        boolean scout=stories.partyRole(this,2),light=scout||marchSpeed()>WorldAI.speed(p);
        return new Escape(light?0:Math.min(gold,5+p.count),Math.min(morale,light?1:5),light,scout);
    }
    public int escapeCost(){return escape().silver();}
    public int escapeMorale(){return escape().morale();}
    private void flee() {
        Party p=parties.get(encounter);
        if(p.kind==Dominion.GATE){
            boolean called=domain.marshal>=0;
            p.count=0;domain.garrisonEngaged=-1;encounter=-1;halt();domain.lift(this,!called);
            if(called){
                career.detach();career.loyalty=Math.max(0,career.loyalty-6);
                withdrawFrom(p.origin);
                note("离开攻城队列，忠诚降低 6 点，撤至"+sites.get(here).name);
            }
            return;
        }
        Escape offer=escape();
        int defended=defence(),cost=offer.silver(),lost=offer.morale();
        career.pass(this,p);
        career.detach();
        gold-=cost;morale-=lost;
        safeUntil=time+40;
        encounter=-1;
        halt();
        if(defended>=0){
            withdrawFrom(defended);
            note("撤至"+sites.get(here).name+"，"+sites.get(defended).name+"守军继续抵抗");return;
        }
        note((offer.scout()?"斥候长带队脱离，士气降低 "+lost+" 点":
            offer.light()?"轻装甩开追兵，安全撤离":"抛下 "+cost+" 银摆脱追兵，士气降低 "+lost+" 点")+career.roads.withdrawn(this,p));
    }
    static final int AUTO_ROLLS=31;
    static double battleWeight(int roll){return .89+roll/100.0;}
    double fieldStrength() {
        double strength=(career.support(this)*1.25+company.extra(this)*TroopKit.UPGRADE+(stories.arsenal==4?1.5:0)+(stories.firstStrike>0?2:0)+3+smithy.strength()+(gear.armor()-4)*.13+
            TroopKit.command(0,false)*troops[0]+TroopKit.command(1,false)*troops[1]+
            TroopKit.command(2,false)*troops[2]+TroopKit.command(3,false)*troops[3]+Discipline.strength(this))*(.75+morale/200.0);
        if(household.travelling(3))strength+=2;
        return strength;
    }
    private void simulate() {
        Party p=parties.get(encounter);
        double strength=fieldStrength();
        double foe=opposition()*battleWeight(next(AUTO_ROLLS));
        if(p.kind==Dominion.GATE&&sites.get(p.origin).town){
            Site s=sites.get(p.origin);
            strength*=domain.siegeTrain.assault();
            foe*=domain.siegeTrain.defence(p.origin);
            foe*=1+(domain.ram==2?.15:.76)*s.wall/100.0+.04*s.work;
        }
        if(p.kind==Dominion.NOBLE)foe*=1.28;
        if(defence()>=0){
            Site fort=sites.get(here);
            strength+=(TroopKit.garrison(0)*fort.watch[0]+TroopKit.garrison(1)*fort.watch[1]+
                TroopKit.garrison(2)*fort.watch[2]+TroopKit.garrison(3)*fort.watch[3])*
                (fort.town?1+fort.wall/240.+fort.work*.06:1);
            if(fort.town)strength*=domain.siegeTrain.defence(here);
        }
        if(p.expedition)foe*=Career.EXPEDITION_WEIGHT;
        foe*=Career.columnFactor(p);
        strength*=career.wounds>0?.91:1;
        boolean win=strength>=foe;
        double ratio=win ? foe/strength : strength/foe;
        int n=Math.min(count(),round(count()*(win ? .35*ratio*ratio : .60)));
        int[] lost=new int[4];
        for(int k=0;k<n;k++) {
            int roll=next(count()-k);
            for(int i=0;i<4;i++) {
                roll-=troops[i]-lost[i];
                if(roll<0) { lost[i]++; break; }
            }
        }
        finishBattle(win,lost);
    }

    /** One-shot settlement for both automatic combat and the server-owned field encounter. */
    public void finishBattle(boolean won,int[] losses) { finishBattle(won,losses,0,-1); }
    public record WallReport(int[] garrisonLost,int damage,int invadersLost,boolean broken,boolean occupied,
                             int reserveWingLost,int invadingWingLost,boolean repulsed) {
        public WallReport(int[] lost,int damage,int invadersLost,boolean broken,boolean occupied,int reserve,int invading){
            this(lost,damage,invadersLost,broken,occupied,reserve,invading,false);
        }
        public WallReport(int[] lost,int damage,int invadersLost,boolean broken){this(lost,damage,invadersLost,broken,false);}
        public WallReport(int[] lost,int damage,int invadersLost,boolean broken,boolean occupied){
            this(lost,damage,invadersLost,broken,occupied,-1,-1);
        }
    }
    public void finishBattle(boolean won,int[] losses,int kills,int auxiliaryLosses) {
        finishBattle(won,losses,kills,auxiliaryLosses,null);
    }
    public void finishBattle(boolean won,int[] losses,int kills,int auxiliaryLosses,WallReport report) {
        finishBattle(won,losses,kills,auxiliaryLosses,report,null);
    }
    public void finishBattle(boolean won,int[] losses,int kills,int auxiliaryLosses,WallReport report,FieldDeeds deeds) {
        finishBattle(won,losses,kills,auxiliaryLosses,report,deeds,false);
    }
    /** A confirmed withdrawal still pays the costs of defeat. It doesn't satisfy
     * a service milestone or consume the cohort's first two battle protections. */
    public void finishBattle(boolean won,int[] losses,int kills,int auxiliaryLosses,WallReport report,FieldDeeds deeds,boolean withdrew) {
        if(mission.active()||encounter<0 || encounter>=parties.size()) return;
        Party p=parties.get(encounter);
        boolean held=report!=null&&report.repulsed;
        if(held&&(won||withdrew||report.occupied||deeds==null||defence()<0||!sites.get(here).town||
                auxiliaryLosses<0||report.invadersLost<0||report.invadersLost>=opposition()))return;
        // The company consumes its one-shot field report in casualties().
        // A relief battle also has a separate watch ledger for the same field.
        var deployment=report==null?null:roster.deployment();
        int initial=1+count()+career.support(this)+(defence()>=0?sites.get(here).guards():0);
        var conduct=honour.before(this);
        int roadDeaths=career.roads.deaths(this,p);
        var receipt=fieldRecord.before(this,won,kills,report,deeds,withdrew);
        if(won&&raidLost&&Raid.mode(this)==Raid.GUARD)Raid.burned(this,0);
        var casualties=roll.casualties(this,won||held,losses,withdrew&&!won);
        int dead=casualties.dead(),injured=casualties.injured(),taken=casualties.captured();
        Party friendlyWing=career.reinforcement(this),hostileWing=enemyWing();
        int foes=p.count+SiegeColumn.size(hostileWing);
        int aid=career.support(this),reserves=0,wingLosses=0;
        int chief=aid==0?-1:parties.get(career.attached).hero;
        if(aid>0){
            Party company=parties.get(career.attached);
            int paid=auxiliaryLosses>=0?Math.min(aid,auxiliaryLosses):won?Math.min(aid,foes/6):aid/2;
            int lead=career.vanguard(this);
            int share=SiegeColumn.share(paid,lead,aid-lead,report==null?-1:report.reserveWingLost);
            wingLosses=share;
            if(share>0){
                if(friendlyWing.count==share)WorldAI.defeat(this,friendlyWing);
                else friendlyWing.count-=share;
            }
            reserves=paid-share;
            if(company.count==reserves){
                // routed() verifies both live armies before handing an
                // ongoing investment to the wing. defeat() zeroes it last.
                if(friendlyWing==null||p.kind==Dominion.GATE&&!won)SiegeColumn.end(this,company);
                WorldAI.defeat(this,company);career.detach();
            }else company.count-=reserves;
            reserves+=share;
        }
        int defended=defence(),guardDeaths=0;
        int fort=defended>=0?defended:p.kind==Dominion.GATE?p.origin:-1;
        if(fort>=0&&sites.get(fort).town)domain.siegeTrain.spent(fort);
        int lossesHere=dead+injured+taken+reserves;
        boolean firstCall;
        if(held){
            // A real engagement, but neither a rout nor a victory. Keep
            // the same casualty ledger and record first-hand experience.
            boolean pending=roll.rollPending();
            roll.attendance(this,p,defended);
            firstCall=!pending&&roll.rollPending();
            int side=compact.congress.blocs.fieldSide(this);
            routes.fought(this,side,p.faction);
            war.casualties(side,lossesHere);
        }else{
            honour.battle(this,won,deeds!=null,initial,foes,defended);
            household.battle(this,won,p,withdrew);
            stories.battle(this,p,won,chief,defended,deeds,dead,injured);
            boolean pending=roll.rollPending();
            roll.battle(this,p,won,dead,injured,defended,deeds!=null,withdrew&&!won);
            firstCall=!pending&&roll.rollPending();
            war.playerBattle(this,p,won,defended,lossesHere,chief,foes);
            if(defended>=0&&won)Dispatches.of(this).defended(this,defended,true,false);
            fronts.playerBattle(this,p,won,defended,lossesHere,chief);
            compact.battle(this,p,won,chief,deeds);
            compact.congress.crises.battle(this,p,won);
            audience.battle(this,p,won,defended);
        }
        String witnessed=deeds==null?"":deeds.record(this,p,won,chief,kills);
        int recognition=deeds==null?0:deeds.recognition(career,won);
        boolean siege=p.kind==Dominion.GATE;
        if(siege){
            CampaignCouncil.of(this).record(this,p.origin,career.realm,chief,reserves-wingLosses,
                friendlyWing==null?-1:friendlyWing.hero,wingLosses,true,won);
            domain.garrisonEngaged=-1;
        }
        if(defended>=0||siege&&report!=null){
            Site s=sites.get(defended>=0?defended:p.origin);
            int n=s.guards();
            if(report==null){
                Dominion.lose(s,won?Math.min(n,foes/5):n);
                if(s.town)s.wall=Math.max(0,s.wall-(won?7:35));
            }else{
                for(int k=0;k<4;k++)s.watch[k]-=Math.min(s.watch[k],Math.max(0,report.garrisonLost[k]));
                if(s.town)s.wall=Math.max(0,s.wall-Math.max(0,report.damage));
            }
            guardDeaths=n-s.guards();
            // The temporary gate party mirrors these same guards. Evacuees
            // keep their billets elsewhere and are not a second casualty.
            war.casualties(s.faction,guardDeaths);
            if(defended>=0&&deployment!=null)roster.defend(this,defended,deployment,report.garrisonLost,withdrew&&!won);
            else roster.reconcile(this,defended>=0?defended:p.origin,true,defended>=0,withdrew&&!won);
        }else if(siege&&won)war.casualties(p.faction,p.count); // legacy autoresolve without a watch report
        battles++;
        encounter=-1;
        halt();
        String companion=held?"":tales.afterBattle(this,p,won,dead,injured,reserves,defended,guardDeaths);
        if(firstCall)companion="";
        String riders=held?"":career.patrolResult(this,p,won,withdrew);
        if(!riders.isEmpty()){
            witnessed=witnessed.isEmpty()?riders:witnessed+"。"+riders;
            companion+="。"+riders;
        }
        if(firstCall)companion+="。打开军旅故事，"+FIRST_CALL;
        Aftermath.witness(this,deeds);
        // A wall report counts the watch on either side. Only a relief battle
        // has a friendly garrison, even if the fortress changes hands below.
        String own=OWN_DEAD+dead+" 人";
        String others=(reserves>0?"，友军阵亡 "+reserves+" 人":"")+
            (defended>=0?"，驻军阵亡 "+guardDeaths+" 人":"");
        String lossReport=own+(taken>0?"，同袍被俘 "+taken+" 人":"")+
            (injured>0?"，负伤 "+injured+" 人":"")+others;
        if(held){
            Party lead=survivingBesieger(p,hostileWing,report.invadersLost,report.invadingWingLost);
            lead.readyAt=time+6*PER_HOUR;
            String title="守住"+sites.get(defended).name+"，围军余 "+(foes-report.invadersLost)+" 人";
            String result=title+"，6 小时后重整。"+lossReport;
            note(result+talents.report(this)+companion);
            chronicle.add(this,0,title,result+(witnessed.isEmpty()?"":"。"+witnessed));
        }else if(won) {
            victories++;
            int bonus=8+foes*4+p.purse+(hostileWing==null?0:hostileWing.purse);
            int gain=5+foes*2+(tales.with(7)?3:0);
            int fame=gainRenown(Math.min(4,(4+foes/3)/3));
            gold+=bonus; xp+=gain;
            int food=Math.max(0,Math.min(1+foes/3,capacity()-load()));
            cargo[0]+=food;
            morale=Math.min(100,morale+8);
            gear.salvage(this,foes);
            int posted=count();
            if(siege){
                Site keep=sites.get(p.origin);
                keep.cash=Math.max(0,keep.cash-p.purse);
                if(report!=null&&report.occupied)domain.evacuate(this,p.origin);
                domain.capture(this,p.origin);
            }
            posted-=count();
            int prisoners=company.capture(this,siege&&report!=null?guardDeaths:foes,p);
            int key=defended>=0?Chronicle.DEFENCE:siege?Chronicle.ATTACK:Chronicle.VICTORY;
            String title=defended>=0?"守住"+sites.get(defended).name:siege?"攻下"+sites.get(p.origin).name:
                victories==1?"初尝胜果":"击败"+p.name;
            String result="击败"+p.name+"。"+own+"，负伤 "+injured+" 人"+others+"。缴获 "+bonus+" 银，声望 +"+fame+"。";
            int completed=career.missions;
            career.win(this,p,kills,key,title,result+witnessed,recognition);
            if(hostileWing!=null)WorldAI.defeat(this,hostileWing);
            WorldAI.defeat(this,p);
            String forces=(prisoners>0?"，俘获 "+prisoners+" 人":"")+(posted>0?"，留守 "+posted+" 人":"");
            if(career.missions>completed)forces+="。"+Career.dutyPay();
            note((defended>=0?"守住"+sites.get(defended).name:"胜利")+"。"+lossReport+forces+"。缴获 "+bonus+" 银，经验 +"+gain+"，声望 +"+fame+
                (food>0?"，面包 +"+food:"")+(recognition>0?"，护援军功 +1":"")+talents.report(this)+companion);
        } else {
            if(siege){
                Site keep=sites.get(p.origin);
                if(report==null){
                    int lostWatch=Math.max(0,Math.min(keep.guards()-1,Math.max(kills,count()/4)));
                    Dominion.lose(keep,lostWatch);
                    war.casualties(keep.faction,lostWatch);
                    if(keep.town)keep.wall=Math.max(0,keep.wall-(domain.ram==2?19:4));
                }
                if(domain.marshal>=0&&domain.marshal==career.attached&&career.canJoin(this,domain.marshal)){
                    Party leader=parties.get(domain.marshal);
                    SiegeColumn.end(this,leader);
                    leader.camp=-1;leader.destination=-1;leader.readyAt=time+12*PER_HOUR;
                }
                domain.lift(this,false);p.count=0;
            }
            company.drop(this,company.prisoners);
            career.wounds=2;
            career.detach();
            int lost=gold*3/10;
            gold-=lost;
            p.purse+=lost;
            for(int i=0;i<GOODS.length;i++) cargo[i]-=cargo[i]/2;
            morale=Math.max(0,morale-(household.travelling(0)?11:15));
            if(defended>=0){
                Site keep=sites.get(defended);
                int lostFoes=report!=null?Math.min(foes,Math.max(0,report.invadersLost)):Math.min(foes-1,guardDeaths/2);
                Party besieger=survivingBesieger(p,hostileWing,lostFoes,report==null?-1:report.invadingWingLost);
                if(SiegeColumn.size(besieger)>0){
                    if((report==null||!keep.town||report.broken)&&(keep.guards()==0||report!=null&&report.occupied)){
                        if(report!=null&&report.occupied)domain.evacuate(this,defended);
                        int hold=Math.min(besieger.count,Math.max(1,besieger.count/4));
                        Dispatches.of(this).defended(this,defended,false,false);
                        domain.conquer(this,defended,besieger.faction,besieger.hero,hold);
                        besieger.count-=hold;
                        if(besieger.count==0)WorldAI.defeat(this,besieger);
                    }else{
                        besieger.readyAt=time+6*PER_HOUR;
                        note(keep.name+"仍有 "+keep.guards()+" 名守军，敌军六小时后重整");
                    }
                }
                withdrawFrom(defended);
            }else{
                // Receipt and war hooks use the force at first contact. On
                // leaving the field only survivors continue with this party.
                // Gate detachments are temporary and already charged to watch.
                if(!siege&&report!=null&&report.invadersLost>0&&p.count>0)
                    survivingBesieger(p,hostileWing,Math.min(foes,report.invadersLost),report.invadingWingLost);
                int safe=career.realm<0?-1:Dominion.closest(this,x,y,career.realm,false);
                place(safe<0?WorldAI.closest(this,x,y,siege?p.origin:-1):safe);
            }
            String result="战败。"+lossReport+"。损失 "+lost+" 银与部分货物，撤至"+sites.get(here).name;
            note(result+talents.report(this)+companion);
            chronicle.add(this,Chronicle.DEFEAT,siege?"攻城受挫":defended>=0?"守军败退":"败退至"+sites.get(here).name,result+(witnessed.isEmpty()?"":"。"+witnessed));
        }
        compact.congress.blocs.settled(this,p);
        lastReportAt=time;
        safeUntil=time+40;
        honour.after(this,conduct);
        household.observe(this);
        fieldRecord.finish(this,receipt,dead,injured,taken,reserves,guardDeaths);
        if(!won&&!held)career.defeated(this,p,withdrew);
        if(withdrew)message+=career.roads.withdrawn(this,p);
        if(!withdrew)career.roads.after(this,roadDeaths);
        career.roads.tick(this);
        wagon.settled(this);
    }
    private Party survivingBesieger(Party p,Party wing,int losses,int wingLosses){
        int share=SiegeColumn.share(losses,p.count,SiegeColumn.size(wing),wingLosses);
        war.casualties(p.faction,losses);
        if(share>0){
            if(wing.count==share)WorldAI.defeat(this,wing);
            else wing.count-=share;
        }
        if(losses-share==p.count){
            // Only a detachment physically at this siege can inherit command.
            if(p.camp>=0&&SiegeColumn.size(wing)>0)SiegeColumn.succeed(this,p,wing);
            WorldAI.defeat(this,p);
            return wing;
        }
        p.count-=losses-share;
        return p;
    }
}

package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** The protagonist's service record. Glory, a purse and a landed title are intentionally distinct. */
public final class Career {
    static final String OATH_RECORD="宣誓入伍",RELEASE_RECORD="卸甲离营";
    public static final String[] RANK={"自由民","新兵","老兵","队正","校尉","将军","封臣","君主"};
    public static final int[] NEED={0,0,12,30,60,90,90,90};
    public static final int[] STANDING={0,0,0,10,20,40,40,60};
    public static final int[] BATTLES={0,0,3,6,11,17,17,17};
    public int realm=FREE,rank,merit,influence,loyalty,attached=-1,join=-1,patron=-1;
    public int lastDuty=-1,duty=-1,grant=-1,record,story,seen,alert=-1,legacy,debts,steward=-1;
    public int distinctions,yearOfSeal=-1;
    public int personalKills,missions,contracts,wounds,skirmishes,annals;
    public int parries,replies,lanceHits,covered;
    public String recordOfArms(){
        return "架开 "+parries+" 次，还击 "+replies+" 次，护援 "+covered+" 次，骑枪命中 "+lanceHits+" 次";
    }
    public int lastJoin=-1,cooldown,rankDay=-1;
    public String dispatch="";
    // Only automatic supply-road orders carry the departure speech. The
    // signed commander survives detaching, changing commander and rereads.
    private String roadCall="";
    // Only suppression of passive contact belongs to this commission.
    // A renewed chase or direct meeting is always a deliberate attack.
    private boolean passedOrder;
    public RoadDuty roads=new RoadDuty();
    public boolean passed(int index,Party party){
        return passedOrder&&index>=0&&duty==index&&party.kind==SORTIE;
    }
    void pass(Campaign c,Party party){
        if(party.kind==SORTIE&&duty>=0&&duty<c.parties.size()&&c.parties.get(duty)==party)
            passedOrder=true;
    }
    public String roadNotice(Campaign c){
        if(ColumnLines.EXPIRED.equals(c.message))return ColumnLines.EXPIRED;
        if(duty<0||duty>=c.parties.size()||roadCall==null||roadCall.isEmpty())return "";
        Party p=c.parties.get(duty);
        if(p.kind!=SORTIE||p.count<=0)return "";
        return roads.phase()!=0?roadCall:roadCall+" "+ColumnLines.reminder(p.count,p.expedition);
    }
    String patrolResult(Campaign c,Party p,boolean won,boolean withdrew){
        if(withdrew||p.kind!=SORTIE||duty<0||duty>=c.parties.size()||c.parties.get(duty)!=p||
                roadCall==null||roadCall.isEmpty())return "";
        return roads.phase()!=0?roads.battleLine(c,won):ColumnLines.result(c,won);
    }
    static int salary(int level){return 6+level*5;}
    static final int DUTY_PAY=18;
    static String dutyPay(){return "军令 +"+DUTY_PAY+" 银";}
    public int stipend(){return realm>=0&&realm<CROWN?salary(rank):0;}
    public int stipend(Campaign c){return ServiceColours.unpaid(c)?0:stipend();}
    public String position(){return position(realm,rank);}
    public boolean rebel(){return realm==CROWN&&rank<7;}
    static String position(int realm,int rank){return realm==FREE?(rank==5?RANK[5]:RANK[0]):realm==CROWN&&rank<7?"义军首领":RANK[rank];}
    public String allegiance(Campaign c){return realm<0?"未立誓":c.country(realm);}
    public int appointment(Campaign c){
        int side=c.compact.congress.blocs.fieldSide(c);
        if(side<0||side==CROWN&&realm==CROWN)return -1;
        int best=-1;double near=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.parties.size();i++){
            Party p=c.parties.get(i);
            if(p.kind!=NOBLE||p.faction!=side||p.count<=0||c.compact.absent(c,p.hero))continue;
            double dist=Math.hypot(p.x-c.x,p.y-c.y);
            if(dist<near){best=i;near=dist;}
        }
        return best;
    }
    public int vanguard(Campaign c){
        if(attached<0||attached>=c.parties.size())return 0;
        Party p=c.parties.get(attached);
        return p.faction==c.compact.congress.blocs.fieldSide(c)&&p.kind==NOBLE&&!c.compact.absent(c,p.hero)?Math.min(16,p.count):0;
    }
    public Party reinforcement(Campaign c){
        if(c.encounter<0||c.encounter>=c.parties.size()||vanguard(c)<=0)return null;
        Party p=c.parties.get(attached);
        if(c.domain.marshal==attached&&c.domain.siege>=0&&c.encounter==c.domain.garrisonEngaged)
            return p.camp==c.domain.siege?SiegeColumn.arrived(c,p):null;
        return SiegeColumn.supporting(c,p,c.parties.get(c.encounter));
    }
    public int support(Campaign c){
        return vanguard(c)+Math.min(8,SiegeColumn.size(reinforcement(c)));
    }
    void detach(){attached=-1;join=-1;}
    void enlist(Campaign c) {
        if(c.here<0||realm>=0||c.domain.siege>=0){c.message="在当地聚落向募兵官宣誓";return;}
        if(c.time<cooldown){c.message="离队不久，军籍还未转回";return;}
        Site s=c.sites.get(c.here);
        if(s.faction>=CROWN){c.message="此处没有王国军团";return;}
        realm=s.faction;patron=s.lord>=0&&s.lord<16?s.lord:c.war.nations[realm].ruler;
        rank=Math.max(1,rank);loyalty=45;
        boolean first=lastJoin<0,uncrowned=rank==5;
        if(first&&!uncrowned)c.audience.remember(patron,1,"你头一回来报到，连盔带都不会扣，还是我替你扣上的。");
        String reply=c.roll.enlisted(c,realm);
        lastJoin=c.day();c.gear.color=realm;
        if(first&&!uncrowned){c.gear.grant(0,1);c.gear.worn[0]=1;}
        int prior=rank;
        c.halt();c.roll.reportForDuty(c);
        String note="在"+s.name+"宣誓，成为"+FACTIONS[realm]+"的"+position()+"，每日领饷 "+stipend()+" 银";
        if(uncrowned&&!first){
            reply="募兵官：“您怎么又来入伍了？旧名册我找到了。将军，还是照老名字登记吗？”";
            note+=" "+RanksTalk.restored(rank);
        }else if(rank>prior){
            reply=RanksTalk.plus(reply,RanksTalk.restore(rank));
            note+=" "+RanksTalk.restored(rank);
        }
        c.note(note);
        c.chronicle.reply(c,Chronicle.OATH,OATH_RECORD,c.message,reply);
        if(!reply.isBlank()){
            c.compact.bulletins.post(c,realm,c.here,"在"+s.name+"再入伍",reply,-1,true,false);
        }
    }
    void promote(Campaign c){
        if(c.here>=0&&c.sites.get(c.here).faction==realm)c.roll.camp(c);
    }
    static int prize(int level){return level*12;}
    static int prizeSlot(int level){return switch(level){case 2->0;case 4->3;default->1;};}
    static int prizeItem(int level){return level==5?4:2;}
    void award(Campaign c,int level){
        if(level<=rank||level>5||level<2)return;
        rank=level;rankDay=c.day();influence+=3;
        int bonus=prize(rank);c.gold+=bonus;
        c.gear.grant(prizeSlot(rank),prizeItem(rank));
        String title=rebel()?"义军整编":"晋升"+position();
        c.note(title+"，赏银 "+bonus+" 银，新军装已入行囊");
        c.chronicle.add(c,Chronicle.PROMOTION+rank-2,title,c.message);
    }
    void creditKills(int kills){personalKills+=Math.max(0,kills);}
    static int baseMerit(Party foe){
        return foe.kind==GATE?7:foe.kind==NOBLE||foe.expedition?6:foe.kind==SORTIE?5:2;
    }
    static int baseMerit(Campaign c,Party foe){
        return c.career.roads.credit(c,foe,baseMerit(foe));
    }
    static int fightingMerit(int kills){return Math.min(2,Math.max(0,kills)/3);}
    void win(Campaign c,Party beaten,int kills,int key,String title,String detail){
        win(c,beaten,kills,key,title,detail,0);
    }
    void win(Campaign c,Party beaten,int kills,int key,String title,String detail,int recognition){
        creditKills(kills);
        if(realm<0||beaten.faction>=0&&c.compact.congress.blocs.fieldSide(c)!=realm){
            c.chronicle.add(c,key,title,detail);offer(c);return;
        }
        if(beaten.expedition||beaten.kind==NOBLE||beaten.kind==GATE||attached>=0){
            distinctions++;c.note("军团记下第 "+distinctions+" 次战役功勋");
        }
        int pay=Math.min(9,baseMerit(c,beaten)+fightingMerit(kills)+recognition);
        if(beaten.kind==SORTIE){
            roads.settled(c,beaten,true);
            missions++;duty=-1;roadCall="";passedOrder=false;c.gold+=DUTY_PAY;
            detail+=" "+dutyPay()+"。"+roads.settledHint(c);
        }
        merit+=pay;influence+=pay;loyalty=Math.min(100,loyalty+4);
        c.chronicle.add(c,key,title,detail+" 军功 +"+pay+" 点，威望 +"+pay+" 点。");
        promote(c);
        c.note(position()+"军功 +"+pay+" 点，威望 +"+pay+" 点"+(kills>0?"，亲手击倒 "+kills+" 人":""));
        offer(c);
    }
    void delivery(Campaign c){
        contracts++;
        if(realm>=0){influence++;loyalty=Math.min(100,loyalty+2);}
        promote(c);offer(c);
    }
    void day(Campaign c){
        int pay=stipend(c);
        if(pay>0){
            c.gold+=pay;
            int bread=Math.max(0,Math.min(2,c.capacity()-c.load()));
            c.cargo[0]+=bread;
            c.note("军需官拨付 "+pay+" 银、"+bread+" 份面包");
        }
        if(debts>0){int n=Math.min(debts,Math.min(12,c.gold));c.gold-=n;debts-=n;}
        if(wounds>0)wounds--;
        roads.tick(c);
        if(duty>=0&&duty<c.parties.size()){
            Party target=c.parties.get(duty);
            if(target.count<=0||target.readyAt<=c.time){
                target.count=0;target.path.clear();duty=-1;roadCall="";passedOrder=false;roads.close();
                c.note(ColumnLines.EXPIRED);
            }
        }
        offer(c);
    }
    public String requirement(){
        if(rank==0)return "在聚落申请投军，或行商赢得五地推举";
        if(rank<5){
            int next=rank+1;
            return "升"+RANK[next]+"须历战 "+BATTLES[next]+" 场，军功 "+NEED[next]+" 点"+
                (STANDING[next]>0?"，声望 "+STANDING[next]+" 点":"")+(next==5?"，攻守城或远征 3 次":"");
        }
        if(rank==5)return "在本国聚落受封需声望 40 点，还须君主许封、交情 12 点或捐军费 720 银";
        if(rank==6)return "请在议事簿查阅自立、受让、夺位或推举的建国条件";
        return "议事簿颁法令、阅国书，领地簿宣战与议和";
    }
    private void release(Campaign c){
        if(realm<0||realm>=CROWN||c.domain.held(c)>0){
            c.message="有地者须先宣布独立";return;
        }
        resign(c,false,null);
    }
    void resign(Campaign c,boolean immediate,String words){
        int prior=realm;
        if(prior<0||prior>=CROWN)return;
        if(c.resumeCompany>=0)c.clearRoute();
        boolean normal=words==null;
        if(normal)words=c.roll.colours.leave(c,c.roll.orderOpen());
        c.roll.left(c,realm,normal);c.halt();detach();rank=0;realm=FREE;patron=-1;grant=-1;yearOfSeal=-1;c.gear.color=CROWN;
        cooldown=immediate?c.time:c.time+PER_DAY;
        CampaignCouncil.of(c).unseat(c);
        if(duty>=0&&duty<c.parties.size()){c.parties.get(duty).count=0;duty=-1;}
        roadCall="";passedOrder=false;roads.close();
        if(c.domain.siege>=0)c.domain.lift(c,false);
        String title=immediate?c.country(prior)+"覆亡，军籍解除":RELEASE_RECORD;
        String fact="交还军籍。保留财物、战绩和部下，"+(immediate?"当日可再投军":"一日后可再投军");
        c.compact.bulletins.post(c,prior,c.here,title,words,-1,true,false);
        c.note(words.replace('\n',' ')+" "+fact);
        c.chronicle.reply(c,Chronicle.RELEASE,title,fact,words);
    }
    public boolean nextExpedition(){return missions%3==2||rank>=4&&distinctions==0;}
    // The first six turns through the duty list still train a small party.
    // Thereafter the post, not the size of the player's army, sets the threat.
    private int veteranDuty(){
        if(rank<4||missions<18)return 0;
        return Math.min(rank==4?3:4,1+(missions-18)/3);
    }
    public int nextDetachment(){
        int veteran=wounds>0?0:veteranDuty();
        if(nextExpedition())return Math.min(10,5+rank)+2*veteran;
        return 2+rank+missions%3+(missions%3==0?veteran/2:veteran);
    }
    public int patrolInterval(){return rank<5?5:8;}
    /** Veteran patrols above the recruit ceiling carry more archers and
     * riders. Blend only the excess over their existing expedition rating,
     * using the same formation as a field deployment. */
    static final double EXPEDITION_WEIGHT=1.08;
    static double columnFactor(Party p){
        if(p.kind==SORTIE&&p.hardened&&p.count>0)return RoadDuty.troopPower(p.count)/p.count;
        return p.kind==SORTIE?columnFactor(p.count,p.expedition):1;
    }
    private static double columnFactor(int n,boolean expedition){
        if(n<=10)return 1;
        double weight=0;
        for(int i=0;i<n;i++)weight+=TroopKit.command(Deployment.enemyRole(SORTIE,expedition,i),false);
        double basis=n*(expedition?EXPEDITION_WEIGHT:1);
        return 1+.25*(weight/basis-1);
    }
    // J previews the next detachment. On resuming an order and in battle,
    // preview the survivors, without spending a random draw on either side.
    public String nextEstimate(){return estimate(nextDetachment(),nextExpedition());}
    public static String columnEstimate(Party p){
        if(p.kind==SORTIE&&p.hardened&&p.count>0&&p.count<=12)
            return Forecasts.front[p.expedition?1:0][p.count-1];
        return p.kind==SORTIE?estimate(p.count,p.expedition):"";
    }
    private static String estimate(int n,boolean expedition){
        if(n<=10)return "";
        if(n>18)return forecast(n,expedition);
        return Forecasts.text[expedition?1:0][n-11];
    }
    private static String forecast(int n,boolean expedition){
        double strength=n*(expedition?EXPEDITION_WEIGHT:1)*columnFactor(n,expedition);
        return forecast(strength);
    }
    private static String forecast(double strength){
        return String.format(java.util.Locale.ROOT,"，敌方战力 %.2f 点（浮动 %.2f–%.2f 点）",strength,
            strength*Campaign.battleWeight(0),strength*Campaign.battleWeight(Campaign.AUTO_ROLLS-1));
    }
    private static final class Forecasts {
        static final String[][] text=new String[2][8];
        static final String[][] front=new String[2][12];
        static {
            for(int exp=0;exp<2;exp++)for(int n=11;n<=18;n++)text[exp][n-11]=forecast(n,exp==1);
            for(int exp=0;exp<2;exp++)for(int n=1;n<=12;n++)
                front[exp][n-1]="，精锐"+forecast(RoadDuty.troopPower(n)*(exp==1?EXPEDITION_WEIGHT:1));
        }
    }
    /** Only a resolved defeat spends this temporary engagement. An avoided
     * contact or an orderly field withdrawal can still be resumed, with the
     * surviving force and the original expiry. No second roll-call credit. */
    void defeated(Campaign c,Party enemy,boolean withdrew){
        if(enemy.kind!=SORTIE||duty<0||duty>=c.parties.size()||c.parties.get(duty)!=enemy)return;
        if(withdrew&&enemy.count>0){passedOrder=true;return;}
        if(withdrew)roads.close();else roads.settled(c,enemy,false);
        enemy.count=0;enemy.path.clear();duty=-1;roadCall="";passedOrder=false;lastDuty=c.day();
    }
    void stopRoad(Campaign c){
        if(duty>=0&&duty<c.parties.size()){
            var p=c.parties.get(duty);
            if(p.kind==SORTIE){p.count=0;p.path.clear();}
            if(c.tracking==duty)c.halt();
        }
        duty=-1;roadCall="";passedOrder=false;
    }
    private void post(Campaign c,Site base,int target,Party leader){
        post(c,base,target,leader,null);
    }
    private void post(Campaign c,Site base,int target,Party leader,RoadDuty.Offer order){
        boolean expedition=nextExpedition();
        String name=expedition?"边军叛骑":missions%3==0?"粮道伏兵":"逃兵团";
        Party det=new Party(name,SORTIE,-1,order!=null?order.foes():nextDetachment(),c.here,c.sites.get(c.here));
        det.expedition=expedition;
        String answer=leader==null?roads.issued(c,det,c.sites.indexOf(base),order):"";
        det.x=target%Terrain.W;det.y=target/Terrain.W;
        det.readyAt=c.time+(expedition?3:2)*PER_DAY;
        // Larger parties already pay out more per man at settlement. Repeated
        // commissions do not also keep multiplying their portable silver.
        det.purse=Math.max(0,16+rank*3-veteranDuty()*9);
        duty=temporary(c,det);passedOrder=false;lastDuty=c.day();skirmishes++;
        if(leader==null)c.command("chase",duty,0);
        dispatch=(expedition? "远征，":"")+"截击"+det.name+"，护住"+base.name+"的粮道";
        if(roads.special())dispatch=(expedition?"远征，":"")+(det.hardened?"截敌于":"押粮至")+base.name;
        roadCall=leader==null?answer:ColumnLines.departure(leader.hero,base.name);
        if(!answer.isEmpty())c.note(answer+" "+roads.description(c,order));
        else if(roadCall.isEmpty())c.note("奉命"+dispatch+"，敌军 "+det.count+" 人");
        else c.note(roadCall+" "+ColumnLines.reminder(det.count,expedition));
    }
    /** A soldier in a resting column can earn an expedition by actually
     * fighting on a supply road. The strategic destination is chosen first
     * so that marching, relief, recovery and siege always take precedence. */
    boolean patrolRoad(Campaign c,Party leader,int rest){
        if(attached<0||attached>=c.parties.size()||c.parties.get(attached)!=leader||
            leader.intent!=Strategy.REST||rest<0||rest!=c.here||leader.camp>=0||!leader.path.isEmpty()||
            leader.count<Strategy.mind(leader.hero).reserve()||leader.readyAt>c.time||leader.inactiveUntil>c.time||
            realm<0||realm>=CROWN||rank<1||leader.faction!=realm||!canJoin(c,attached)||
            duty>=0||roads.carrying()||c.day()-Math.max(lastDuty,lastJoin)<patrolInterval()||
            c.paused||c.encounter>=0||c.time<c.safeUntil||c.domain.siege>=0||c.mission.active()||c.naval.afloat()||
            c.war.fighting(c,realm)>0||c.war.nations[realm].policy!=WarCouncil.REST||
            stipend(c)==0||FortSupply.sealed(c,rest))return false;
        Site start=c.sites.get(rest);
        if(start.faction!=realm||leader.x!=start.x||leader.y!=start.y)return false;
        long roads=WarRoutes.links(c,rest)&WarRoutes.owned(c,realm);
        int target=-1;
        double best=Double.NEGATIVE_INFINITY;
        for(;roads!=0;roads&=roads-1){
            int id=Long.numberOfTrailingZeros(roads);
            if(FortSupply.sealed(c,id))continue;
            var s=c.sites.get(id);
            double span=Math.hypot(s.x-start.x,s.y-start.y);
            double score=(nextExpedition()?span:-span)+Terrain.hash(c.seed+c.day(),id,leader.hero)%47;
            if(score>best){target=id;best=score;}
        }
        if(target<0)return false;
        Site base=c.sites.get(target);
        var road=c.route(leader.x,leader.y,base.x,base.y);
        // Never invent a contact inside a town, on water or at a remote point.
        for(int i=road.size()*(nextExpedition()?2:1)/3;i<road.size()-4;i++){
            int cell=road.get(i),x=cell%Terrain.W,y=cell/Terrain.W;
            if(i<4||Terrain.at(c.seed,x,y)==Terrain.BRIDGE||Terrain.at(c.seed,x,y)==Terrain.WATER||
                Realm.near(Terrain.blockX(x),Terrain.blockZ(y))>=0)continue;
            leader.destination=target;leader.path=road;leader.intent=Strategy.PATROL;
            post(c,base,cell,leader);
            return true;
        }
        return false;
    }
    private void dispatch(Campaign c,RoadDuty.Offer selected){
        if(roads.carrying()){c.message=roads.introduction(c)+" "+roads.summary(c);return;}
        if(realm<0||realm>=CROWN){c.message="先加入一国的军队";return;}
        if(duty>=0&&duty<c.parties.size()&&c.parties.get(duty).count>0){
            c.command("chase",duty,0);return;
        }
        if(c.here<0||c.sites.get(c.here).faction!=realm||c.domain.siege>=0){c.message="请在本国聚落承接军令";return;}
        if(lastDuty==c.day()){c.message="这一天的军令已经发过";return;}
        Site s=c.sites.get(c.here);
        boolean expedition=nextExpedition();
        Site base=s;
        if(expedition){
            double best=Double.POSITIVE_INFINITY;
            for(Site candidate:c.sites)if(candidate.faction==realm&&candidate!=s){
                double approach=Math.hypot(candidate.x-c.x,candidate.y-c.y);
                for(Site foreign:c.sites)if(foreign.faction!=realm){
                    double score=Math.hypot(candidate.x-foreign.x,candidate.y-foreign.y)+approach*.48;
                    if(c.domain.hostile(realm,foreign.faction))score-=32;
                    if(c.domain.besieger(c,c.sites.indexOf(candidate))>=0)score-=52;
                    if(score<best){base=candidate;best=score;}
                }
            }
        }
        int target=-1;
        for(int ring=4;ring<=9&&target<0;ring++){
            for(int dir=0;dir<8;dir++){
                double angle=(dir+c.day()+s.lord)*Math.PI/4;
                int tx=base.x+round(Math.sin(angle)*ring),ty=base.y+round(Math.cos(angle)*ring);
                if(Terrain.atlas(c.seed).connected(tx,ty)&&Terrain.at(c.seed,tx,ty)!=Terrain.BRIDGE&&
                    !c.route(c.x,c.y,tx,ty).isEmpty()){target=tx+ty*Terrain.W;break;}
            }
        }
        if(target<0){c.message="山路不通，斥候未回";return;}
        post(c,base,target,null,selected);
    }
    boolean canJoin(Campaign c,int id){
        if(id<0||id>=c.parties.size())return false;
        int side=c.compact.congress.blocs.fieldSide(c);
        if(side<0||side==CROWN&&realm==CROWN)return false;
        Party p=c.parties.get(id);
        return p.kind==NOBLE&&p.hero>=0&&p.hero<LORDS.length&&p.faction==side&&p.count>0&&!c.compact.absent(c,p.hero);
    }
    void attach(Campaign c,int id){
        if(id<0||id>=c.parties.size()){c.message="本国军团暂时无法会合";return;}
        Party p=c.parties.get(id);
        if(!canJoin(c,id)){c.message="须选择现役本国军团";return;}
        if(c.domain.siege>=0){c.message="请先解除包围";return;}
        if(Math.hypot(p.x-c.x,p.y-c.y)<1.5){link(c,id);return;}
        c.command("chase",id,0);
        if(c.tracking==id){join=id;c.note("奉调前往"+p.name+"，到达后随军行进");}
    }
    void link(Campaign c,int id){
        c.halt();c.clearRoute();attached=id;
        Party p=c.parties.get(id);
        c.x=p.x;c.y=p.y;c.here=c.nearestSite();c.paused=false;
        c.note("编入"+p.name+"。空格暂停，驻足离队");
        c.chronicle.add(c,Chronicle.JOIN,"随军出征",c.message);
    }
    void follow(Campaign c) {
        if(attached<0)return;
        if(!canJoin(c,attached)){
            detach();c.halt();c.note("所部已经溃散，重整队伍");return;
        }
        Party p=c.parties.get(attached);
        if(p.camp<0)alert=-1;
        c.x=p.x;c.y=p.y;int last=c.here;c.here=c.nearestSite();
        if(c.here>=0&&last!=c.here)c.deliver();
        if(p.camp>=0&&c.domain.siege<0&&rank>=3&&c.encounter<0&&p.camp!=alert&&c.domain.canAttack(c,p.camp)){
            alert=p.camp;
            c.paused=true;c.note("军团正在围攻"+c.sites.get(p.camp).name+"，可在领地簿发起强攻");
        }
    }
    public void command(Campaign c,String op,int a,int b){
        switch(op){
            case "oath" -> c.roll.request(c,MusterRoll.OATH);
            case "patrol" -> dispatch(c,null);
            case "road" -> {
                var order=roads.accept(c,a,b);
                if(order!=null){
                    if(order.mode()==RoadDuty.LOCAL)dispatch(c,order);
                    else post(c,c.sites.get(order.site()),order.cell(),null,order);
                }
            }
            case "attach" -> attach(c,appointment(c));
            case "enrol" -> attach(c,a);
            case "release" -> release(c);
            case "grant" -> c.roll.request(c,MusterRoll.GRANT);
            case "rebel" -> c.roll.request(c,MusterRoll.BANNER);
            case "crown" -> c.compact.decrees.request(c);
            case "reply" -> choose(c,a,b);
        }
    }
    // Single pending letter. A decision always carries the id of the displayed letter.
    // This keeps a double click or a late packet from deciding the next one by mistake.
    // Old letters already in the courier bag may still be answered once. New
    // campaigns use the indexed military chapters so two coronations cannot fire.
    void offer(Campaign c){
        if(rank>0&&realm>=0&&realm<CROWN)c.roll.promotions(c);
    }
    public String[] letter(Campaign c){
        String lord=patron>=0&&patron<LORDS.length?LORDS[patron]:"老队正";
        return switch(story){
            case 1->new String[]{"炉火旁的名册","入营当天，"+lord+"的书记把两个名字推到你面前：一个逃兵求你作保，一个粮商已经先付了钱。手头只剩一枚腰牌，今晚就得定下给谁。","替逃兵作保，付 20 银","替粮商看车，得 24 银"};
            case 2->new String[]{"渡口的欠条","有个船户听说你手头宽裕，带着一张浸湿的借据找上门，想求你帮忙赎回被扣的船。商行也派了人来，愿出高价，只要你在借据上按个手印。","替船户赎船，付 65 银","签给商行，得 42 银"};
            case 3->new String[]{"首战之后","辎重车上有一袋军饷，没人来认领。伤兵们围坐在车旁，你的军士捏着一张欠粮单，问你这钱怎么用。","分给伤兵，士气加 9 点","填补军费，得 38 银"};
            case 4->new String[]{"不归的哨骑","营里有人唱起了你的战歌，这时北坡吹来三声短号。守令不许离岗，可谷底还有两名哨骑没回来。","亲自去接，军功加 2 点","守住粮道，威望加 5 点"};
            case 5->new String[]{"最后一袋面粉","钱箱空了，伙夫正把最后一只面袋抖了个底朝天。有人肯先垫八十银，只是往后你得按日归还。","借 80 银，合还 96 银","典当私物，得 24 银"};
            case 6->new String[]{"旧城议席","战报送到的那天，你的商队也进了城。商会要设宴请你，还说可以把你的纹章挂上城门。工匠们却想劝你把钱拿出来，给伤兵开间作坊。","开设作坊，付 150 银","接受宴请，威望加 6 点"};
            case 7->new String[]{"将军的印信",lord+"把印信递给你时，压低声音说，等宴会散了，你去外头看看，还有两队兵在雨里等着发饷。","补发军饷，付 75 银","请领军器，获得骑枪"};
            case 8->new String[]{"断裂的封蜡","旧主派来的人把一截断剑扔在地上。门外有人等你开门，城头上也有人正悄悄解下旧旗。","宽赦旧部，声望加 5 点","留人修城，增加 3 名士兵"};
            case 9->new String[]{"加冕日的风","执笔的老人问你第一道王命写给谁，说完朝王座底下指了指。你那双旧军靴还搁在那儿，靴帮早已磨得发白。","减免各地税赋","扩充近卫，付 100 银"};
            case 10->new String[]{"他记得那枚腰牌","你担保过的那个逃兵送来一车粮食，还带来了几个从前的同袍。他们问你，队里还收不收人。","收为弓手，至多 2 人","分粮给乡民，声望加 4 点"};
            case 11->new String[]{"粮商的第二本账","当初雇你的粮商又来了，带着两本账簿。一本记着赚了多少，一本记着饥荒那年谁家欠了粮。","勾销欠账，声望加 4 点","收回利钱，得 68 银"};
            default->new String[]{"行军书简","下一封书信会随军职、战绩、声望与钱囊而来。","",""};
        };
    }
    private void choose(Campaign c,int id,int answer){
        if(id!=story||id<=0||answer<0||answer>1)return;
        boolean first=answer==0;
        int fee=first?switch(id){case 1->20;case 2->65;case 6->150;case 7->75;default->0;}:id==9?100:0;
        if(c.gold<fee){c.message="银币不足，可暂缓答复";return;}
        // Keep a paid offer open until the whole contingent can be posted. The player
        // may have lost the seat or filled it after reading the letter.
        int reinforcements=first?0:id==8?3:id==9?6:0;
        int seat=c.domain.home(c),slots=Math.max(0,c.limit()-c.company.occupied(c));
        if(reinforcements>0&&(seat>=0?c.freeBunks(c.sites.get(seat)):slots)<reinforcements){
            c.message=(seat>=0?c.sites.get(seat).name+"营房":"军伍")+"需空出 "+reinforcements+" 个位置，可暂缓答复";
            return;
        }
        if(first&&id==10&&slots==0){c.message="军伍已满，可暂缓答复";return;}
        String[] page=letter(c);
        c.gold-=fee;
        switch(id){
            case 1->{legacy=first?1:2;if(first){c.gainRenown(2);loyalty+=4;}else c.gold+=24;}
            case 2->{if(first){c.gainRenown(4);influence+=3;}else{c.gold+=42;c.morale-=5;}}
            case 3->{if(first){c.morale+=9;c.gainRenown(2);}else c.gold+=38;}
            case 4->{if(first){merit+=2;loyalty-=6;}else{loyalty+=5;influence+=5;}}
            case 5->{if(first){debts+=96;c.gold+=80;}else{c.gold+=24;c.morale-=4;}}
            case 6->{if(first){c.gainRenown(6);c.xp+=28;}else influence+=6;}
            case 7->{if(first){c.audience.remember(patron,2,"那回欠的军饷，是你自己掏钱补上的。当将军的肯往队尾看一眼，我可没见过几个。");c.gainRenown(4);c.morale+=8;}else{c.gear.grant(4,2);c.xp+=10;}}
            case 8->{if(first)c.gainRenown(5);}
            case 9->{if(first){for(Site s:c.sites)if(s.lord==HOLDER)s.tax=0;c.gainRenown(6);}}
            case 10->{if(first)c.roster.recruit(c,2,Math.min(2,slots),c.here,page[0]);else c.gainRenown(4);}
            case 11->{if(first)c.gainRenown(4);else c.gold+=68;}
        }
        if(reinforcements>0){
            if(seat>=0)c.roster.reinforce(c,seat,1,reinforcements,page[0]);
            else c.roster.recruit(c,1,reinforcements,c.here,page[0]);
        }
        c.morale=Math.max(0,Math.min(100,c.morale));loyalty=Math.min(100,Math.max(0,loyalty));
        record|=(first?1:0)<<id;seen|=1<<id;story=0;annals++;
        c.chronicle.choice(c,Chronicle.REPLY+id,page[0],page[1],page[2+answer]);
        promote(c);c.note("《"+page[0]+ "》选择了"+page[2+answer]);offer(c);
    }
}

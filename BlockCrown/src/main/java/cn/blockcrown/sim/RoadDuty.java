package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** The signed commission and its possible relief leg belong to one enlistment.
 * Roads, however, cannot be reopened by changing the player's allegiance.
 * Zero state represents both untouched and pre-commission saves: old orders
 * keep their old reward, even if the wearer has since been promoted. */
public final class RoadDuty {
    public static final int LOCAL=1, FRONT=2, GRAIN=3, DELIVER=4, SALVAGE=5, DECLINE=6, ASK=7;
    public static final int LOAVES=5, LOW=36;
    private int kind,to=-1,realm=-1,merit,due,revision,line,told,local,notice;
    private static final int WEEK=7*PER_DAY,BYPASS=1,BLOCKADE=4;
    private int[] frontUntil=new int[Realm.PLACES.length],grainUntil=new int[Realm.PLACES.length];
    private int[] reopen=new int[Realm.PLACES.length];

    public record Offer(int mode,int site,int cell,int foes,boolean expedition,int credit,int extra,
                        int hours,int pressure,int token,String blocked){
        public boolean available(){return blocked.isEmpty();}
    }
    public int phase(){return kind;}
    public int destination(){return to;}
    public boolean carrying(){return kind==DELIVER||kind==SALVAGE;}
    public int left(Campaign c){return Math.max(0,due-c.time);}
    public int reward(){return merit;}
    public int recovery(Campaign c){
        if(!carrying())return 0;
        var s=c.sites.get(to);
        return s.guards()>0?Math.min(3,Math.max(0,60-c.war.morale(to))):0;
    }
    public boolean valid(Campaign c){
        if(kind<0||kind>SALVAGE||revision<0||reopen==null||reopen.length!=Realm.PLACES.length)return false;
        for(int day:reopen)if(day<0||day>c.day()+7)return false;
        if(told<0||told>7||line<0||line>6||notice<0||(notice&~(BYPASS|BLOCKADE))!=0||local<0||local>1_000_000||
            frontUntil==null||frontUntil.length!=reopen.length||grainUntil==null||grainUntil.length!=reopen.length)return false;
        for(int i=0;i<frontUntil.length;i++)if(frontUntil[i]<0||frontUntil[i]>(long)c.time+WEEK||
                Math.abs((long)grainUntil[i])>(long)c.time+WEEK)return false;
        if(kind==0)return to==-1&&realm==-1&&merit==0&&due==0&&line==0&&notice==0&&local==0;
        if(line==0)return false;
        if(to<0||to>=c.sites.size()||realm<0||realm>=CROWN)return false;
        int index=c.career.duty;
        if(carrying())return merit>=0&&merit<=(kind==SALVAGE?1:3)&&due>0&&due<=c.time+PER_DAY&&index<0;
        if(index<0||index>=c.parties.size()||due!=0)return false;
        var p=c.parties.get(index);
        if((kind!=GRAIN&&(local!=0||notice!=0))||(notice&BLOCKADE)!=0||p==null||p.kind!=SORTIE||p.hardened!=(kind==FRONT)||p.hardened&&(p.count<1||p.count>12))return false;
        if(kind==FRONT)return merit==(p.expedition?6:5);
        return p.expedition?merit==5||merit==6:merit>=2&&merit<=5;
    }
    private void touch(){revision=revision==Integer.MAX_VALUE?1:revision+1;}
    void close(){
        if(kind==0)return;
        kind=merit=due=line=local=notice=0;to=realm=-1;touch();
    }
    public static boolean choices(Campaign c){
        var k=c.career;
        return k.realm>=0&&k.realm<CROWN&&k.rank>=3&&k.rank<=6&&k.missions>=3;
    }
    /** Credit freezes on issue. Small parties do not lose credit for bringing
     * reinforcements, and disbanding or getting hurt cannot increase it. */
    public static int localCredit(Campaign c,boolean expedition){
        var k=c.career;
        if(k.rank<2||k.rank>=5||k.missions<3)return expedition?6:5;
        return expedition?5:6-k.rank;
    }
    private boolean linked(Campaign c,Party p){
        int id=c.career.duty;
        return kind>0&&!carrying()&&p.kind==SORTIE&&id>=0&&id<c.parties.size()&&c.parties.get(id)==p;
    }
    int credit(Campaign c,Party p,int original){return linked(c,p)?merit:original;}
    public boolean special(){return kind==FRONT||kind==GRAIN;}
    private static int rotation(Campaign c){return Math.floorMod(c.career.skirmishes,6);}
    public String introduction(Campaign c){
        return introduction(c,null);
    }
    public String introduction(Campaign c,Offer supply){
        if(carrying())return RoadWords.waiting(c,c.sites.get(to).name);
        String town=supply!=null&&supply.mode==GRAIN&&supply.site>=0?c.sites.get(supply.site).name:"";
        return RoadWords.invitation(c,rotation(c),told,town);
    }
    public String briefing(Campaign c,Offer order){
        return RoadWords.report(c,order,rotation(c),told,-1);
    }
    public String dutyName(Campaign c,Offer o){
        if(o.mode==FRONT)return "那伙人交给我";
        if(o.mode==GRAIN)return o.site<0?"押粮":c.sites.get(o.site).name+"的面包，我去送";
        return "照原来那张办";
    }
    public String description(Campaign c,Offer o){
        if(!o.available())return o.blocked;
        String town=o.site>=0?c.sites.get(o.site).name:"";
        String text=switch(o.mode){
            case FRONT->"截敌，"+town+"粮道有精锐 "+o.foes+" 人";
            case GRAIN->"押粮，先打退 "+o.foes+" 人。获胜得 "+Career.DUTY_PAY+" 银，24 小时内到"+town+
                    "交面包 5 份"+(o.extra>0?"，军功再 +"+o.extra+" 点。战败仍可补交，军功 +1 点":
                    "，补当地存粮与守军士气，不另计军功");
            default->(o.expedition?"边军叛骑":c.career.missions%3==0?"粮道伏兵":"逃兵团")+"共 "+o.foes+" 人";
        };
        return text+(o.mode==GRAIN?"":"，获胜得 "+Career.DUTY_PAY+" 银")+(o.expedition?"。打完计远征 1 次，胜败都算，撤离不算":"");
    }
    String issued(Campaign c,Party p,int site,Offer selected){
        close();
        var k=c.career;
        if(selected==null&&(k.rank<2||k.rank>=5||k.missions<3))return "";
        Offer grain=k.rank>=5&&selected!=null&&selected.mode==LOCAL?offer(c,GRAIN):selected;
        kind=selected==null?LOCAL:selected.mode;
        realm=k.realm;to=site;line=1+rotation(c);
        merit=selected==null?localCredit(c,p.expedition):selected.credit;
        if(kind!=LOCAL)reopen[site]=c.day()+7;
        p.hardened=kind==FRONT;
        touch();
        if(selected==null)return "";
        String city=c.sites.get(to).name;
        String request=RanksTalk.plus(introduction(c,grain),briefing(c,selected));
        String response=RoadWords.signed(c,kind,city,line-1);
        if(k.rank<5)told|=RoadWords.opener(c,told);
        if(kind==GRAIN&&k.rank<5&&RoadWords.ghost(c,told))told|=RoadWords.GHOST;
        c.chronicle.choice(c,0,(kind==FRONT?"截敌":kind==GRAIN?"押粮":"军令")+"（"+city+"）",
            request+"\n"+description(c,selected)+"\n"+response,dutyName(c,selected));
        return response;
    }
    String battleLine(Campaign c,boolean won){
        return kind==FRONT?RoadWords.result(c,kind,c.sites.get(to).name,won):"";
    }
    String withdrawn(Campaign c,Party p){
        if(!linked(c,p)||!special())return "";
        return (kind==GRAIN?"。已撤离，":"。")+"军令仍有效，第 "+(p.readyAt/PER_DAY+1)+" 日到期"+
                (kind==GRAIN?"。分出胜负后才能交粮":"");
    }
    int deaths(Campaign c,Party foe){
        if(kind!=GRAIN||!linked(c,foe))return -1;
        return deaths(c);
    }
    private int deaths(Campaign c){
        int n=0;
        for(int i=0;i<3;i++)if(c.roll.status(i)==4)n++;
        return n;
    }
    /** The order's resolved leg is recorded only after actual losses, retreat,
     * command handover and the current soldiers' availability are known. */
    void after(Campaign c,int before){
        if(before<0||!carrying())return;
        clampLocal(c);
        String city=c.sites.get(to).name;
        String words=kind==DELIVER?RoadWords.result(c,GRAIN,city,true):
            RoadWords.defeated(c,city,deaths(c)>before,c.here==to,shortfall(c)==0);
        String memo=words.isEmpty()?summary(c):RanksTalk.plus(words,summary(c));
        c.chronicle.add(c,0,(kind==DELIVER?"押粮":"战败补交")+"（"+city+"）",memo);
        c.note(RanksTalk.plus(c.message,memo));
    }
    /** A field withdrawal can resume the same assignment. Only a completed
     * fight can open delivery and only the original battle can grant a win. */
    void settled(Campaign c,Party p,boolean won){
        if(!linked(c,p))return;
        if(kind==FRONT&&won&&c.sites.get(to).faction==realm)frontUntil[to]=c.time+WEEK;
        if(kind!=GRAIN){close();return;}
        int difference=(p.expedition?6:5)-merit;
        merit=won?difference:Math.min(1,difference);
        kind=won?DELIVER:SALVAGE;
        due=c.time+PER_DAY;touch();
    }
    public String remaining(Campaign c){
        int ticks=left(c);
        return ticks/PER_HOUR+" 小时"+(ticks%PER_HOUR==0?"":" "+ticks%PER_HOUR*6+" 分");
    }
    public String summary(Campaign c){return summary(c,true);}
    public String summary(Campaign c,boolean onMap){
        if(!carrying())return "";
        boolean shortLoad=kind==SALVAGE&&shortfall(c)>0;
        return (kind==SALVAGE?"战败补交":"押粮")+"到"+c.sites.get(to).name+
                (shortLoad?"，还缺面包 "+shortfall(c)+" 份":"，面包 5 份")+"，余 "+remaining(c)+
                (!onMap||shortLoad?"":"，按 J 交粮");
    }
    public String settledHint(Campaign c){
        return carrying()?" "+summary(c):"";
    }
    String watch(Campaign c,int place){
        if(kind<GRAIN)return "";
        if(place==to)return carrying()?RoadWords.HERE:"";
        return RoadWords.WATCH.replace("{城}",c.sites.get(to).name);
    }
    public boolean passedBy(Campaign c){
        return kind==GRAIN&&c.here==to&&c.encounter<0&&!c.mission.active()&&
                c.sites.get(to).faction==realm&&open(c,to);
    }
    /** A baker can answer in person. Villages have no storekeeper actor,
     * so the attempted delivery itself carries the clerk's signed reply. */
    String baker(Campaign c,int place){
        if((notice&BYPASS)!=0||kind!=GRAIN||place!=to||!c.sites.get(place).town||
            c.sites.get(place).faction!=realm||!open(c,place))return "";
        notice|=BYPASS;return RoadWords.ROAD_FIRST;
    }
    String news(Campaign c,int place,int worker){
        int until=Math.abs(grainUntil[place]);
        if(until>c.time&&until>=frontUntil[place])
            return grainUntil[place]<0&&((worker+place+c.day())&1)==0?RoadWords.RETURNED:RoadWords.LOAVES_IN;
        return frontUntil[place]>c.time?RoadWords.ROAD:"";
    }
    private void finish(Campaign c,String message){
        String title=kind==FRONT?"截敌":kind==GRAIN?"押粮":"交粮";
        if(special())c.career.stopRoad(c);
        close();
        c.chronicle.add(c,0,title,message);
        c.note(message);
    }
    private boolean surrounded(Campaign c){
        return c.domain.siege==to||c.domain.besieger(c,to)>=0;
    }
    private String voided(Campaign c){
        return "军令作废，不计失误"+(c.career.lastDuty==c.day()?"":"，今日可再领军令");
    }
    void tick(Campaign c){
        if(kind<FRONT||c.encounter>=0||c.mission.active())return;
        clampLocal(c);
        if(c.career.realm!=realm){finish(c,voided(c));return;}
        var s=c.sites.get(to);
        boolean lost=s.faction!=realm,ash=c.war.burned(c,to);
        if(lost||ash){
            String words=RoadWords.gone(c,s.name,carrying(),c.domain.hostile(realm,s.faction),!lost&&ash,kind==DELIVER);
            String flag=s.name+(lost?"易主":"遭焚");
            finish(c,words+" "+flag+"，"+(carrying()?"送粮作罢，不扣面包，不另罚":voided(c)));return;
        }
        if(!carrying()){
            int id=c.career.duty;
            if(id>=0&&id<c.parties.size()&&c.time>=c.parties.get(id).readyAt)
                finish(c,RoadWords.noContact(c,kind,s.name)+" 军令过期");
            return;
        }
        if(c.time>due){
            finish(c,RoadWords.late(c,s.name,line-1,kind==SALVAGE,c.here==to&&shortfall(c)>0&&!surrounded(c),s.town)+
                (kind==SALVAGE?" 补交逾期，不扣面包，不另罚":" 押粮逾期，战功照算"));
            return;
        }
        if(surrounded(c)){
            if((notice&BLOCKADE)==0){notice|=BLOCKADE;c.note(RoadWords.waitOutside(c,s.name));}
        }else notice&=~BLOCKADE;
    }
    void bought(Campaign c,int n){
        if(kind>=GRAIN&&n>0&&c.here==to)local=Math.min(1_000_000,local+n);
    }
    void consumed(int n){
        if(n>0&&local>0)local=Math.max(0,local-n);
    }
    private int boat(Campaign c){return c.naval.good()==0?c.naval.hold():0;}
    private void clampLocal(Campaign c){
        if(local>0)local=Math.min(local,c.cargo[0]+boat(c));
    }
    private int eligible(Campaign c){
        return Math.max(0,c.cargo[0]-Math.max(0,local-boat(c)));
    }
    public int shortfall(Campaign c){
        return Math.max(0,Math.max(LOAVES-eligible(c),c.dailyFood()+LOAVES-c.cargo[0]));
    }
    public int boughtHere(Campaign c){return local;}
    private static boolean open(Campaign c,int site){
        return !FortSupply.sealed(c,site)&&!c.compact.decrees.autonomous(site)&&
            !c.compact.estates.neutral(c,site)&&TradeGuide.open(c,site);
    }
    private static String inactive(Campaign c){
        if(c.mission.active()||c.encounter>=0)return "交战未决";
        if(c.domain.siege>=0)return "围城期间不能离营";
        if(c.naval.afloat())return "先上岸";
        if(c.career.attached>=0)return "须先离开行军队列";
        return "";
    }
    private String missing(Campaign c,int mode){
        var k=c.career;
        if(!choices(c))return "须为在役队正或以上，完成三次军令";
        if(k.duty>=0||carrying())return "先办完上一道军令";
        if(k.lastDuty==c.day())return "今日已经领令";
        if(c.here<0||c.sites.get(c.here).faction!=k.realm)return "请回本国聚落领令";
        String why=inactive(c);
        if(!why.isEmpty())return why;
        if(mode==LOCAL)return "";
        if(mode==FRONT&&k.rank>=5)return "将军与封臣沿用高阶军令";
        if(k.wounds>0&&mode==FRONT)return "休养后再领精锐截击";
        if(!open(c,c.here))return "此地粮道不通";
        return "";
    }

    private Offer locked(int mode,String reason){
        return new Offer(mode,-1,-1,0,false,0,0,0,0,0,reason);
    }
    private static int pressure(Campaign c,int dest,int side){
        var s=c.sites.get(dest);
        for(var enemy:c.parties){
            if(enemy.count<=0||enemy.kind!=NOBLE&&enemy.kind!=2||enemy.faction<0||
                    !c.domain.hostile(side,enemy.faction))continue;
            if(Math.hypot(enemy.x-s.x,enemy.y-s.y)<34)return 4;
        }
        if(s.stock[0]<18)return 3;
        for(long mask=WarRoutes.links(c,dest);mask!=0;mask&=mask-1){
            int other=c.sites.get(Long.numberOfTrailingZeros(mask)).faction;
            if(other>=0&&c.domain.hostile(side,other))return 2;
        }
        return 0;
    }
    /** All candidates are linked, passable roads. The map's terrain path is
     * used for the intercept, and for the ETA printed before accepting. */
    public Offer offer(Campaign c,int mode){
        if(mode!=LOCAL&&mode!=FRONT&&mode!=GRAIN)return locked(mode,"未知军令");
        String why=missing(c,mode);
        if(!why.isEmpty())return locked(mode,why);
        var k=c.career;
        boolean expedition=k.nextExpedition();
        int ordinary=localCredit(c,expedition),n=k.nextDetachment();
        if(mode==LOCAL)return order(c,LOCAL,-1,-1,n,expedition,ordinary,0,0,0,"");
        var start=c.sites.get(c.here);
        long roads=WarRoutes.links(c,c.here)&WarRoutes.owned(c,k.realm);
        int site=-1,cell=-1,hours=0,alert=0,retry=Integer.MAX_VALUE;
        double best=-1;
        for(;roads!=0;roads&=roads-1){
            int dest=Long.numberOfTrailingZeros(roads);
            var s=c.sites.get(dest);
            double span=Math.hypot(s.x-start.x,s.y-start.y);
            if(span<35||!open(c,dest))continue;
            if(mode==GRAIN&&(s.stock[0]>=LOW||!TradeRoutes.keys(c,dest).isEmpty()))continue;
            int pressure=pressure(c,dest,k.realm);
            if(mode==FRONT&&pressure==0)continue;
            if(c.day()<reopen[dest]){retry=Math.min(retry,reopen[dest]-c.day());continue;}
            double score=pressure*100+span;
            if(score<=best)continue;
            var path=c.route(c.x,c.y,s.x,s.y);
            if(path.size()<12||path.size()>=180)continue;
            double px=c.x,py=c.y,cost=0;
            for(int i=0;i<path.size()-5;i++){
                int q=path.get(i),x=q%Terrain.W,y=q/Terrain.W;
                int tile=Terrain.at(c.seed,x,y);
                cost+=Math.hypot(x-px,y-py)/c.groundRate(tile,true);px=x;py=y;
                if(i<path.size()*2/3||tile==Terrain.BRIDGE||tile==Terrain.WATER||
                        Realm.near(Terrain.blockX(x),Terrain.blockZ(y))>=0)continue;
                int travel=(int)Math.ceil(cost/c.speedBase());
                cell=q;site=dest;best=score;alert=pressure;hours=travel;
                break;
            }
        }
        if(cell<0)return locked(mode,retry!=Integer.MAX_VALUE?"同地七日内不再发令，还剩 "+retry+" 日":
            mode==FRONT?"附近没有受威胁的本国粮道":"邻近本国据点暂无缺粮委托");
        int full=expedition?6:5;
        if(mode==FRONT)n=alert==4?12:alert==3?10:11;

        String shortage=mode==GRAIN&&c.cargo[0]<LOAVES+c.dailyFood()?
                "需面包 "+(LOAVES+c.dailyFood())+" 份，含一日口粮":"";
        return order(c,mode,site,cell,n,expedition,mode==FRONT?full:ordinary,mode==GRAIN?full-ordinary:0,hours,alert,shortage);
    }
    private Offer order(Campaign c,int mode,int site,int cell,int foes,boolean expedition,int credit,int extra,
                        int hours,int alert,String blocked){
        int token=0;
        if(blocked.isEmpty()){
            var k=c.career;
            int place=site<0?0:c.sites.get(site).faction+1;
            int price=mode==GRAIN||mode==DELIVER?c.dailyFood():0;
            // A quote is bound to its route, garrison and authority. An unrelated
            // movement across the map must not invalidate the same order.
            int stock=price>0?c.sites.get(site).stock[0]:0;
            int sack=price>0?c.cargo[0]:0;
            int morale=mode==DELIVER?recovery(c):c.morale;
            int troops=java.util.Arrays.hashCode(c.troops);
            token=java.util.Objects.hash(c.seed,c.here,k.realm,k.rank,k.missions,k.skirmishes,k.lastDuty,
                c.day(),revision,kind,mode,site,cell,place,foes,expedition,credit,extra,alert,hours,price,stock,sack,morale,due,troops,local,c.roll.alias,c.roll.falseRations(),c.tales.with(4));
            if(token==0)token=1;
        }
        return new Offer(mode,site,cell,foes,expedition,credit,extra,hours,alert,token,blocked);
    }
    public String deliveryBlock(Campaign c){
        if(!carrying()||c.career.duty>=0)return "先打完这一仗";
        if(c.encounter>=0||c.mission.active())return "交战未决";
        if(c.time>due)return "已过交粮期限";
        if(c.career.realm!=realm||c.sites.get(to).faction!=realm)return "当地已换旗";
        String busy=inactive(c);
        if(!busy.isEmpty())return busy;
        if(c.here!=to)return "先到"+c.sites.get(to).name;
        if(!open(c,to))return "须等解围、复市后再交";
        String keys=TradeRoutes.keys(c,to);
        if(!keys.isEmpty())return keys;
        if(c.sites.get(to).space(0)<LOAVES)return "粮仓不足五个空位";
        int missing=LOAVES-eligible(c);
        if(missing>0)return (local>0?"当地买的不算，":"")+"还须从别处运来 "+missing+ " 份，余 "+remaining(c);
        return shortfall(c)>0?"口粮还缺 "+shortfall(c)+" 份，可在当地买":"";
    }
    public String cost(Campaign c,boolean decline){
        if(decline)return "不扣面包，不另罚。放弃后不能再交";
        int aid=recovery(c);
        return "面包 −5 份"+(aid>0?"，守军士气 +"+aid+" 点":"")+
                (merit>0?"，军功 +"+merit+" 点，威望 +"+merit+" 点":"");
    }
    public String atStore(Campaign c){
        if(!carrying()||c.here!=to||!open(c,to)||!inactive(c).isEmpty()||shortfall(c)==0)return "";
        return RoadWords.reject(c.sites.get(to).town,local>0,eligible(c)>=LOAVES);
    }
    private void hand(Campaign c){
        var s=c.sites.get(to);
        int aid=recovery(c),pay=merit;
        String result="交粮后"+cost(c,false)+"。"+s.name+"库存 "+(s.stock[0]+LOAVES)+" 份";
        c.cargo[0]-=LOAVES;
        s.stock[0]+=LOAVES;
        if(aid>0)c.war.fortify(to,aid);
        c.career.merit+=pay;c.career.influence+=pay;
        // Sign records whether the delivery was a recovery. Zero remains
        // the legacy state; the absolute value is the expiry in either case.
        grainUntil[to]=(kind==SALVAGE?-1:1)*(c.time+WEEK);
        String words=RoadWords.receive(c,s.town,line-1,kind==SALVAGE);
        finish(c,words+" "+result);
        c.career.promote(c);
    }
    /** Merely reaching the settlement never surrenders any bread. */
    void arrive(Campaign c){
        if(!carrying()||c.here!=to||c.encounter>=0||c.mission.active())return;
        tick(c);
        if(carrying()&&c.career.attached<0&&open(c,to)){
            String order=kind==SALVAGE?"补交":"交";
            c.note(c.sites.get(to).name+order+"面包 "+LOAVES+" 份，余 "+remaining(c));
        }
    }
    public int askToken(Campaign c){
        return !passedBy(c)?0:order(c,ASK,to,-1,0,false,0,0,0,0,"").token;
    }
    public Offer receipt(Campaign c,boolean decline){
        int action=decline?DECLINE:DELIVER;
        if(!carrying()||c.career.duty>=0)return locked(action,"请先打完这一仗");
        if(c.encounter>=0||c.mission.active())return locked(action,"交战未决");
        return order(c,action,to,-1,0,false,0,merit,0,0,decline?"":deliveryBlock(c));
    }
    /** Re-read the precise offer before spending any supplies or a daily order. */
    Offer accept(Campaign c,int action,int token){
        int prior=kind;
        tick(c);
        if(prior!=kind)return null;
        if(action==ASK){
            if(token==0||askToken(c)!=token){c.message="军情已变，请重看军令";return null;}
            String why="先打完这一仗";
            if((notice&BYPASS)==0){
                notice|=BYPASS;
                c.note(RoadWords.early(c.sites.get(to).town)+" "+why);
            }else c.message=why;
            return null;
        }
        var now=action==DELIVER||action==DECLINE?receipt(c,action==DECLINE):offer(c,action);
        if(!now.available()){c.message=now.blocked;return null;}
        if(now.token!=token||token==0){c.message="军情已变，请重看军令";return null;}
        if(action==DECLINE){
            finish(c,RoadWords.decline(c,c.sites.get(to).name)+" "+cost(c,true));return null;
        }
        if(action==DELIVER){hand(c);return null;}
        return now;
    }
    public static double own(Campaign c){return c.fieldStrength()*(c.career.wounds>0?.91:1);}
    public static double enemy(Offer offer){
        int n=offer.foes;
        if(n<1)return 0;
        var p=new Party();
        p.kind=SORTIE;p.count=n;p.expedition=offer.expedition;p.hardened=offer.mode==FRONT;
        return n*(offer.expedition?Career.EXPEDITION_WEIGHT:1)*Career.columnFactor(p);
    }
    public static double low(Offer offer){return enemy(offer)*Campaign.battleWeight(0);}
    public static double high(Offer offer){return enemy(offer)*Campaign.battleWeight(Campaign.AUTO_ROLLS-1);}
    static int role(int i){return i%5==0?3:i%3==1?2:1;}
    static double troopPower(int n){
        double sum=0;
        for(int i=0;i<n;i++)sum+=TroopKit.command(role(i),false);
        return sum;
    }
}

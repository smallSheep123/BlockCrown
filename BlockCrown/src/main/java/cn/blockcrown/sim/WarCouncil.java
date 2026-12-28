package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;

/** The state shared by governors, the moving armies, and the diplomacy screen.
 * Dates are one-based campaign days, supplies are tenths of a week, money is silver.
 * No second copy of the current wars or of the ownership of a settlement is kept here. */
public final class WarCouncil {
    public static final int S=120;
    public static final int HOLD=0,TAKE=1,SIEGE=2,RAID=3,REST=4,PEACE=5;
    static final int SIDES=CROWN+1, PLACES=Realm.PLACES.length, PAIRS=SIDES*(SIDES-1)/2;
    static final int[] CROWNS={0,3,4,6,8,10,13,14,-1};
    static final int[] PREFERRED={9,21,11,19,34,28,44,40,-1};
    // The disputed crossings are also objectives for the side defending
    // them. National preferences only contribute to the tactical estimate.
    private static final int[] OBJECTIVE={9,23,9,23,32,28,40,40};
    private static final String[] POLICIES={"固守","夺点","围城","破袭","休整","求和"};
    public static int week(Campaign c){return 1+(c.day()-1)/7;}
    static int clamp(int n){return Math.max(0,Math.min(100,n));}
    private static int signed(int n){return Math.max(-100,Math.min(100,n));}
    static boolean side(int id){return id>=0&&id<SIDES;}
    static boolean site(int id){return id>=0&&id<PLACES;}
    static boolean pair(int a,int b){return side(a)&&side(b)&&a!=b;}
    private static int edge(int a,int b){
        int hi=Math.max(a,b);
        return hi*(hi-1)/2+Math.min(a,b);
    }
    static int until(Campaign c,int days){return days<=0?Integer.MAX_VALUE:c.day()+days;}
    static int[] filled(int n,int v){int[] a=new int[n];Arrays.fill(a,v);return a;}

    public static final class Nation {
        public int food=80,wear=10,authority=60,discord=20,treasury=6*S,morale=60,loyalty=60;
        public int policy=HOLD,target=-1,raid=-1,ruler=-1;
        public int[] top={-1,-1,-1};
        // One field army may carry each instruction. A fallen leader cannot be
        // replaced mid-assault by the other army without another council decision.
        int reportDay;
        int general=-1,raider=-1,wing=-1,muster,raidMuster,exile,starving,lostSites,force,loss,wonWeek,restUntil;
        int decree=-1,decreeSite=-1,decreeHero=-1,decreeUntil,focus=-1,ratio=100,value,grade;
        int[] history=new int[12];
        int[] bias=new int[6],expires=new int[6];
        /** Time-limited changes are sparse. A missing entry is full production. */
        int[] products,ends;
        int draft=100,draftUntil;
        ArmyProvisions.Receipt shipment;
        int cargo=-1,buyer=-1,deliveryUntil;
        public Nation(){}
    }
    public Nation[] nations=new Nation[SIDES];
    public int lastWeek;
    int lastDay;
    boolean palmRoad,snowRoad;
    public void palms(boolean active){palmRoad=active;}
    // Symmetric pairs share a single record. Scores are oriented toward the
    // smaller faction number. Strategic claims and their accrued points are directed.
    private int[] relations=new int[PAIRS],scores=new int[PAIRS],cease=new int[PAIRS],trade=new int[PAIRS],opened=new int[PAIRS];
    private int[] resumed=new int[PAIRS];
    private boolean[] suspended=new boolean[PAIRS];
    private int[] objectives=filled(SIDES*SIDES,-1),held=new int[SIDES*SIDES];
    private int[] occupation=new int[PLACES],integration=new int[PLACES],loyalty=filled(PLACES,60),former=filled(PLACES,-1);
    private boolean[] soothe=new boolean[PLACES];
    private int[] fires=new int[PLACES],raids=new int[PLACES],defence=filled(PLACES,60);
    private int[] output=filled(PLACES,100),outputUntil=new int[PLACES],lease=filled(PLACES,-1),leaseUntil=new int[PLACES];
    private int[] alert=new int[PLACES],saved=new int[PLACES],relief=new int[PLACES],assisted=new int[PLACES];
    private int[] routed=new int[LORDS.length],absentArmy=new int[LORDS.length];
    int[] supply=new int[PLACES],blockade=new int[PLACES];

    public WarCouncil(){
        for(int i=0;i<SIDES;i++){
            Nation n=nations[i]=new Nation();
            n.ruler=CROWNS[i];
            n.food=switch(i){case 2->55;case 3->66;case 4->44;default->80;};
        }
        for(int a:new int[]{0,1,4,6}){
            int b=a<2?a+2:a+1;
            relate(a,b,-50);
            claim(a,b,OBJECTIVE[a]);claim(b,a,OBJECTIVE[b]);
        }
    }
    public int relation(int a,int b){return pair(a,b)?relations[edge(a,b)]:0;}
    public void relate(int a,int b,int delta){
        if(pair(a,b))relations[edge(a,b)]=signed(relation(a,b)+delta);
    }
    public int score(int a,int b){return pair(a,b)?scores[edge(a,b)]*(a<b?1:-1):0;}
    public void points(int a,int b,int delta){
        if(pair(a,b))scores[edge(a,b)]=signed(score(a,b)+delta)*(a<b?1:-1);
    }
    public int truce(int a,int b){return pair(a,b)?cease[edge(a,b)]:0;}
    public int opened(int a,int b){return pair(a,b)?opened[edge(a,b)]:0;}
    public boolean suspended(int a,int b){return pair(a,b)&&suspended[edge(a,b)];}
    public void liftTruce(Campaign c,int a,int b){
        if(!pair(a,b))return;
        int k=edge(a,b);cease[k]=0;suspended[k]=false;
    }
    /** Succession changes the flag, not the war. No new declaration, peace
     * event, treaty counter, holding allowance or countdown starts here. */
    public void inherit(Campaign c,int former,int successor,int other){
        if(!pair(former,successor)||!pair(former,other))return;
        if(c.domain.amberFoe==former)c.domain.amberFoe=successor;
        int old=edge(former,other),from=former*SIDES+other,to=other*SIDES+former;
        boolean active=c.domain.hostile(former,other);
        if(other!=successor){
            int next=edge(successor,other),out=successor*SIDES+other,in=other*SIDES+successor;
            scores[next]=score(former,other)*(successor<other?1:-1);
            opened[next]=opened[old];resumed[next]=resumed[old];cease[next]=cease[old];suspended[next]=suspended[old];
            trade[next]=trade[old];
            objectives[out]=objectives[from];objectives[in]=objectives[to];
            held[out]=held[from];held[in]=held[to];
            c.domain.war(successor,other,active);
        }
        if(nations[other].focus==former)nations[other].focus=active&&other!=successor?successor:-1;
        if(nations[former].focus==other)nations[former].focus=-1;
        c.domain.war(former,other,false);
        scores[old]=opened[old]=resumed[old]=cease[old]=trade[old]=0;
        suspended[old]=false;
        objectives[from]=objectives[to]=-1;
        held[from]=held[to]=0;
    }
    public int goal(int a,int b){return pair(a,b)?objectives[a*SIDES+b]:-1;}
    public void claim(int claimant,int opponent,int site){
        if(pair(claimant,opponent)&&(site==-1||site(site)))objectives[claimant*SIDES+opponent]=site;
    }
    public int fighting(Campaign c,int side){
        return side(side)?Integer.bitCount(c.domain.enemies[side]):0;
    }
    public int armed(Campaign c,int side){
        int count=0;
        if(side(side)||side==AMBER)for(Party p:c.parties)
            if(p.faction==side&&available(c,p))count+=p.count;
        return count;
    }
    static boolean available(Campaign c,Party p){
        return p.count>0&&(p.kind==2||p.kind==NOBLE&&p.hero>=0&&!c.compact.absent(c,p.hero));
    }
    public int wins(Campaign c,int side){return history(c,side,1);}
    public int losses(Campaign c,int side){return history(c,side,2);}
    public int streakLost(int side){return side(side)?nations[side].lostSites:0;}
    public int hunger(int side){return side(side)?nations[side].starving:0;}
    private int history(Campaign c,int side,int column){
        if(!side(side))return 0;
        int sum=0,week=week(c);
        int[] ticks=nations[side].history;
        for(int i=0;i<12;i+=3)if(ticks[i]>week-4&&ticks[i]<=week)sum+=ticks[i+column];
        return sum;
    }
    private void result(Campaign c,int side,boolean won){
        if(!side(side))return;
        int w=week(c),i=w%4*3;
        int[] ticks=nations[side].history;
        if(ticks[i]!=w){ticks[i]=w;ticks[i+1]=ticks[i+2]=0;}
        ticks[i+(won?1:2)]++;
    }
    public boolean adjacent(Campaign c,int a,int b){
        return pair(a,b)&&WarRoutes.adjacent(c,a,b);
    }
    public double ratio(Campaign c,int side,int site){
        return side(side)&&site(site)?WarPlans.ratio(c,side,site):0;
    }
    public int acceptance(Campaign c,int a,int b,int termValue){
        if(!pair(a,b))return 0;
        boolean other=(c.domain.enemies[a]&~(1<<b))!=0;
        int fifths=nations[a].wear*3-2*score(a,b)+relation(a,b);
        termValue+=c.relations.backing(c,a);
        return Math.floorDiv(fifths,5)+termValue+(other?15:0);
    }
    public boolean peace(Campaign c,int a,int b,int days){
        if(!pair(a,b)||days<=0)return false;
        int slot=edge(a,b);
        boolean ended=c.domain.hostile(a,b)||suspended[slot];
        if(!ended&&cease[slot]>=c.day()+days)return false;
        cease[slot]=Math.max(cease[slot],c.day()+days);
        if(ended){
            suspended[slot]=false;
            c.domain.war(a,b,false);c.domain.treaties++;
            c.compact.decrees.orders.peace(c,a,b);
            standDown(c,a,b);standDown(c,b,a);
            c.compact.congress.peace(c,a,b);
            String report=switch(c.domain.treaties%3){
                case 1 -> "军队还没到家，卖盐的商人已经赶着骡子上路了。";
                case 2 -> "哨兵还站在原处，没人告诉他们可以回家了。";
                default -> "两边的哨兵喊了半天话，确认没听错，才把弓弦松下来。";
            };
            String words=RanksTalk.peace(c,a,b,c.country(a)+"与"+c.country(b)+"停战了。"+report);
            c.compact.bulletins.post(c,a,-1,"议和",words,b,false,false);
        }
        return true;
    }
    /** A hearing suspends the same war. The score, its current objectives and
     * the limit on points for holding them survive the hearing. */
    public boolean pause(Campaign c,int a,int b,int days){
        if(!pair(a,b)||days<=0)return false;
        int slot=edge(a,b);
        if(c.domain.hostile(a,b)){
            suspended[slot]=true;
            CampaignCouncil.of(c).pause(a,b);
            c.domain.war(a,b,false);
            standDown(c,a,b);standDown(c,b,a);
            c.compact.congress.blocs.standDown(c);
        }else if(cease[slot]<=c.day())return false;
        cease[slot]=Math.max(cease[slot],c.day()+days);
        return true;
    }
    /** End a short interruption of this war. A new declaration would erase
     * the score and restart the one-per-war reading of an older treaty. */
    boolean resumeWar(Campaign c,int a,int b){
        if(!suspended(a,b)||!c.compact.congress.warAllowed(c,a,b)||c.compact.allied(a,b))return false;
        int k=edge(a,b);
        suspended[k]=false;cease[k]=0;resumed[k]=c.day();
        nations[a].restUntil=nations[b].restUntil=c.day()+7;
        c.domain.war(a,b,true);
        return true;
    }
    private void standDown(Campaign c,int a,int b){
        Nation n=nations[a];
        if(n.target>=0&&c.sites.get(n.target).faction==b){n.target=-1;n.general=n.wing=-1;}
        if(n.raid>=0&&c.sites.get(n.raid).faction==b){n.raid=-1;n.raider=-1;}
        if(fighting(c,a)==0){n.policy=REST;n.focus=-1;}
        for(Party p:c.parties)if(p.faction==a&&WarPlans.officer(c,p)!=-1){
            int place=p.camp>=0?p.camp:p.destination;
            int near=WorldAI.closest(c,p.x,p.y,-1);
            if(place>=0&&c.sites.get(place).faction==b||near>=0&&c.sites.get(near).faction==b){
                recall(c,p);
                int home=closest(c,p.x,p.y,a,false);
                if(home>=0){
                    var s=c.sites.get(home);
                    p.destination=home;p.intent=Strategy.RECOVER;
                    p.path=c.route(p.x,p.y,s.x,s.y);
                }
            }
        }
        if(a==c.career.realm&&c.encounter<0){
            int target=c.domain.siege;
            if(target>=0&&c.sites.get(target).faction==b)c.domain.lift(c,false);
            target=c.domain.armyOrder;
            if(target>=0&&c.sites.get(target).faction==b)c.domain.armyOrder=-1;
        }
    }
    static void recall(Campaign c,Party p){
        if(p.camp>=0)SiegeColumn.end(c,p);
        p.path.clear();p.camp=p.destination=-1;p.intent=Strategy.REST;p.readyAt=c.time+20;
    }
    public boolean declare(Campaign c,int a,int b){
        if(!pair(a,b)||c.domain.hostile(a,b)||truce(a,b)>c.day()||c.compact.finalPeace()||c.compact.allied(a,b)||
            !c.compact.congress.warAllowed(c,a,b)||fighting(c,a)>=2||fighting(c,b)>=2||
            nations[a].exile!=0||nations[b].exile!=0)return false;
        startWar(c,a,b);
        return true;
    }
    void breach(Campaign c,int a,int b){
        if(!pair(a,b)||c.domain.hostile(a,b))return;
        boolean broke=truce(a,b)>c.day()||c.compact.finalPeace();
        if(broke){
            c.compact.broken++;
            for(int other=0;other<SIDES;other++)if(other!=a)relate(a,other,-15);
        }
        startWar(c,a,b);
        if(broke&&a==CROWN&&c.career.rank==7&&c.career.realm==CROWN)c.stories.warn(c,5);
    }
    void startWar(Campaign c,int a,int b){
        if(!pair(a,b)||c.domain.hostile(a,b))return;
        cease[edge(a,b)]=scores[edge(a,b)]=0;suspended[edge(a,b)]=false;
        opened[edge(a,b)]=c.day();resumed[edge(a,b)]=0;
        held[a*SIDES+b]=held[b*SIDES+a]=0;
        c.domain.war(a,b,true);
        c.roll.colours.conflict(c,a,b);
        if(a==CROWN||b==CROWN){
            int enemy=a==CROWN?b:a;
            c.relations.familyVoice[enemy]=0;
            c.relations.peace.war(enemy);
        }
    }
    public void trade(Campaign c,int a,int b,int days){
        if(pair(a,b))trade[edge(a,b)]=days<0?0:until(c,days);
    }
    private boolean open(Campaign c,int a,int b){
        return pair(a,b)&&!suspended(a,b)&&!c.domain.hostile(a,b);
    }
    boolean trading(Campaign c,int a,int b){return open(c,a,b)&&trade[edge(a,b)]>c.day();}
    public void proposal(Campaign c,int side,int policy,int site,int days){
        order(c,side,-1,policy,site,days);
    }
    public void lead(Campaign c,int hero,int policy,int site,int days){
        if(hero<0||hero>=LORDS.length)return;
        Party p=lord(c,hero);
        if(p!=null&&(p.faction==hero/2||p.faction==CROWN&&c.career.realm==CROWN))
            order(c,p.faction,hero,policy,site,days);
    }
    private void order(Campaign c,int side,int hero,int policy,int site,int days){
        if(!side(side)||policy<HOLD||policy>PEACE||site != -1&&!site(site))return;
        Nation n=nations[side];
        n.decree=policy;n.decreeSite=site;n.decreeHero=hero;n.decreeUntil=until(c,days);
        WarPlans.decide(c,side);
        // A seven-day operation needs seven days in the field, in addition
        // to assembly. Holding or negotiating takes effect immediately.
        int depart=n.target>=0?n.muster:n.raidMuster;
        if(days>0&&(n.target>=0||n.raid>=0)&&depart>c.day())n.decreeUntil+=depart-c.day();
    }
    public void boost(Campaign c,int side,int policy,int delta,int days){
        if(!side(side)||policy<HOLD||policy>PEACE)return;
        nations[side].bias[policy]=delta;nations[side].expires[policy]=until(c,days);
    }
    public String strategy(Campaign c,int side){
        return side(side)?POLICIES[nations[side].policy]:"";
    }
    public String rationale(Campaign c,int side){
        return BookRows.plain(String.join("，",rationaleRows(c,side)));
    }
    public String[] rationaleRows(Campaign c,int side){
        if(!side(side))return new String[0];
        Nation n=nations[side];
        int site=n.target>=0?n.target:n.raid;
        return new String[]{BookRows.line("作战目标",site<0?"尚未指定":c.sites.get(site).name),
            BookRows.line("攻守兵力比",site<0?"暂无目标":n.ratio+"%"),
            BookRows.line("存粮可用",n.food/10+"."+n.food%10+" 周"),
            BookRows.line("厌战",n.wear+" 点")};
    }

    public int occupiedWeeks(int site){return site(site)?occupation[site]/7:0;}
    public int loyalty(int site){return site(site)?loyalty[site]:0;}
    public void allegiance(int site,int delta){if(site(site))loyalty[site]=clamp(loyalty[site]+delta);}
    public int morale(int site){return site(site)?defence[site]:0;}
    public void fortify(int site,int delta){if(site(site))defence[site]=clamp(defence[site]+delta);}
    public int raidCount(int site){return site(site)?raids[site]:0;}
    public void warn(Campaign c,int site,int days,boolean early){
        if(!site(site))return;
        alert(c,site,days,50);
        if(early)relief[site]=alert[site];
    }
    public void alert(Campaign c,int site,int days,int savePercent){
        if(!site(site))return;
        alert[site]=until(c,days);saved[site]=clamp(savePercent);
    }
    int civilianCost(Campaign c,int id,int loss){
        return alert[id]>c.day()?loss*(100-saved[id])/100:loss;
    }
    boolean warned(Campaign c,int site){return site(site)&&relief[site]>c.day();}
    public void burn(Campaign c,int site,int days){
        if(!site(site)||days<=0)return;
        c.compact.burn(c,site);
        fires[site]=Math.max(fires[site],until(c,days));
    }
    public boolean burned(Campaign c,int site){return site(site)&&fires[site]>c.day();}
    public void output(Campaign c,int site,int percent,int days){
        if(!site(site))return;
        output[site]=clamp(percent);outputUntil[site]=until(c,days);
    }
    public void draft(Campaign c,int side,int percent,int days){
        if(!side(side))return;
        Nation n=nations[side];n.draft=clamp(percent);n.draftUntil=until(c,days);
    }
    public void product(Campaign c,int side,int good,int percent,int days){
        if(!side(side)||good < -1||good>=Campaign.GOODS.length)return;
        Nation n=nations[side];
        if(n.products==null){
            n.products=filled(Campaign.GOODS.length+1,100);
            n.ends=new int[n.products.length];
        }
        n.products[good+1]=clamp(percent);n.ends[good+1]=until(c,days);
    }
    public void transfer(Campaign c,int from,int to,int good,int days){
        if(!pair(from,to)||good<0||good>=Campaign.GOODS.length)return;
        Nation n=nations[from];n.cargo=good;n.buyer=to;n.deliveryUntil=days<0?0:until(c,days);
    }
    /** Existing concessions change payee or debtor, not quantity or expiry date. */
    void inheritRevenue(int former,int successor){
        for(int i=0;i<lease.length;i++)if(lease[i]==former)lease[i]=successor;
        for(Nation n:nations)if(n.buyer==former)n.buyer=successor;
        Nation before=nations[former],now=nations[successor];
        if(before.deliveryUntil>0){
            now.cargo=before.cargo;now.buyer=before.buyer;now.deliveryUntil=before.deliveryUntil;
            before.cargo=before.buyer=-1;before.deliveryUntil=0;
        }
    }
    public void lease(Campaign c,int site,int lessee,int days){
        if(!site(site)||(!side(lessee)&&lessee!=-1))return;
        lease[site]=lessee;leaseUntil[site]=lessee<0?0:until(c,days);
    }
    int ownerOfRevenue(Campaign c,int id){
        int owner=c.sites.get(id).faction;
        return leaseUntil[id]>c.day()&&open(c,owner,lease[id])?lease[id]:owner;
    }
    private int share(Campaign c,int site){
        if(!site(site)||burned(c,site))return 0;
        if(c.compact.congress.legal(site)==c.sites.get(site).faction)return 100;
        return integration[site]<56?50:100;
    }
    public int yieldPercent(Campaign c,int site){
        int pct=share(c,site);
        if(pct==0)return 0;
        if(outputUntil[site]>c.day())pct=pct*output[site]/100;
        int side=c.sites.get(site).faction;
        if(!side(side))return pct;
        Nation n=nations[side];
        return n.ends!=null&&n.ends[0]>c.day()?pct*n.products[0]/100:pct;
    }
    public int productPercent(Campaign c,int site,int good){
        int pct=yieldPercent(c,site);
        if(pct==0||good<0||good>=Campaign.GOODS.length)return 0;
        int side=c.sites.get(site).faction;
        if(!side(side))return pct;
        Nation n=nations[side];
        if(n.ends!=null&&n.ends[good+1]>c.day())pct=pct*n.products[good+1]/100;
        if(good<=1)pct=pct*c.compact.grainPercent(c,side)/100;
        return clamp(pct);
    }
    public int recruitPercent(Campaign c,int site){
        int pct=share(c,site);
        if(pct==0||c.compact.draftFrozen(c,site))return 0;
        int side=c.sites.get(site).faction;
        if(!side(side))return pct;
        if(!WarRoutes.connected(c,site))pct/=2;
        Nation n=nations[side];
        pct=pct*c.compact.decrees.levy(side)/100;
        return n.draftUntil>c.day()?pct*n.draft/100:pct;
    }
    /** Distribute sub-unit income deterministically. A village producing one
     * recruit at half strength must not be rounded down every single day. */
    static int portion(int amount,int percent,int day,int id){
        int product=amount*percent;
        return product/100+(Math.floorMod(day*37+id*11,100)<product%100?1:0);
    }
    public void markets(Campaign c){
        for(int id=0;id<c.sites.size();id++){
            Site s=c.sites.get(id);
            Nation n=side(s.faction)?nations[s.faction]:null;
            for(int g=0;g<Campaign.GOODS.length;g++){
                int before=s.stock[g];
                s.balanceStock(g);
                int extra=s.stock[g]-before;
                if(extra<=0)continue;
                extra=portion(extra,productPercent(c,id,g),c.day(),id+g);
                // Reparations use today's actual output. Existing stock in the
                // market or a passing caravan cannot be sold again as tribute.
                if(extra>0&&n!=null&&n.cargo==g&&n.deliveryUntil>c.day()&&open(c,s.faction,n.buyer)){
                    int to=closest(c,s.x,s.y,n.buyer,false);
                    if(to>=0){
                        Site port=c.sites.get(to);int sent=Math.min(extra,port.space(g));
                        port.stock[g]+=sent;extra-=sent;
                    }
                }
                s.stock[g]=before+extra;
            }
            int cash=(s.town?1000:380)+(c.household.steward(1,id)?200:0);
            s.cash+=Math.max(0,Math.min(cash/5,cash-s.cash));
            int recruits=portion(c.next(s.town?3:5),recruitPercent(c,id),c.day(),id);
            s.recruits=Math.min(s.town?6:9,s.recruits+c.honour.volunteers(c,id,recruits));
        }
    }
    public boolean unsettled(int site){return site(site)&&former[site]>=0;}
    /** Player costs are checked by the command that submits the occupation choice.
     * AI governors pay from their own treasury in the same transaction. */
    public boolean after(Campaign c,int site,int choice){
        if(!unsettled(site)||choice<0||choice>2)return false;
        Site s=c.sites.get(site);
        if(choice==1&&s.lord==HOLDER&&!TradeRoutes.keys(c,site).isEmpty())return false;
        int side=s.faction,old=former[site];
        if(!side(side))return false;
        Nation n=nations[side];
        switch(choice){
            case 0->{
                if(s.lord!=HOLDER){
                    if(n.treasury<S/2)return false;
                    n.treasury-=S/2;
                }
                soothe[site]=true;
            }
            case 1->{
                n.food+=10;relate(side,old,-5);
                s.prosperity=Math.max(0,s.prosperity-civilianCost(c,site,15));
            }
            case 2->{
                burn(c,site,56);relate(side,old,-20);
                if(s.lord==HOLDER)c.relations.oar.burn(site);
                n.loyalty=clamp(n.loyalty-5);
                for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==side)allegiance(i,-5);
            }
        }
        former[site]=-1;
        return true;
    }
    void changed(Campaign c,int site,int side){
        c.relations.gates.clear(site);c.relations.wall.reset(site);
        if(site==AMBER_GATE&&side!=AMBER)c.compact.estates.gateTaken(c);
        occupation[site]=integration[site]=0;former[site]=-1;soothe[site]=false;
        loyalty[site]=c.compact.congress.legal(site)==side?60:Math.max(10,45-3*Math.max(0,c.domain.lands(c,side)-12));
        defence[site]=60;blockade[site]=supply[site]=0;
        if(side(side)&&nations[side].exile>0){
            c.roll.colours.returnHome(c,side,site);
            nations[side].exile=0;
        }
    }
    public void cede(Campaign c,int site,int side){
        if(!site(site)||!side(side))return;
        Site s=c.sites.get(site);
        if(s.faction!=side){
            // Move what can actually be housed before handing over the gates.
            int old=s.faction;
            c.domain.evacuate(c,site);c.roster.release(c,site);Arrays.fill(s.watch,0);
            if(s.lord==HOLDER&&side!=CROWN)FamilyLife.lost(c,site);
            c.domain.siegeTrain.spent(site);
            s.faction=side;s.tax=1;s.net=0;
            if(side(old)&&c.domain.lands(c,old)==0){
                nations[old].exile=c.day()+112;
                c.roll.colours.lost(c,old,site,side);
            }
            s.lord=side==CROWN?HOLDER:-1;
            if(side!=CROWN)for(Party p:c.parties)if(p.kind==NOBLE&&p.faction==side&&!c.compact.absent(c,p.hero)){
                s.lord=p.hero;if(s.lord==nations[side].ruler)break;
            }
            s.protectedUntil=Math.max(s.protectedUntil,c.time+4*PER_DAY);
            changed(c,site,side);
            CampaignCouncil.of(c).settlement(c,site,side,old);
        }
        c.domain.clearSite(c,site);
    }
    void conquered(Campaign c,int id,int old,int side,boolean player){
        conquered(c,id,old,side,player,Dispatches.Entry.ASSAULT);
    }
    void conquered(Campaign c,int id,int old,int side,boolean player,Dispatches.Entry cause){
        changed(c,id,side);
        c.routes.fought(c,side,old);
        Site s=c.sites.get(id);
        if(pair(side,old)){
            Nation n=nations[side],enemy=nations[old];
            points(side,old,s.town?25:10);
            enemy.wear=clamp(enemy.wear+(s.town?10:4));
            if(s.town){
                n.authority=clamp(n.authority+8);
                enemy.authority=clamp(enemy.authority-10);
            }
            enemy.lostSites++;n.lostSites=0;
            result(c,side,true);result(c,old,false);
            if(c.domain.lands(c,old)==0){
                enemy.exile=c.day()+112;
                c.roll.colours.lost(c,old,id,side);
            }
        }
        if(old==AMBER)result(c,side,true);
        if(side(side)){
            former[id]=old;
            Nation n=nations[side];
            if(!player&&!after(c,id,n.food<30||n.treasury<S||c.compact.budgetFrozen(c,side)?1:0))
                after(c,id,1);
        }
        CampaignCouncil.of(c).transfer(c,id,side,cause);
        c.compact.conquered(c,id,old,side,player,cause);
        c.compact.decrees.orders.captured(c,id);
    }
    void casualties(int side,int lost){
        if(side(side)&&lost>0)nations[side].loss+=lost;
    }
    public int routed(int hero){return hero>=0&&hero<routed.length?routed[hero]:0;}
    public void reserveExile(Campaign c,int hero){
        if(hero<0||hero>=LORDS.length)return;
        Party p=lord(c,hero);
        if(p==null||p.count<=0)return;
        absentArmy[hero]=p.count;p.count=0;recall(c,p);
    }
    /** Only the troops actually set aside on removal may be transferred.
     * The named lord remains in the ledger and never receives them twice. */
    int handOver(int hero){
        return drawExile(hero,Integer.MAX_VALUE);
    }
    public int drawExile(int hero,int max){
        if(hero<0||hero>=absentArmy.length||max<=0)return 0;
        int men=Math.min(max,absentArmy[hero]);
        absentArmy[hero]-=men;
        return men;
    }
    boolean absent(Campaign c,Party p){
        if(p.hero<0||p.hero>=LORDS.length)return false;
        if(c.compact.absent(c,p.hero)){
            reserveExile(c,p.hero);return true;
        }
        if(absentArmy[p.hero]>0){
            p.count=absentArmy[p.hero];absentArmy[p.hero]=0;
            p.readyAt=c.time+1;
        }
        return false;
    }
    void routed(Party p){
        if(p.hero>=0&&p.hero<routed.length&&p.count>0)routed[p.hero]=p.count;
    }
    private void field(Campaign c,int winner,int loser,int defeated){
        crossing(c,winner,loser,defeated,false);
        if(pair(winner,loser))c.fronts.victory(c,winner);
    }
    /** The encounter already owns the troop losses. Do not notify FrontEvents twice. */
    void crossing(Campaign c,int winner,int loser,int defeated,boolean half){
        if(!pair(winner,loser))return;
        c.routes.fought(c,winner,loser);
        int value=Math.max(3,Math.min(12,defeated/2));
        points(winner,loser,half?(value+1)/2:value);
        Nation n=nations[winner];
        if(n.wonWeek!=week(c)){n.wear=clamp(n.wear-3);n.wonWeek=week(c);}
        n.authority=clamp(n.authority+3);
        result(c,winner,true);result(c,loser,false);
    }
    void clash(Campaign c,Party win,Party loser,int lost,int defeated){
        casualties(win.faction,lost);casualties(loser.faction,defeated);
        if(win.faction==AMBER||loser.faction==AMBER){
            result(c,win.faction,true);result(c,loser.faction,false);
            return;
        }
        Dispatches.of(c).battle(c,win,loser,defeated);
        field(c,win.faction,loser.faction,defeated);
        c.fronts.clash(c,win.faction,loser.faction,win.hero,loser.hero);
    }
    void repulsed(Campaign c,Site site,Party invader){
        Dispatches.of(c).repulsed(c,c.sites.indexOf(site),invader.faction);
        c.routes.fought(c,site.faction,invader.faction);
        result(c,site.faction,true);result(c,invader.faction,false);
        if(site.town)c.fronts.victory(c,site.faction);
        c.fronts.clash(c,site.faction,invader.faction,-1,invader.hero);
    }
    public void playerBattle(Campaign c,Party foe,boolean won,int defended,int lost,int chief){
        playerBattle(c,foe,won,defended,lost,chief,foe.count+SiegeColumn.size(
            c.encounter>=0&&c.encounter<c.parties.size()&&c.parties.get(c.encounter)==foe?c.enemyWing():
            defended>=0?SiegeColumn.arrived(c,foe):null));
    }
    // Snapshot before charging allied casualties: the player's commander
    // may have fallen, making a fresh query of the contact incomplete.
    void playerBattle(Campaign c,Party foe,boolean won,int defended,int lost,int chief,int engaged){
        int side=c.compact.congress.blocs.fieldSide(c);
        c.routes.fought(c,side,foe.faction);
        if(foe.faction==AMBER&&c.domain.hostile(side,AMBER)){
            casualties(side,lost);
            if(foe.kind!=GATE||!won)result(c,side,won);
            return;
        }
        if(!pair(side,foe.faction))return;
        casualties(side,lost);
        // A gate party represents the watch, not another army. Survivors
        // can retreat after the inner crest falls. The watch ledger bills
        // its actual losses once the casualty report is applied.
        if(won&&foe.kind!=GATE)casualties(foe.faction,engaged);
        if(defended<0&&foe.kind!=GATE){
            if(won)field(c,side,foe.faction,engaged);
            else field(c,foe.faction,side,lost);
        }else if(won&&defended>=0||!won&&foe.kind==GATE){
            // A failed attack never enters conquered(). Successful attacks
            // are counted with the actual transfer, not here and again there.
            result(c,side,won);result(c,foe.faction,!won);
        }
        if(won&&defended>=0&&c.sites.get(defended).town)c.fronts.victory(c,side);
    }

    /** Once per real engagement. A weekly status check is not a new siege. */
    void besieged(Campaign c,int id,int attacker){
        c.relations.wall.reset(id);
        Site s=c.sites.get(id);
        assisted[id]=0;
        blockade[id]=c.day();
        supply[id]=s.town?Math.max(0,Math.min(6,(s.stock[0]+s.stock[1]/2+11)/12)):0;
        c.fronts.besieged(c,id,attacker);
        c.compact.estates.attack(c,id);
        if(s.town){
            c.compact.news(c,s.faction,id,"围城",s.name+"被围住了。城里人提着桶在井边排队，怕过几天打不上水。");
            for(int side=0;side<SIDES;side++)if(pair(side,s.faction)&&c.compact.allied(side,s.faction)&&
                !supports(c,side,id))c.compact.news(c,side,id,"盟友拒援",
                    c.country(side)+"回信说路不好走，援军来不了。可昨天还有商队从那条路上过。");
        }
    }
    boolean starved(Campaign c,Party p){
        int id=p.camp;
        if(id<0||blockade[id]==0||!c.sites.get(id).town)return false;
        Site s=c.sites.get(id);
        if(c.day()>=blockade[id]+7){
            blockade[id]+=7;fortify(id,-5);supply[id]=Math.max(0,supply[id]-1);
            s.stock[0]=Math.max(0,s.stock[0]-Math.max(1,s.guards()/2));
            s.wall=Math.max(0,s.wall-12);
        }
        return defence[id]<20||supply[id]==0&&c.routes.scarcity(c,id,blockade[id]);
    }
    private boolean supports(Campaign c,int side,int id){
        int ally=c.sites.get(id).faction;
        return pair(side,ally)&&(assisted[id]&(1<<side))==0&&c.compact.allied(side,ally)
            &&relation(side,ally)+50-nations[side].wear>=40;
    }
    boolean aid(Campaign c,Party p,int id){
        if(!supports(c,p.faction,id))return false;
        Site site=c.sites.get(id);
        int n=Math.min(c.freeBunks(site),Math.min(Math.max(0,p.count-1),armed(c,p.faction)/5));
        if(n<=0)return false;
        assisted[id]|=1<<p.faction;
        p.count-=n;site.watch[1]+=n;
        c.compact.news(c,p.faction,id,"盟友赴援",c.country(p.faction)+"的援军进了城。人数不多，守军赶紧给他们腾出了铺位。");
        return true;
    }
    int ally(Campaign c,Party p){
        for(Party foe:c.parties)if(foe.camp>=0&&foe.count>0&&WarPlans.officer(c,foe)!=-1&&
            c.sites.get(foe.camp).town&&supports(c,p.faction,foe.camp)){
            boolean other=false;
            for(Party q:c.parties)if(q!=p&&q.faction==p.faction&&q.intent==Strategy.RELIEF&&
                q.count>0&&q.destination==foe.camp){other=true;break;}
            if(!other)return foe.camp;
        }
        return -1;
    }
    void raid(Campaign c,Party p,int id){
        Site s=c.sites.get(id);int side=p.faction,enemy=s.faction;
        if(!pair(side,enemy))return;
        c.routes.fought(c,side,enemy);
        raids[id]++;
        Nation a=nations[side],b=nations[enemy];
        int taken=Math.min(10,b.food);
        b.food-=taken;a.food=Math.min(520,a.food+taken);
        if(taken>=10)c.fronts.victory(c,side);
        boolean cannotHold=ratio(c,side,id)<1||p.count<=s.guards();
        if(cannotHold&&!burned(c,id)){
            burn(c,id,56);relate(side,enemy,-20);a.loyalty=clamp(a.loyalty-5);
            for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==side)allegiance(i,-5);
        }
        int loss=Math.min(Math.max(0,p.count-1),s.guards()/4);
        p.count-=loss;casualties(side,loss);
        s.prosperity=Math.max(0,s.prosperity-civilianCost(c,id,5));
        s.protectedUntil=Math.max(s.protectedUntil,c.time+4*PER_DAY);
        a.raider=a.raid=-1;
    }
    void day(Campaign c){
        int day=c.day(),week=week(c);
        if(day<=lastDay)return;
        lastDay=day;
        c.fronts.expire(c);c.compact.day(c);c.compact.estates.day(c);c.roll.colours.day(c);
        for(int a=0;a<SIDES;a++)for(int b=a+1;b<SIDES;b++){
            int k=edge(a,b);
            if(suspended[k]&&cease[k]<=day&&resumeWar(c,a,b))c.roll.colours.resumed(c,a,b,-1);
        }
        for(int i=0;i<c.sites.size();i++){
            int side=c.sites.get(i).faction;
            if(side!=c.compact.congress.legal(i)&&occupation[i]<Integer.MAX_VALUE){
                occupation[i]++;
                integration[i]=Math.min(56,integration[i]+(soothe[i]?2:1));
            }
            if(blockade[i]!=0&&i!=c.domain.siege&&c.domain.besieger(c,i)<0)blockade[i]=0;
            if(blockade[i]==0&&defence[i]<60)fortify(i,1);
        }
        if(lastWeek>=week)return;
        boolean initial=lastWeek==0;
        lastWeek=week;c.domain.nextTreaty=7*week+1;
        for(int side=0;side<SIDES;side++){
            WarEconomy.settle(c,side,initial);
            if(!initial)held(c,side);
        }
        c.compact.week(c);c.fronts.week(c);
        for(int side=0;side<SIDES;side++)WarPlans.decide(c,side);
        diplomacy(c);
    }
    private void held(Campaign c,int side){
        for(int b=0;b<SIDES;b++){
            int id=goal(side,b),i=side*SIDES+b;
            if(c.domain.hostile(side,b)&&id>=0&&held[i]<20&&c.sites.get(id).faction==side&&
                c.day()>=Math.max(opened[edge(side,b)],resumed[edge(side,b)])+7){
                held[i]+=2;points(side,b,2);
            }
        }
    }
    private boolean reclaim(Campaign c,int a,int b){
        if(nations[a].wear>=25||a==CROWN||fighting(c,a)>=2)return false;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==b&&c.compact.congress.legal(i)==a&&ratio(c,a,i)>=1.2){
            if(!declare(c,a,b))return false;
            claim(a,b,i);c.roll.colours.resumed(c,a,b,i);return true;
        }
        return false;
    }
    private void diplomacy(Campaign c){
        for(int a=0;a<SIDES;a++)for(int b=a+1;b<SIDES;b++){
            int k=edge(a,b);
            if(c.compact.congress.limited(c,a,b))continue;
            if(!c.domain.hostile(a,b)){
                if(c.compact.congress.session(c))continue;
                if(cease[k]>0&&cease[k]<=c.day()&&!suspended[k]&&!reclaim(c,a,b)&&!reclaim(c,b,a))
                    cease[k]=c.day()+56;
                continue;
            }
            // A succession retains the original negotiation table. It never
            // authorises an ordinary automatic treaty on behalf of the player.
            if(b==CROWN&&FrontTreaties.pair(c,a,b)<0)continue;
            if(nations[a].policy!=PEACE&&nations[b].policy!=PEACE&&
                (nations[a].wear<60||nations[b].wear<60))continue;
            int ask=nations[a].policy==PEACE?a:b,other=a+b-ask;
            if(c.fronts.negotiate(c,ask,other)||b==CROWN)continue;
            int offer=Math.max(0,50-acceptance(c,other,ask,10)+3)/4;
            if(offer>nations[ask].treasury/S||offer>5)continue;
            if(peace(c,ask,other,112)){
                nations[ask].treasury-=offer*S;nations[other].treasury+=offer*S;
                trade(c,ask,other,112);
            }
        }
    }
    public boolean valid(Campaign c){
        if(c==null||nations==null||nations.length!=SIDES||lastWeek<0||lastDay<0||
            !sizes(PAIRS,relations,scores,cease,trade,opened,resumed)||!sizes(SIDES*SIDES,objectives,held)||
            !sizes(PLACES,occupation,integration,loyalty,former,fires,raids,defence,output,outputUntil,lease,leaseUntil,
                alert,saved,relief,assisted,supply,blockade)||!sizes(LORDS.length,routed,absentArmy)||
            suspended==null||suspended.length!=PAIRS||soothe==null||soothe.length!=PLACES)return false;
        for(Nation n:nations){
            if(n==null||n.food<0||n.treasury<0||n.shipment!=null&&!n.shipment.valid(c)||n.starving<0||n.lostSites<0||n.loss<0||n.force<0||
                n.reportDay<0||n.reportDay>c.day()||!percents(n.wear,n.authority,n.discord,n.morale,n.loyalty,n.draft)||
                n.policy<0||n.policy>PEACE||n.decree < -1||n.decree>PEACE||!places(n.target,n.raid,n.decreeSite)||
                n.decreeHero< -1||n.decreeHero>=LORDS.length||
                !sizes(3,n.top)||!places(n.top)||!sizes(12,n.history)||!sizes(6,n.bias,n.expires)||
                n.ruler < -1||n.ruler>=LORDS.length||n.general<WarPlans.DEPUTY||n.general>=LORDS.length||
                n.wing< -1||n.wing>=LORDS.length||n.wing>=0&&n.wing==n.general||
               n.raider<WarPlans.DEPUTY||n.raider>=LORDS.length||n.focus < -1||n.focus>CROWN||
                n.buyer < -1||n.buyer>CROWN||n.cargo < -1||n.cargo>=Campaign.GOODS.length||
                (n.ends!=null||n.products!=null)&&(!sizes(7,n.ends,n.products)||!percents(n.products)))return false;
        }
        if(!percents(loyalty)||!percents(defence)||!percents(saved)||!percents(output)||!places(objectives))return false;
        for(int i=0;i<PLACES;i++)if(former[i]<-1||former[i]>CROWN&&!(i==AMBER_GATE&&former[i]==AMBER)||lease[i]<-1||lease[i]>CROWN||
            supply[i]<0||blockade[i]<0||occupation[i]<0||integration[i]<0||integration[i]>56||fires[i]<0||raids[i]<0)return false;
        for(int i=0;i<PAIRS;i++)if(scores[i]!=signed(scores[i])||relations[i]!=signed(relations[i])||
            cease[i]<0||trade[i]<0||opened[i]<0||resumed[i]<0||suspended[i]&&cease[i]==0)return false;
        for(int hero=0;hero<LORDS.length;hero++)if(absentArmy[hero]<0||routed[hero]<0)return false;
        for(int h:held)if(h<0||h>20)return false;
        return true;
    }
    private static boolean sizes(int n,int[]... arrays){
        for(int[] field:arrays)if(field==null||field.length!=n)return false;
        return true;
    }
    private static boolean percents(int... a){for(int v:a)if(v<0||v>100)return false;return true;}
    private static boolean places(int... a){for(int v:a)if(v!=-1&&!site(v))return false;return true;}
}

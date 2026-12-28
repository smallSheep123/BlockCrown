package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.round;
import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;

/** NPC routing, real goods transfers, and off-screen engagements. */
final class WorldAI {
    private WorldAI() {}
    static void populate(Campaign c) {
        String[] names={"远帆商队","驼铃商队","谷穗商队","红松商队"};
        int[] homes={1,4,3,5};
        for(int i=0;i<homes.length;i++) {
            Site s=c.sites.get(homes[i]);
            Party p=new Party(names[i],0,s.faction,5+i,homes[i],s);
            c.parties.add(p);
            dispatch(c,p,homes[i]);
        }
        addWarband(c,"山口劫匪",1,-1,3,32,41);
        addWarband(c,"黑松盗伙",1,-1,7,52,64);
        addWarband(c,"北岸游匪",1,-1,6,81,16);
        addWarband(c,"荒原马贼",1,-1,12,102,58);
        addWarband(c,"南谷盗匪",1,-1,8,30,85);
        addWarband(c,"赤岭巡骑",2,0,12,42,26);
        addWarband(c,"河岸守卫",2,1,14,90,45);
        addWarband(c,"银杉哨骑",2,2,13,77,18);
        addWarband(c,"暮砧轻骑",2,3,12,94,71);
        addWarband(c,"空鞍帮",1,-1,7,84,41);
        addWarband(c,"盐路强盗",1,-1,5,42,66);
        addWarband(c,"鹿角逃兵",1,-1,10,94,28).deserters=true;
    }
    static void frontier(Campaign c) {
        String[] trade={"冰线驮队","南帆船行","琥砂铃队","赤枫货栈"};
        String[] watch={"霜隘游哨","碧湾护商骑","琥砂骆队卫","大角斥候"};
        String[] outlaws={"雪口逃兵","鹫爪帮","落锚盗","赤盐私贩","裂瓮客","沙梁马匪","断角帮","黑麦山贼"};
        for(int region=0;region<4;region++){
            int hub=24+region*6;
            Site port=c.sites.get(hub);
            Party caravan=new Party(trade[region],0,port.faction,6+region%3,hub,port);
            c.parties.add(caravan);
            dispatch(c,caravan,hub);
            Site keep=c.sites.get(hub+1);
            c.parties.add(new Party(watch[region],2,keep.faction,12+region%3,hub+1,keep));
            for(int i=0;i<2;i++){
                Site site=c.sites.get(hub+2+i*2);
                Party raider=new Party(outlaws[region*2+i],1,-1,5+i*4+region,hub,site);
                raider.deserters=region==0&&i==0;
                int a=Campaign.anchor(c.seed,site.x+9,site.y+12-i*18);
                if(a>=0&&Terrain.atlas(c.seed).connected(a%Terrain.W,a/Terrain.W)){
                    raider.x=a%Terrain.W;raider.y=a/Terrain.W;
                }
                raider.purse=0;
                c.parties.add(raider);
            }
        }
    }
    private static Party addWarband(Campaign c,String name,int kind,int faction,int count,int x,int y) {
        Party p=new Party(name,kind,faction,count,0,c.sites.get(0));
        p.x=x*3;p.y=y*3;p.origin=closest(c,p.x,p.y,-1);p.purse=0;
        int a=Campaign.anchor(c.seed,p.x,p.y);
        if(a<0) {p.x=c.sites.get(1).x;p.y=c.sites.get(1).y;}
        else {p.x=a%Terrain.W;p.y=a/Terrain.W;}
        c.parties.add(p);
        assign(c,p);
        return p;
    }
    static double speed(Party p) { return p.kind==Dominion.NOBLE?8.8:p.kind==0 ? 7.2 : p.kind==1 ? 10.36 : 11.4; }
    /** These tests run for every candidate in the per-tick encounter loops.
     * Most parties can be rejected by one coordinate; keep the same circular
     * threshold for the handful that share a road. */
    static boolean meets(Party a,Party b,double range){
        double dx=a.x-b.x;
        if(Math.abs(dx)>range)return false;
        double dy=a.y-b.y;
        return Math.abs(dy)<=range&&Math.hypot(dx,dy)<=range;
    }
    static int closest(Campaign c,double x,double y,int exclude) {
        int idx=-1;
        double dist=Double.MAX_VALUE;
        for(int i=0;i<c.sites.size();i++) {
            if(i==exclude) continue;
            Site s=c.sites.get(i);
            double d=Math.hypot(x-s.x,y-s.y);
            if(d<dist) { idx=i;dist=d; }
        }
        return idx;
    }
    static void step(Campaign c) {
        // An old ledger starts at its own date. No retroactive harvests or story decisions.
        if(c.war.lastWeek==0&&c.time%PER_DAY!=0)c.war.day(c);
        for(int i=0;i<c.parties.size();i++) {
            Party p=c.parties.get(i);
            if((p.kind==2||p.kind==Dominion.NOBLE)&&p.faction>=0&&p.faction<Dominion.CROWN&&
                c.war.nations[p.faction].exile>0){
                var court=c.war.nations[p.faction];
                if(Strategy.remnants(c,p)){
                    Campaign.Position step=c.advance(p.x,p.y,p.path,speed(p));
                    p.x=step.x();p.y=step.y();
                    continue;
                }
                // A weekly order cannot outlive the court. Recheck movement
                // on the normal review clock and at the point of contact.
                if(p.intent==Strategy.STORM&&(court.exile<=c.day()||p.path.isEmpty()||p.rethink<=c.time)&&
                    !WarPlans.returnOrder(c,p.faction,p.camp>=0?p.camp:p.destination,c.day())&&
                    !(p.camp==c.domain.siege&&p.camp>=0&&c.career.attached==i))
                    WarCouncil.recall(c,p);
            }
            if(p.kind==Dominion.NOBLE||p.kind==2&&c.compact.estates.deputy(c,p)){
                c.domain.commander(c,p);
                if(p.intent==Strategy.RAID&&p.count>0&&p.readyAt<=c.time&&p.camp<0)interdict(c,p);
                continue;
            }
            // A successor inherits the predecessor's merchants, even for a
            // saved convoy between markets. An independent revolt does not.
            if(p.kind==0)p.faction=c.compact.decrees.effective(p.faction);
            if(p.kind>=Dominion.SORTIE||p.inactiveUntil>c.time)continue;
            if(p.denUntil>0){
                if(Raid.hours(c,p)>0)continue;
                p.denUntil=0;
            }
            if(p.kind==2){
                if(p.count==0){WarEconomy.regroup(c,p,12);continue;}
                if(p.readyAt>c.time)continue;
            }
            if(p.count==0) respawn(c,p);
            if(p.kind==0){
                if(p.count==0)continue;
                if(p.destination<0){
                    if(p.rethink>c.time)continue;
                    target(c,p,refuge(c,p,-1,false));
                }else if(c.domain.hostile(p.faction,c.sites.get(p.destination).faction)||
                         (p.path.isEmpty()||(c.time+i)%20==0)&&FortSupply.sealed(c,p.destination)){
                    target(c,p,refuge(c,p,p.destination,false));
                }
                if(p.destination<0)continue;
                if(p.intent==Strategy.EVADE&&p.rethink<=c.time)p.intent=Strategy.REST;
                if(p.rethink<=c.time&&(c.time+i)%5==0)evade(c,p);
            }else if(p.kind!=2||!RoadSkirmish.muster(c,p)){
                if(p.path.isEmpty()||(c.time+i)%9==0)assign(c,p);
            }
            Campaign.Position pos=c.advance(p.x,p.y,p.path,speed(p));
            p.x=pos.x();p.y=pos.y();
            if(p.kind==0&&p.path.isEmpty()&&p.destination>=0){
                Site port=c.sites.get(p.destination);
                if(p.x==port.x&&p.y==port.y)dispatch(c,p,p.destination);
                else p.path=c.route(p.x,p.y,port.x,port.y);
            }
        }
        Raid.dusk(c);
        if(c.encounter>=0||c.fronts.crossing(c))return;
        c.domain.clashes(c);
        if(c.encounter>=0)return;
        RoadSkirmish.resolve(c);
    }
    /** Only the physical cargo of an enemy grain convoy is available. A
     * cargo loss is not a field victory and never debits the public stores.
     * Timber and iron loads are lost only on an outstanding military route. */
    static void interdict(Campaign c,Party p){
        if(!WarCouncil.side(p.faction))return;
        for(Party wagon:c.parties){
            if(wagon.kind!=0||wagon.count<=0||wagon.count>=p.count||wagon.freight<=0||wagon.good<0||
                !c.domain.hostile(p.faction,wagon.faction)||!meets(p,wagon,1.1))continue;
            if(wagon.good>1){
                if(c.domain.siegeTrain.supply.breakLoad(c,wagon,p))return;
                continue;
            }
            if(c.routes.safeConvoy(c,wagon,p))continue;
            var n=c.war.nations[p.faction];
            int taken=Math.min(520-n.food,Math.min(10,wagon.freight));
            if(taken<=0)return;
            n.food+=taken;wagon.freight-=taken;
            if(wagon.freight==0)wagon.good=-1;
            p.readyAt=c.time+Campaign.PER_HOUR;
            return;
        }
    }

    private static void respawn(Campaign c,Party p) {
        if(p.kind==0) {
            if(!market(c,p,p.origin)){
                int safe=refuge(c,p,p.origin,true);
                if(safe<0){p.inactiveUntil=c.time+Campaign.PER_HOUR;return;}
                p.origin=safe;
            }
            Site home=c.sites.get(p.origin);
            p.x=home.x;p.y=home.y;
            p.count=5+c.next(4);
            int grant=Math.min(100,home.cash/6);
            p.purse+=grant;home.cash-=grant;
            dispatch(c,p,p.origin);
        } else {
            Site den=c.sites.get(p.origin);
            int x=den.x,y=den.y;
            for(int i=0;i<50;i++) {
                x=den.x+c.next(89)-44;
                y=den.y+c.next(89)-44;
                if(Terrain.atlas(c.seed).connected(x,y) && Math.hypot(x-c.x,y-c.y)>20) break;
            }
            if(!Terrain.atlas(c.seed).connected(x,y)) {x=den.x;y=den.y;}
            p.x=x;p.y=y;
            p.count=3+c.next(10);p.purse=0;
            assign(c,p);
        }
    }
    static void defeat(Campaign c,Party p) {
        if(p.kind==Dominion.NOBLE){SiegeColumn.routed(c,p);c.war.routed(p);}
        boolean camp=p.denUntil>0&&Raid.hours(c,p)>0;
        p.denUntil=0;
        p.count=0;
        p.camp=-1;p.intent=Strategy.REST;
        p.path.clear();
        p.inactiveUntil=c.time+(2+c.next(3))*PER_DAY+(camp?Raid.SCATTER:0);
    }

    // Look ahead only a short stretch. Replace at most 24 steps, then rejoin the same
    // road and settle the very same freight at its original market. No global replanning.
    static void evade(Campaign c,Party p){
        if(p.path.size()<6)return;
        int last=Math.min(23,p.path.size()-1),meet=p.path.get(last);
        double dx=meet%Terrain.W-p.x,dy=meet/Terrain.W-p.y,length=Math.max(1,Math.hypot(dx,dy));
        Party threat=null;
        double best=16;
        for(Party q:c.parties)if(q.count>p.count&&(q.kind==1||
                q.intent==Strategy.RAID&&c.domain.hostile(q.faction,p.faction))){
            double x=q.x-p.x,y=q.y-p.y,d=Math.hypot(x,y);
            if(d<best&&x*dx+y*dy>0&&Math.abs(x*dy-y*dx)<length*6){
                best=d;threat=q;
            }
        }
        if(threat==null)return;
        p.rethink=c.time+24;
        p.intent=Strategy.EVADE;
        double sign=(threat.x-p.x)*dy-(threat.y-p.y)*dx<0?-1:1;
        for(int i=0;i<2;i++,sign=-sign){
            int x=round(p.x+dx*.38-dy*sign*10/length),y=round(p.y+dy*.38+dx*sign*10/length);
            if(!Terrain.atlas(c.seed).connected(x,y))continue;
            var first=c.route(p.x,p.y,x,y);
            var next=c.route(x,y,meet%Terrain.W,meet/Terrain.W);
            if(first.isEmpty()||next.isEmpty()||first.size()+next.size()>last+25)continue;
            boolean safe=true;
            for(int point:first)if(Math.hypot(point%Terrain.W-threat.x,point/Terrain.W-threat.y)<Math.min(4,best)){
                safe=false;break;
            }
            if(!safe)continue;
            p.path.subList(0,last+1).clear();
            first.addAll(next);first.addAll(p.path);p.path=first;p.recalls++;
            return;
        }
    }

    private static void assign(Campaign c,Party p) {
        int tx=-1,ty=-1;
        double radius=p.kind==1?24:39;
        boolean playerTarget=p.kind==1 && c.time>=c.safeUntil && c.here<0
                && c.count()+c.career.support(c)<p.count+3 && c.tracking!=c.parties.indexOf(p)&&!c.relations.field.passed(c,p);
        if(playerTarget && Math.hypot(c.x-p.x,c.y-p.y)<radius) {
            tx=round(c.x);ty=round(c.y);
            radius=Math.hypot(c.x-p.x,c.y-p.y);
        }
        for(Party other:c.parties) {
            if(other.count<=0) continue;
            boolean target = p.kind==1 ? other.kind==0 && other.count<p.count : other.kind==1&&
                (other.count<=p.count+1||other.count<=p.count*5/4);
            if(!target) continue;
            double d=Math.hypot(other.x-p.x,other.y-p.y);
            if(d<radius) { tx=round(other.x);ty=round(other.y);radius=d; }
        }
        if(tx>=0){p.destination=-1;p.intent=Strategy.HUNT;}
        if(tx<0&&p.kind==2){
            for(Party merchant:c.parties)if(merchant.kind==0&&merchant.count>0&&merchant.intent==Strategy.EVADE&&
                    Math.hypot(merchant.x-p.x,merchant.y-p.y)<52){
                tx=round(merchant.x);ty=round(merchant.y);
                p.destination=-1;p.intent=Strategy.ESCORT;break;
            }
        }
        if(tx<0) {
            if(!p.path.isEmpty()&&p.intent!=Strategy.HUNT&&p.intent!=Strategy.ESCORT)return;
            p.intent=Strategy.PATROL;
            int start=c.next(c.sites.size()),index=-1;
            double best=Double.MAX_VALUE;
            for(int scan=0;scan<c.sites.size();scan++){
                int id=(start+scan)%c.sites.size();
                Site q=c.sites.get(id);
                if(p.kind==2&&q.faction!=p.faction)continue;
                double d=Math.hypot(q.x-p.x,q.y-p.y);
                if(d<4)continue;
                double score=d+scan*2.6;
                if(p.kind==2&&c.domain.besieger(c,id)>=0)score-=95;
                if(score<best){index=id;best=score;}
            }
            if(index<0)return;
            p.destination=index;
            Site s=c.sites.get(index);
            tx=s.x;ty=s.y;
            if(p.kind==1) {
                tx+=c.next(13)-6;
                ty+=c.next(13)-6;
                if(!Terrain.atlas(c.seed).connected(tx,ty)) { tx=s.x;ty=s.y; }
            }
        }
        p.path=c.route(p.x,p.y,tx,ty);
    }

    // Caravans travel under their own flag, not the player's invitation or safe conduct.
    private static boolean market(Campaign c,Party p,int id){
        return !c.domain.hostile(p.faction,c.sites.get(id).faction)&&!FortSupply.sealed(c,id);
    }
    private static int refuge(Campaign c,Party p,int skip,boolean preferHome){
        int pick=-1,rank=3;
        double shortest=Double.MAX_VALUE;
        for(int i=0;i<c.sites.size();i++){
            if(i==skip)continue;
            Site s=c.sites.get(i);
            int priority=!preferHome?0:s.faction!=p.faction?2:s.town?0:1;
            if(priority>rank)continue;
            double dx=s.x-p.x,dy=s.y-p.y,distance=dx*dx+dy*dy;
            if((priority<rank||distance<shortest)&&market(c,p,i)){
                pick=i;rank=priority;shortest=distance;
            }
        }
        return pick;
    }
    private static void target(Campaign c,Party p,int id){
        p.destination=id;
        if(id<0){
            // Keep cargo and purse on the road. Reconsider once per hour if
            // every gate is shut, including after reloading this wait.
            p.path.clear();p.intent=Strategy.REST;p.rethink=c.time+Campaign.PER_HOUR;
            return;
        }
        Site to=c.sites.get(id);
        p.path=c.route(p.x,p.y,to.x,to.y);
    }
    /** A hostile market cannot unload an incoming freight batch or fund a
     * replacement caravan. Retain its load and choose a real friendly port. */
    static void divert(Campaign c,int site){
        for(var p:c.parties)if(p.kind==0&&c.domain.hostile(p.faction,c.sites.get(site).faction)&&
            (p.destination==site||p.origin==site)){
            int home=refuge(c,p,site,true);
            if(p.origin==site&&home>=0)p.origin=home;
            if(p.destination==site)target(c,p,home);
        }
    }
    /** Choose a profitable destination using marginal prices, without mutating its inventory in advance. */
    private static void dispatch(Campaign c,Party p,int origin) {
        Site from=c.sites.get(origin);
        p.origin=origin;p.intent=Strategy.REST;p.rethink=c.time+5;p.departedAt=c.time;
        boolean closed=!market(c,p,origin);
        if(!closed&&p.freight>0) {
            int id=p.good;
            while(p.freight>0 && from.space(id)>0 && from.cash>=from.sell(id)) {
                int price=from.sell(id);
                from.cash-=price; p.purse+=price;
                from.stock[id]++; p.freight--;
            }
            if(p.freight==0) p.good=-1;
        }
        int bestSite=-1,bestItem=-1,bestQty=0;
        double bestScore=0;
        int trade=WarCouncil.side(from.faction)?c.compact.decrees.trade(from.faction):100;
        int capacity=WarCouncil.portion(14,trade,c.day(),origin);
        for(int i=0;i<c.sites.size();i++) {
            if(i==origin) continue;
            Site to=c.sites.get(i);
            if(!market(c,p,i))continue;
            if(closed&&p.freight==0)continue;
            double hours=1+Math.hypot(to.x-from.x,to.y-from.y)/speed(p);
            if(c.war.trading(c,from.faction,to.faction))hours/=1.15;
            if(WarCouncil.side(to.faction))hours*=100.0/c.compact.decrees.trade(to.faction);
            for(int g=0;g<Campaign.GOODS.length;g++) {
                if(p.freight>0 && p.good!=g) continue;
                double priority=c.domain.siegeTrain.supply.route(c,p,origin,i,g);
                int buyCost=0,income=0;
                int max=Math.min(to.space(g),p.freight>0?p.freight:Math.min(from.stock[g],capacity));
                for(int q=1;q<=max;q++) {
                    if(p.freight==0) buyCost+=from.price(g,from.stock[g]-q+1,true);
                    income+=to.price(g,to.stock[g]+q-1,false);
                    if(buyCost>p.purse || income>to.cash) break;
                    double score=(income-buyCost)*priority/hours;
                    if(score>bestScore) {
                        bestScore=score;bestSite=i;bestItem=g;bestQty=q;
                    }
                }
            }
        }
        if(bestSite<0){
            bestSite=refuge(c,p,origin,false);
        }else if(p.freight==0) {
            p.good=bestItem;
            while(p.freight<bestQty) {
                int price=from.buy(bestItem);
                p.purse-=price;from.cash+=price;
                from.stock[bestItem]--;p.freight++;
            }
        }
        target(c,p,bestSite);
    }
}

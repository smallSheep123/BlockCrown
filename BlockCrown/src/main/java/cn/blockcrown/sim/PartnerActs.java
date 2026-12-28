package cn.blockcrown.sim;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Consequences of the eight routes. A copy, an exhibit and an office are independent. */
final class PartnerActs {
    private PartnerActs(){}
    private static void faith(Campaign c,int k,int n){
        Tales.Link l=c.tales.links[k];
        l.trust=Math.max(0,Math.min(20,l.trust+n));
    }
    private static void trustPeople(Campaign c,int site,int n){c.compact.localAid(c,site,n);}
    // Political effects follow the office. Evidence and manuscripts still
    // belong to the eight original cases, even after a change of sovereign.
    static void suspect(Compact q,int side,int amount){
        int realm=q.decrees.effective(side);
        q.suspicion[realm]=bound(q.suspicion[realm]+amount);
    }
    private static void relief(Campaign c,int side,int delta){
        var realm=c.war.nations[c.compact.decrees.effective(side)];realm.food=Math.max(0,realm.food+delta);
    }
    private static void loaves(Campaign c,int n){c.cargo[0]+=Math.min(n,Math.max(0,c.capacity()-c.load()));}
    private static void retire(Campaign c,int k,int place){
        c.stories.depart(c,k,true);
        c.tales.links[k].site=place;
    }
    private static void officer(Campaign c,int k){
        c.stories.appoint(k);
        c.career.influence+=2;
    }
    static void finish(Campaign c,int k,int act,int n,Stories.Progress p){
        Stories s=c.stories;Compact q=c.compact;
        boolean genuine=c.tales.links[k].outcome==Tales.PUBLIC||p.returned>0;
        int quality=genuine?2:1;
        // A negative settlement can send the person home. It never removes an exhibit
        // that was independently supplied by that realm's general.
        switch(k*100+act*10+n){
            case 11->faith(c,k,1);
            case 21->{q.care++;trustPeople(c,12,10);}
            case 22->{trustPeople(c,0,5);trustPeople(c,13,5);}
            case 31->{faith(c,k,2);q.kept++;}
            case 32->quality=1;
            case 33->{quality=0;c.gold+=2*S;faith(c,k,-4);q.profit++;}
            case 41->{s.relief=1;trustPeople(c,12,20);retire(c,k,12);}
            case 42->{officer(c,k);c.morale=bound(c.morale+5);}
            case 43->retire(c,k,12);

            case 111->faith(c,k,1);
            case 122->{faith(c,k,-1);trustPeople(c,19,-5);}
            case 131,134->{
                trustPeople(c,21,10);trustPeople(c,23,10);q.care++;
                if(n==4){p.returned=1;quality=2;}
            }
            case 132->{s.firstStrike=1;faith(c,k,-2);}
            case 141->{s.waterway=1;trustPeople(c,21,20);retire(c,k,21);}
            case 142->officer(c,k);
            case 143->retire(c,k,21);

            case 211->{c.morale=bound(c.morale-5);faith(c,k,1);}
            case 212->trustPeople(c,18,5);
            case 221->faith(c,k,1);
            case 222->{if(p.record(act)==null)trust(c,5,5);}
            case 223->{c.gold+=S/10;faith(c,k,-2);}
            case 231->trustPeople(c,9,10);
            case 232->{faith(c,k,1);quality=1;}
            case 241->{
                for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==q.decrees.effective(2)){
                    var v=c.sites.get(i);v.prosperity=bound(v.prosperity+10);
                }
                retire(c,k,18);
            }
            case 242->officer(c,k);
            case 243->retire(c,k,18);

            case 311->{faith(c,k,1);s.arsenal=1;}
            case 312->{faith(c,k,-1);s.arsenal=0;}
            case 321->{faith(c,k,1);trustPeople(c,15,5);suspect(q,3,5);}
            case 331,332,333->s.arsenal=3;
            case 341->{trustPeople(c,15,20);s.watch=1;}
            case 342->{s.arsenal=4;q.downgrade(3);c.xp+=12;}
            case 343->{s.watch=2;suspect(q,3,10);}

            case 411,412->{trustPeople(c,29,n==1?5:10);faith(c,k,1);}
            case 413->{loaves(c,2);trustPeople(c,29,-5);faith(c,k,-1);}
            case 423,424->suspect(q,4,n==3?5:10);
            case 431,432->{
                int last=n==1?27:29;
                for(int i=27;i<=29;i++)trustPeople(c,i,i==last?-10:10);
            }
            case 433->{for(int i=27;i<=29;i++)trustPeople(c,i,20);q.care++;}
            case 441->{relief(c,4,10);retire(c,k,24);}
            case 442->officer(c,k);
            case 443->{
                c.fronts.takeStore(c);
                loaves(c,18);relief(c,4,-10);
                for(int i=24;i<=29;i++)trustPeople(c,i,-20);
                retire(c,k,24);
            }

            case 511->faith(c,k,1);
            case 522->trustPeople(c,32,5);
            case 531->{faith(c,k,2);q.kept++;trustPeople(c,32,10);}
            case 532->faith(c,k,1);
            case 533->{quality=0;c.gold+=2*S;q.profit++;faith(c,k,-4);}
            case 541,543->officer(c,k);
            case 542,544->{trustPeople(c,32,20);retire(c,k,32);}

            case 611,621->faith(c,k,1);
            case 612->trustPeople(c,40,5);
            case 631->{relief(c,6,5);relief(c,7,5);q.reputation(q.decrees.effective(6),5);q.reputation(q.decrees.effective(7),5);}
            case 632->{q.reputation(q.decrees.effective(7),10);relief(c,6,-5);}
            case 633->{relief(c,6,10);relief(c,7,10);trustPeople(c,41,20);}
            case 641->{trustPeople(c,40,20);retire(c,k,40);}
            case 642->officer(c,k);
            case 643->{
                trustPeople(c,40,-20);q.broken++;
                c.war.points(q.decrees.effective(6),q.decrees.effective(7),10);
                retire(c,k,40);
            }

            case 711->faith(c,k,1);
            case 712->c.gold+=S/10;
            case 731->{faith(c,k,2);trustPeople(c,46,10);}
            case 732->trust(c,14,5);
            case 733->{quality=0;c.gold+=2*S;q.profit++;faith(c,k,-4);}
            case 741->{trustPeople(c,46,20);q.reputation(q.decrees.effective(7),10);}
            case 742->officer(c,k);
            case 743->{c.gold+=2*S;q.profit++;retire(c,k,46);}
        }
        if(k==2&&act==4&&n<3&&s.tasks.exposed(c))c.renown=Math.max(0,c.renown-5);
        if(act==3&&quality>0)q.trace(k,quality);
        if(c.tales.links[k].trust<2&&c.tales.with(k))s.depart(c,k,false);
    }
}

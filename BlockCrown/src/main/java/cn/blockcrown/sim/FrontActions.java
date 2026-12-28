package cn.blockcrown.sim;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Effects shared by the map, live battles and absent-player resolutions.
 * Only the campaign clock advances the deadlines. */
final class FrontActions {
    private FrontActions(){}
    static void release(Campaign c,int side,int percent){
        side=side(c,side);
        for(var p:c.parties)if(p.kind==Dominion.NOBLE&&p.faction==side&&p.count>0)
            p.count=Math.max(1,p.count-(p.count*percent+50)/100);
    }
    static void loyalty(Campaign c,int side){
        side=side(c,side);
        if(c.career.realm==side)c.career.loyalty=bound(c.career.loyalty-8);
        else trust(c,c.war.nations[side].ruler,-4);
    }
    static void closeWater(Campaign c,boolean close){
        if(close){c.fronts.restrict(c);return;}
        c.fronts.waterUntil=-1;
        waterEffects(c,0,false);
    }
    static void waterEffects(Campaign c,int duration,boolean measured){
        boolean closed=duration>0;
        c.war.product(c,side(c,7),-1,closed?70:100,duration);
        c.war.boost(c,side(c,7),WarCouncil.TAKE,closed?20:0,duration);
        c.war.output(c,38,closed?measured?90:80:100,duration);
    }
    static boolean reina(Campaign c){
        if(!c.fronts.active(A3)||c.war.nations[side(c,0)].ruler!=1)return false;
        release(c,0,15);food(c,0,20);
        c.fronts.end(c,A3,0,8);return true;
    }
    static int batch(Campaign c,int good){
        var s=c.sites.get(c.fronts.events[C2].site);
        // Value a batch at the local half-payroll price. Preserve the three
        // wheat to one bread conversion even when the two stalls disagree.
        int loaves=Math.max(1,Math.round((S/2f)/Math.max(1,s.buy(0))));
        return good==0?loaves:3*loaves;
    }
    private static void dayOfHunger(Campaign c,int action){
        FrontEvents f=c.fronts;
        Event e=f.events[C2];
        if(action==5){e.site=24;f.ninth(c);return;}
        if(action==4){
            var snow=c.war.nations[side(c,4)];
            snow.loyalty=bound(snow.loyalty+12);snow.morale=bound(snow.morale-10);
            f.end(c,C2,action,5);
            return;
        }
        if(action==3){
            e.order=3;f.evacuees=100;
            return;
        }
        if(action==9){
            f.civilians=true;
            if(f.evacuees>50){
                c.compact.care+=2;c.compact.reputation(side(c,5),5);
                c.war.draft(c,side(c,4),95,0);
                f.end(c,C2,3,3);
            }else automatic(c,C2);
            return;
        }
        e.until=e.day+14;e.order=1;
        if(action==6)return;
        int good=action>=7?1:0;
        int qty=batch(c,good);
        boolean sale=action==2||action==8;
        c.cargo[good]-=qty;
        food(c,4,5);f.batches++;
        if(sale){
            c.gold+=S;
            if(!f.priceTaken){
                c.compact.profit++;c.compact.reputation(side(c,4),-5);
                f.priceTaken=true;c.stories.warn(c,4);
            }
        }else c.gainRenown(3);
        int result=sale?2:1;
        if(f.batches>=2&&c.war.nations[side(c,4)].food>=30)f.end(c,C2,result,result);
        else c.note(FrontLines.line(c,C2,result));
    }
    private static void vote(Campaign c,int act){
        var f=c.fronts;
        if(act==4){f.civilians=true;return;}
        int yes=votes(c);
        if(act==1&&c.renown>=30)yes--;
        if(act==2)yes-=2;
        if(act==3)yes++;
        if(act>0)c.compact.news(c,side(c,5),30,FrontReport.TITLE[C3],FrontLines.line(C3,act==1&&c.renown>=30?1:act+1));
        f.blockade=yes>=3&&!f.signed(2)?6:0;
        f.end(c,C3,act,yes>=3?5:6);
    }
    private static int harvest(Campaign c){
        var hills=c.war.nations[side(c,0)];
        if(hills.discord>=45){release(c,0,30);food(c,0,30);return 6;}
        food(c,0,-20);hills.wear=bound(hills.wear+8);
        return 7;
    }
    static void silence(Campaign c){
        var n=c.war.nations[side(c,3)];
        if(!alarm(c)){
            c.war.fortify(c.fronts.events[B2].site,-10);
            n.discord=bound(n.discord+6);
        }
    }
    static void automatic(Campaign c,int n){
        FrontEvents f=c.fronts;
        if(!f.active(n)||f.mission==n)return;
        var w=c.war;
        var nation=w.nations;
        if(treatyNode(n)){f.deals[n/4].expire(c,n/4);return;}
        switch(n){
            case A1->{w.relate(side(c,0),side(c,2),-10);w.boost(c,side(c,2),WarCouncil.RAID,10,28);f.end(c,A1,0,5);}
            case A2->{
                if(!c.domain.hostile(side(c,0),side(c,2))){
                    f.finish(c,A2,0,0,"攻方没来。守军把油罐搬回库房，木垛一根也没少。");
                    return;
                }
                int defender=side(c,f.events[A2].side);
                boolean burn=nation[defender].discord<50;
                if(burn)w.burn(c,9,56);
                f.end(c,A2,0,burn?7:origin(c,defender)==0?9:8);
            }
            case A3->{if(!reina(c))f.end(c,A3,0,harvest(c));}
            case B1->{food(c,3,-20);f.end(c,B1,0,6);}
            case B2->{silence(c);f.end(c,B2,0,alarm(c)?4:7);}
            case B3->FrontCrossing.cancel(c,f.events[B3]);
            case C1->{w.relate(side(c,4),side(c,5),-10);f.end(c,C1,0,5);}
            case C2->{
                var snow=nation[side(c,4)];
                if(f.events[C2].order==3){
                    snow.wear=bound(snow.wear+2);
                    f.end(c,C2,3,4);
                }else if(f.batches>=2&&snow.food>=30)f.end(c,C2,1,1);
                else{
                    if(f.batches>0)c.compact.news(c,side(c,4),28,FrontReport.TITLE[C2],FrontLines.line(C2,7));
                    if(snow.food<20){
                        snow.discord=bound(snow.discord+15);snow.loyalty=bound(snow.loyalty+8);
                        f.end(c,C2,0,8);
                    }else{snow.wear=bound(snow.wear+8);f.end(c,C2,0,9);}
                }
            }
            case C3->vote(c,0);
            case D1->{
                if(c.domain.hostile(side(c,6),side(c,7))){
                    if(inService(c,14))w.lead(c,14,WarCouncil.RAID,40,7);
                    else w.proposal(c,side(c,7),WarCouncil.RAID,40,7);
                }
                f.end(c,D1,0,4);
            }
            case D2->f.end(c,D2,0,9);
            case D3->f.council(c,0);
        }
    }
    static void respond(Campaign c,int n,int act){
        var f=c.fronts;
        var w=c.war;
        var nations=w.nations;
        Event e=f.events[n];
        if(act==30){
            int custodian=FrontReport.receipt(c,n,e);
            if(custodian<0||!FrontLines.present(c,custodian))return;
            c.compact.testimony(c,n/4);
            c.note(FrontLines.rubbing(custodian));
            return;
        }
        if(act==31){c.compact.testimony(c,2);c.note(FrontLines.line(c,C1,4));return;}
        if(n==B3){FrontCrossing.request(c,e,act);return;}
        if(FrontBattle.type(n,act&15)>0){
            FrontBattle.begin(c,n,act&15,act>=16);
            return;
        }
        c.gold-=FrontReport.cost(c,n,act);
        int echo=act,x=FrontTreaties.a(c,n/4),y=FrontTreaties.b(c,n/4);
        switch(n){
            case A1->{
                if(act==1||act==4)c.compact.testimony(c,0);
                if(act==1){trust(c,1,8);nations[x].discord=bound(nations[x].discord+8);}
                if(act==2){c.compact.reputation(y,8);loyalty(c,0);}
                if(act==3){c.gold+=S/2;c.compact.profit++;food(c,0,-10);}
                if(act==4){c.gainRenown(5);w.relate(x,y,10);}
            }
            case A2->{
                int side=c.career.realm;
                w.cede(c,9,side);w.relate(x,y,5);
                trust(c,nations[side].ruler,-5);echo=6;
            }
            case A3->{
                if(act==1){food(c,0,10);c.career.merit=Math.max(0,c.career.merit-3);c.compact.care++;}
                if(act==2)c.career.merit+=5;
                if(act==3){
                    if(FrontReport.passes(c,n,0))nations[x].discord=bound(nations[x].discord-15);
                    else{harvest(c);echo=4;}
                }
                if(act==4){trust(c,0,5);trust(c,1,5);echo=5;}
            }
            case B1->{
                if(act==1||act==2){
                    trust(c,act==1?2:7,8);
                    var side=nations[act==1?x:y];
                    side.discord=bound(side.discord+8);
                }else if(act==3){c.gold+=S;c.compact.profit++;f.bribe=c.day()+56;}
                else{
                    for(int side:new int[]{x,y}){
                        var country=nations[side];
                        country.treasury=Math.max(0,country.treasury-2*S);country.wear=bound(country.wear+5);
                    }
                    c.compact.testimony(c,1);echo=5;
                }
            }
            case B2->{
                if(FrontReport.passes(c,n,3)){
                    nations[y].discord=bound(nations[y].discord-10);
                    w.product(c,y,5,90,56);echo=5;
                }else{silence(c);echo=6;}
            }
            case C1->{
                if(act==1){
                    f.witness=true;
                    e.order=1;e.site=31;e.until=Integer.MAX_VALUE;
                    c.note(FrontLines.line(C1,1));return;
                }
                if(act==2){c.gold+=S;c.compact.profit++;c.compact.reputation(y,5);}
                if(act==3){nations[y].discord=bound(nations[y].discord+12);f.publicStamp=true;}
                if(act>=3)c.compact.testimony(c,2);
            }
            case C2->{dayOfHunger(c,act);return;}
            case C3->{vote(c,act);return;}
            case D1->{
                if(act==1)w.relate(x,y,10);
                if(act==2){c.gainRenown(4);c.compact.testimony(c,3);}
                if(act==3){
                    c.compact.reputation(y,5);w.relate(x,y,-15);c.compact.broken++;
                    c.stories.warn(c,7);
                }
            }
            case D2->{
                if(FrontReport.passes(c,n,6)){
                    closeWater(c,false);
                    if(act==4){
                        nations[x].wear=bound(nations[x].wear-5);nations[y].wear=bound(nations[y].wear-5);
                        w.relate(x,y,8);
                    }
                    echo=act==3?6:7;
                }else echo=8;
            }
            case D3->{
                if(act==8){f.council(c,act);return;}
                if(act==2||act==3){
                    f.duel=act==2?1:-1;f.contest=2;c.note(FrontLines.line(n,act-1));
                }else{
                    boolean another=f.gifts!=0;
                    f.gifts+=(act%2==0?1:-1)*(act>=6?2:1);
                    c.note(another?"另一位老人也收下了，翻过来看了看底：“就这一件？也罢，我再斟酌。”":FrontLines.line(n,4));
                }
                if(Math.abs(f.gifts)==2&&(f.contest==-1||f.contest==2))f.council(c,act);
                return;
            }
            default->throw new IllegalStateException("Invalid front "+n);
        }
        f.end(c,n,act,echo);
    }
}

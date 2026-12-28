package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Political decisions change the live court, army and territory seen on both maps.
 * A protagonist promotion that references an act calls the same completion method. */
final class CourtActs {
    private CourtActs(){}
    private static void standing(Campaign c,int side,int d){
        c.compact.reputation(side,d);
    }
    private static void power(Campaign c,int side,int d){
        var n=c.war.nations[c.compact.decrees.effective(side)];n.authority=bound(n.authority+d);
    }
    private static void split(Campaign c,int side,int d){
        var n=c.war.nations[c.compact.decrees.effective(side)];n.discord=bound(n.discord+d);
    }
    private static void suspect(Campaign c,int side,int d){
        var q=c.compact;q.suspicion[side]=bound(q.suspicion[side]+d);
    }
    private static void food(Campaign c,int side,int d){
        var n=c.war.nations[c.compact.decrees.effective(side)];n.food=Math.max(0,n.food+d);
    }
    private static void people(Campaign c,int site,int d){c.compact.localAid(c,site,d);}
    private static void retire(Campaign c,int id){c.compact.absentUntil(c,id,Compact.RETIRED,-1);}
    private static void hire(Campaign c,int lord,int number){
        Party p=lord(c,lord);
        if(p==null||p.count<=0)return;
        int n=Math.min(Math.max(0,number),Math.max(0,32-p.count));
        p.count+=n;
    }
    private static void change(Campaign c,int side){
        if(c.compact.decrees.effective(side)!=side)return;
        c.compact.ruler(c,side,GENERAL[side]);
        c.compact.decrees.support|=1<<side;
    }
    private static void follow(Campaign c,int hero){
        Party p=lord(c,hero);
        if(p==null||p.faction<0||p.faction>CROWN)return;
        int former=p.faction;
        if(former==c.career.realm)trust(c,hero,10);
        if(c.career.realm!=CROWN){
            c.compact.decrees.pledged|=1<<hero;return;
        }
        if(former==CROWN)return;
        for(Site s:c.sites)if(s.lord==hero&&s.faction==former)s.lord=hero^1;
        if(c.war.nations[former].ruler==hero)c.compact.ruler(c,former,hero^1);
        p.faction=CROWN;p.camp=-1;p.destination=-1;p.path.clear();p.intent=Strategy.REST;
        p.rethink=0;p.readyAt=c.time;
        var b=c.audience.bonds[hero];b.post=-1;b.until=-1;
        c.compact.release(hero);
    }
    static void acceptRetainers(Campaign c){
        int pledged=c.compact.decrees.pledged;c.compact.decrees.pledged=0;
        for(int i=0;i<16;i++)if((pledged&(1<<i))!=0)follow(c,i);
    }
    private static void settled(Stories.Progress p,int act,boolean alternate){
        p.remember(act,p.variant(act)|StoryVariants.SETTLED|StoryVariants.flag(alternate,StoryVariants.THIRD));
    }
    static void finish(Campaign c,int id,int act,int n,Stories.Progress p){
        int side=id/2;
        Compact q=c.compact;
        int holder=q.decrees.effective(side);
        boolean inherited=holder==CROWN;
        var state=c.war.nations[holder];
        int code=100*id+10*act+n;
        int context=p.variant(act);
        boolean first=(context&StoryVariants.FIRST)!=0,second=(context&StoryVariants.SECOND)!=0;
        ChapterResults battle=p.record(act);
        if(battle!=null&&battle.report!=null&&battle.code%10==n){
            // The fight itself has already charged the garrison and diplomatic
            // costs. Only the delivery and political result belong to this turn.
            switch(battle.code){
                case ChapterBattle.GRAIN->{
                    Site village=c.sites.get(2);
                    village.stock[0]+=Math.min(3,village.space(0));
                    if(village.faction==q.decrees.effective(2))food(c,2,10);
                }
                case ChapterBattle.IRON->hire(c,first?7:6,2);
                case ChapterBattle.SEAL->{power(c,6,10);split(c,6,20);}
            }
            return;
        }
        if(c.domain.lands(c,holder)==0){
            // In exile, personal evidence and obligations still stand. No occupied town
            // is silently reassigned by a conversation with its dispossessed owner.
            if(code==132||code==732||code==1532||code==733||code==722&&!first)settled(p,act,false);
            if(code==233||code==1133){
                // A port can fall between signing and arrival. The personal
                // pledge still binds, even if the former realm owns no land.
                follow(c,id);
                if(c.career.realm!=CROWN)settled(p,act,code==233);
            }
            q.decrees.exiles|=1<<side;
            trust(c,id,10);c.xp+=3;
            if(act==2&&id==GENERAL[side]&&evidence(code))q.trace(side,1);
            return;
        }
        if(act==2&&id==GENERAL[side]&&evidence(code))q.trace(side,1);
        // The completed courier journey itself is a kept engagement.
        if(p.routeCount>0&&p.losses==0&&!(first&&(code==721||code==722||code==322)))trust(c,id,5);
        if(inherited&&act==3){
            switch(code){
                case 131,731->{split(c,side,-10);return;}
                case 231->{split(c,side,-10);power(c,side,-5);return;}
                case 1531->{split(c,side,-10);people(c,43,10);return;}
            }
        }
        switch(code){
            case 11->trust(c,0,5);
            case 12->{trust(c,0,5);c.career.influence++;}
            case 13->suspect(c,0,5);
            case 21->{state.wear=bound(state.wear+5);c.war.relate(0,2,-10);}
            case 22->{state.wear=bound(state.wear+5);c.war.relate(0,2,5);}
            case 23->{standing(c,1,5);trust(c,0,10);}
            case 31->{if(!first)power(c,0,-5);split(c,0,-20);}
            case 32->{q.suppress(0);if(first)c.gold+=2*S;else q.decrees.landPromise|=1;trust(c,1,-10);}
            case 33->{change(c,0);trust(c,1,10);}
            case 111->{trust(c,1,10);people(c,12,5);}
            case 112->trust(c,1,5);
            case 113->{suspect(c,0,5);trust(c,1,10);}
            case 121->{hire(c,0,3);trust(c,1,-10);people(c,12,-10);people(c,13,-10);}
            case 122->{if(!first)suspect(c,0,10);trust(c,1,10);}
            case 123->{hire(c,0,4);trust(c,1,10);}
            case 131->{
                if(first)q.ruler(c,0,0);
                else{if(second)q.release(1);trust(c,1,10);}
                split(c,0,-10);
            }
            case 132->{if(first)power(c,0,10);else change(c,0);c.fronts.petition(c,0);}
            case 133->{if(second)q.release(1);q.decrees.autonomy(c,12);q.decrees.autonomy(c,13);}

            case 211->trust(c,2,10);
            case 212->{trust(c,2,10);state.morale=bound(state.morale+10);}
            case 213->{trust(c,2,10);c.gold+=S/10;}
            case 221->{
                if((context&StoryVariants.THIRD)!=0)c.war.relate(q.decrees.effective(1),q.decrees.effective(3),-15);
                else{food(c,3,-10);trust(c,2,-10);people(c,21,-10);people(c,23,-10);c.stories.warn(c,1);}
            }
            case 222->{trust(c,2,5);people(c,21,5);people(c,23,5);}
            case 223->{if((context&StoryVariants.FOURTH)==0)suspect(c,1,20);trust(c,2,10);}
            case 231->{
                if(!first&&c.war.losses(c,1)>c.war.wins(c,1)){
                    change(c,1);
                    if(state.ruler==2)settled(p,act,false);
                }
                split(c,1,-10);
            }
            case 232->{if(first)q.ruler(c,1,3);else{trust(c,2,10);state.morale=bound(state.morale+5);}}
            case 233->{
                follow(c,2);suspect(c,1,20);
                if(c.career.realm!=CROWN)settled(p,act,true);
            }
            case 311,312->{trust(c,3,5);if(n==2)standing(c,1,5);}
            case 313->{c.gold+=S/5;trust(c,3,-10);}
            case 321->{if(first)trust(c,3,5);else{people(c,4,-10);trust(c,3,10);trust(c,2,-10);}}
            case 322->{if(first)q.trace(1,1);else{suspect(c,1,5);people(c,4,10);}}
            case 323->trust(c,3,5);
            case 331->{
                split(c,1,-20);if(!second)power(c,1,-5);
                if(!first&&c.war.losses(c,1)>c.war.wins(c,1))change(c,1);
            }
            case 332->{q.suppress(1);people(c,4,10);if(!first)trust(c,3,10);}
            case 333->{q.suppress(1);if(!second)q.decrees.pass[1]=Integer.MAX_VALUE;q.broken++;c.gold+=S;}

            case 411->suspect(c,2,5);
            case 412->trust(c,4,5);
            case 413->trust(c,4,10);
            case 421,422,423->{
                food(c,2,10);
                if(n==2)standing(c,1,5);
                if(n==3)standing(c,0,-10);
            }
            case 431->{power(c,2,-5);split(c,2,-20);people(c,16,10);}
            case 432->{trust(c,4,10);q.suppress(2);}
            case 433->{q.suppress(2);state.morale=bound(state.morale+10);c.war.relate(0,2,-10);}
            case 511->trust(c,5,p.losses>0?5:10);
            case 521->{trust(c,5,10);if(!first)c.xp+=6;}
            case 522->trust(c,4,10);
            case 523->trust(c,5,10);
            case 531->{people(c,16,-10);people(c,18,-10);q.decrees.engines++;c.stories.warn(c,2);}
            case 532->people(c,16,5);
            case 533->trust(c,5,10);

            case 611->trust(c,6,5);
            case 612->suspect(c,3,5);
            case 613->{people(c,15,10);trust(c,6,-5);}
            case 621->{standing(c,1,-10);hire(c,first?7:6,2);}
            case 622->{trust(c,6,10);hire(c,first?7:6,2);}
            case 623->people(c,3,10);
            case 631->{if(!first)power(c,3,-5);split(c,3,-20);people(c,15,15);}
            case 632->{if(!first)power(c,3,5);q.suppress(3);}
            case 633->{if(first){split(c,3,-20);q.trace(3,1);}else change(c,3);}
            case 711->{suspect(c,3,5);trust(c,7,10);}
            case 712->trust(c,7,5);
            case 713->{trust(c,6,5);trust(c,7,-10);}
            case 721->{
                if(first){split(c,3,-5);trust(c,7,-5);}
                else{trust(c,6,10);trust(c,7,-10);}
            }
            case 722->{
                if(first){split(c,3,5);trust(c,7,5);}
                else if(state.authority<50){if(second)q.release(7);change(c,3);}
                else standing(c,3,-20);
                if(!first)settled(p,act,!inherited&&state.ruler==7);
            }
            case 723->{split(c,3,-10);trust(c,7,10);}
            case 731->{
                if(first)q.ruler(c,3,6);
                else if(second)q.release(7);
                split(c,3,-20);
            }
            case 732->{if(first){power(c,3,10);people(c,15,10);}else change(c,3);}
            case 733->{
                if(first)q.ruler(c,3,6);
                Party a=lord(c,7);
                int free=Math.max(0,Math.min(3,c.limit()-c.company.occupied(c)));
                int number=second?c.war.drawExile(7,free):Math.min(a==null?0:a.count,free);
                if(number>0){
                    if(!second)a.count-=number;
                    c.roster.recruit(c,1,number,c.here,"格兰旧部");
                }
                else settled(p,act,false);
                retire(c,7);
            }

            case 811->{q.care++;food(c,4,-5);trust(c,8,5);}
            case 812->{q.care++;people(c,24,10);}
            case 813->{people(c,24,-10);trust(c,8,5);}
            case 821->{c.career.merit+=2;c.gold+=S/10;people(c,29,-20);}
            case 822->{people(c,29,10);trust(c,8,5);}
            case 823->{people(c,29,20);power(c,4,-5);}
            case 831->{
                if(first||second)split(c,4,-20);else c.fronts.ninth(c);
                for(int i=24;i<=29;i++)people(c,i,10);
            }
            case 832->{
                if(first||second){people(c,29,20);power(c,4,-5);}
                else{q.suppress(4);c.gold+=2*S;if(!inherited)q.decrees.landPromise|=1<<4;}
            }
            case 833->{c.fronts.ninth(c);power(c,4,-20);standing(c,4,-20);}
            case 911->trust(c,9,10);
            case 912->trust(c,9,5);
            case 913->{trust(c,9,-20);c.gold+=S/10;}
            case 921->{if(!first){trust(c,8,-5);trust(c,9,10);}}
            case 922->trust(c,8,5);
            case 923->{c.gold+=S;people(c,27,-10);q.profit++;}
            case 931->c.war.proposal(c,holder,WarCouncil.HOLD,-1,28);
            case 932->retire(c,9);
            case 933->power(c,4,5);

            case 1011->{trust(c,10,10);people(c,30,-5);}
            case 1012->{suspect(c,5,5);trust(c,10,5);}
            case 1013->people(c,33,10);
            case 1021->{food(c,4,10);standing(c,4,10);}
            case 1022->food(c,5,10);
            case 1023->{c.gold+=S/2;q.profit++;}
            case 1031->{people(c,30,15);people(c,31,15);if(!first)power(c,5,-5);}
            case 1032->{power(c,5,10);split(c,5,-20);if(first)q.ruler(c,5,10);else trust(c,10,20);}
            case 1033->{retire(c,10);if(!inherited)c.war.nations[5].ruler=-1;if(!first)people(c,33,-10);}
            case 1111->{c.gold+=S/10;food(c,5,-5);trust(c,11,-5);}
            case 1112->{trust(c,11,5);food(c,5,-5);}
            case 1113->{food(c,5,5);trust(c,11,10);}
            case 1121->{q.kept++;trust(c,11,10);}
            case 1122->{suspect(c,5,5);trust(c,11,-5);}
            case 1123->{q.profit++;c.gold+=S/2;trust(c,11,-20);}
            case 1131->{retire(c,11);split(c,5,-10);}
            case 1132->power(c,5,10);
            case 1133->{
                follow(c,11);suspect(c,5,20);
                if(c.career.realm!=CROWN)settled(p,act,false);
            }

            case 1211->{c.career.merit+=2;trust(c,12,5);}
            case 1212->{q.care++;people(c,38,10);}
            case 1213->{c.morale=bound(c.morale-5);trust(c,12,10);}
            case 1221->trust(c,12,10);
            case 1222->{people(c,41,10);trust(c,12,-5);}
            case 1223->trust(c,12,10);
            case 1231->{power(c,6,first?5:20);split(c,6,-10);}
            case 1232->{power(c,6,10);people(c,41,10);}
            case 1233->{power(c,6,-10);trust(c,12,20);}
            case 1234->{power(c,6,10);split(c,6,20);}
            case 1311->{food(c,6,10);trust(c,12,10);trust(c,13,-5);}
            case 1312->{power(c,6,5);trust(c,13,10);suspect(c,6,5);people(c,38,10);}
            case 1313->{trust(c,12,5);trust(c,13,5);}
            case 1321->{power(c,6,10);people(c,41,10);}
            case 1322->trust(c,12,10);
            case 1323->{people(c,41,20);q.care++;}
            case 1331->{if(first){power(c,6,-5);c.war.relate(holder,q.decrees.effective(7),10);}else{people(c,41,-10);food(c,6,-5);food(c,7,10);}}
            case 1332->{c.war.relate(holder,q.decrees.effective(7),10);state.wear=bound(state.wear+10);}
            case 1333->{people(c,41,-10);c.war.points(holder,q.decrees.effective(7),5);c.stories.warn(c,6);}

            case 1411->{q.kept++;trust(c,14,20);}
            case 1412->{q.kept++;trust(c,14,10);}
            case 1413->trust(c,14,-5);
            case 1421->state.morale=bound(state.morale+10);
            case 1422->{people(c,45,10);people(c,47,10);}
            case 1423->{q.care++;people(c,46,10);}
            case 1431->{if(!first)split(c,7,10);people(c,46,20);}
            case 1432->{people(c,46,10);trust(c,14,10);}
            case 1433->{q.suppress(7);power(c,7,10);c.stories.warn(c,7);}
            case 1511->trust(c,15,10);
            case 1512->{people(c,43,10);trust(c,15,10);}
            case 1513->{people(c,43,-20);trust(c,15,-20);}
            case 1521->{trust(c,15,10);split(c,7,-10);}
            case 1522,1523->trust(c,15,5);
            case 1531->{if(second){split(c,7,-10);people(c,43,10);}else{split(c,7,-20);power(c,7,-5);}}
            case 1532->{if(first)power(c,7,10);else change(c,7);}
            case 1533->q.decrees.autonomy(c,43);
        }
    }
    static boolean evidence(int code){
        return switch(code){case 122,223,523,723,921,922,1121,1222,1522,1523->true;default->false;};
    }
}

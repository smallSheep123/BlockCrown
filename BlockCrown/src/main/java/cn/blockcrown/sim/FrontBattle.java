package cn.blockcrown.sim;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.FrontEvents.*;

/** A live mission and its command resolution share a single settlement.
 * Negative outcomes denote a retreat or an injury, never an expired offer. */
final class FrontBattle {
    private FrontBattle(){}
    static int type(int n,int act){
        return switch(n){
            case A2->act==1?RESCUE:act==2?TIMBER:0;
            case B2->act==1?BELL:0;
            case B3->act==1?LION:act==2?FORD:act==3?PINCER:0;
            case D2->act==1?WATER:act==2?GATEHOUSE:0;
            case D3->act==1?HUNT:0;
            default->0;
        };
    }
    static double ratio(Campaign c,int n,int act){
        int cap=switch(c.career.rank){case 0,1,2->0;case 3->12;case 4->40;default->Integer.MAX_VALUE;};
        int party=1+Math.min(cap,c.count())+(c.tales.companion>=0?1:0);
        double morale=c.morale/60.;
        return switch(type(n,act)){
            case TIMBER->party*morale/Math.max(6,Math.min(30,Math.round(party*1.1)));
            case GATEHOUSE->party*morale/Math.max(8,Math.min(16,Math.round(party*1.2)));
            case LION,FORD,PINCER->FrontCrossing.estimate(c,act);
            default->morale;
        };
    }
    static void begin(Campaign c,int n,int act,boolean command){
        var f=c.fronts;
        Event e=f.events[n];
        if(!command){
            if(!c.mission.begin(c,type(n,act),n*32+act,FrontReport.venue(c,n,e)))return;
            e.order=act;f.mission=n;
        }
        if(n==A2&&act==2&&c.career.realm==side(c,2)){trust(c,4,-5);trust(c,5,5);}
        if(n==B2&&c.career.realm==side(c,1))FrontActions.loyalty(c,1);
        if(n==D2&&act==2&&c.career.realm!=side(c,7))trust(c,c.war.nations[side(c,6)].ruler,-15);
        if(!command)return;
        double r=ratio(c,n,act);
        int outcome=r>=1?2:r>=.8?1:0;
        resolve(c,n,act,outcome,outcome==1?1:0,false);
    }
    static void resolve(Campaign c,int n,int act,int outcome,int progress,boolean exposed){
        FrontEvents f=c.fronts;
        int site=f.events[n].site;
        boolean success=outcome==2,partial=outcome==1;
        switch(n){
            case A2->{
                if(act==1){
                    c.war.burn(c,9,56);
                    if(success){c.compact.care++;c.gainRenown(4);c.war.alert(c,9,7,50);}
                    else if(outcome>=0&&(partial||progress>0))c.gainRenown(1);
                    if(!success&&(partial||progress>0))f.finish(c,n,act,2,"救出来几个。驿长数了一遍人，又回头去看那间塌了的屋子。");
                    else f.end(c,n,act,success?1:2);
                }else{
                    if(!success)c.war.burn(c,9,partial?28:56);
                    c.career.merit+=success?10:partial?5:0;
                    f.end(c,n,act,success?3:partial?4:5);
                }
            }
            case B2->{
                if(success||partial){
                    if(success)c.compact.care++;
                    c.war.alert(c,site,7,success?50:25);
                }else FrontActions.silence(c);
                f.end(c,n,act,success?1:partial?2:3);
            }
            // Pre-contact saves contain no allocated armies. Finish their
            // existing ticket without debiting a remote army or garrison.
            case B3->lion(c,act,act==2?c.war.ratio(c,side(c,3),site)>=1:success,outcome,false);
            case D2->{
                if(act==1){
                    if(exposed){
                        if(c.renown<20&&c.audience.bonds[12].trust<8){
                            FrontActions.loyalty(c,6);
                            if(c.career.realm==side(c,6))c.career.merit=Math.max(0,c.career.merit-3);
                        }
                        if(!success)c.compact.news(c,side(c,6),40,FrontReport.TITLE[n],FrontLines.line(n,2));
                    }
                    if(success){c.compact.care++;c.compact.reputation(side(c,7),5);}
                    if(success&&exposed)f.finish(c,n,act,1,"巡逻兵的灯照到了你脸上。你没停，剩下的水还是送进了帐篷。");
                    else f.end(c,n,act,success?1:3);
                }else{
                    if(success)FrontActions.closeWater(c,false);
                    f.end(c,n,act,success?4:5);
                }
            }
            case D3->{
                f.contest=success?1:-1;
                if(!success){
                    if(outcome>=0&&(partial||progress==1))c.gainRenown(1);
                    c.note(FrontLines.line(n,3));
                }
            }
        }
    }
    /** Narrative effects only. Either an ordinary encounter or FrontCrossing
     * has already paid the full cost, including any rescued troops. */
    static void lion(Campaign c,int act,boolean won,int outcome){
        lion(c,act,won,outcome,true);
    }
    private static void lion(Campaign c,int act,boolean won,int outcome,boolean fought){
        FrontEvents f=c.fronts;
        Event e=f.events[B3];
        FrontCrossing.stopWaiting(c,e);
        int hammer=side(c,3),river=side(c,1);
        var n=c.war.nations[hammer];
        boolean saved=act==4||act==2&&outcome==2;
        int echo=won?7:8;
        if(won){
            n.discord=bound(n.discord+15);
            c.compact.prestige[7]=bound(c.compact.prestige[7]+15);
            if(act==3&&outcome==SUCCESS){c.war.points(hammer,river,10);echo=5;}
            if(act==2&&outcome>=0)c.career.merit+=5;
        }else{
            n.wear=bound(n.wear+10);
            if(act==2&&saved)trust(c,7,15);
            if(fought&&!saved&&(Terrain.mix(c.seed+e.day)&1)==0)c.compact.detain(c,7,river,28);
        }
        if(act==1&&outcome!=-2){
            c.career.merit+=outcome==-1?3:8;
            echo=outcome==-1?2:1;
        }
        if(act==2)echo=saved?3:4;
        if(act==4)echo=6;
        boolean caught=!won&&c.compact.absent(c,7)&&c.compact.detained(7)==Compact.PRISON&&c.compact.holder(7)==river;
        String report=FrontLines.line(c,B3,echo);
        if(echo==8&&!caught)report="格兰没能过河，带着剩下的人退了回来。披风丢在水里，谁也没提。";
        if((echo==1||echo==2)&&caught)report+="格兰没能上来，有人看见他被对面押走了。";
        if(echo==4&&won)report="渡口丢过一阵，旗也倒在水里。格兰从对岸杀回来，又夺了回去。";
        if(echo==6&&won)report="格兰带人上了岸，经过时看了你一眼：“你不让，我也过得来。”";
        f.finish(c,B3,act,echo,report);
    }
}

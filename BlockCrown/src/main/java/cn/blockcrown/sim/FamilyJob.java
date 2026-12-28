package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Household.*;

/** A family errand has a real itinerary. Visiting a place on the map in survey mode never counts. */
final class FamilyJob {
    static final int FIRST=1,SECOND=2,REPAIR=3,PARENTAL=4,WISH=5;
    private static final String[][] TITLES={
        {"核对抚恤","修客船","雾峡回信","交换战报","矿营粮棚","借据","量水尺","散户名录"},
        {"传令人的证词","试航","林边见面","两名逃兵","欠粮名册","账房选址","两地水位","护送三户人"},
        {"漏发的抚恤","修船补漏","整理墓园","教新兵用盾","核对粮单","重算旧账","疏通水闸","安顿散户"},
        {"送达抚恤","老水手","修整墓地","军营一日","白炬关守夜","清点军粮","替人守井","再胜一仗"}
    };
    int kind,started,until,cursor,hours,target=-1,blocked,amount,good=-1;
    int[] stops;
    // Store the response that belongs to this task, even if another plot is
    // resolved before the report. Only the script key persists, not a preview.
    String response="";
    boolean achieved,expired,paid;
    String title(int i){return kind==WISH?ASPIRATION[i]:TITLES[kind-1][i];}
    private static int[] route(int... stops){return stops;}
    private static boolean plaque(Campaign c){return c.stories.stage(9)>=1&&!c.stories.failed(9,1);}
    static FamilyJob begin(Campaign c,int i,int kind){
        var j=new FamilyJob();j.kind=kind;j.started=c.day();
        if(kind==FIRST||kind==SECOND)j.response=FamilyWords.variant(c,i,kind==FIRST?"oneend":"twoend");
        int home=c.household.base(c,i);
        j.stops=switch(kind){
            case FIRST->switch(i){
                case 0->plaque(c)?route(13):route(12,13);
                case 1->{j.cargo(2,6);yield route(4);}
                case 2->route(8,16);
                case 3->{j.until=c.day()+14;yield route();}
                case 4->{j.cargo(0,6);yield route(29);}
                case 5->route(33,32);
                case 6->{j.cargo(2,4);yield route(41);}
                default->route(46,47);
            };
            case SECOND->switch(i){
                case 0->route(11);
                case 1->route(4,20,23);
                case 2->route(9);
                case 3->route(3,15);
                case 4->route(27,28);
                case 5->route(31);
                case 6->route(40,44);
                default->route(47,42);
            };
            case REPAIR->route(new int[]{11,23,9,15,28,31,44,42}[i]);
            case PARENTAL->switch(i){
                case 0->route(10,13);
                case 1->route(23,4);
                case 2->route(9);
                case 3->route(22);
                case 4->route(24);
                case 5->route(34);
                case 6->{j.cargo(0,3);yield route(38);}
                default->{j.until=c.day()+28;yield route();}
            };
            case WISH->route(site(home)?home:HOME[i]);
            default->throw new IllegalArgumentException("Invalid family errand");
        };
        j.destination(c,i);return j;
    }
    private void cargo(int type,int qty){good=type;amount=qty;}
    private void destination(Campaign c,int i){
        hours=blocked=0;
        if(cursor>=stops.length){target=-1;return;}
        target=stops[cursor];
        if(i==2&&target==9&&!safe(c,9))target=16;
        if(!accessible(c,target))blocked=c.day();
    }
    boolean finish(){return achieved||expired;}
    int duration(int i){
        if(kind==WISH)return 48;
        if(kind==REPAIR)return 12;
        if(kind==SECOND)return i==0?8:i==2?12:i==5?48:0;
        if(kind==PARENTAL)return i==4?8:i==2||i==3||i==6?24:0;
        return 0;
    }
    boolean test(){return stops.length==0;}
    boolean shortcut(int i){return i==5&&kind==SECOND;}
    boolean needsGoods(){return amount>0&&!paid;}
    private String load(){return needsGoods()?amount+" 份"+GOODS[good]:"";}
    String locked(Campaign c,int i){
        if(finish())return "";
        if(test())return "须打赢一场战斗";
        if(kind==WISH&&FamilyWishes.paused(c,i))return FamilyWishes.obstacle(c,i);
        if(kind==FIRST&&i==2&&noParent(c,i))return "等伊蕾娜有了下落";
        if(!accessible(c,target))return "道路受阻，等待或议和"+(blocked>0?"，第 "+(blocked+7)+" 日另寻去处":"");
        if(c.here!=target)return "先去"+Folio.site(c,target);
        if(needsGoods()&&c.cargo[good]<amount)return "还缺"+GOODS[good]+" ×"+(amount-c.cargo[good]);
        return "";
    }
    int destination(Campaign c,int i,boolean reporting){
        return reporting||finish()?c.household.place(c,i):target;
    }
    String preview(Campaign c,int i){
        if(test())return describe(c,i);
        var itinerary=new StringBuilder();
        for(int n=0;n<stops.length;n++){
            if(n!=0)itinerary.append(" → ");
            itinerary.append(Folio.site(c,n==cursor?target:stops[n]));
        }
        if(needsGoods())itinerary.append("，交付 ").append(load());
        int stay=duration(i);
        if(stay>0)itinerary.append(kind==PARENTAL&&i==4?"，夜间值守 ":"，停留 ").append(stay).append(" 小时");
        if(kind==SECOND&&i==7)itinerary.append("，可通行四天");
        if(!accessible(c,target))itinerary.append("，现在道路受阻");
        return itinerary.toString();
    }
    int waitLength(Campaign c,int i){
        int need=Math.min(24,Math.max(1,duration(i)-hours));
        if(kind!=PARENTAL||i!=4)return need;
        int elapsed=0;
        do{
            int hour=(c.hour()+elapsed)%24;
            if(hour>=21||hour<5)need--;
            elapsed++;
        }while(need>0&&elapsed<24);
        return elapsed;
    }
    String describe(Campaign c,int i){
        if(expired)return "已过期，回去交代。";
        if(achieved)return "已办妥，找"+name(i)+"复命";
        if(test())return "第 "+until+" 日前赢一场"+(kind==FIRST?"野战":"战斗");
        int need=duration(i);
        String current=Folio.site(c,target);
        if(stops[cursor]!=target)current+="（原定"+Folio.site(c,stops[cursor])+"）";
        return "第 "+(cursor+1)+" 站是"+current+"（共 "+stops.length+" 站）"+(needsGoods()?"，交付 "+load():"")+
            (need==0?"，到场办理":"，"+(i==4&&kind==PARENTAL?"夜间值守 ":"停留 ")+hours+" 小时，需满 "+need+" 小时");
    }
    boolean act(Campaign c,int i){
        if(finish()||test()||!locked(c,i).isEmpty())return false;
        if(needsGoods()){c.cargo[good]-=amount;paid=true;}
        if(duration(i)==0)advance(c,i);
        else c.message=RanksTalk.plus(title(i),describe(c,i));
        return true;
    }
    void advance(Campaign c,int i){
        cursor++;
        if(cursor==stops.length)achieved=true;
        destination(c,i);c.household.version++;c.message=RanksTalk.plus(title(i),describe(c,i));
    }
    void hour(Campaign c,int i){
        if(kind==WISH&&FamilyWishes.paused(c,i))return;
        if(finish()||test()||needsGoods()||c.here!=target||c.domain.siege>=0||!accessible(c,target)||c.naval.sailing())return;
        int duration=duration(i);if(duration==0)return;
        int last=(c.hour()+23)%24;
        if(kind==PARENTAL&&i==4&&last>=5&&last<21)return;
        if(++hours>=duration)advance(c,i);
    }
    void day(Campaign c,int i){
        if(finish())return;
        if(test()){
            if(c.day()>=until){expired=true;c.household.version++;}
            return;
        }
        if(kind==WISH&&FamilyWishes.paused(c,i)||kind==FIRST&&i==2&&noParent(c,i)){blocked=0;return;}
        if(accessible(c,target)){blocked=0;return;}
        if(i==2&&target==9&&!safe(c,9)){target=16;blocked=0;c.household.version++;return;}
        if(blocked==0)blocked=c.day();
        if(c.day()-blocked<7)return;
        int near=refuge(c,i,target,true);
        if(near<0)near=c.household.base(c,i);
        if(accessible(c,near)){target=near;blocked=0;c.household.version++;}
    }
    void victory(Campaign c,Party foe){
        if(finish()||!test()||c.day()>=until)return;
        if(kind==FIRST&&(foe.kind==Dominion.GATE||c.defence()>=0))return;
        achieved=true;c.household.version++;
    }
    boolean valid(Campaign c,int i){
        if(response==null||switch(kind){
            case FIRST->!response.equals("oneend")&&!(i==0&&response.equals("x3"));
            case SECOND->!response.equals("twoend")&&!(i==0&&response.equals("x5")||i==6&&response.equals("x9"));
            default->!response.isEmpty();
        })return false;
        if(kind<FIRST||kind>WISH||stops==null||stops.length>3||cursor<0||cursor>stops.length||
            started<1||started>c.day()||good< -1||good>=GOODS.length||amount<0||amount>6||
            (amount>0)!=(good>=0)||hours<0||hours>48||expired&&achieved||blocked<0||blocked>c.day())return false;
        for(int s:stops)if(!site(s))return false;
        if(test())return (i==3&&kind==FIRST||i==7&&kind==PARENTAL)&&target==-1&&until>started;
        return expired?false:achieved?target==-1&&cursor==stops.length:site(target)&&cursor<stops.length;
    }
}

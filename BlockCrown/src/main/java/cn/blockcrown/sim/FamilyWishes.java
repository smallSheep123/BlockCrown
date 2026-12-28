package cn.blockcrown.sim;

import static cn.blockcrown.sim.Household.*;

/** A wish is the person's own project. Its timetable, local effect and report
 * survive a change of relationship. Reading a page never settles it. */
final class FamilyWishes {
    private FamilyWishes(){}
    static final int PENDING=1, DONE=2, STOPPED=3;
    static final String NEWS="旁人捎来的话";
    private static final int[][] SITES={{1},{4,23},{16},{},{29,27,28},{31,33,32},{40,44},{46,47}};

    static boolean helping(Bond a){return a.job!=null&&a.job.kind==FamilyJob.WISH;}
    static boolean quiet(Household h,int i){
        return h.people[i].closed()||h.married(i)&&h.separated>0;
    }
    static boolean ships(Household h,int i){
        return i==1&&h.people[i].limits==1&&!h.people[i].boatsBack&&
            (!h.married(i)||h.separated>0);
    }
    // A hostile border bars a visit. It need not stop residents working on
    // their own side of it. Fire and an actual investment stop the project.
    private static int unsafe(Campaign c,int i){
        for(int site:SITES[i])if(!safe(c,site))return site;
        return -1;
    }
    static boolean paused(Campaign c,int i){
        var h=c.household;
        return h.married(i)&&h.held>=0||ships(h,i)||FamilyLife.truceNeeded(c,i)||unsafe(c,i)>=0;
    }
    static String obstacle(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        if(h.married(i)&&h.held>=0)return "等"+name(i)+"获释，再接着办";
        if(ships(h,i))return "客船还在军中，这件事先停着";
        boolean begun=helping(a)||a.wish==PENDING;
        int at=unsafe(c,i);
        if(at>=0)return c.sites.get(at).name+(begun?"眼下无法进入，这件事先停着":"眼下无法进入，等能进去再谈");
        if(FamilyLife.truceNeeded(c,i))return begun?"两国交战，停战后接着办。":"等两国停战再谈。";
        return "";
    }
    static boolean shown(Campaign c,int i){
        var a=c.household.people[i];
        return a.wish>0||helping(a)||FamilyLife.available(c,i);
    }
    static boolean ready(Campaign c,int i){
        return FamilyLife.available(c,i)&&c.household.people[i].job==null&&!paused(c,i);
    }
    static String status(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        if(a.wish==DONE)return "已了心愿";
        if(a.wish==STOPPED)return "已搁置";
        String block=obstacle(c,i);
        if(!block.isEmpty())return block;
        if(helping(a))return a.job.finish()?a.job.title(i)+"，从亲友页复命。":a.job.describe(c,i);
        if(a.wish!=PENDING)return "";
        if(a.until<=c.day())return "日子到了，明天就有消息";
        String due="第 "+a.until+" 日可办成";
        if(quiet(h,i))return name(i)+"没有停手，自己接着办，"+due;
        return a.wishDay==c.day()?"今天刚定下，"+due:due;
    }

    static void begin(Campaign c,int i,int action){
        var h=c.household;var a=h.people[i];
        a.wishDay=c.day();
        switch(action){
            case 1 -> {
                c.gold-=120;a.wish=PENDING;a.until=c.day()+7;
                if(h.married(i))h.change(c,2);
            }
            case 2 -> a.job=FamilyJob.begin(c,i,FamilyJob.WISH);
            case 3 -> {a.wish=PENDING;a.until=c.day()+28;}
            case 4 -> {
                a.wish=STOPPED;
                if(h.married(i))h.change(c,-6);
                h.say(c,i,"wishstop");
            }
            default -> throw new IllegalArgumentException("family wish");
        }
    }
    // The two days of work are not a completed local project. It takes
    // another five days to open the doors, even if she now works alone.
    static void report(Campaign c,int i,boolean together){
        var h=c.household;var a=h.people[i];
        a.wish=PENDING;a.until=c.day()+5;
        if(together){
            if(h.married(i)&&h.separated==0)h.change(c,2);
            c.message=ASPIRATION[i]+"，"+status(c,i);
        }
    }
    static void departing(Campaign c,int i){
        var a=c.household.people[i];
        if(helping(a)){
            boolean complete=a.job.achieved;
            a.job=null;
            if(complete)report(c,i,false);
            else a.wishDay=0;
        }
        if(a.wish==PENDING&&ships(c.household,i))finish(c,i,true);
    }

    static void day(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        // A pre-update save may be past due, separated or already reconciled.
        if(i==1&&a.limits==1&&h.married(i)&&h.separated==0)a.boatsBack=true;
        if(a.closed()&&helping(a))departing(c,i);
        if(a.wish!=PENDING)return;
        if(a.closed()&&ships(h,i)){finish(c,i,true);return;}
        if(paused(c,i)){
            a.until=Math.max(a.until,c.day())+1;h.version++;
        }else if(c.day()>=a.until)finish(c,i,false);
    }
    private static void finish(Campaign c,int i,boolean seized){
        var h=c.household;var a=h.people[i];
        if(a.wish!=PENDING)return;
        boolean report=seized||quiet(h,i);
        a.wishLine=seized?"wishseized":FamilyWords.variant(c,i,report?"wishshut":"wishend");
        a.wish=seized?STOPPED:DONE;a.until=0;h.version++;
        if(!seized)FamilyLife.award(c,i);
        String words=FamilyWords.get(i,a.wishLine);
        if(report)h.remember(c,i,NEWS,words);
        else h.replyExact(c,i,a.wishLine,h.present(c,i)?0:2);
        c.chronicle.add(c,0,ASPIRATION[i],report?words:RanksTalk.plus(name(i),words));
    }
    static String result(Campaign c,int i){
        var h=c.household;var a=h.people[i];
        if(!a.wishLine.isEmpty())return a.wishLine;
        // Legacy receipts have no master text. Do not award or rewrite them.
        return a.wish==DONE?FamilyWords.variant(c,i,quiet(h,i)?"wishshut":"wishend"):"";
    }
    static boolean narrated(String key){return key.startsWith("wishshut")||key.equals("wishseized");}

    static boolean valid(Campaign c,int i,Bond a){
        if(a.wishDay<0||a.wishDay>c.day()||a.ashesDay<0||a.ashesDay>c.day()||
            a.ashesDay>0&&(i==2||a.met==0)||a.boatsBack&&(i!=1||a.limits!=1)||
            a.wishLine==null||a.wishLine.length()>20||a.wishDay>0&&a.wish==0&&!helping(a)||
            (a.wish!=0||helping(a))&&a.met==0||a.wish!=0&&helping(a)||
            a.wish==PENDING&&(a.until<1||(long)a.until>c.day()+28L))return false;
        if(a.wishLine.isEmpty())return true; // old save or no report
        if(a.wish==STOPPED)return i==1&&a.wishLine.equals("wishseized");
        return a.wish==DONE&&switch(a.wishLine){
            case "wishend","wishshut" -> true;
            case "x24","wishshutalone" -> i==2;
            case "x11","wishshutbranch" -> i==6;
            default -> false;
        };
    }
}

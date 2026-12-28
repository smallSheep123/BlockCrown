package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import static cn.blockcrown.sim.Career.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.MusterRoll.*;

/** Read-only projection for the player's career. A route opens an existing
 * book, commission or map marker; it never posts an order or spends cash. */
public final class ServicePath {
    private ServicePath(){}
    public enum Stat {
        BATTLES("历战"),MERIT("军功"),STANDING("声望"),SIEGES("攻守");
        private final String label;
        Stat(String label){this.label=label;}
        public String label(){return label;}
    }
    public record Meter(Stat stat,int have,int need){
        public String label(){return stat.label();}
        public boolean met(){return have>=need;}
        public String unit(){return stat==Stat.BATTLES||stat==Stat.SIEGES?" 场":" 点";}
        public String text(){return label()+" "+have+"/"+need+unit();}
    }
    public enum Kind { COUNCIL, OFFICER, SITE, COMPANY, CAMP, LAND, JOURNAL, RECORD }
    public record Link(String title,Kind kind,int id,String hint){}
    public record Card(int grade,String status,String pay,String condition,String rights,String award,String note,
                       List<Meter> marks,Link next,Link duty,Link history){}
    private static final String[] RIGHTS={"","可领军令，随本国军团出征","可受断后之命，仍只调自己的兵",
        "可领兵围攻，聚落归本国领主","可提议主攻，聚落归本国领主","亲自领兵可接管聚落，调兵需 5 点威望",
        "可调封地驻军，调动军团需 5 点威望","集结全国军团需 5 点威望"};
    private static boolean serving(Campaign c){return c.career.realm>=0&&c.career.realm<CROWN;}
    /** Include exactly the live and archived dispatches listed under U.
     * There is no independent J copy that could outlive a change of oath. */
    public static List<Council.Entry> dispatches(Campaign c){
        var items=new ArrayList<Council.Entry>(2);
        CampaignCouncil.of(c).list(c,items);
        return List.copyOf(items);
    }
    public static String shortTitle(Council.Entry item){
        return item.id()==CampaignCouncil.TENT?"军议":"战后";
    }
    public static int suggested(Campaign c){
        if(c.career.realm==CROWN)return 7;
        if(c.career.realm<0)return 1;
        if(c.career.rank==6&&c.domain.held(c)==0)return 6;
        return Math.min(7,c.career.rank+1);
    }
    private static List<Meter> progress(Campaign c,int level){
        if(level<2||level>5)return List.of();
        var result=new ArrayList<Meter>(4);
        result.add(new Meter(Stat.BATTLES,c.roll.battles,BATTLES[level]));
        result.add(new Meter(Stat.MERIT,c.career.merit,NEED[level]));
        if(STANDING[level]>0)result.add(new Meter(Stat.STANDING,c.renown,STANDING[level]));
        if(level==5)result.add(new Meter(Stat.SIEGES,c.roll.sieges,3));
        return List.copyOf(result);
    }
    private static String history(Campaign c,int level){
        int key=switch(level){
            case 1->Chronicle.OATH;
            case 6->Chronicle.GRANT;
            case 7->Chronicle.CROWN;
            default->Chronicle.PROMOTION+level-2;
        };
        for(var entry:c.chronicle.pages)if(entry.key==key)
            return "第 "+entry.day+" 日，"+entry.country()+"，"+entry.title;
        return "";
    }
    private static String estate(Campaign c){
        var petition=c.roll.petition(c);
        if(petition==null)return c.domain.held(c)>0?"已掌 "+c.domain.held(c)+" 处领地":"将军需声望 40 点，在本国聚落请求受封";
        if(!petition.requirement().isEmpty())return petition.requirement();
        return Folio.site(c,petition.place())+"，"+(petition.cost()==0?"免缴":(petition.renewal()?"印契 ":"捐军费 ")+petition.cost()+" 银");
    }
    private static String condition(Campaign c,int level){
        if(level==1){
            if(c.career.realm<0){
                if(c.time<c.career.cooldown)return "离营未满一日，暂不能再投军";
                if(c.here>=0&&c.sites.get(c.here).faction<CROWN)return c.sites.get(c.here).name+"可向当地募兵官报名";
            }
            return "在王国聚落向募兵官宣誓入伍";
        }
        if(level==6)return estate(c);
        if(level==7)return "建国可选自立、受让、夺位或五地推举";
        return "";
    }
    private static String reward(Campaign c,int level){
        if(level==1)return "入伍领"+Wardrobe.PIECES[0][1]+"，随军领取军饷与面包";
        if(level==6)return c.career.rank==6&&c.domain.held(c)==0&&c.roll.promotionTaken(6)?
            "失地后可在本国申请复封，印契 120 银":"君主许封、交情 12 点或捐军费 720 银";
        if(level==7)return "颁布法令，签署国书与和约，处置领地";
        int slot=prizeSlot(level),item=prizeItem(level);
        String piece=Wardrobe.PIECES[slot][item];
        if(c.roll.promotionTaken(level)&&level>c.career.rank)return "已录入旧军阶，恢复时不重发赏银或军装";
        return "初晋赏 "+prize(level)+" 银，威望 +3 点，授"+piece+(c.gear.owns(slot,item)?"（已有）":"");
    }
    private static String note(Campaign c,int level,List<Meter> marks){
        int pending=c.roll.commission(c);
        if(pending>=0&&level==suggested(c))return "军旅待办「"+c.roll.heading(c,pending)+"」";
        if(level<=c.career.rank&&!c.career.rebel()){
            var old=history(c,level);
            if(!old.isEmpty())return old;
        }
        if(level==7){
            if(c.career.rank==7)return "已有 "+c.compact.decrees.recognized()+" 国承认";
            return "在建国页逐项查看王位与领地条件";
        }
        if(level==6&&c.career.rank>=5&&serving(c))return "在军旅名册核对封地与费用，确认后生效";
        if(level==1)return c.career.realm==FREE?"申请后在军旅名册应名":"J 军籍随军或领令出战";
        if(!serving(c))return c.career.rebel()?"义军另按建国条件办理":"需先加入一国的军队";
        if(level>c.career.rank+1)return "须先升至"+RANK[level-1]+"，按次序办理晋升";
        if(level<=c.career.rank)return "军旅年表可查历战与往事";
        var need=new StringJoiner("、");
        for(var m:marks)if(!m.met())need.add(m.label()+" "+(m.need()-m.have())+m.unit());
        if(need.length()>0)return "还差 "+need;
        return "已够资格，扎营或返本国聚落办理";
    }
    private static Link sheet(String label,int key,String why){return new Link(label,Kind.COUNCIL,key,why);}
    private static Link camp(String label){return new Link(label,Kind.CAMP,0,"回到军籍，查看军令、随军和回营选项");}
    private static Link progressLink(Campaign c){
        int id=c.roll.commission(c);
        if(id>=0)return sheet(id==RECORD?"继续补册":id==ROLL?"答复点名":id==ACCOUNT?"办理追账":
            id==EXILE?"回应流亡":id==OATH?(c.roll.colours.pending()?"换号衣":"投军应名"):id==GRANT?"查看封地":id==CROWNED?"加冕礼":"晋升答复",id,c.roll.heading(c,id));
        if(c.career.realm==CROWN)return c.career.rank==7?sheet("阅国书",Decrees.ROYAL,"查看已承认的国家"):
            sheet("建国条件",Decrees.FOUND,"查阅建国的四条途径");
        if(!serving(c))return sheet("投军条件",SERVICE,"在军旅名册申请投军");
        var route=c.career.roads;
        if(route.carrying())return c.here==route.destination()?camp("交粮"):
            new Link("交粮定位",Kind.SITE,route.destination(),route.summary(c)+"。只查看，不出发");
        if(c.career.rank>=5)return c.career.rank==6&&c.domain.held(c)>0?sheet("建国条件",Decrees.FOUND,"查阅建国的四条途径"):
            sheet(c.career.rank==6?"复封条件":"受封条件",SERVICE,"查看军旅名册，按实际条件申请");
        if(c.roll.eligible(c)){
            if(c.here<0||c.sites.get(c.here).faction!=c.career.realm){
                int home=Dominion.closest(c,c.x,c.y,c.career.realm,false);
                if(home>=0)return new Link("回营定位",Kind.SITE,home,c.sites.get(home).name+"，只在地图标出，也可就地扎营");
            }
            return camp("回到军籍");
        }
        int target=c.career.duty;
        if(target>=0&&target<c.parties.size()&&c.parties.get(target).count>0)
            return new Link("军令定位",Kind.COMPANY,target,c.parties.get(target).name+"。只查看，不出发");
        return camp("查看军令");
    }
    private static Link duty(Campaign c,int grade){
        var life=c.career;
        if(c.domain.underArms())return new Link("查看围城",Kind.LAND,0,"查看正在进行的攻城");
        if(grade==7)return life.rank==7?sheet("全国调度",Statecraft.ARMY,"查看可用的军令与代价"):
            sheet("建国途径",Decrees.FOUND,"逐项查阅加冕条件");
        if(life.rank>=5&&life.realm>=0&&grade>=5)return sheet("本军调度",Statecraft.ARMY,"查看可调军团与条件");
        if(life.rank>=4&&serving(c)&&grade>=4)return sheet("主攻提案",Statecraft.PROPOSAL,"议事簿每四周一议");
        if(grade>=3&&life.rank>=3&&serving(c))return sheet("围城目标",Statecraft.FIRST+life.realm,"本国军情与主攻目标");
        int leader=life.attached>=0?life.attached:life.appointment(c);
        if(leader>=0&&leader<c.parties.size()&&life.canJoin(c,leader))
            return new Link("随军军团",Kind.OFFICER,c.parties.get(leader).hero,c.parties.get(leader).name+"，查看主将与位置");
        return sheet("查看战线",-1,"最新军情与战线");
    }
    public static Card read(Campaign c,int requested){
        int grade=Math.max(1,Math.min(7,requested));
        var life=c.career;
        boolean current=life.rank==grade&&!life.rebel();
        String status=current?"现职":life.rebel()?"军阶参照":grade==suggested(c)&&grade<7?"下一阶":grade<life.rank?"往阶":"条件";
        int ceiling=Math.min(40,20+c.renown/10+2*grade+c.talents.command());
        String pay=(grade==7?"自筹军饷":"王国日饷 "+Career.salary(grade)+" 银")+"，编制上限 "+ceiling+" 人";
        List<Meter> marks=progress(c,grade);
        Link next=progressLink(c),duty=duty(c,grade);
        if(duty.kind()==next.kind()&&duty.id()==next.id())duty=sheet("查看战线",-1,"在议事簿查看战线");
        Link history=c.fieldRecord.present()?new Link("本战清册",Kind.RECORD,0,"上次野战或攻守城的实绩"):
            new Link("回顾经历",Kind.JOURNAL,0,"回阅军旅年表与受赏记录");
        return new Card(grade,status,pay,condition(c,grade),RIGHTS[grade],reward(c,grade),note(c,grade,marks),marks,next,duty,history);
    }
}

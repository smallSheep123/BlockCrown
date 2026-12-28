package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import static cn.blockcrown.sim.Campaign.GOODS;

/** A bounded, read-only receipt for the latest ordinary campaign battle.
 * The battle pays out as usual. Opening or reloading this page never pays again. */
public final class FieldRecord {
    public static final int FIELD=0,ATTACK=1,DEFEND=2;
    public record Soldier(int id,String name,int role,int status,int kills,int gradeBefore,int gradeAfter){}
    public record Command(int group,int id,boolean acting,int relayed,int steadied,int advanced){
        public Command(int group,int id,boolean acting,int relayed,int steadied){
            this(group,id,acting,relayed,steadied,0);
        }
        public String post(){return Lineup.division(group)+(acting?"代领":"队长");}
        public String result(){
            var line=new java.util.StringJoiner("，");
            if(advanced>0)line.add("先动 "+advanced+" 人");
            if(relayed>0||advanced+steadied==0)line.add("就近传令 "+relayed+" 人");
            if(steadied>0)line.add("稳住 "+steadied+" 人");
            return line.toString();
        }
    }
    // Omitted from pre-existing reports. Resolve names against the frozen
    // roll, never a successor or a promoted soldier in the current party.
    private ArrayList<Command> commands;
    // Frozen JSON value in the original ledger. This key must survive changes
    // to the label printed by the career and battle books.
    private static final String MERIT_KEY="军功";
    public record Change(String name,int before,int after){
        public String label(){return MERIT_KEY.equals(name)?ServicePath.Stat.MERIT.label():name;}
        public int delta(){return after-before;}
    }
    public record Piece(int slot,int item){
        public String name(){return Wardrobe.PIECES[slot][item];}
    }
    private int number,day,hour,kind,enemy,flag=-1,size,aid,watch,wall,prisonersBefore,prisonersAfter;
    private int dead,hurt,captive,reserves,guards,kills,checks,answers,lances,covered;
    private String opponent="",place="",settlement="";
    private boolean won,withdrew,personal,repulsed;
    // Optional on earlier saves. Capture the actual service return instead
    // of consulting a later rank, changed oath or a newly pending letter.
    private Credit credit;
    private record Credit(int base,int fighting,int aid,boolean major,int office,int decision){
        int sum(){return base+fighting+aid;}
        boolean valid(){
            return (base==0||base>=2&&base<=7)&&fighting>=0&&fighting<=2&&aid>=0&&aid<=1&&
                (base>0||sum()==0)&&office>=0&&office<=7&&
                (decision==-1||decision>=MusterRoll.OATH&&decision<=MusterRoll.RECORD);
        }
    }
    private int[] proficiency=new int[Talents.MARCH];
    private final ArrayList<Soldier> roll=new ArrayList<>();
    private final ArrayList<Change> changes=new ArrayList<>();
    private final ArrayList<Piece> acquired=new ArrayList<>();
    private record Veteran(Roster.Man actor,int role,int fights,int kills){}
    private record Balances(int silver,int experience,int renown,int merit,int influence,int loyalty,int morale,
                            int pay,int food,int[] goods,int[] owned,int prisoners){
        Balances(Campaign c){
            this(c.gold,c.xp,c.renown,c.career.merit,c.career.influence,c.career.loyalty,c.morale,c.wages(),c.dailyFood(),
                c.cargo.clone(),c.gear.own.clone(),c.company.prisoners);
        }
    }
    /** Issued and consumed synchronously by finishBattle. References here
     * deliberately survive the roster's archive trim for the current battle. */
    public static final class Snapshot {
        private final Campaign owner;
        private final int prior,foes,flag,kind,men,allies,watch,wall,kills;
        private final int base,aid,sieges,grade,decision,site;
        private final String foe,place;
        private final boolean won,withdrew;
        private final int repelled;
        private final FieldDeeds deeds;
        private final Balances assets;
        private final ArrayList<Veteran> present=new ArrayList<>();
        private Snapshot(Campaign c,boolean win,int score,Campaign.WallReport walls,FieldDeeds witness,boolean retired){
            owner=c;prior=c.battles;won=win;withdrew=!win&&retired;kills=Math.max(0,score);deeds=witness;
            var p=c.parties.get(c.encounter);
            int defence=c.defence();
            kind=defence>=0?DEFEND:p.kind==Dominion.GATE?ATTACK:FIELD;
            site=defence>=0?defence:kind==ATTACK?p.origin:-1;
            place=site>=0&&site<c.sites.size()?c.sites.get(site).name:"";
            Campaign.Party second=c.enemyWing();
            foe=p.name+(second==null?"":"、"+second.name);foes=c.opposition();flag=p.faction;
            repelled=kind==DEFEND&&walls!=null&&walls.repulsed()?foes-walls.invadersLost():0;
            men=c.count();allies=c.career.support(c);
            watch=kind==DEFEND?c.sites.get(defence).guards():0;
            wall=site>=0&&site<c.sites.size()&&walls!=null?Math.min(c.sites.get(site).wall,Math.max(0,walls.damage())):0;
            assets=new Balances(c);
            base=Career.baseMerit(c,p);aid=witness==null?0:witness.recognition(c.career,win);
            sieges=c.roll.sieges;grade=c.career.rank;decision=c.roll.commission(c);
            // A withdrawal does not advance any soldier's experience. Retain
            // the signed deployment separately from the change in grades.
            var signed=c.roster.deployment();
            var deployed=new HashSet<Integer>();
            if(signed!=null)for(int id:signed.ids())deployed.add(id);
            for(var m:c.roster.people(c))if(m.status==Roster.READY&&(signed==null||deployed.contains(m.id)))
                present.add(new Veteran(m,m.role,m.fights,m.kills));
        }
    }
    public Snapshot before(Campaign c,boolean won,int kills,Campaign.WallReport walls,FieldDeeds deeds,boolean retired){
        if(c.encounter<0||c.encounter>=c.parties.size()||c.mission.active())return null;
        return new Snapshot(c,won,kills,walls,deeds,retired);
    }
    public void finish(Campaign c,Snapshot s,int fallen,int injured,int captured,int allied,int watchLoss){
        if(s==null||s.owner!=c||s.prior+1!=c.battles||c.encounter>=0||number==c.battles)return;
        c.spoils=new Spoils();
        number=c.battles;day=c.day();hour=c.hour();kind=s.kind;place=s.place;
        opponent=s.foe==null?"":s.foe;flag=s.flag;enemy=s.foes;size=s.men;aid=s.allies;watch=s.watch;wall=s.wall;
        won=s.won;withdrew=s.withdrew;personal=s.deeds!=null;
        repulsed=s.repelled>0;
        settlement=repulsed?"围军剩余 "+s.repelled+" 人，6 小时后重整":"";
        if(kind==ATTACK&&won&&s.site>=0&&s.site<c.sites.size()){
            var seat=c.sites.get(s.site);
            settlement=(seat.lord==Dominion.HOLDER?"归你治理":Dominion.owner(seat)+"接管")+
                "，驻军 "+seat.guards()+" 人";
        }
        dead=fallen;hurt=injured;captive=captured;reserves=allied;guards=watchLoss;
        kills=personal?s.kills:0;checks=personal?s.deeds.checks():0;answers=personal?s.deeds.answers():0;
        lances=personal?s.deeds.lances():0;covered=personal?s.deeds.cover():0;
        boolean trained=personal&&!c.talents.report(c).isEmpty();
        for(int i=0;i<proficiency.length;i++)proficiency[i]=trained?c.talents.lastGain(i):0;
        commands=null;roll.clear();changes.clear();acquired.clear();
        for(var old:s.present){
            var m=old.actor;
            if(!s.withdrew&&m.fights<=old.fights)continue;
            roll.add(new Soldier(m.id,m.name,old.role,m.status,Math.max(0,m.kills-old.kills),
                TroopKit.grade(old.fights),TroopKit.grade(m.fights)));
        }
        roll.sort(java.util.Comparator.comparingInt((Soldier m)->priority(m.status))
            .thenComparing(java.util.Comparator.comparingInt(Soldier::kills).reversed())
            .thenComparingInt(Soldier::id));
        var a=s.assets;
        int earned=c.career.merit-a.merit,fighting=Career.fightingMerit(s.kills),decision=c.roll.commission(c);
        boolean paid=won&&earned==Math.min(9,s.base+fighting+s.aid);
        credit=new Credit(paid?s.base:0,paid?fighting:0,paid?s.aid:0,c.roll.sieges>s.sieges,
            c.career.rank>s.grade?c.career.rank:0,decision!=s.decision?decision:-1);
        prisonersBefore=a.prisoners;prisonersAfter=c.company.prisoners;
        put("银币",a.silver,c.gold);put("部队经验",a.experience,c.xp);
        put("声望",a.renown,c.renown);put(MERIT_KEY,a.merit,c.career.merit);
        put("威望",a.influence,c.career.influence);put("忠诚",a.loyalty,c.career.loyalty);put("士气",a.morale,c.morale);
        put("押送俘虏",a.prisoners,prisonersAfter);
        for(int i=0;i<GOODS.length;i++)put(GOODS[i],a.goods[i],c.cargo[i]);
        put("每日军饷",a.pay,c.wages());put("每日口粮",a.food,c.dailyFood());
        for(int slot=0;slot<a.owned.length;slot++)for(int item=0;item<Wardrobe.PIECES[slot].length;item++)
            if((a.owned[slot]&(1<<item))==0&&c.gear.owns(slot,item))acquired.add(new Piece(slot,item));
    }
    private void put(String name,int before,int after){
        if(before!=after)changes.add(new Change(name,before,after));
    }
    private static int priority(int status){
        return switch(status){
            case Roster.DEAD -> 0;case Roster.CAPTURED -> 1;case Roster.WOUNDED -> 2;
            case Roster.POSTED -> 3;case Roster.READY -> 5;default -> 4;
        };
    }
    public boolean present(){return number>0;}
    public int number(){return number;}
    public int opponents(){return enemy;}
    public int battleDay(){return day;}
    public boolean won(){return won;}
    public boolean repulsed(){return repulsed;}
    boolean heldAt(Campaign c,Campaign.Party p){
        return repulsed&&p!=null&&p.camp>=0&&p.camp<c.sites.size()&&p.faction==flag&&
            p.readyAt>c.time&&place.equals(c.sites.get(p.camp).name);
    }
    public boolean walled(){return kind!=FIELD;}
    public int flag(){return flag;}
    public String title(){return won?"胜利":repulsed?"守住":withdrew?"撤军":"战败";}
    public String date(){return "第 "+day+" 日 "+(hour<10?"0":"")+hour+" 时";}
    public String enemy(){return opponent;}
    public String theatre(){return (personal?"亲自出战":"自动指挥")+"，"+switch(kind){
        case ATTACK -> "进攻"+place;case DEFEND -> "驰援"+place;default -> "野战";
    };}
    public List<Soldier> roll(){return java.util.Collections.unmodifiableList(roll);}
    public List<Command> commands(){return commands==null?List.of():java.util.Collections.unmodifiableList(commands);}
    public Command command(int id){
        if(commands!=null)for(var cmd:commands)if(cmd.id==id)return cmd;
        return null;
    }
    private Soldier commander(Command cmd){
        if(cmd==null||cmd.group<Lineup.FOOT||cmd.group>Lineup.HORSE||cmd.id<=0||
            cmd.relayed<0||cmd.steadied<0||cmd.steadied>FieldOrders.STEADY_LIMIT||
            cmd.advanced<0||cmd.advanced>0&&kind!=FIELD||
            cmd.steadied>0&&(cmd.group!=Lineup.FOOT||kind!=FIELD))return null;
        Soldier lead=null;
        int others=0;
        for(var man:roll)if(Lineup.group(man.role)==cmd.group){
            if(man.id==cmd.id)lead=man;else others++;
        }
        return lead!=null&&lead.gradeBefore>0&&cmd.relayed<=others&&cmd.steadied<=others&&cmd.advanced<=others?lead:null;
    }
    public boolean attest(int battle,Command cmd){
        if(!personal||!present()||number!=battle||commander(cmd)==null)return false;
        if(commands==null)commands=new ArrayList<>(3);
        for(var prior:commands)if(prior.group==cmd.group)return false;
        commands.add(cmd);
        return true;
    }
    public List<Change> changes(){return java.util.Collections.unmodifiableList(changes);}
    public List<Piece> acquired(){return java.util.Collections.unmodifiableList(acquired);}
    public boolean personal(){return personal;}
    public int kills(){return kills;}
    public int dead(){return dead;}
    public int wounded(){return hurt;}
    public int captured(){return captive;}
    public int gain(int arm){return arm>=0&&arm<proficiency.length?proficiency[arm]:0;}
    private String notice(){return "军旅新增「"+MusterRoll.subject(credit.decision)+"」";}
    /** A stale notice is still part of the battle record, but no longer
     * links to an answered chapter or an unrelated new order. */
    private record Body(List<String> lines,int invitation){}
    public record Row(String text,int page){}
    public List<Row> wrap(Campaign c,java.util.function.Function<String,List<String>> split){
        Body body=body();
        int page=c.fieldRecord==this&&body.invitation>=0&&c.roll.commission(c)==credit.decision?credit.decision:-1;
        var rows=new ArrayList<Row>(body.lines.size());
        for(int i=0;i<body.lines.size();i++)
            for(String line:split.apply(body.lines.get(i)))rows.add(new Row(line,i==body.invitation?page:-1));
        return rows;
    }
    public List<String> summary(){
        return rows().stream().map(BookRows::plain).toList();
    }
    /** One item per row in the campaign ledger. The four-space gutter is
     * a view concern only. Existing serialized battle records remain valid. */
    public List<String> rows(){return body().lines;}
    private Body body(){
        int invitation=-1;
        var lines=new ArrayList<String>();
        lines.add("本队参战    你和 "+size+" 名部下");
        if(aid>0)lines.add("援军    "+aid+" 人");
        if(watch>0)lines.add("驻军    "+watch+" 人");
        lines.add("敌方    "+opponent);
        lines.add("敌军参战    "+enemy+" 人");
        lines.add("本队阵亡    "+dead+" 人");
        lines.add("本队负伤    "+hurt+" 人");
        lines.add("本队被俘    "+captive+" 人");
        if(aid>0)lines.add("友军阵亡    "+reserves+" 人");
        if(kind==DEFEND)lines.add("守军阵亡    "+guards+" 人");
        if(!settlement.isEmpty())lines.add(settlement);
        if(wall>0)lines.add("城墙受损    "+wall+" 点");
        if(personal){
            lines.add("本人击倒    "+kills+" 人");
            lines.add("本人架开    "+checks+" 次");
            lines.add("本人还击    "+answers+" 次");
            if(lances+covered>0){
                lines.add("骑枪命中    "+lances+" 次");
                lines.add("截刀救援    "+covered+" 次");
            }
            for(var cmd:commands()){
                var lead=commander(cmd);
                if(lead!=null){
                    lines.add(cmd.post()+"    "+lead.name);
                    if(cmd.advanced>0)lines.add("先动    "+cmd.advanced+" 人");
                    if(cmd.relayed>0||cmd.advanced+cmd.steadied==0)lines.add("就近传令    "+cmd.relayed+" 人");
                    if(cmd.steadied>0)lines.add("稳住    "+cmd.steadied+" 人");
                }
            }
            for(int k=0;k<proficiency.length;k++)if(proficiency[k]>0)
                lines.add(Talents.name(k)+"熟练    +"+proficiency[k]+" 点");
        }
        int n=prisonersAfter-prisonersBefore;
        if(n!=0)lines.add((n>0?"新增俘虏    ":"失去俘虏    ")+Math.abs(n)+" 人");
        for(var piece:acquired)lines.add("行装新增    "+piece.name());
        if(credit!=null){
            lines.add(withdrew?"主动撤军，幸存者不增历练":"历战次数    +1 场");
            if(!withdrew&&credit.major)lines.add("攻守与远征次数    +1 场");
            if(credit.base>0){
                lines.add("基础军功    "+credit.base+" 点");
                if(credit.fighting>0)lines.add("亲击军功    "+credit.fighting+" 点");
                if(credit.aid>0)lines.add("护援军功    "+credit.aid+" 点");
                if(credit.sum()>9)lines.add("每战军功上限    9 点");
                lines.add("军功    +"+Math.min(9,credit.sum())+" 点");
            }
            if(credit.office>0)lines.add("军阶晋升    "+Career.RANK[credit.office]);
            if(credit.decision>=0){invitation=lines.size();lines.add(notice());}
        }
        return new Body(lines,invitation);
    }
    public boolean valid(){
        if(number<0||day<0||hour<0||hour>=24||kind<FIELD||kind>DEFEND||enemy<0||
            opponent==null||opponent.length()>128||place==null||place.length()>64||won&&withdrew||
            size<0||aid<0||watch<0||wall<0||prisonersBefore<0||prisonersAfter<0||
            dead<0||hurt<0||captive<0||reserves<0||guards<0||kills<0||checks<0||answers<0||lances<0||covered<0||
            roll==null||roll.size()>128||changes==null||changes.size()>16||acquired==null||acquired.size()>32||
            proficiency==null||proficiency.length!=Talents.MARCH)return false;
        if(!present()&&(!roll.isEmpty()||!changes.isEmpty()||!acquired.isEmpty()))return false;
        if(repulsed&&(won||withdrew||!present()||!personal||kind!=DEFEND||enemy==0||place.isEmpty()||
                settlement==null||settlement.isEmpty()))return false;
        if(settlement==null||settlement.length()>64||!settlement.isEmpty()&&!repulsed&&(!present()||kind!=ATTACK||!won))return false;
        if(credit!=null&&(!present()||!credit.valid()||!won&&credit.base>0||withdrew&&credit.major||
            credit.aid>0&&(!personal||covered<=0)||credit.base>0&&changes.stream().noneMatch(ch->
            ch!=null&&MERIT_KEY.equals(ch.name)&&ch.delta()==Math.min(9,credit.sum()))))return false;
        for(int n:proficiency)if(n<0||n>Talents.PER_FIGHT)return false;
        var ids=new HashSet<Integer>();
        for(var m:roll)if(m==null||m.id<=0||!ids.add(m.id)||m.name==null||m.name.length()>32||m.role<0||
            m.role>3||m.status<0||m.status>Roster.LEFT||m.kills<0||m.gradeBefore<0||m.gradeAfter>2||m.gradeAfter<m.gradeBefore)return false;
        if(commands!=null){
            if(!present()||!personal||commands.size()>3)return false;
            int seen=0;
            for(var cmd:commands){
                if(commander(cmd)==null||(seen&1<<cmd.group)!=0)return false;
                seen|=1<<cmd.group;
            }
        }
        for(var row:changes)if(row==null||row.name==null||row.name.length()>24||row.before==row.after)return false;
        for(var gear:acquired)if(gear==null||!Wardrobe.valid(gear.slot,gear.item))return false;
        return true;
    }
}

package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import static cn.blockcrown.sim.Campaign.GOODS;

public final class FieldRecordChecks {
    private static int checks;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static Campaign campaign(){
        var c=Campaign.create(143748L);
        check(!c.fieldRecord.present()&&c.fieldRecord.valid(),"first page should be empty");
        c.roster.recruit(c,1,6,0,"征兵");
        c.roster.recruit(c,2,3,0,"征兵");
        c.roster.recruit(c,3,2,0,"征兵");
        c.cargo=new int[]{8,6,4,3,4,9};c.gold=143;c.xp=11;
        encounter(c);return c;
    }
    private static void encounter(Campaign c){
        for(int i=0;i<c.parties.size();i++){
            var foe=c.parties.get(i);
            if(foe.kind==1&&foe.count>0){foe.count=12;c.intercept(i);return;}
        }
        throw new AssertionError("missing opponents");
    }
    private static void change(Campaign c,String name,int delta){
        var lines=c.fieldRecord.changes().stream().filter(r->r.name().equals(name)).toList();
        check(delta==0?lines.isEmpty():lines.size()==1&&lines.get(0).delta()==delta,"delta "+name+" "+delta+" / "+lines);
    }
    private static final FieldDeeds DEEDS=new FieldDeeds(1,1,1,0,-1,-1);
    private static void witness(){
        var c=campaign();var p=c.parties.get(c.encounter);
        var deed=new FieldDeeds(0,0,0,2,0,-1);
        String original=Dominion.LORDS[0];
        try{
            String rescued=deed.record(c,p,true,0),ordinary=deed.record(c,p,true,1);
            Dominion.LORDS[0]="同袍";
            check(deed.record(c,p,true,0).equals(rescued.replace(original,Dominion.LORDS[0])),
                "the same displayed name must not turn a commander into a regular soldier");
            check(deed.record(c,p,true,1).equals(ordinary),"wrong commander received credit");
        }finally{Dominion.LORDS[0]=original;}
    }
    private static void victory(){
        var c=campaign();
        var roster=c.roster.people(c);
        int[] ids=roster.stream().mapToInt(m->m.id).toArray();
        int[] kills=new int[ids.length];kills[9]=2;kills[10]=1;
        int[] losses={ids[3],ids[4],ids[5],ids[11]};
        c.roster.field(ids,losses,kills);
        roster.get(9).fights=2;
        var sort=new Talents.Sortie();
        sort.hit(Talents.BLADE,100,1,2,3);sort.hit(Talents.RIDE,101,2,2,7);sort.hit(Talents.BOW,102,3,18,4);
        c.talents.settle(c,sort,DEEDS);
        var ahead=c.fieldRecord.before(c,true,3,null,DEEDS,false);
        int money=c.gold,experience=c.xp,prisoners=c.company.prisoners;
        c.finishBattle(true,new int[]{0,3,1,0},3,0,null,DEEDS,false);
        var r=c.fieldRecord;
        check(r.valid()&&r.present()&&r.number()==1&&r.personal()&&r.kills()==3,"personal result");
        check(r.dead()==1&&r.wounded()==3&&r.captured()==0&&r.roll().size()==ids.length,"ordinary losses");
        check(r.gain(0)==3&&r.gain(1)==2&&r.gain(2)==2,"training");
        check(!r.acquired().isEmpty(),"missing salvage");
        var loot=r.acquired().get(0);
        check(c.gear.owns(loot.slot(),loot.item())&&loot.name().equals(Wardrobe.PIECES[loot.slot()][loot.item()]),"wrong gear");
        var seen=new HashSet<Integer>();
        for(var row:r.roll()){
            var m=c.roster.get(c,row.id());
            check(m!=null&&m.name.equals(row.name())&&m.role==row.role()&&m.status==row.status()&&seen.add(row.id()),"person changed");
            if(m.id==ids[9])check(row.gradeBefore()==0&&row.gradeAfter()==1&&row.kills()==2,"promotion");
        }
        change(c,"银币",c.gold-money);change(c,"部队经验",c.xp-experience);change(c,"押送俘虏",c.company.prisoners-prisoners);
        var lines=r.summary();var saved=r.changes().toString();var names=r.roll().toString();
        c.command("treat",0,0);c.command("pardon",0,0);c.command("wear",loot.slot(),loot.item());
        c.finishBattle(true,new int[4]);r.finish(c,ahead,19,19,19,19,19);
        check(lines.equals(r.summary())&&saved.equals(r.changes().toString())&&names.equals(r.roll().toString()),"later commands altered receipt");
        encounter(c);c.command("auto",0,0);
        check(r.number()==2&&r.valid()&&!r.personal()&&r.kills()==0&&r.gain(0)==0,"old field carried into auto");
        check(r.roll().stream().noneMatch(row->row.kills()>0),"auto awarded kills");
    }
    private static void defeat(){
        var c=campaign();
        c.company.prisoners=5;
        int gold=c.gold;var stock=c.cargo.clone();
        c.finishBattle(false,new int[4],0,0,null,DEEDS,true);
        var r=c.fieldRecord;
        check(r.valid()&&r.title().equals("撤军")&&r.acquired().isEmpty(),"confirmed withdrawal");
        change(c,"银币",-gold*3/10);change(c,"押送俘虏",-5);
        for(int i=0;i<GOODS.length;i++)change(c,GOODS[i],-stock[i]/2);
        String foe=r.enemy();c.parties.get(0).name="";c.cargo[0]=500;
        check(r.enemy().equals(foe),"foreign change rewrote history");change(c,GOODS[0],-stock[0]/2);
        c=campaign();c.finishBattle(false,new int[4]);
        check(c.fieldRecord.valid()&&c.fieldRecord.title().equals("战败")&&!c.fieldRecord.personal(),"regular defeat");
    }
    private static void siege(){
        var c=campaign();
        var p=c.parties.get(c.encounter);
        p.kind=Dominion.GATE;p.origin=1;p.faction=c.sites.get(1).faction;
        p.name=c.sites.get(1).name;c.sites.get(1).wall=62;
        c.finishBattle(false,new int[4],0,0,new Campaign.WallReport(new int[4],12,1,false),DEEDS,false);
        var r=c.fieldRecord;
        check(r.valid()&&r.theatre().contains(c.sites.get(1).name)&&r.summary().contains("城墙受损 12 点"),"wall damage");
        check(r.summary().stream().noneMatch(s->s.contains("守军阵亡")),"enemy counted as own");
    }
    private static void rosterOverflow(){
        var c=campaign();
        c.roster.recruit(c,1,48,0,"征兵");c.renown=300;
        var soldiers=c.roster.people(c);
        int[] ids=soldiers.stream().mapToInt(m->m.id).toArray();
        c.roster.field(ids,soldiers.stream().filter(m->m.role==1).mapToInt(m->m.id).toArray(),new int[ids.length]);
        c.finishBattle(false,new int[]{0,54,0,0},0,0,null,DEEDS,false);
        check(c.fieldRecord.valid()&&c.fieldRecord.roll().size()==ids.length,"archive trim dropped deployed men");
        check(c.fieldRecord.roll().stream().filter(m->m.status()==Roster.DEAD).count()==36,"deaths lost from archive");
        check(c.fieldRecord.wounded()==18&&c.fieldRecord.dead()==36,"wound totals");
    }
    private static void labels(){
        var c=campaign();c.finishBattle(false,new int[4]);
        var rows=c.fieldRecord.rows();
        check(rows.contains("本队负伤    0 人")&&rows.contains("本队阵亡    0 人"),"zero casualty rows "+rows);
        check(rows.stream().map(BookRows::plain).toList().equals(c.fieldRecord.summary()),"ledger text mismatch");
        String text=BookRows.line("重整剩余时间","12 小时");
        for(int space:new int[]{3,4,5}){
            java.util.function.ToIntFunction<String> measure=s->s.codePoints().map(p->p==' '?space:p<128?6:9).sum();
            int min=measure.applyAsInt(text);
            for(int px=45;px<=480;px++){
                String row=BookRows.align(text,px,measure);
                int gap=px-measure.applyAsInt(row);
                check(px<min?row.equals(text):gap>=0&&gap<space,"right edge "+px+" "+row);
                check(row.startsWith("重整剩余时间    ")&&row.endsWith("12 小时"),"label or time dropped");
            }
            for(String prose:new String[]{"老狮·格兰","一段    正文    换行","原文\n名目    数字","“甲    乙”","仅一行"})
                check(BookRows.align(prose,320,measure).equals(prose),"non-field changed");
        }
        // An isolated 3.47 px space is 4 in Font.width but twenty spaces
        // occupy just 70 px. Cover the 320-wide campaign book and large view.
        for(double space:new double[]{3.47,3.65,4.25}){
            java.util.function.ToIntFunction<String> measure=s->(int)Math.ceil(s.codePoints()
                .mapToDouble(p->p==' '?space:p<128?5.6:8.8).sum());
            String field=BookRows.line("队正","第 8 天出发，还剩 7 天");
            for(int px=measure.applyAsInt(field);px<=530;px++){
                String row=BookRows.align(field,px,measure);int dx=px-measure.applyAsInt(row);
                check(dx>=0&&dx<Math.ceil(space)&&row.startsWith("队正    ")&&row.endsWith("第 8 天出发，还剩 7 天"),
                    "fractional advance "+space+" box "+px+" remainder "+dx);
            }
        }
    }
    public static void main(String[] args){
        victory();defeat();siege();rosterOverflow();labels();witness();System.out.println("FIELD_RECORD_OK checks="+checks);
    }
}

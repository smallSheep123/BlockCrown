package cn.blockcrown.client;

import cn.blockcrown.Soldier;
import cn.blockcrown.sim.BowShot;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Fencing;
import cn.blockcrown.sim.TroopKit;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** A non-animated drill card. Values are derived from the physical item and
 * the simulation once, after the client has loaded the equipment registry. */
record UnitNotes(String attack,String trait,String command,String[] help) {
    private static final UnitNotes[] CARDS=new UnitNotes[8*13];
    static UnitNotes get(int role,boolean kit){return get(role,kit,0);}
    static UnitNotes get(int role,boolean kit,int code){
        int i=role*2+(kit?1:0)+8*code;
        if(CARDS[i]==null)CARDS[i]=make(role,kit,code);
        return CARDS[i];
    }
    private static String n(double value){
        return BigDecimal.valueOf(value).setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
    private static UnitNotes make(int role,boolean kit,int code){
        String power=n(Soldier.armedAttack(role,kit)+Discipline.melee(code));
        String close="近战伤害 "+power+" 点";
        String attack,trait,explain;
        switch(role){
            case 2->{
                int near=TroopKit.BOW_NEAR,field=TroopKit.bowRange(false),post=TroopKit.bowRange(true);
                String draw=n(BowShot.DRAW/20.0);
                String aim=BigDecimal.valueOf(TroopKit.aimError(kit)).multiply(BigDecimal.valueOf(100-Discipline.focus(code)))
                    .movePointLeft(2).stripTrailingZeros().toPlainString();
                attack="射程 "+near+" 至 "+field+" 格，城头 "+post+" 格";
                trait="开弓 "+draw+" 秒，"+(kit?"石剑":"木剑")+"伤害 "+power+" 点";
                explain="距离须大于 "+near+" 格且小于 "+field+" 格，城头哨位上限 "+post+" 格。满弓至少 "+draw+" 秒，近身拔副剑。"
                    +"箭伤随碰撞速度变化。野战系数 "+n(TroopKit.arrow(kit,false))+"，城头 "+n(TroopKit.arrow(kit,true))+
                    "，瞄准误差系数 "+aim+"。换箭间隔 "+Discipline.reload(code)+" 刻。";
            }
            case 3->{
                String charge=n(TroopKit.charge(kit)+Discipline.impact(code));
                attack=close+"，架枪伤害 "+charge+" 点";
                trait="战马增载 "+TroopKit.HORSE_LOAD+" 份，攻守城步战";
                explain="马速与枪向合适才能架枪。盾能挡住冲锋。狭道、攻守城或部署处没有空间时步战。";
            }
            default->{
                boolean cover=Fencing.training(role,kit,false)>0;
                attack=close+"，"+(cover?"可为同伴截刀":"可举盾自保");
                trait=cover?"距敌 2.7 格内，护卫 3.5 格内":"换发"+cn.blockcrown.sim.Company.ISSUE[role]+"后可截刀";
                explain=(cover?"持盾截刀":"换装后才能截刀")+"。三人均须步战，护卫须看得见双方，距敌不超过 2.7 格，距友军不超过 3.5 格。"
                +"可拦下劈和重砍，保护射手、队长、生命不超过 40% 的友军或未举盾的你。";
            }
        }
        if(code!=0){
            explain=trait+"。"+explain;
            trait=Discipline.name(code)+"，"+Discipline.effect(code);
        }
        double bonus=Discipline.power(code)*.01;
        String rating="野战战力 "+n(TroopKit.command(role,kit)+bonus)+" 点，驻防战力 "+n(TroopKit.garrison(role))+" 点";
        if(bonus!=0)rating+=role==3?"，攻守城无专修加成":"，随你守城另加 "+n(bonus)+" 点战力";
        return new UnitNotes(attack,trait,rating,new String[]{
            attack,trait,explain,"近战数值为普通一击的基础伤害，未扣护甲或格挡。",rating,
            "自动指挥时每人贡献的基础战力。随军未计士气，驻防用常装，未计工事。单独的剧情战斗另行计算。"
        });
    }
}

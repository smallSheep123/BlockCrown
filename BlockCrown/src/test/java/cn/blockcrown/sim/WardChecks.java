package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Company.*;

/** Named patients, batch quotes, the same purse and one escort reward. */
public final class WardChecks {
    private static int checks;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static Campaign camp(){
        Campaign c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.gold=180;c.xp=61;c.sites.get(1).cash=84;
        check(c.here==1&&c.company.town(c),"doctor unavailable");
        return c;
    }
    private static void act(Campaign c,int kind,int value){
        c.command("ward",value,c.company.wardTicket(c,kind,value));
    }
    private static int admit(Campaign c,int role){
        int seat=c.troops[role]-1;
        var m=c.roster.slot(c,role,seat);
        check(m!=null&&m.member<0,"missing ordinary soldier");
        c.roster.wound(c,role,seat);c.troops[role]--;c.company.wounded[role]++;
        check(m.status==Roster.WOUNDED&&c.roster.get(c,m.id)==m,"lost identity");
        return m.id;
    }
    private static void doctor(){
        Campaign c=camp();
        var co=c.company;
        for(int i=0;i<4;i++)c.roster.recruit(c,i,3,0,"征兵");
        c.household.pair=5;c.household.people[5].state=Household.MARRIED;c.household.plan=Household.FOLLOW;
        co.contracts=co.issued=14;
        int xp=c.xp,full=c.wages(),slots=co.occupied(c),silver=c.gold+c.sites.get(1).cash;
        int militia=admit(c,0),infantry=admit(c,1),first=admit(c,2),second=admit(c,2),rider=admit(c,3);
        int pay=c.wagesWith(co.restoredPay(c,PATIENT,first));
        check(c.roster.valid(c)&&co.injured()==5&&co.occupied(c)==slots&&pay>c.wages(),"invalid patients");
        int quote=co.wardTicket(c,PATIENT,first);
        c.command("ward",second,quote);c.command("ward",-1,quote);c.command("ward",first,-1);
        c.command("ward",first,quote^1);
        check(co.restored==0&&co.injured()==5&&c.gold==180,"changed patient accepted");
        c.gold--;c.command("ward",first,quote);
        check(co.restored==0&&c.gold==179,"old price accepted");
        c.gold++;c.command("ward",first,quote);c.command("ward",first,quote);
        act(c,PATIENT,first);act(c,PATIENT,1);act(c,PATIENT,Integer.MAX_VALUE);
        check(c.gold==171&&c.wages()==pay&&co.restored==1&&co.wounded[2]==1,"named charge or wage");
        check(c.roster.get(c,first).lastRecovery==c.day()&&c.roster.get(c,first).returns==1&&
            c.roster.get(c,second).status==Roster.WOUNDED&&c.roster.get(c,rider).status==Roster.WOUNDED,
            "changed a different soldier");
        pay=c.wagesWith(co.restoredPay(c,BULK,2));
        act(c,BULK,0);act(c,BULK,-1);act(c,BULK,5);act(c,BULK,Integer.MAX_VALUE);
        check(c.gold==171&&co.injured()==4,"silent clamping");
        c.gold=17;act(c,BULK,2);
        check(c.gold==17&&co.injured()==4&&co.available(c,BULK)==1,"partial charge");
        c.gold=171;c.here=-1;act(c,BULK,2);act(c,PATIENT,militia);
        c.here=1;c.domain.siege=0;act(c,PATIENT,militia);act(c,BULK,2);c.domain.siege=-1;
        check(c.gold==171&&co.injured()==4,"doctor outside settlement");
        act(c,BULK,2);
        check(c.gold==153&&co.injured()==2&&c.wages()==pay&&c.roster.get(c,rider).status==Roster.READY&&
            c.roster.get(c,second).status==Roster.READY&&c.roster.get(c,infantry).status==Roster.WOUNDED,"wrong triage");
        c.command("treat",0,0);
        check(co.injured()==0&&co.restored==5&&c.wages()==full&&co.occupied(c)==slots&&c.xp==xp&&
            c.gold==135&&c.gold+c.sites.get(1).cash==silver&&co.issued==14&&c.roster.valid(c),"legacy treatment");
        c.roster.recruit(c,0,1,0,"征兵");
        var recruit=c.roster.slot(c,0,c.troops[0]-1);
        int[] casualties={recruit.id,2};
        c.roster.field(casualties,casualties,null);
        c.roll.operationLoss(c,true,new int[]{2,0,0,0},2);
        int until=c.roll.cohort.until[1];
        act(c,PATIENT,2);act(c,PATIENT,3);
        check(co.injured(c)==2&&co.injured()==1&&c.gold==135&&until>c.day(),"treated a named comrade");
        act(c,PATIENT,recruit.id);act(c,PATIENT,2);act(c,BULK,1);
        check(co.injured(c)==1&&co.injured()==0&&c.gold==126&&c.roll.cohort.until[1]==until&&
            c.roster.get(c,2).status==Roster.WOUNDED&&c.roster.valid(c),"injury clock bypass");
        int[] troops=c.troops.clone();co.day(c,true);
        check(Arrays.equals(troops,c.troops)&&co.injured(c)==1,"daily recovery affected cohort");
    }
    private static void broker(){
        Campaign c=camp();var co=c.company;
        co.prisoners=8;c.sites.get(1).cash=37;
        int before=c.gold+c.sites.get(1).cash;
        check(co.available(c,REDEEM)==3&&co.exchangeNeed(c)==0,"wrong capacity");
        c.roll.cohort.status[0]=Cohort.CAPTURED;c.household.held=2;
        check(co.exchangeNeed(c)==4,"missing family or cohort reserve");
        int q=co.wardTicket(c,REDEEM,2);
        c.sites.get(1).cash--;c.command("ward",2,q);c.sites.get(1).cash++;
        c.command("ward",3,q);c.command("ward",2,q^1);
        for(int n:new int[]{0,-1,4,9,Integer.MAX_VALUE})act(c,REDEEM,n);
        for(int n:new int[]{0,-1,9,Integer.MAX_VALUE})act(c,RELEASE,n);
        c.here=2;act(c,REDEEM,1);c.here=1;
        check(co.prisoners==8&&co.pardoned==0&&co.ransomed==0&&c.gold==180,"invalid offer");
        c.command("ward",2,q);c.command("ward",2,q);
        check(co.prisoners==6&&co.ransomed==2&&c.gold==204&&c.sites.get(1).cash==13&&
            c.gold+c.sites.get(1).cash==before,"double ransom");
        c.command("ransom",0,0);
        check(co.prisoners==5&&co.ransomed==3&&c.gold==216&&c.sites.get(1).cash==1,"old ransom");
        c.here=-1;act(c,RELEASE,1);
        check(co.prisoners==4&&co.exchangeNeed(c)==4&&co.pardoned==1&&c.gold==216&&
            c.household.held==2&&c.roll.status(0)==Cohort.CAPTURED,"reserve consumed by preview");
    }
    private static void split(){
        Campaign c=camp();var co=c.company;c.tales.companion=5;
        for(int total=1;total<=16;total++)for(int batch=1;batch<=total;batch++){
            c.renown=3;c.morale=55;c.tales.links[5].trust=4;
            co.prisoners=total;
            int before=co.pardoned;
            while(co.prisoners>0){
                int n=Math.min(co.prisoners,batch),left=co.prisoners-n;
                int fame=co.releaseFame(c,n)+c.renown,morale=co.releaseMorale(c,n)+c.morale;
                int q=co.wardTicket(c,RELEASE,n);
                c.command("ward",n,q);c.command("ward",n,q);
                check(co.prisoners==left&&c.renown==fame&&c.morale==morale,"quoted reward differed");
                if(left>0)check(c.tales.links[5].trust==4&&c.morale==55,"shortcut friendship");
            }
            check(c.renown==3+Math.max(1,total/3)&&c.morale==57&&c.tales.links[5].trust==5&&
                co.pardoned-before==total,"split reward "+total+"/"+batch);
        }
        c.morale=99;c.renown=99;co.prisoners=8;
        check(co.releaseFame(c,8)==1&&co.releaseMorale(c,8)==1,"clamped reward");
        act(c,RELEASE,2);c.command("pardon",0,0);
        check(c.morale==100&&c.renown==100&&co.prisoners==0,"legacy remainder");
        c.morale=10;c.renown=10;co.prisoners=5;
        act(c,RELEASE,3);co.prisoners=0; // party defeated or exchanged
        check(co.capture(c,4)==1,"new escort");
        act(c,RELEASE,1);
        check(c.morale==12&&c.renown==12&&co.prisoners==0,"previous escort leaked");
    }
    public static void main(String[] args){
        doctor();broker();split();
        System.out.println("WardChecks "+checks+" passed");
    }
}

package cn.blockcrown.sim;

import java.util.Arrays;
import java.lang.reflect.Method;
import static cn.blockcrown.sim.Spoils.*;
import static cn.blockcrown.sim.Smithy.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** Verify one and only one use of the separately gathered broken kit. */
public final class SpoilsChecks {
    private static int checks,loads;
    private static Object gson;
    private static Method encode,decode;
    private static void check(boolean value,String what){checks++;if(!value)throw new AssertionError(what);}
    private static String json(Object c){
        try{return gson==null?"":(String)encode.invoke(gson,c);}
        catch(Exception err){throw new AssertionError(err);}
    }
    private static Campaign load(Campaign c){
        check(c.spoils.valid(c)&&c.fieldRecord.valid(),"persist "+c.message);
        if(gson==null)return c;
        try{
            String text=json(c);Campaign d=(Campaign)decode.invoke(gson,text,Campaign.class);
            check(text.equals(json(d))&&d.spoils.valid(d)&&d.fieldRecord.valid(),"load "+c.message);loads++;return d;
        }catch(Exception err){throw new AssertionError(err);}
    }
    private static void battle(Campaign c,int size,boolean won){
        int id=-1;
        for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==1&&c.parties.get(i).count>0){id=i;break;}
        check(id>=0,"missing band");
        c.encounter=id;c.parties.get(id).count=size;
        c.finishBattle(won,new int[4]);
        check(c.fieldRecord.present()&&c.fieldRecord.valid()&&c.fieldRecord.won()==won,"report");
    }
    private static Campaign win(int enemy){
        var c=Campaign.create(143748);
        check(c.spoils.valid(c)&&!c.spoils.pending(c)&&!c.spoils.offer(c,PACK).enabled(),"empty");
        c.roster.recruit(c,1,5,0,"征兵");
        c.roster.recruit(c,2,3,0,"征兵");
        c.roster.recruit(c,3,2,0,"征兵");
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).town){c.here=i;break;}
        c.halt();c.gold=600;c.xp=40;
        Arrays.fill(c.cargo,0);
        battle(c,enemy,true);
        check(c.spoils.pending(c)&&c.fieldRecord.opponents()==enemy,"victory");
        check(c.company.friendly(c),"home");
        return c;
    }
    private static void deny(Campaign c,int n,int stamp){
        int amount=c.load(),money=c.gold,spirit=c.morale,mode=c.spoils.choice();
        String before=json(c);c.command("spoils",n,stamp);
        check(before.equals(json(c))&&c.load()==amount&&c.gold==money&&c.morale==spirit&&mode==c.spoils.choice(),"failed guard "+n);
    }
    private static Campaign use(Campaign c,int n){
        var q=c.spoils.offer(c,n);
        check(q.enabled(),"locked "+q);
        var r=c.fieldRecord;var receipt=json(r);
        deny(c,n,q.seal()+1);
        c.command("spoils",n,q.seal());
        check(c.spoils.valid(c)&&!c.spoils.pending(c)&&c.spoils.choice()==n,"use "+n);
        check(receipt.equals(json(c.fieldRecord)),"rewrote field summary");
        String text=c.spoils.receipt(c);
        check(!text.isBlank()&&c.spoils.day()==c.day(),"missing receipt");
        if(n==PACK||n==STORE){
            String bins="铁锭 "+c.spoils.iron(r)+" 份、原木 "+c.spoils.wood(r)+" 份、皮革 "+c.spoils.hides(r)+" 份";
            check(bins.equals(c.spoils.contents(r)),"material units");
            check(text.equals(n==PACK?bins:c.sites.get(c.here).name+"入库，"+bins),"material receipt");
        }
        if(n==SHARE)check(text.equals("士气 +"+q.morale()+" 点"),"actual morale points");
        deny(c,n,q.seal());
        c=load(c);
        check(text.equals(c.spoils.receipt(c)),"receipt changed");
        for(int i=PACK;i<=LAST;i++){
            var fresh=c.spoils.offer(c,i);
            check(!fresh.enabled(),"reload allowed repeat");
            deny(c,i,fresh.seal());
        }
        return c;
    }
    private static void materials(){
        for(int enemy:new int[]{1,2,3,5,10,12,19,27,90}){
            var c=win(enemy);var s=c.spoils;var r=c.fieldRecord;
            int iron=s.iron(r),wood=s.wood(r),leather=s.hides(r);
            check(iron>=0&&iron<=3&&wood==1&&leather>=0&&leather<=2&&s.credit(r)<=40,"maximum");
            check((enemy>2)==(iron>0)&&(enemy>=5)==(leather>0),"small encounters");
            int start=c.load(),cash=c.gold;
            c=use(load(c),PACK);
            check(c.load()==start+s.burden(r)&&c.cargo[IRON]==iron&&c.cargo[WOOD]==wood&&c.cargo[HIDE]==leather&&
                c.gold==cash,"cargo");
            if(enemy>=12){
                var quote=c.smithy.quote(c,MAKE,0);
                check(quote.allowed(),"bars unable to forge");
                int[] stock=c.sites.get(c.here).stock.clone();
                c.command("smith",quote.packet(),quote.seal());
                check(c.smithy.forged()==1&&c.cargo[IRON]==iron-2&&c.cargo[WOOD]==wood-1&&c.cargo[HIDE]==leather-2&&
                    Arrays.equals(stock,c.sites.get(c.here).stock),"local materials charged twice");
            }
        }
    }
    private static void logistics(){
        var c=win(17);var s=c.spoils;int before=c.gold;
        c.cargo[1]=c.capacity()-c.load();
        var q=s.offer(c,PACK);check(!q.enabled(),"overweight");deny(c,PACK,q.seal());
        c.cargo[1]-=s.burden(c.fieldRecord);
        check(s.offer(c,PACK).enabled(),"exact fit");
        int number=c.here;var site=c.sites.get(number);
        check(!s.offer(c,STORE).enabled(),"not our fief");
        site.lord=Dominion.HOLDER;var id=s.offer(c,STORE);
        check(id.enabled(),"own fief");
        int old=site.stock[IRON];site.stock[IRON]+=site.space(IRON);
        check(!s.offer(c,STORE).enabled(),"warehouse full");deny(c,STORE,id.seal());
        site.stock[IRON]=old;c.here=-1;deny(c,STORE,id.seal());c.here=number;
        c.domain.siege=number;deny(c,STORE,id.seal());c.domain.siege=-1;
        int[] goods=c.cargo.clone(),stock=site.stock.clone();int money=site.cash;
        stock[IRON]+=s.iron(c.fieldRecord);stock[WOOD]+=s.wood(c.fieldRecord);stock[HIDE]+=s.hides(c.fieldRecord);
        c=use(c,STORE);site=c.sites.get(number);
        check(Arrays.equals(c.cargo,goods)&&Arrays.equals(site.stock,stock)&&c.gold==before&&site.cash==money,"transfer");
        site.lord=-1;c.here=-1;
        check(c.spoils.valid(c)&&c.spoils.receipt(c).contains(site.name),"lost fief, historical receipt");
        c=win(25);c.morale=100;check(!c.spoils.offer(c,SHARE).enabled(),"full spirits");
        c.morale=99;var share=c.spoils.offer(c,SHARE);
        int load=c.load();c=use(c,SHARE);
        check(share.morale()==1&&c.morale==100&&load==c.load(),"capped morale");
    }
    private static void kit(){
        for(int arm=0;arm<4;arm++){
            var c=win(24);int n=KIT+arm;
            var s=c.spoils;var q=s.offer(c,n);
            check(q.enabled(),"arm "+arm);
            int cost=Company.COST[arm]-s.discount(c.fieldRecord,arm);
            check(q.silver()==cost&&cost>=Company.COST[arm]/2&&q.experience()==Company.TRAIN[arm],"kit price");
            int town=c.here;
            c.here=-1;deny(c,n,q.seal());c.here=town;
            c.gold=cost-1;deny(c,n,q.seal());c.gold++;
            c.xp=Company.TRAIN[arm]-1;deny(c,n,q.seal());c.xp++;
            int money=c.sites.get(town).cash;
            int wages=c.wagesWith(c.company.defaultPaid(c,arm));
            c=use(c,n);
            check(c.company.owns(arm)&&c.company.uses(arm)&&c.sites.get(town).cash==money+cost&&
                c.gold==0&&c.xp==0&&c.wages()==wages,"issue");
            c.command("issue",arm,0);
            check(c.company.owns(arm)&&!c.company.uses(arm)&&c.spoils.valid(c),"unissued receipt");
            battle(c,13,true);
            check(c.spoils.choice()==0&&!c.spoils.offer(c,n).enabled(),"two contracts");
            deny(c,n,q.seal());
        }
    }
    private static void lifetime(){
        var c=win(15);var s=c.spoils;var q=s.offer(c,PACK);
        for(int i:new int[]{0,-5,LAST+1,Integer.MIN_VALUE,Integer.MAX_VALUE})deny(c,i,q.seal());
        int place=c.here;c.here=-1;deny(c,PACK,q.seal());c.here=place;
        c.time+=PER_DAY;deny(c,PACK,q.seal());
        c.time+=PER_DAY;check(s.pending(c),"early expiration");
        c.time+=PER_DAY;check(!s.pending(c),"expired still pending");
        deny(c,PACK,s.offer(c,PACK).seal());
        c=win(15);q=c.spoils.offer(c,PACK);
        battle(c,15,true);deny(c,PACK,q.seal());
        check(c.spoils.pending(c),"new pile");
        battle(c,12,false);
        check(!c.spoils.pending(c)&&c.spoils.burden(c.fieldRecord)==0,"defeat");
        for(int i=PACK;i<=LAST;i++)deny(c,i,c.spoils.offer(c,i).seal());
    }
    public static void main(String[] args)throws Exception{
        try{
            var cls=Class.forName("com.google.gson.Gson");gson=cls.getConstructor().newInstance();
            encode=cls.getMethod("toJson",Object.class);decode=cls.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException absent){System.out.println("Gson unavailable");}
        materials();logistics();kit();lifetime();
        System.out.println("SPOILS_OK checks="+checks+" loads="+loads);
    }
}

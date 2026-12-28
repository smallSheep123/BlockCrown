package cn.blockcrown.sim;

import java.util.Arrays;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.util.HashSet;
import static cn.blockcrown.sim.Smithy.*;
import static cn.blockcrown.sim.Campaign.*;

/** Verify all assemblies, receipts, changing markets, inventory and stale quotes. */
public final class SmithChecks {
    private static int tests,saves;
    private static Object gson;
    private static Method encode,decode;
    private static void check(boolean value,String what){
        tests++;
        if(!value)throw new AssertionError(what);
    }
    private static String json(Campaign c){
        try{return gson==null?"":(String)encode.invoke(gson,c);}
        catch(Exception err){throw new AssertionError(err);}
    }
    private static Campaign load(Campaign c){
        check(c.smithy.valid(c),"persist "+c.message);
        if(gson==null)return c;
        try{
            String text=json(c);
            Campaign d=(Campaign)decode.invoke(gson,text,Campaign.class);
            check(text.equals(json(d))&&d.smithy.valid(d),"load "+c.message);saves++;return d;
        }catch(Exception err){throw new AssertionError(err);}
    }
    private static Campaign base(){
        Campaign c=Campaign.create(143748);c.gold=12000;c.halt();
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).town){c.here=i;break;}
        Arrays.fill(c.cargo,0);return c;
    }
    private static Site town(Campaign c){return c.sites.get(c.here);}
    private static void use(Campaign c,Quote q){
        check(q!=null&&q.allowed(),"blocked "+q);
        int cash=c.gold+town(c).cash;
        c.command("smith",q.packet(),q.seal());
        check(c.smithy.valid(c)&&cash==c.gold+town(c).cash,"post "+c.message);
        int m=c.smithy.forged(),g=c.gold,s=c.smithy.worn(),r=c.smithy.history().size();
        c.command("smith",q.packet(),q.seal());
        check(m==c.smithy.forged()&&c.gold==g&&s==c.smithy.worn()&&r==c.smithy.history().size(),"duplicate "+q);
    }
    private static void stale(Campaign c,Quote q){
        String before=json(c);int g=c.gold,qty=c.load(),n=c.smithy.forged();
        c.command("smith",q.packet(),q.seal());
        check(g==c.gold&&qty==c.load()&&n==c.smithy.forged()&&before.equals(json(c)),"stale "+q);
    }
    private static void variations()throws Exception{
        HashSet<String> shapes=new HashSet<>();
        for(int form=0;form<FORMS;form++){
            Campaign c=base();
            var h=c.smithy;var t=town(c);
            check(h.grade()==0&&h.held()==null&&h.worn()<0&&h.heat(c)==5,"initial");
            c.cargo[IRON]=1;c.cargo[WOOD]=1;
            var q=h.quote(c,MAKE,form);
            var w=q.weapon();int[] before=t.stock.clone();
            check(w.form()==form&&w.type()==form/8&&shapes.add(w.type()+" "+w.details()),"shape");
            check(w.edge()>0&&w.tempo()>=-25&&w.speed()>65&&w.distance()>=300&&w.distance()<=515,"stats "+form);
            int price=w.fee();
            for(int g:new int[]{IRON,WOOD,HIDE}){
                int n=g==IRON?w.iron():g==WOOD?w.wood():w.hide();
                for(int j=0;j<n-c.cargo[g];j++)price+=t.price(g,t.stock[g]-j,true);
            }
            int old=c.gold,original=c.gear.worn[4],own=c.gear.own[4];use(c,q);
            check(price==q.cost()&&c.gold==old-price&&c.load()==0&&w.equals(h.get(0)),"cost");
            check(t.stock[IRON]==before[IRON]-w.iron()+1&&t.stock[WOOD]==before[WOOD]-w.wood()+1&&
                t.stock[HIDE]==before[HIDE]-w.hide(),"stock");
            check(h.heat(c)==5-w.heat()&&h.forged()==1,"heat");
            use(c,h.quote(c,CARRY,0));c=load(c);h=c.smithy;
            check(w.equals(h.held())&&h.blade(c)==w.type()&&h.strength()>0&&h.weaponName(c).equals(w.name()),"wear");
            check(!h.quote(c,SMELT,0).allowed()&&!h.quote(c,CARRY,0).allowed(),"no smelting in hand");
            c.command("wear",1,0);check(h.held()!=null,"changed tunic");
            c.command("wear",4,15);check(h.held()!=null&&c.gear.own[4]==own,"fake gear");
            c.command("wear",4,original);check(h.held()==null&&h.blade(c)==original&&h.strength()==0,"regular gear");
            use(c,h.quote(c,CARRY,0));use(c,h.quote(c,PUT_BACK,0));
            c.cargo[0]=c.capacity();
            check(!h.quote(c,SMELT,0).allowed(),"full baggage");
            c.cargo[0]=0;use(c,h.quote(c,SMELT,0));
            check(h.space()==0&&c.cargo[IRON]==w.recoverIron()&&c.cargo[WOOD]==w.recoverWood()&&c.cargo[HIDE]==0,"recovery");
            c.time+=24*PER_HOUR;check(h.heat(c)==h.limit(),"rest");
            load(c);
        }
    }
    private static void commissions(){
        Campaign c=base();var h=c.smithy;
        int before=c.gold,periods=12;long seed=c.random;
        for(int j=0;j<periods;j++){
            Site s=town(c);s.cash=1800;Arrays.fill(s.stock,16);
            int rank=h.grade();
            var offer=h.offer(c);var w=offer.sample();
            check(offer.period()==j+1&&!offer.closed(),"period "+j);
            int accepted=0;
            for(int f=0;f<FORMS;f++){
                Quote q=h.quote(c,ORDER,f);if(q.allowed())accepted++;
                check(q.allowed()==(w.form()==f||offer.alternate()==f),"wrong offer");
                if(offer.alternate()==f)check(q.pay()==offer.pay(w)-20,"premium");
            }
            check(accepted==2&&w.grade()==rank,"accepted parts");
            var bill=h.quote(c,ORDER,w.form());int bank=c.gold;
            if(j%2==0)use(c,bill);
            else{
                use(c,h.quote(c,MAKE,w.form()));var held=h.quote(c,HAND_IN,0);
                use(c,h.quote(c,CARRY,0));stale(c,held);check(!h.quote(c,HAND_IN,0).allowed(),"worn");
                use(c,h.quote(c,PUT_BACK,0));use(c,h.quote(c,HAND_IN,0));
            }
            check(c.gold==bank+bill.pay()-bill.cost()&&h.orders()==j+1&&h.space()==0,"wallet");
            check(h.offer(c).closed()&&!h.quote(c,ORDER,w.form()).allowed(),"closed");
            c=load(c);h=c.smithy;
            check(h.offer(c).closed(),"closed after save");
            int kind=w.type();c.time+=PERIOD*PER_DAY;
            check(h.offer(c).sample().type()!=kind&&c.random==seed,"rotating offers");
        }
        check(c.gold>before&&h.points()==24&&h.grade()==2&&h.limit()==7&&h.history().size()==12,"master");
    }
    private static void rejection(){
        Campaign c=base();var h=c.smithy;
        int at=c.here;var qa=h.quote(c,MAKE,7);int q=qa.cost();
        c.gold=q-1;stale(c,qa);c.gold=q;
        c.cargo[IRON]++;stale(c,qa);c.cargo[IRON]--;
        int prev=town(c).stock[IRON];town(c).stock[IRON]=0;
        stale(c,qa);town(c).stock[IRON]=prev;
        c.here=-1;stale(c,qa);
        for(int i=0;i<c.sites.size();i++)if(i!=at){
            c.here=i;stale(c,qa);
            if(!town(c).town)check(h.offer(c)==null&&h.quote(c,MAKE,7).allowed()==false,"village");
        }
        c.here=at;c.domain.siege=at;stale(c,qa);c.domain.siege=-1;
        c.encounter=0;stale(c,qa);c.encounter=-1;
        c.time+=PER_DAY;stale(c,qa);
        c.gold=9999;
        var offer=h.offer(c);var order=h.quote(c,ORDER,offer.sample().form());
        town(c).cash=order.pay()-1;
        stale(c,order);town(c).cash=1500;
        c.time+=PER_DAY*PERIOD;stale(c,order);
        use(c,h.quote(c,MAKE,1));
        check(h.heat(c)==2&&h.rest(c,3)==3,"cooling");
        check(!h.quote(c,MAKE,1).allowed(),"too soon");c.time+=3*PER_HOUR-1;
        check(!h.quote(c,MAKE,1).allowed()&&h.rest(c,3)==1,"one tick");c.time++;
        use(c,h.quote(c,MAKE,1));
        for(int i=2;i<SLOTS;i++){c.time+=PER_DAY;use(c,h.quote(c,MAKE,i));}
        c.time+=PER_DAY;check(h.space()==-1&&!h.quote(c,MAKE,0).allowed(),"rack full");
        use(c,h.quote(c,ORDER,h.offer(c).sample().form()));
        c=load(c);h=c.smithy;String before=json(c);
        for(int p:new int[]{Integer.MIN_VALUE,-1,0,1,63,64+24,128+25,192+5,254,333,400,448,Integer.MAX_VALUE})
            c.command("smith",p,Integer.MAX_VALUE);
        check(before.equals(json(c)),"invalid command");
    }
    private static void corrupt()throws Exception{
        Campaign c=base();var h=c.smithy;
        use(c,h.quote(c,MAKE,0));
        Field f=Smithy.class.getDeclaredField("rack");f.setAccessible(true);
        var list=(Weapon[])f.get(h);var w=list[0];
        for(Weapon bad:new Weapon[]{null,new Weapon(-1,0,c.day(),c.here),new Weapon(24,0,1,c.here),
                new Weapon(0,1,1,c.here),new Weapon(0,0,0,c.here),new Weapon(0,0,1,-1)}){
            list[0]=bad;check(!h.valid(c),"bad item "+bad);
        }
        list[0]=w;check(h.valid(c),"restore");
        f=Smithy.class.getDeclaredField("supplied");f.setAccessible(true);
        ((int[])f.get(h))[c.here]=1;check(!h.valid(c),"bad offer");
    }
    public static void main(String[] args)throws Exception{
        try{
            var cls=Class.forName("com.google.gson.Gson");gson=cls.getConstructor().newInstance();
            encode=cls.getMethod("toJson",Object.class);decode=cls.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException absent){System.out.println("Gson unavailable");}
        variations();commissions();rejection();corrupt();
        System.out.println("SMITH_OK checks="+tests+" forms="+FORMS+" commissions=12 reloads="+saves);
    }
}

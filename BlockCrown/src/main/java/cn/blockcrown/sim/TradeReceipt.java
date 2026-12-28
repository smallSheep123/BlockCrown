package cn.blockcrown.sim;

/**
 * One actual return per carrier. These receipts are read-only balances, never
 * spendable purses or inventory. In particular an estimate is not revenue and
 * a crate kept by the player is not a sale. Null is a valid pre-ledger save.
 */
public final class TradeReceipt {
    private TradeReceipt(){}
    private static boolean commodity(int good){return good>=0&&good<Campaign.GOODS.length;}
    private static boolean batch(int count,int amount,int max){
        return count>=0&&count<=max&&amount>=count&&amount<=34*count;
    }
    private static boolean place(Campaign c,int i){return i>=0&&i<c.sites.size();}

    public record Road(int day,int from,int to,int item,int sent,int cost,int fee,int estimate,
                       int sold,int revenue,int lost,int stolen,int ordered,int bought,int paid,
                       int missing,int resale,int stock,boolean closed,boolean guarded){
        /** The price already includes the carter's fee. A return purchase
         * consumes the actual proceeds once; any later resale is extra. */
        public int net(){return revenue-stolen+resale-cost-paid;}
        public int kept(){return bought>0?ordered:item;}
        public int lostCargo(){return lost+missing;}
        public int remainder(){return bought>0?bought-missing:sent-sold-lost;}
        boolean valid(Campaign c){
            if(day<1||day>c.day()||!place(c,from)||!place(c,to)||from==to||!commodity(item)||
               sent<1||!batch(sent,cost-fee,Enterprise.LOAD)||fee<4||fee>40||
               estimate!=0&&!batch(sent,estimate,Enterprise.LOAD)||!batch(sold,revenue,sent)||
               lost<0||lost>sent-sold||stolen<0||stolen>revenue-paid||
               !batch(bought,paid,Enterprise.LOAD)||missing<0||missing>bought||
               closed&&sold>0||stock<0||stock>remainder()||resale<0||resale>34*(remainder()-stock))return false;
            return bought>0?commodity(ordered)&&ordered!=item&&sent==sold+lost&&sold>0:ordered==-1;
        }
    }

    /**
     * Day zero denotes goods under way. Auto-bought consignments carry their
     * actual invoice. A mixed or inherited personal load has no known basis,
     * so cost zero must never be shown as a profit on the full cargo value.
     */
    public record Sea(int trip,int day,int from,int to,int item,int sent,int cost,int expected,
                      int estimate,int sold,int revenue,int lost,int unloaded,boolean returned,boolean closed){
        public boolean priced(){return cost>0;}
        public int stock(){return sent-sold-lost-unloaded;}
        public int port(){return returned?from:to;}
        public int net(){return revenue-cost;}
        public int expectedNet(){return estimate-cost;}
        static Sea load(int trip,int from,int to,Naval.Offer q,int basis){
            return new Sea(trip,0,from,to,q.good(),q.quantity(),basis,q.accepted(),q.income(),0,0,0,0,false,false);
        }
        Sea land(Campaign c,boolean back,boolean barred,int survivors){
            return new Sea(trip,c.day(),from,to,item,sent,cost,expected,estimate,0,0,sent-survivors,0,back,closed||barred);
        }
        Sea refused(){
            return new Sea(trip,0,from,to,item,sent,cost,expected,estimate,0,0,0,0,false,true);
        }
        Sea dispose(int quantity,int cash){
            boolean sale=cash>0;
            return new Sea(trip,day,from,to,item,sent,cost,expected,estimate,sold+(sale?quantity:0),revenue+cash,
                           lost,unloaded+(sale?0:quantity),returned,closed);
        }
        boolean valid(Campaign c,int trips){
            return trip>=1&&trip<=trips&&day>=0&&day<=c.day()&&place(c,from)&&place(c,to)&&from!=to&&
                Naval.port(from)&&Naval.port(to)&&commodity(item)&&sent>=1&&sent<=28&&
                (cost==0||batch(sent,cost,28))&&batch(expected,estimate,sent)&&batch(sold,revenue,sent)&&
                lost>=0&&lost<=sent&&unloaded>=0&&unloaded<=sent&&stock()>=0&&
                (day>0||sold+lost+unloaded==0&&!returned);
        }
    }
}

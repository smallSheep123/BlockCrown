package cn.blockcrown.sim;

import static cn.blockcrown.sim.Entrenchment.*;

public final class EntrenchmentChecks {
    private static int total;
    private static void check(boolean b,String what){total++;if(!b)throw new AssertionError(what);}
    private static void layout(){
        var flat=choose(0,0,(x,z)->143);
        check(flat!=null&&flat.z()==8&&flat.wing()==2&&flat.y()==143,"survey");
        for(int i=-10;i<=10;i++)check(flat.at(i,143,8)==(Math.abs(i)<=2),"only temporary rail");
        for(int bad:new int[]{-1,1}){
            check(choose(0,0,(x,z)->x*bad==3?CLOSED:143)==null,"no second lane");
            check(choose(0,0,(x,z)->x*bad==3?147:143)==null,"cliff");
            var narrow=choose(0,0,(x,z)->x*bad==4?CLOSED:143);
            check(narrow!=null&&narrow.wing()==1,"short timber fallback");
        }
        check(choose(0,0,(x,z)->z%3==1?CLOSED:140)==null,"obstructed");
        var alternate=choose(0,0,(x,z)->z==8?CLOSED:140);
        check(alternate==null,"must survey the whole bypass");
        for(int dx=-6;dx<=6;dx++)for(int n=0;n<100;n++){
            int lane=flat.bypass(n,dx+.5);
            check(Math.abs(lane)>=3&&Math.abs(lane)<=4,"safe flank");
            if(Math.abs(dx)>0)check(dx*lane>0,"do not cross a file");
        }
    }
    private static void terrain(){
        int real=0,full=0;
        for(long seed:new long[]{143748,143749,1,2026}){
            var world=Terrain.atlas(seed);
            for(var p:Realm.PLACES)if(p.town()){
                int x=p.bx(),z=p.bz()-Realm.WALL;
                Ground survey=(bx,bz)->{
                    var col=world.column(bx,bz);
                    if(col.flooded()||col.span())return CLOSED;
                    int height=col.floor();
                    // Raised street treads must not be replaced by a barricade.
                    if(Math.abs(bx-x)<=3&&(world.column(bx,bz-1).floor()==height+1||
                            world.column(bx,bz+1).floor()==height+1))return CLOSED;
                    return height+1;
                };
                var line=choose(x,z,survey);
                full++;
                if(seed==143748&&p==Realm.PLACES[1])check(line!=null,"test castle has no clean approach");
                if(line==null)continue;
                real++;
                check(line.z()-z>=6&&line.z()-z<=10,"between crest and gate");
                for(int i=-line.wing();i<=line.wing();i++)
                    check(survey.feet(line.x()+i,line.z())==line.y(),"level post");
                for(int side:new int[]{-1,1})for(int j=1;j<=2;j++)for(int k=-2;k<=2;k++){
                    int y=survey.feet(x+side*(line.wing()+j),line.z()+k);
                    check(y!=CLOSED&&Math.abs(y-line.y())<=1,"impassable side");
                }
            }
        }
        check(real>0,"no castles");
        System.out.println("ENTRENCHMENT_ATLAS clear="+real+" safeFallback="+(full-real));
    }
    private static void assembly(){
        var b=new Barrier();
        check(!b.up()&&!b.hit(20)&&b.start(11)&&!b.start(14),"one commission");
        check(!b.finish(35,true)&&b.building()&&b.progress(35)<100,"premature");
        b.cancel();check(!b.finish(100,true)&&b.start(106),"interrupt");
        check(!b.finish(106+BUILD,false)&&b.available()&&!b.up(),"occupied space");
        check(b.start(176)&&b.finish(176+BUILD,true)&&!b.available()&&b.up(),"build");
        for(int i=0;i<3;i++)check(!b.hit(14)&&b.up(),"gradual destruction");
        check(b.hit(14)&&!b.up()&&!b.start(300)&&!b.hit(14),"no second stock");
        var a=new Barrier();
        a.start(10);a.finish(10+BUILD,true);
        check(!a.hit(26)&&a.hit(26),"axe");
    }
    private static void blaze(){
        for(int t=0;t<=BURN;t++){
            Fire spare=new Fire();spare.light(57);
            check(spare.canRescue(57+t)==(t+DOUSE<BURN),"last chance");
            check(spare.start(57+t)==(t<BURN)&&!spare.canRescue(57+t),"one sandbag");
        }
        for(int i=0;i<64;i++){
            double dx=4*Math.sin(i),dz=4*Math.cos(i);
            check(Hoarding.crossesFire(dx,0,dz,-dx,0,-dz),"running through fire");
            check(!Hoarding.crossesFire(dx,3.5,dz,-dx,4,-dz),"different level");
            check(!Hoarding.crossesFire(dx,-.5,dz,-dz,.5,dx),"tangent");
            check(Hoarding.crossesFire(dx,-1,dz,dx*.6,0,dz*.6),"unsafe crank");
        }
        check(Hoarding.crossesFire(0,0,0,0,0,0)&&!Hoarding.crossesFire(3,0,0,3,0,0),"stationary");
        var f=new Fire();
        check(!f.hot()&&!f.start(1)&&f.sand(),"no false alarms");
        f.light(8);
        check(f.start(11)&&!f.start(12),"one worker");
        check(f.tick(25)==0&&!f.finish(25),"dousing takes time");
        f.stop();
        check(f.sand()&&!f.finish(50)&&f.tick(30)==5&&f.tick(30)==0,"interrupted");
        check(f.start(35)&&!f.finish(35+DOUSE-1)&&f.finish(35+DOUSE),"full douse");
        check(!f.hot()&&!f.sand()&&f.tick(80)==0,"extinguished");
        f.light(95);
        check(!f.start(98),"no second bucket");
        int damage=0;
        for(int t=95;t<300;t++)damage+=f.tick(t);
        check(!f.hot()&&damage==20,"limited heat");
        f=new Fire();f.light(0);f.light(21);
        check(f.tick(22)==5,"relight cannot reset damage");
        check(f.start(125)&&!f.finish(125+DOUSE)&&f.tick(125+DOUSE)==0&&f.sand(),"burned out naturally");
    }
    public static void main(String[] args){
        layout();assembly();blaze();terrain();
        System.out.println("ENTRENCHMENT_OK checks="+total);
    }
}

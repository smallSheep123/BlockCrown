package cn.blockcrown.sim;

import java.util.ArrayList;

public final class MusterChecks {
    private static int checks,parties,cells,surveys;
    private static void ok(boolean b,String why){
        if(!b)throw new AssertionError(why+" at "+checks);
        checks++;
    }
    private static final Muster.Ground FLAT=(x,z,m)->90;
    private static int r2(Muster.Place p){return p.x()*p.x()+p.z()*p.z();}
    private static void islands(){
        Muster m=new Muster(0,90,0,FLAT);
        var horse=m.claim(3,90,-1,true);
        var bow=m.claim(0,90,0,false);
        ok(r2(bow)>=4&&r2(bow)<=9,"solo archer");
        ok(r2(horse)==10&&horse.mounted(),"personal horse");
        ok(m.claim(2,90,0,false).z()!=0||bow.x()!=2,"share a square");
        for(boolean mounted:new boolean[]{false,true}){
            m=new Muster(0,90,0,(x,z,h)->Math.abs(x)==1||Math.abs(z)==1?Muster.CLOSED:90);
            ok(m.claim(0,90,0,mounted)==null,"water gap");
            m=new Muster(0,90,0,(x,z,h)->x==1&&z==0?91:Muster.CLOSED);
            var ledge=m.claim(0,90,0,mounted);
            ok(ledge.x()==1&&ledge.y()==91,"one reachable step");
            m=new Muster(0,90,0,(x,z,h)->x==1&&z==0?92:Muster.CLOSED);
            ok(m.claim(0,90,0,mounted)==null,"cannot jump a two-block wall");
            m=new Muster(0,90,0,(x,z,h)->z==0&&x>=0?90+x:Muster.CLOSED);
            var path=m.claim(0,90,0,mounted);
            ok(path.x()==2&&path.y()==92,"steps");
            m=new Muster(0,90,0,(x,z,h)->h?Muster.CLOSED:90);
            ok(m.claim(0,90,0,true)==null&&m.claim(0,90,0,false)!=null,"dismount under canopy");
        }
        m=new Muster(0,90,0,(x,z,h)->90);
        ok(m.claim(0,110,0,false).y()==110,"separate floors");
    }
    private static void muster(int count,int heading,int kind){
        double a=heading*Math.PI/4;
        boolean narrow=kind==3;
        var plan=new FieldPlan(0,0,Math.sin(a),Math.cos(a),narrow?3:9,narrow);
        Muster.Ground surface=(x,z,h)->{
            surveys++;
            if(narrow&&Math.abs(x*plan.dz()-z*plan.dx())>2.65)return Muster.CLOSED;
            return 90+Math.floorDiv(x,6);
        };
        var m=new Muster(0,90,0,surface);
        var places=new ArrayList<Muster.Place>();
        int side=narrow?2:3;
        int x=plan.bx(side,-1),z=plan.bz(side,-1);
        places.add(m.claim(x,surface.floor(x,z,true),z,true));
        int files=Math.min(plan.files(),count);
        for(int j=0;j<count;j++){
            int role=switch(kind){
                case 0->2;
                case 1->3;
                default->j%5==4&&!narrow?3:j%3==0?2:1;
            };
            boolean riding=role==3;
            double lane=(j%files-(files-1)*.5)*(narrow?1.65:1.99);
            double depth=3-(j/files)*2.29-(role==2?3:0);
            x=plan.bx(lane,depth);z=plan.bz(lane,depth);
            int y=surface.floor(x,z,riding);
            ok(y!=Muster.CLOSED,"bad fixture");
            var p=m.claim(x,y,z,riding);
            ok(p!=null,"no room");
            ok(r2(p)>=4&&p.y()==surface.floor(p.x(),p.z(),riding),"hero or obstacle");
            for(var q:places){
                int dx=Math.abs(p.x()-q.x()),dz=Math.abs(p.z()-q.z());
                ok(dx!=0||dz!=0,"stacked soldiers");
                if(riding&&q.mounted())ok(dx>1||dz>1,"stacked horses");
            }
            places.add(p);cells++;
        }
        parties++;
    }
    public static void main(String[] args){
        islands();
        for(int angle=0;angle<8;angle++)for(int kind=0;kind<4;kind++)
            for(int n=1;n<=40;n++)muster(n,angle,kind);
        System.out.println("MUSTER_OK parties="+parties+" cells="+cells+" probes="+surveys+" checks="+checks);
    }
}

package cn.blockcrown.sim;

/** The campaign grid, the chunk generator and the distant forest share seed-independent
 * geographical bands. Neither an occupation nor a change of season can move a road or a tree.
 * The fractional part of the sample controls the fade through the foothills. */
public final class Provinces {
    private Provinces(){}
    public static final int VALE=0,FROST=1,COAST=2,DUNES=3,COPSE=4;
    public static double sample(double x,double y){
        if(x<324&&y<247)return 0;
        double n=Terrain.noise(157,x,y,17)-.5;
        double west=x-352+29*n;
        if(y<276&&west>-18){
            double pass=112-y+19*n;
            if(pass>0)return encode(FROST,Math.min(pass,west+18),22);
            if(west>0&&y<266)return encode(COAST,Math.min(Math.min(-pass,west),266-y),24);
        }
        double south=y-265+21*n;
        if(south<=0)return 0;
        double river=x-198+31*n;
        return encode(river>0?DUNES:COPSE,Math.min(south,Math.abs(river)),26);
    }
    private static double encode(int zone,double depth,double width){
        double t=Math.min(1,Math.max(0,depth/width));
        return zone+.999*t*t*(3-2*t);
    }
    public static int at(int x,int z){
        double s=sample(Terrain.gridX(x),Terrain.gridY(z));
        return s-(int)s>.22?(int)s:VALE;
    }
    public static boolean pine(int zone,int y,int z,int roll){
        return zone==FROST||y>170||zone==VALE&&(y>132||z<-625||roll%9<3)||
            zone==COAST&&roll%5==1;
    }
    public static int density(int zone,int kind){
        return switch(kind){
            case Terrain.FOREST->zone==DUNES?31:zone==FROST?57:73;
            case Terrain.HIGH->zone==DUNES?3:15;
            default->zone==DUNES?2:6;
        };
    }
    public static int height(int zone,boolean pine,int roll){
        return pine?8+roll/9%8:zone==DUNES?6+roll/9%4:zone==COPSE?6+roll/9%6:5+roll/9%4;
    }
    public static boolean bloom(int zone,boolean pine,int roll){
        return !pine&&zone==COPSE&&roll%13<3;
    }
    public static boolean snow(int x,int z,int height){
        return height>90+Terrain.noise(177,x,z,41)*38;
    }
}

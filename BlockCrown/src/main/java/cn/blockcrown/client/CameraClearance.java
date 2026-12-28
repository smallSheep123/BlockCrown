package cn.blockcrown.client;

/** A short, vertical clearance around the rear camera. The player, terrain,
 * input and collision system are never moved. Pure geometry so the edge
 * cases can be checked without a running game. All coordinates relative to
 * the lens, y at the ground for units, upper chest for the player. */
final class CameraClearance {
    // Only a few allies can fit in the first two blocks of a view. Keep
    // their IDs for one frame, to release them a little farther out.
    private final int[] ids=new int[24];
    private final int[] seen=new int[24];
    private int size;
    private int frame;
    void reset(){size=0;frame=0;}
    void begin(){
        frame++;
        for(int i=size-1;i>=0;i--){
            if(frame-seen[i]<=1)continue;
            ids[i]=ids[--size];seen[i]=seen[size];
        }
    }
    boolean cut(int id,boolean horse,double height,double x,double y,double z,
                double px,double py,double pz){
        // Cheap rejection before the short list. Use the interpolated
        // position for both parts of a mounted pair, never its server box.
        if(x*x+z*z>9||y>2.6||y+height< -2.6)return false;
        int i=0;
        while(i<size&&ids[i]!=id)i++;
        if(i<size&&seen[i]==frame)return true;
        double margin=i<size?.16:0;
        double dist2=px*px+py*py+pz*pz;
        if(!(dist2>.16))return false;
        // Clip a short segment of the optical axis to the height of the
        // body, then find its nearest horizontal point. Steep overhead views
        // and a wall that has already pushed the camera forward both work.
        double from=0,to=Math.min(.38,(1.22+margin)/Math.sqrt(dist2));
        double bottom=y-.07-margin,top=y+height+margin;
        if(Math.abs(py)<1e-6){
            if(bottom>0||top<0)return false;
        }else{
            double a=bottom/py,b=top/py;
            from=Math.max(0,Math.min(a,b));
            to=Math.min(to,Math.max(a,b));
            if(from>to)return false;
        }
        double h2=px*px+pz*pz;
        // Never take a unit beyond the player out of view, even when the
        // camera backs into a wall and is closer than usual.
        if(h2>.16&&x*px+z*pz>=h2)return false;
        double t=h2<1e-9?from:Math.max(from,Math.min(to,(x*px+z*pz)/h2));
        double dx=x-px*t,dz=z-pz*t;
        double radius=(horse?1.04:.64)+margin;
        if(dx*dx+dz*dz>radius*radius)return false;
        if(i<ids.length){
            if(i==size)size++;
            ids[i]=id;seen[i]=frame;
        }
        return true;
    }
}

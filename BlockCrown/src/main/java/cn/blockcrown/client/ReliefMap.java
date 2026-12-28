package cn.blockcrown.client;

import cn.blockcrown.sim.Terrain;
import java.util.concurrent.CompletableFuture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Orthographic relief. A heading costs one mesh bake. Panning and zooming only move a quad. */
final class ReliefMap implements AutoCloseable {
    private static ReliefMap world;
    private final long seed;
    private final CompletableFuture<Mesh> mesh;
    private final ResourceLocation[] textures=new ResourceLocation[4];
    private final View[] views=new View[4];
    private record Sheet(View view,int[] pixels) {}
    private CompletableFuture<Sheet> task;
    private int baking;
    private View view;

    // The cache belongs to exactly one client world, including trips to and from
    // the field. Only immutable terrain and ordinary Java arrays go to the worker.
    static ReliefMap forSeed(long seed){
        if(world==null||world.seed!=seed){
            release();
            world=new ReliefMap(seed);
        }
        return world;
    }
    static void release(){
        if(world!=null)world.close();
        world=null;
    }
    private ReliefMap(long seed){
        this.seed=seed;
        mesh=CompletableFuture.supplyAsync(()->new Mesh(seed),net.minecraft.Util.backgroundExecutor());
        request(0);
    }
    private void request(int i){
        baking=i;
        task=mesh.thenApplyAsync(m->{
            var camera=new View(m,i);
            int[] pixels=camera.bake();
            for(int k=0;k<pixels.length;k++){
                int c=pixels[k];
                pixels[k]=(c&0xff00ff00)|(c&255)<<16|(c>>>16&255);
            }
            return new Sheet(camera,pixels);
        },net.minecraft.Util.backgroundExecutor());
    }
    // Keep the old, fully interactive view until the requested heading is complete.
    // Queue at most one CPU rasterization, even when Q/E are spammed.
    boolean ready(int heading){
        int i=heading&3;
        if(textures[i]!=null)return true;
        if(task==null)request(i);
        if(!task.isDone())return false;
        var sheet=task.join();
        task=null;
        if(i!=baking){request(i);return false;}
        View v=views[i]=sheet.view;
        var pixels=new NativeImage(v.w,v.h,false);
        for(int y=0,k=0;y<v.h;y++)for(int x=0;x<v.w;x++)pixels.setPixelRGBA(x,y,sheet.pixels[k++]);
        var texture=new DynamicTexture(pixels);
        texture.setFilter(true,false);
        textures[i]=Minecraft.getInstance().getTextureManager().register("blockcrown_relief",texture);
        return true;
    }

    double fitScale(int width, int height, int heading) {
        return views[heading & 3].fitScale(width, height);
    }

    void draw(GuiGraphics g, int left, int top, int width, int height, double centerX,
              double centerY, double pixelsPerCell, int heading) {
        int i = heading & 3;
        view = views[i];
        view.camera(left, top, width, height, centerX, centerY, pixelsPerCell);
        int w = view.w, h = view.h;
        // The exact same subpixel origin is used for the surface, pins, routes and cursor.
        float k = (float)(pixelsPerCell / View.P);
        g.pose().pushPose();
        g.pose().translate(view.left, view.top, 0);
        g.pose().scale(k, k, 1);
        g.blit(textures[i], 0, 0, 0f, 0f, w, h, w, h);
        g.pose().popPose();
    }

    int projectX(double x, double y) { return view.projectX(x, y); }
    int projectY(double x, double y) { return view.projectY(x, y); }
    int pick(int mx, int my) { return view.pick(mx, my); }
    double[] point(double x,double y){return view.point(x,y);}
    double[] worldDelta(double dx, double dy) { return view.worldDelta(dx, dy); }

    @Override public void close() {
        if(task!=null)task.cancel(false);
        mesh.cancel(false);
        for (int i = 0; i < textures.length; i++) {
            if (textures[i] != null) Minecraft.getInstance().getTextureManager().release(textures[i]);
            textures[i] = null;
        }
    }

    /** Integer coordinates are tile centres. Each tile contains eight triangles. */
    static final class Mesh {
        static final int W = Terrain.W, H = Terrain.H, NX = 2 * W + 1, NY = 2 * H + 1;
        static final double CX = (W - 1) * .5, CY = (H - 1) * .5;
        final int salt;
        final Terrain.Atlas atlas;
        final int[] terrain = new int[W * H];
        final double[] z = new double[NX * NY];
        final double[] shade = new double[z.length];

        Mesh(long seed) {
            salt = (int)(seed ^ (seed >>> 32));
            atlas=Terrain.atlas(seed);
            for(int i=0;i<terrain.length;i++)terrain[i]=atlas.land(i%W,i/W);
            for(int i=0;i<z.length;i++) {
                double x=(i%NX-1)*.5,y=(i/NX-1)*.5;
                double elevation=atlas.surface(x,y);
                z[i]=.06+Math.max(0,elevation-Terrain.SEA)*.015;
            }
            // A two-sweep distance envelope caps |dz/dx| and |dz/dy| at .51.
            // Even the steepest rear face projects monotonically at all four headings.
            for (int i = 0; i < z.length; i++) {
                if (i % NX != 0) z[i] = Math.min(z[i], z[i - 1] + .255);
                if (i >= NX) z[i] = Math.min(z[i], z[i - NX] + .255);
            }
            for (int i = z.length - 1; i >= 0; i--) {
                if (i % NX < NX - 1) z[i] = Math.min(z[i], z[i + 1] + .255);
                if (i + NX < z.length) z[i] = Math.min(z[i], z[i + NX] + .255);
            }
            // Round the axis-aligned distance ridges, retaining the same slope bound.
            double[] softened = new double[z.length];
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < z.length; i++) {
                    int u = i % NX;
                    softened[i] = .50 * z[i] + .25 * (z[u == 0 ? i : i - 1] + z[u == NX - 1 ? i : i + 1]);
                }
                for (int i = 0; i < z.length; i++)
                    z[i] = .50 * softened[i] + .25 * (softened[i < NX ? i : i - NX] +
                            softened[i >= z.length - NX ? i : i + NX]);
            }
            // Sun elevation and direction are world-fixed. Terrain casts shadows to the southeast.
            for (int i = 0; i < z.length; i++) {
                int u = i % NX, v = i / NX;
                double occlusion = 0;
                for (int j = 1; j <= Math.min(12, Math.min(u, v)); j++)
                    occlusion = Math.max(occlusion, z[i - j * (NX + 1)] - z[i] - j * .19);
                shade[i] = Math.min(.22, occlusion * .24);
            }
        }

        static boolean wet(int t) { return t == Terrain.WATER || t == Terrain.BRIDGE; }
        int tile(int x, int y) {
            return terrain[Math.max(0, Math.min(W - 1, x)) + W * Math.max(0, Math.min(H - 1, y))];
        }
        int hash(int x, int y) {
            int n = salt + x * 0x1b873593 + y * 0x52468d1b;
            n = (n ^ (n >>> 16)) * 0x7feb352d;
            n = (n ^ (n >>> 15)) * 0x846ca68b;
            return (n ^ (n >>> 16)) & 255;
        }
        double noise(int x, int y, int size) {
            int u = x / size, v = y / size;
            double a = (x % size) / (double)size, b = (y % size) / (double)size;
            return ((1 - b) * ((1 - a) * hash(u, v) + a * hash(u + 1, v))
                    + b * ((1 - a) * hash(u, v + 1) + a * hash(u + 1, v + 1))) / 255;
        }
        double elevation(double x, double y) {
            double u = Math.max(0, Math.min(NX - 1, x * 2 + 1));
            double v = Math.max(0, Math.min(NY - 1, y * 2 + 1));
            int a = Math.min(NX - 2, (int)u), b = Math.min(NY - 2, (int)v);
            int i = a + b * NX;
            u -= a;
            v -= b;
            // The diagonal is the same NW-SE edge used by the triangle renderer below.
            return (1 - Math.max(u, v)) * z[i] + Math.min(u, v) * z[i + NX + 1] +
                    (u > v ? (u - v) * z[i + 1] : (v - u) * z[i + NX]);
        }
    }

    /** Pure Java camera and software rasterizer. No Minecraft state or GL context is needed to test it. */
    static final class View {
        static final int P = 5;
        static final double TILT = .72, RISE = Math.sqrt(1 - TILT * TILT);
        final Mesh mesh;
        final double cos, sin, midX, midY;
        final int w, h;
        double scale = 1, left, top;

        View(Mesh mesh, int heading) {
            this.mesh = mesh;
            double theta = Math.toRadians(8 + 90 * heading);
            cos = Math.cos(theta);
            sin = Math.sin(theta);
            double span = Math.abs(cos) * Mesh.W + Math.abs(sin) * Mesh.H;
            double depth = Math.abs(sin) * Mesh.W + Math.abs(cos) * Mesh.H;
            w = (int)Math.ceil(P * (span + 2));
            h = (int)Math.ceil(P * (depth * TILT + 15));
            midX = w * .5;
            midY = h * .5 + 4 * P;
        }

        double fitScale(int width, int height) {
            return Math.min(width * (double)P / w, height * (double)P / h);
        }
        void camera(int x, int y, int width, int height, double cx, double cy, double scale) {
            this.scale = Math.max(1.e-6, scale);
            double dx = cx - Mesh.CX, dy = cy - Mesh.CY;
            left = x + width * .5 - this.scale * (midX / P + cos * dx + sin * dy);
            top = y + height * .5 - this.scale * (h * .5 / P + TILT * (cos * dy - sin * dx));
        }
        double u(double x, double y) {
            return midX + P * (cos * (x - Mesh.CX) + sin * (y - Mesh.CY));
        }
        double v(double x, double y, double z) {
            return midY + P * (TILT * (cos * (y - Mesh.CY) - sin * (x - Mesh.CX)) - RISE * z);
        }
        int projectX(double x, double y) { return (int)Math.round(left + scale * u(x, y) / P); }
        int projectY(double x, double y) {
            return (int)Math.round(top + scale * v(x, y, mesh.elevation(x, y)) / P);
        }
        double[] worldDelta(double dx, double dy) {
            return new double[]{(cos * dx - sin * dy / TILT) / scale, (sin * dx + cos * dy / TILT) / scale};
        }
        double[] point(double mx,double my) {
            double across = (mx - left) / scale - midX / P;
            double down = (my - top) / scale - midY / P;
            double lo = down / TILT, hi = lo + 9;
            // Trace an orthographic ray against the same piecewise-linear terrain as the bake.
            for (int n = 0; n < 22; n++) {
                double depth = (lo + hi) * .5;
                double x = Mesh.CX + cos * across - sin * depth;
                double y = Mesh.CY + sin * across + cos * depth;
                if (TILT * depth - RISE * mesh.elevation(x, y) < down) lo = depth;
                else hi = depth;
            }
            return new double[]{Mesh.CX+cos*across-sin*hi,Mesh.CY+sin*across+cos*hi};
        }
        int pick(int mx, int my) {
            var pos=point(mx,my);
            int tx=(int)Math.round(pos[0]),ty=(int)Math.round(pos[1]);
            // At low zoom a half-pixel of GUI rounding can cross a compressed rear slope.
            // Prefer an exact projected centre, breaking ties with the geometric hit above.
            if (scale < 8 && (!Terrain.valid(tx,ty)||projectX(tx,ty)!=mx||projectY(tx,ty)!=my)){
                int radius=Math.min(6,Math.max(1,(int)Math.ceil(2.6/scale)));
                double best=Double.POSITIVE_INFINITY;
                int match=-1;
                for(int j=Math.max(0,ty-radius);j<=Math.min(Mesh.H-1,ty+radius);j++)
                    for(int i=Math.max(0,tx-radius);i<=Math.min(Mesh.W-1,tx+radius);i++)
                        if(projectX(i,j)==mx&&projectY(i,j)==my){
                            double error=(i-pos[0])*(i-pos[0])+(j-pos[1])*(j-pos[1]);
                            if(error<best){match=j*Mesh.W+i;best=error;}
                        }
                if(match>=0)return match;
            }
            if (!Terrain.valid(tx, ty)) return -1;
            return ty * Mesh.W + tx;
        }

        int[] bake() {
            int[] rgb = new int[w * h];
            double[] rx = new double[mesh.z.length], ry = new double[mesh.z.length];
            for (int i = 0; i < rx.length; i++) {
                double x = (i % Mesh.NX - 1) * .5, y = (i / Mesh.NX - 1) * .5;
                rx[i] = u(x, y);
                ry[i] = v(x, y, mesh.z[i]);
            }
            for (int y = 0; y < Mesh.NY - 1; y++) {
                for (int x = 0; x < Mesh.NX - 1; x++) {
                    int a = x + Mesh.NX * y, d = a + Mesh.NX + 1;
                    triangle(rgb, rx, ry, a, a + 1, d);
                    triangle(rgb, rx, ry, a, d, a + Mesh.NX);
                }
            }
            slab(rgb);
            trees(rgb);
            return rgb;
        }

        private void triangle(int[] rgb, double[] rx, double[] ry, int a, int b, int c) {
            double x0 = rx[a], y0 = ry[a], dxb = rx[b] - x0, dyb = ry[b] - y0;
            double dxc = rx[c] - x0, dyc = ry[c] - y0;
            int x1 = (int)Math.floor(Math.min(x0, Math.min(rx[b], rx[c])));
            int y1 = (int)Math.floor(Math.min(y0, Math.min(ry[b], ry[c])));
            int x2 = (int)Math.ceil(Math.max(x0, Math.max(rx[b], rx[c])));
            int y2 = (int)Math.ceil(Math.max(y0, Math.max(ry[b], ry[c])));
            double inv = 1 / (dxb * dyc - dyb * dxc);
            double z = mesh.z[a], zb = mesh.z[b] - z, zc = mesh.z[c] - z;
            boolean upper = b == a + 1;
            double dx = 2 * (upper ? zb : zb - zc), dy = 2 * (upper ? zc - zb : zc);
            double light = (.76 + .50 * dx + .41 * dy) / Math.sqrt(1 + dx * dx + dy * dy);
            double shade = (mesh.shade[a] + mesh.shade[b] + mesh.shade[c]) / 3;
            double brightness = .5 + .67 * Math.max(0, light) - shade;
            int gx = a % Mesh.NX, gy = a / Mesh.NX;
            int type = mesh.tile(gx / 2, gy / 2);
            if (type == Terrain.HIGH || z > 1.8) {
                // A chipped stone surface on top of the large, navigable slopes.
                double facets = mesh.noise(gx, gy, 3) - .5;
                brightness += .41 * facets + (mesh.hash(gx, gy) - 128) * .00057;
            }
            for (int y = y1; y < y2; y++) {
                double py = y + .5 - y0;
                for (int x = x1; x < x2; x++) {
                    double px = x + .5 - x0;
                    double s = (px * dyc - py * dxc) * inv;
                    double t = (py * dxb - px * dyb) * inv;
                    if (s < -1.e-7 || t < -1.e-7 || s + t > 1.0000001) continue;
                    double ax = (gx + (upper ? s + t : s)) * .5;
                    double ay = (gy + (upper ? t : s + t)) * .5;
                    double height = z + s * zb + t * zc;
                    int color = surface(type, ax, ay, height, brightness);
                    rgb[x + w * y] = 0xff000000 | haze(color, y);
                }
            }
        }

        private int surface(int type, double x, double y, double z, double light) {
            int tx = (int)x, ty = (int)y;
            int px = (int)(x * P), py = (int)(y * P);
            int grain = mesh.hash(px, py), color;
            if (Mesh.wet(type)) {
                if (type == Terrain.BRIDGE) {
                    int band = py % P;
                    if (band == 0 || band > 3) return px % 5 < 2 ? 0xF9D890 : 0x553827;
                    return px % 3 == 0 ? 0x97643E : 0xF5C678;
                }
                boolean bank = px % P < 1 && !Mesh.wet(mesh.tile(tx - 1, ty))
                        || px % P > 3 && !Mesh.wet(mesh.tile(tx + 1, ty))
                        || py % P < 1 && !Mesh.wet(mesh.tile(tx, ty - 1))
                        || py % P > 3 && !Mesh.wet(mesh.tile(tx, ty + 1));
                int ripple = mesh.hash(px / 4, py);
                return bank ? 0x93C4B1 : ripple > 241 ? 0xB5D6C8 : ripple > 112 ? 0x5E8791 : 0x486F7B;
            }
            if(mesh.atlas.hasRoad(tx,ty)){
                double d=mesh.atlas.roadDistance(Terrain.blockX(x-.5),Terrain.blockZ(y-.5));
                if(d<6.)return shade(0xE5C28C,light);
            }
            if (type == Terrain.HIGH || z > 1.8) {
                double line = Math.min(2.9, 1.84 + y * .085) + (grain - 128) * .0010
                        + (mesh.noise(px, py, 15) - .5) * .98;
                color = z > line ? 0xEDE8DA : z > line - .18 ? 0xC5C0AE : z > 1.6 ? 0x807F79 : 0x959257;
            } else if (type == Terrain.FOREST) {
                color = grain > 165 ? 0x5F7A45 : 0x526C40;
            } else if (type == Terrain.SAND) {
                color = ((py + px / 4 + tx / 2) % 11 == 0) ? 0xC59E5E : 0xE4C180;
            } else {
                int lot = mesh.hash(tx / 3, ty / 2);
                color = lot > 195 ? 0xCDC078 : lot < 55 ? 0xA3AB63 : 0xB9B46A;
                if (lot > 178 && (px + py / 3) % 4 == 0) color = 0xA49650;
                if (z < .33) color = 0xC6B178;
            }
            return shade(color, light + (grain - 128) * .00038);
        }

        private static int shade(int color, double k) {
            int r = Math.min(255, (int)((color >>> 16) * k));
            int g = Math.min(255, (int)(((color >> 8) & 255) * k));
            int b = Math.min(255, (int)((color & 255) * k + Math.max(0, 1 - k) * 27));
            return r << 16 | g << 8 | b;
        }
        private int haze(int color, int y) {
            double t = Math.max(0, 1.0 - y * 1.6 / h);
            int f = (int)(t * t * 108), k = 256 - f;
            int rb = ((color & 0xFF00FF) * k + 0xDA00CF * f) >>> 8;
            int g = ((color & 0xFF00) * k + 0xDA00 * f) >>> 8;
            return (rb & 0xFF00FF) | (g & 0xFF00);
        }

        // Cut through the near edge of the mesh to reveal a layered rock/wood plinth.
        private void slab(int[] rgb) {
            for (int x = 0; x < w; x++) {
                int y = h - 1;
                while (y >= 0 && rgb[x + y * w] == 0) y--;
                if (y < 0) continue;
                double a = (x + .5 - midX) / P;
                double d1 = (Mesh.W * .5 + Math.signum(sin) * cos * a) / Math.abs(sin);
                double d2 = (Mesh.H * .5 - Math.signum(cos) * sin * a) / Math.abs(cos);
                int bottom = Math.min(h - 1, (int)(midY + P * (TILT * Math.min(d1, d2) + 1.05)));
                for (int j = y + 1; j <= bottom; j++) {
                    int band = bottom - j;
                    int c = band == 0 ? 0x302319 : band == 1 ? 0xD3A265 : band < 6 ? 0x533724 :
                            j == y + 1 ? 0x574529 : (j + mesh.hash(x / 6, 7) / 88) % 4 == 0 ? 0x805834 : 0x946C46;
                    rgb[x + w * j] = 0xff000000 | (d1 < d2 ? shade(c, .77) : c);
                }
            }
        }

        private void trees(int[] rgb) {
            for (int n = 0; n < mesh.terrain.length; n++) {
                int x = n % Mesh.W, y = n / Mesh.W;
                if (mesh.tile(x, y) != Terrain.FOREST) continue;
                int jitter = mesh.hash(x, y);
                if (jitter < 116) continue;
                double tx = x + (mesh.hash(x, -y) - 128) / 400.;
                double ty = y + (mesh.hash(-x, y) - 128) / 400.;
                int px = (int)Math.round(u(tx, ty));
                int py = (int)Math.round(v(tx, ty, mesh.elevation(tx, ty)));
                int size=3+jitter%5;
                if(py<=size||py>=h||px<3||px>w-4||mesh.atlas.hasRoad(x,y))continue;
                int light = haze(jitter > 132 ? 0x789752 : 0x69854D, py);
                int dark = haze(jitter > 132 ? 0x354A2D : 0x2F472E, py);
                for (int i = -2; i <= 2; i++) rgb[px + i + py * w] = 0xff000000 | dark;
                rgb[px + (py - 1) * w] = 0xff503922;
                for (int i = 2; i <= size; i++) {
                    int half = (size - i + (i % 3 == 2 ? 1 : 0)) / 3;
                    for (int j = -half; j <= half; j++) {
                        int color = j < 0 || i == size ? light : dark;
                        rgb[px + j + (py - i) * w] = 0xff000000 | color;
                    }
                }
            }
        }
    }
}


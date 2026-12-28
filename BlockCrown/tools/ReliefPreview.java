package cn.blockcrown.client;

import cn.blockcrown.sim.Terrain;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Headless visual/round-trip test. Run after compileJava, using the compiled mod classes on the classpath. */
public class ReliefPreview {
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(".localbuild/relief-test");
        Files.createDirectories(dir);
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 143748L;
        long start = System.nanoTime();
        var mesh = new ReliefMap.Mesh(seed);
        System.out.printf("Seed %d, mesh %.1f ms%n", seed, (System.nanoTime() - start) / 1e6);
        for (int i = 0; i < 4; i++) {
            var view = new ReliefMap.View(mesh, i);
            long bake = System.nanoTime();
            int[] rgb = view.bake();
            System.out.printf("Heading %d, %dx%d, bake %.1f ms%n",
                    i, view.w, view.h, (System.nanoTime() - bake) / 1e6);
            var image = new BufferedImage(view.w, view.h, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, view.w, view.h, rgb, 0, view.w);
            ImageIO.write(image, "png", dir.resolve("view-" + i + ".png").toFile());
            double fit = view.fitScale(640, 310);
            for (double zoom : new double[]{1, 2, 5}) {
                view.camera(7, 41, 640, 310, ReliefMap.Mesh.CX - (zoom==1?0:27.4), ReliefMap.Mesh.CY - (zoom==1?0:26.2), fit * zoom);
                long check = System.nanoTime();
                double error=0;
                int ties=0;
                int misses = 0, total = Terrain.W * Terrain.H;
                for (int k = 0; k < total; k++) {
                    int x = k % Terrain.W, y = k / Terrain.W;
                    int sx = view.projectX(x, y), sy = view.projectY(x, y);
                    // At low zoom several cells share the same integer GUI pixel. A hit
                    // must project back onto that pixel. Fractional projections must
                    // recover the exact block independently of display precision.
                    int hit=view.pick(sx,sy);
                    if (hit!=k) {
                        if(hit<0||view.projectX(hit%Terrain.W,hit/Terrain.W)!=sx||
                                view.projectY(hit%Terrain.W,hit/Terrain.W)!=sy)misses++;
                        else ties++;
                    }
                    double px=view.left+view.scale*view.u(x,y)/ReliefMap.View.P;
                    double py=view.top+view.scale*view.v(x,y,mesh.elevation(x,y))/ReliefMap.View.P;
                    var corr=view.point(px,py);
                    error=Math.max(error,Math.max(Math.abs(x-corr[0]),Math.abs(y-corr[1])));
                    if (zoom == 1 && (sx < 7 || sx > 647 || sy < 41 || sy > 351))
                        throw new AssertionError("Map cropped at fit scale");
                }
                System.out.printf("  max round-trip error %.8f blocks, shared pixels %d, no match %d%n",
                        error*Terrain.SCALE,ties,misses);
                if (misses>0||error*Terrain.SCALE>=.001||zoom>=5&&ties>0)throw new AssertionError("Projection or picking");
                int impossible = view.pick(-100000, -100000);
                if (impossible != -1) throw new AssertionError("Unexpected outside pick: " + impossible);
                System.out.printf("  Zoom %.0f, %d/%d centres, %.1f ms%n",
                        zoom, total - misses, total, (System.nanoTime() - check) / 1e6);
            }
        }
    }
}

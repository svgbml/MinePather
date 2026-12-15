package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.nio.file.Path;
import java.util.List;

/**
 * #path on a saved map from a start to goals: prints the route and every tick where the player's body box takes up
 * a cell holding a wall block (cobblestone_wall, andesite_wall...), and whether it then overlaps the wall's hitbox.
 * Usage: WallCheck map.json sx sy sz gx gy gz [gx gy gz ...]
 */
public final class WallCheck {
    public static void main(String[] args) throws Exception {
        MapFile map = MapFile.read(Path.of(args[0]));
        MoveRules.current = MoveRules.of(System.getProperty("mc", map.mc));
        World w = map.toWorld();
        int[] mb = map.bounds();
        double sx = Double.parseDouble(args[1]), sy = Double.parseDouble(args[2]), sz = Double.parseDouble(args[3]);
        for (int i = 4; i + 2 < args.length; i += 3) {
            Goal.Block g = new Goal.Block(Integer.parseInt(args[i]), Integer.parseInt(args[i + 1]), Integer.parseInt(args[i + 2]));
            PlanSettings s = new PlanSettings();
            s.cpuTimeBudget = true;
            long t0 = System.nanoTime();
            List<double[]> path = Lab.preview(w, mb, new PlayerSim(w, sx, sy, sz, 0), List.of(g), s, () -> false);
            double[] end = path.get(path.size() - 1);
            boolean made = Math.floor(end[0]) == g.x() && Math.floor(end[2]) == g.z() && Math.abs(end[1] - g.y()) < 1;
            System.out.printf("goal %s: %s, %d ticks, searched %.1f s, ends at %.2f %.2f %.2f%n", g, made ? "found" : "NOT found",
                    path.size() - 1, (System.nanoTime() - t0) / 1e9, end[0], end[1], end[2]);
            int c = ClipCheck.clip(w, path);
            if (c >= 0) System.out.printf("  CLIPS at tick %d: %.3f %.3f %.3f%n", c, path.get(c)[0], path.get(c)[1], path.get(c)[2]);
            String lastWall = null;
            for (int k = 0; k < path.size(); k++) {
                double[] q = path.get(k);
                String here = wallCells(w, q);
                if (here != null && !here.equals(lastWall))
                    System.out.printf("  tick %d at %.3f %.3f %.3f: body in the cell of %s%n", k, q[0], q[1], q[2], here);
                lastWall = here;
                if (Boolean.getBoolean("trace") && k % Integer.getInteger("every", 5) == 0) System.out.printf("    %4d %.2f %.2f %.2f%n", k, q[0], q[1], q[2]);
            }
        }
    }

    /** The wall blocks whose cells the body box (crouching height) takes up, or null. */
    static String wallCells(World w, double[] q) {
        StringBuilder sb = new StringBuilder();
        for (int x = (int) Math.floor(q[0] - 0.3); x <= (int) Math.floor(q[0] + 0.3 - 1e-9); x++)
            for (int y = (int) Math.floor(q[1]); y <= (int) Math.floor(q[1] + 1.5 - 1e-9); y++)
                for (int z = (int) Math.floor(q[2] - 0.3); z <= (int) Math.floor(q[2] + 0.3 - 1e-9); z++) {
                    BlockState st = w.get(x, y, z);
                    if (st != null && st.toString().contains("_wall") && !st.toString().contains("wall_")) sb.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(st).append("; ");
                }
        return sb.length() == 0 ? null : sb.toString();
    }
}

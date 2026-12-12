package io.github.svgbml.minepather.core.lab;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * A small in-game test course: the first {@code perFamily} jumps of each HardBatch family that the planner made at
 * least {@code minRate} of the time in a batch run, one per lane. Writes jump_course.mcfunction (the build) and
 * quick-stations.txt (lane, id, start x y z yaw, goal x y z), for a script that runs #goto on each in a real client.
 * <pre>
 * java -cp ... QuickWorld batch.csv outDir [perFamily=10] [minRate=0.8] [seed=1] [skipBlocks=a,b]
 * </pre>
 */
public final class QuickWorld {
    public static void main(String[] args) throws Exception {
        Path csv = Path.of(args[0]), out = Path.of(args[1]);
        int per = args.length > 2 ? Integer.parseInt(args[2]) : 10;
        double minRate = args.length > 3 ? Double.parseDouble(args[3]) : 0.8;
        long seed = args.length > 4 ? Long.parseLong(args[4]) : 1;
        Set<String> skip = args.length > 5 ? Set.of(args[5].split(",")) : Set.of();

        Set<String> good = new HashSet<>();
        for (String line : Files.readAllLines(csv)) {
            String[] f = line.split(";");
            if (f.length < 5 || f[0].equals("family") || f[0].equals("course") || !f[4].equals("possible")) continue;
            int att = Integer.parseInt(f[2]), made = Integer.parseInt(f[3]);
            if (att > 0 && made >= minRate * att) good.add(f[1]);
        }

        JumpCourse jc = new JumpCourse();
        Map<String, Integer> count = new HashMap<>();
        Random r = new Random(seed);
        for (int n = 0; n < 20000; n++) {
            HardBatch.Cfg c = HardBatch.gen(r, n);
            if (!good.contains(c.id()) || count.getOrDefault(c.family(), 0) >= per) continue;
            if (skip.stream().anyMatch(b -> c.id().contains(b))) continue;
            count.merge(c.family(), 1, Integer::sum);
            jc.add(c.family(), c.family(), c.id(), "possible", "", c.build());
        }
        jc.resolveConnections();
        jc.write(out);

        List<String> lines = new ArrayList<>();
        for (int i = 0; i < jc.stations.size(); i++) {
            JumpCourse.Station s = jc.stations.get(i);
            lines.add(String.format(Locale.ROOT, "%d;%s;%.3f %.3f %.3f %.0f;%d %d %d", i, s.name,
                    s.start[0], s.start[1], s.start[2], s.start[3], s.goal[0], s.goal[1], s.goal[2]));
        }
        Files.write(out.resolve("quick-stations.txt"), lines);
        System.out.println(jc.stations.size() + " jumps: " + count);
    }
}

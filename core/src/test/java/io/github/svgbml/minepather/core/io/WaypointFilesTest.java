package io.github.svgbml.minepather.core.io;

import io.github.svgbml.minepather.core.io.WaypointFiles.Waypoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The waypoint file readers, on small made-up files in the mods' formats (see WaypointFiles). */
class WaypointFilesTest {
    private static final String OVERWORLD = "minecraft:overworld", NETHER = "minecraft:the_nether", END = "minecraft:the_end";

    /** A points file as VoxelMap writes it: three header lines, then a line per waypoint. */
    private static final String POINTS = String.join("\n",
            "subworlds:",
            "oldNorthWorlds:",
            "seeds:",
            "name:Home,x:120,z:-45,y:64,enabled:true,red:0.0,green:1.0,blue:0.0,suffix:house,world:,dimensions:overworld#",
            "name:Tower,x:-300,z:800,y:150,enabled:true,red:1.0,green:0.0,blue:0.0,suffix:,world:,dimensions:overworld#",
            "name:Mine,x:5,z:6,y:-30,enabled:false,red:0.5,green:0.5,blue:0.5,suffix:pickaxe,world:,dimensions:overworld#",
            "name:Portal,x:800,z:-96,y:70,enabled:true,red:0.5,green:0.0,blue:1.0,suffix:,world:,dimensions:the_nether#",
            "name:Island,x:1000,z:0,y:60,enabled:true,red:0.5,green:0.0,blue:1.0,suffix:,world:,dimensions:the_end#",
            "");

    @Test
    void voxelMap() {
        assertEquals(List.of(new Waypoint("Home", 120, 64, -45, "VoxelMap"), new Waypoint("Tower", -300, 150, 800, "VoxelMap"),
                new Waypoint("Mine", 5, -30, 6, "VoxelMap")), WaypointFiles.parseVoxelMap(POINTS, OVERWORLD));
    }

    @Test
    void voxelMapKeepsOnlyThisDimension() {
        assertEquals(List.of("Portal"), WaypointFiles.parseVoxelMap(POINTS, NETHER).stream().map(Waypoint::name).toList());
        assertEquals(List.of("Island"), WaypointFiles.parseVoxelMap(POINTS, END).stream().map(Waypoint::name).toList());
        assertEquals(List.of(), WaypointFiles.parseVoxelMap(POINTS, "mymod:moon"));
        // one waypoint in two dimensions, a modded one by its full id, and a line that names none (the overworld)
        String more = "name:Both,x:16,z:-16,y:70,dimensions:overworld#the_nether#\n"
                + "name:Moon,x:1,z:2,y:3,dimensions:mymod:moon#\n"
                + "name:Nowhere,x:7,z:8,y:9,enabled:true\n";
        assertEquals(List.of("Both", "Nowhere"), WaypointFiles.parseVoxelMap(more, OVERWORLD).stream().map(Waypoint::name).toList());
        assertEquals(List.of("Both"), WaypointFiles.parseVoxelMap(more, NETHER).stream().map(Waypoint::name).toList());
        assertEquals(List.of("Moon"), WaypointFiles.parseVoxelMap(more, "mymod:moon").stream().map(Waypoint::name).toList());
    }

    @Test
    void voxelMapNetherIsAtOverworldScale() {
        // VoxelMap keeps x and z at overworld scale and shows them in the nether as (int) (x / 8), rounded toward 0
        assertEquals(List.of(new Waypoint("Portal", 100, 70, -12, "VoxelMap")), WaypointFiles.parseVoxelMap(POINTS, NETHER));
        assertEquals(List.of(new Waypoint("Both", 2, 70, -2, "VoxelMap")),
                WaypointFiles.parseVoxelMap("name:Both,x:16,z:-16,y:70,dimensions:overworld#the_nether#", NETHER));
        assertEquals(List.of(new Waypoint("Both", 16, 70, -16, "VoxelMap")),
                WaypointFiles.parseVoxelMap("name:Both,x:16,z:-16,y:70,dimensions:overworld#the_nether#", OVERWORLD));
    }

    @Test
    void voxelMapUnescapesNames() {
        String text = "name:Base~comma~ east~colon~ door,x:1,z:2,y:3,world:,dimensions:overworld#\n"
                + "name:a~slash~b ~less~3 ~question~ ~star~,x:1,z:2,y:3,world:,dimensions:overworld#\n";
        assertEquals(List.of("Base, east: door", "a/b <3 ? *"),
                WaypointFiles.parseVoxelMap(text, OVERWORLD).stream().map(Waypoint::name).toList());
    }

    @Test
    void voxelMapReadsOldNumberDimensions() {
        // older VoxelMap wrote dimensions as numbers, and a deathpoints line in the header
        String text = "subworlds:\noldNorthWorlds:\nseeds:\ndeathpoints:1\n"
                + "name:Old home,x:10,z:20,y:70,enabled:true,red:0.5,green:0.5,blue:0.5,suffix:,world:,dimensions:0#\n"
                + "name:Old fortress,x:-80,z:160,y:40,enabled:true,red:0.5,green:0.5,blue:0.5,suffix:,world:,dimensions:-1#\n"
                + "name:Old end,x:0,z:0,y:50,enabled:true,red:0.5,green:0.5,blue:0.5,suffix:,world:,dimensions:1#\n";
        assertEquals(List.of(new Waypoint("Old home", 10, 70, 20, "VoxelMap")), WaypointFiles.parseVoxelMap(text, OVERWORLD));
        assertEquals(List.of(new Waypoint("Old fortress", -10, 40, 20, "VoxelMap")), WaypointFiles.parseVoxelMap(text, NETHER));
        assertEquals(List.of(new Waypoint("Old end", 0, 50, 0, "VoxelMap")), WaypointFiles.parseVoxelMap(text, END));
    }

    @Test
    void voxelMapNamesTheSubworld() {
        String text = "subworlds:Survival,Creative~comma~ old,\n"
                + "name:Spawn,x:0,z:0,y:64,world:Survival,dimensions:overworld#\n"
                + "name:Spawn,x:9,z:9,y:64,world:Creative~comma~ old,dimensions:overworld#\n";
        assertEquals(List.of("Spawn (Survival)", "Spawn (Creative, old)"),
                WaypointFiles.parseVoxelMap(text, OVERWORLD).stream().map(Waypoint::name).toList());
    }

    @Test
    void voxelMapSkipsBrokenLines() {
        String text = "subworlds:a,b,\nseeds:all#123,\n"
                + "name:Good,x:1,z:2,y:3,dimensions:overworld#\n"
                + "name:No x,x:many,z:2,y:3,dimensions:overworld#\n"
                + "x:1,z:2,y:3,dimensions:overworld#\n"
                + "name:,x:1,z:2,y:3,dimensions:overworld#\n"
                + "garbage\n"
                + ",,,\n"
                + "name:No height,x:4,z:5,dimensions:overworld#\n";
        assertEquals(List.of(new Waypoint("Good", 1, 3, 2, "VoxelMap"), new Waypoint("No height", 4, null, 5, "VoxelMap")),
                WaypointFiles.parseVoxelMap(text, OVERWORLD));
    }

    @Test
    void xaeroReadsAsBefore() {
        String text = String.join("\n",
                "#",
                "#waypoint:name:initials:x:y:z:color:disabled:type:set:rotate_on_tp:tp_yaw:visibility_type:destination",
                "#",
                "waypoint:Home:H:100:64:-20:6:false:0:gui.xaero_default:false:0:0:false",
                "waypoint:gui.xaero_deathpoint:D:5:70:5:0:false:1:gui.xaero_default:false:0:0:false",
                "waypoint:gui.xaero_deathpoint_old:D:6:71:6:0:false:1:gui.xaero_default:false:0:0:false",
                "waypoint:Shop§§ east:S:-1:80:-2:3:false:0:gui.xaero_default:false:0:0:false",
                "waypoint:Somewhere:S:300:~:-400:3:false:0:gui.xaero_default:false:0:0:false",
                "waypoint:Broken:B:x:1:2:3:false:0:gui.xaero_default:false:0:0:false",
                "waypoint:Short:S:1:2:3",
                "sets:gui.xaero_default");
        assertEquals(List.of(new Waypoint("Home", 100, 64, -20, "Xaero"), new Waypoint("Latest Death", 5, 70, 5, "Xaero"),
                new Waypoint("Old Death", 6, 71, 6, "Xaero"), new Waypoint("Shop: east", -1, 80, -2, "Xaero"),
                new Waypoint("Somewhere", 300, null, -400, "Xaero")), WaypointFiles.parseXaero(text));
        assertEquals("Somewhere: 300 ? -400 (Xaero)", new Waypoint("Somewhere", 300, null, -400, "Xaero").toString());
    }
}

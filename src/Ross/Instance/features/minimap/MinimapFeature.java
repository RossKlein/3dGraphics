package Ross.Instance.features.minimap;

import Ross.Modules.Job;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.Tick;
import Ross.Modules.world.terrain.region.MapPainter;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * A map of the ground around the camera, north up, in the colours of {@link MapPainter}. It only shows regions that the
 * terrain has made for itself, and has none made. M goes from the small map to the large one, to none and back.
 */
public final class MinimapFeature implements SceneFeature {

    private final Regions         regions;
    private final MinimapRenderer renderer;

    /** Those painted or being painted. Of the update thread. */
    private final Set<RegionCoord> asked = new HashSet<>();

    private boolean wasDown;

    /**
     * @param regions finished ones, from any thread; null for those that are not
     * @param hidden  whether the map is not to be seen now, from any thread
     */
    public MinimapFeature(Regions regions, BooleanSupplier hidden) {
        this.regions  = regions;
        this.renderer = new MinimapRenderer(hidden);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public List<Job> update(Tick tick) {
        boolean down = tick.input().isKeyDown(GLFW.GLFW_KEY_M);
        if (down && !wasDown) renderer.nextSize();
        wasDown = down;

        Vec3f       camera = tick.camera().position();
        double      reach  = MinimapRenderer.REACH;
        RegionCoord from   = RegionCoord.at(camera.x() - reach, camera.z() - reach);
        RegionCoord to     = RegionCoord.at(camera.x() + reach, camera.z() + reach);
        asked.removeIf(c -> c.x() < from.x() || c.x() > to.x() || c.z() < from.z() || c.z() > to.z());

        List<Job> jobs = new ArrayList<>();
        for (int z = from.z(); z <= to.z(); z++) {
            for (int x = from.x(); x <= to.x(); x++) {
                RegionCoord which = new RegionCoord(x, z);
                if (regions.at(which) != null && asked.add(which)) jobs.add(painting(which));
            }
        }
        return jobs;
    }

    private Job painting(RegionCoord which) {
        // Held from here on, as the terrain may forget them before the job runs.
        Map<RegionCoord, Region> near = new HashMap<>();
        for (int z = -1; z <= 1; z++) {
            for (int x = -1; x <= 1; x++) {
                RegionCoord coord  = new RegionCoord(which.x() + x, which.z() + z);
                Region      region = regions.at(coord);
                if (region != null) near.put(coord, region);
            }
        }
        // Forgotten between the caller's look and this one: the next tick sees that it is gone.
        if (!near.containsKey(which)) asked.remove(which);

        Job job = new Job() {
            @Override public void code() {
                if (near.containsKey(which)) renderer.show(which, new MapPainter(near::get).paint(which));
            }
        };
        job.name       = "minimap " + which.x() + "," + which.z();
        job.priority   = Job.Priority.LOW;
        job.background = true;
        return job;
    }
}
